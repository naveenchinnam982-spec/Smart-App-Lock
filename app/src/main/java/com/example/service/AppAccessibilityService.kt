package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.example.data.local.AppLockDatabase
import com.example.data.local.AppLockPreferences
import com.example.data.model.LockTimeout
import com.example.data.repository.AppRepository
import com.example.ui.LockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * High-performance, lightweight Accessibility Service for instantaneous (0ms) event-driven
 * foreground package detection. Captures WINDOW_STATE_CHANGED events from the
 * Android window manager and immediately triggers the lock authentication overlay
 * only when an actual Activity of a protected app is brought to the foreground.
 */
class AppAccessibilityService : AccessibilityService() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Default + serviceJob)

    private lateinit var preferences: AppLockPreferences
    private lateinit var db: AppLockDatabase
    private lateinit var repository: AppRepository
    private lateinit var powerManager: PowerManager
    private lateinit var keyguardManager: KeyguardManager

    private val packageActivitiesCache = ConcurrentHashMap<String, Set<String>>()

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                AppSessionManager.relockAll()
            }
        }
    }

    private val callReceiver = CallStateReceiver()

    companion object {
        @Volatile
        var isRunning: Boolean = false
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        initDependencies()
        AppSessionManager.initDefaultLauncher(this)

        val screenFilter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            screenFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        try {
            val callFilter = IntentFilter("android.intent.action.PHONE_STATE")
            ContextCompat.registerReceiver(
                this,
                callReceiver,
                callFilter,
                ContextCompat.RECEIVER_EXPORTED
            )
        } catch (_: Exception) {}

        // Lean, battery-friendly configuration without FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
        val info = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.DEFAULT
            notificationTimeout = 50
        }
        serviceInfo = info

        // Synchronously load initial protected packages on IO
        serviceScope.launch(Dispatchers.IO) {
            try {
                val initialList = db.lockedAppDao().getAllLockedAppsSync().map { it.packageName }
                AppSessionManager.syncProtectedPackages(initialList)
            } catch (_: Exception) {}
        }

        // Synchronize protected packages in-memory cache in real time
        serviceScope.launch {
            db.lockedAppDao().getAllLockedApps().collect { list ->
                AppSessionManager.syncProtectedPackages(list.map { it.packageName })
            }
        }

        // Synchronize scheduled app lock candidates in real time
        serviceScope.launch {
            db.lockedAppDao().getAllSchedules().collect { schedules ->
                val enabledPkgs = schedules.filter { it.isEnabled }.map { it.packageName }
                AppSessionManager.syncScheduledCandidatePackages(enabledPkgs)
            }
        }
    }

    private fun initDependencies() {
        if (!::preferences.isInitialized) {
            preferences = AppLockPreferences.getInstance(this)
            db = AppLockDatabase.getInstance(this)
            repository = AppRepository(this)
            powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val targetPackage = event.packageName?.toString() ?: return
        if (targetPackage.isEmpty() || targetPackage == packageName) return

        initDependencies()

        // Respect global protection toggle
        if (!preferences.isServiceEnabled()) return

        // If phone lockscreen (keyguard) is active or screen is off, do not trigger app lock
        if (keyguardManager.isKeyguardLocked || !powerManager.isInteractive) return

        // If phone call is ringing or active, never trigger app lock
        if (AppSessionManager.isCallActive() || AppSessionManager.isCallRelatedPackage(targetPackage)) return

        // If system UI (notification shade, volume panel, status bar, keyboards) or launcher: update session & return
        if (AppSessionManager.isSystemUi(targetPackage) || AppSessionManager.isLauncher(targetPackage)) {
            AppSessionManager.onForegroundPackageChanged(targetPackage, preferences.getLockTimeout(), packageName)
            return
        }

        // Only process if the package is explicitly locked or has an enabled schedule
        if (!AppSessionManager.isPackageProtected(targetPackage) &&
            !AppSessionManager.hasScheduledCandidate(targetPackage)
        ) {
            AppSessionManager.onForegroundPackageChanged(targetPackage, preferences.getLockTimeout(), packageName)
            return
        }

        // Crucial: Only trigger if the event represents an actual Activity of the protected app,
        // and NEVER a notification banner, quick reply, call screen, toast, popup, or background widget!
        if (!isActivityEvent(targetPackage, event.className)) {
            return
        }

        serviceScope.launch {
            checkAndLockPackage(targetPackage)
        }
    }

    private fun isActivityEvent(targetPackage: String, className: CharSequence?): Boolean {
        if (className == null) return true
        val classStr = className.toString()
        if (classStr.isEmpty()) return true

        // Filter out notifications, quick replies, remote inputs, overlays, dialogs, popups
        if (AppSessionManager.isNotificationOrSystemOverlay(classStr)) {
            return false
        }

        // Never lock incoming call, in-call screen, or VoIP activities (e.g. WhatsApp Call)
        if (AppSessionManager.isCallRelatedActivity(classStr)) {
            return false
        }

        val lower = classStr.lowercase()
        // Toasts, popup windows, and menus should not trigger app lock
        if (lower.contains("toast") || lower.contains("popupwindow") || lower.contains("tooltip")) {
            return false
        }

        // Explicit Activity class names
        if (lower.contains("activity")) {
            return true
        }

        val activities = packageActivitiesCache.computeIfAbsent(targetPackage) { pkg ->
            try {
                val pkgInfo = packageManager.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
                pkgInfo.activities?.map { it.name }?.toSet() ?: emptySet()
            } catch (_: Exception) {
                emptySet()
            }
        }

        if (activities.isNotEmpty()) {
            if (activities.contains(classStr)) return true
            if (classStr.startsWith(".") && activities.contains(targetPackage + classStr)) return true
        }

        try {
            val componentName = if (classStr.startsWith(".")) {
                ComponentName(targetPackage, targetPackage + classStr)
            } else {
                ComponentName(targetPackage, classStr)
            }
            if (packageManager.getActivityInfo(componentName, 0) != null) {
                return true
            }
        } catch (_: Exception) {}

        // For a protected package, if the window event is not a system UI/widget element,
        // treat it as an activity opening so the lock reliably triggers
        return !classStr.startsWith("android.widget.") && !classStr.startsWith("android.view.")
    }

    private suspend fun checkAndLockPackage(targetPackage: String) {
        if (targetPackage == packageName) return
        if (AppSessionManager.isSystemUi(targetPackage) || AppSessionManager.isLauncher(targetPackage)) return

        val isScheduledNow = if (AppSessionManager.hasScheduledCandidate(targetPackage)) {
            repository.isPackageScheduledToLock(targetPackage)
        } else {
            false
        }
        AppSessionManager.setScheduledLockActive(targetPackage, isScheduledNow)

        if (!AppSessionManager.isPackageProtected(targetPackage)) {
            AppSessionManager.onForegroundPackageChanged(targetPackage, preferences.getLockTimeout(), packageName)
            return
        }

        val globalLockTimeout = preferences.getLockTimeout()
        val lockedEntity = db.lockedAppDao().getLockedApp(targetPackage)

        // Check Guest Mode whitelist
        if (preferences.isGuestModeEnabled() && lockedEntity?.isGuestAllowed == true) {
            return
        }

        // Determine effective timeout for this app
        val effectiveTimeout = if (preferences.isMaximumSecurityMode()) {
            LockTimeout.IMMEDIATELY
        } else if (!lockedEntity?.customTimeout.isNullOrEmpty()) {
            LockTimeout.fromName(lockedEntity?.customTimeout)
        } else {
            globalLockTimeout
        }

        AppSessionManager.onForegroundPackageChanged(targetPackage, effectiveTimeout, packageName)

        // Centralized anti-duplicate and authentication session guard
        if (AppSessionManager.canLaunchLockScreen(targetPackage, effectiveTimeout, packageName)) {
            launchLockActivity(targetPackage)
        }
    }

    private fun launchLockActivity(targetPackage: String) {
        AppSessionManager.recordLockInitiated(targetPackage)

        val intent = Intent(this, LockActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            putExtra(LockActivity.EXTRA_PACKAGE_NAME, targetPackage)
        }

        val activityOptions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ActivityOptions.makeBasic().apply {
                setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                )
            }.toBundle()
        } else {
            ActivityOptions.makeBasic().toBundle()
        }

        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            AppMonitorService.NOTIFICATION_LOCK_OVERLAY_ID,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // Layer 1: Background activity start via PendingIntent; only fall back to Layer 2 if it fails
        var launched = false
        try {
            fullScreenPendingIntent.send(this, 0, null, null, null, null, activityOptions)
            launched = true
        } catch (e: Exception) {
            android.util.Log.w("AppAccessibilityService", "PendingIntent launch failed, trying startActivity", e)
        }

        if (!launched) {
            try {
                startActivity(intent, activityOptions)
            } catch (_: Exception) {
                try {
                    startActivity(intent)
                } catch (e: Exception) {
                    android.util.Log.w("AppAccessibilityService", "Fallback startActivity failed", e)
                    AppSessionManager.recordLockDismissed()
                }
            }
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Exception) {}
        try {
            unregisterReceiver(callReceiver)
        } catch (_: Exception) {}
        serviceScope.cancel()
    }
}
