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
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.example.data.local.AppLockDatabase
import com.example.data.local.AppLockPreferences
import com.example.data.local.LockedAppEntity
import com.example.data.model.LockTimeout
import com.example.data.repository.AppRepository
import com.example.ui.LockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight, event-driven Accessibility Service for real-time foreground app detection.
 *
 * Key reliability guarantees:
 * - Ignores keyboards/IMEs, permission prompts, autofill, photo pickers, dialogs, bottom sheets,
 *   and system UI overlays so internal navigation inside unlocked apps (e.g. WhatsApp Chats/Settings,
 *   Instagram Notes/Profile/Settings, YouTube, Gallery, Chrome) NEVER triggers unwanted lock pop-ups.
 * - Detects Android Sharesheet (ACTION_SEND / ACTION_SEND_MULTIPLE) and temporary share-target
 *   Activities without disrupting or crashing the share workflow.
 * - Never interrupts UPI/NPCI payment PIN screens or system biometric confirmation dialogs.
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
    private val lockedAppCache = ConcurrentHashMap<String, LockedAppEntity>()

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                AppSessionManager.onScreenOff()
            }
        }
    }

    private val callReceiver = CallStateReceiver()

    companion object {
        private const val TAG = "AppAccessibilityService"

        private val _isRunningFlow = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunningFlow.asStateFlow()

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        _isRunningFlow.value = true
        initDependencies()
        AppSessionManager.initSystemPackages(this)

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
        } catch (e: Exception) {
            Log.w(TAG, "Unable to register call state receiver", e)
        }

        // Lean, battery-friendly configuration without reading screen content
        val info = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.DEFAULT
            notificationTimeout = 50
        }
        serviceInfo = info

        serviceScope.launch(Dispatchers.IO) {
            try {
                val initialList = db.lockedAppDao().getAllLockedAppsSync()
                lockedAppCache.clear()
                initialList.forEach { lockedAppCache[it.packageName] = it }
                AppSessionManager.syncProtectedPackages(initialList.map { it.packageName })
            } catch (e: Exception) {
                Log.w(TAG, "Initial accessibility protected package sync failed", e)
            }
        }

        serviceScope.launch {
            db.lockedAppDao().getAllLockedApps().collect { list ->
                lockedAppCache.clear()
                list.forEach { lockedAppCache[it.packageName] = it }
                AppSessionManager.syncProtectedPackages(list.map { it.packageName })
            }
        }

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
        val classStr = event.className?.toString()

        initDependencies()

        // Respect global protection toggle
        if (!preferences.isServiceEnabled()) return

        // If phone lockscreen (keyguard) is active or screen is off, do not trigger app lock
        if (keyguardManager.isKeyguardLocked || !powerManager.isInteractive) return

        // If phone call is ringing or active, never trigger app lock
        if (AppSessionManager.isCallActive() || AppSessionManager.isCallRelatedPackage(targetPackage)) return

        // 1. Android Sharesheet / Chooser / Resolver: preserve origin app and track share handoff
        if (AppSessionManager.isSharesheetEvent(targetPackage, classStr)) {
            AppSessionManager.recordSharesheetOpened(AppSessionManager.currentForegroundPackage)
            return
        }

        // 2. Transient system UI, keyboards/IMEs, permission prompts, photo pickers,
        //    NPCI UPI PIN & payment biometric confirmation: keep current unlocked app alive!
        if (AppSessionManager.isTransientSystemPackage(targetPackage, classStr) ||
            AppSessionManager.isPaymentSecurityEvent(targetPackage, classStr)
        ) {
            AppSessionManager.keepAliveActiveApp()
            return
        }

        // 3. Home Launcher or Recents: genuine exit / transition
        if (AppSessionManager.isLauncher(targetPackage, classStr)) {
            AppSessionManager.onForegroundPackageChanged(
                targetPackage,
                preferences.getLockTimeout(),
                packageName,
                classStr
            )
            return
        }

        // 4. Ongoing share workflow into a temporary share target (e.g. PhonePe -> WhatsApp ContactPicker):
        //    Track transition cleanly without popping LockActivity or tearing down ACTION_SEND payload.
        if (AppSessionManager.shouldAllowShareWorkflow(targetPackage, classStr)) {
            AppSessionManager.onForegroundPackageChanged(
                targetPackage,
                preferences.getLockTimeout(),
                packageName,
                classStr
            )
            return
        }

        // 5. Fast-path for an already-unlocked app staying in the foreground (internal navigation,
        //    Instagram Notes, Stories, Reels, menus, camera, dialogs): NEVER re-lock or query DB!
        if (targetPackage == AppSessionManager.currentForegroundPackage &&
            AppSessionManager.isAppUnlocked(targetPackage)
        ) {
            AppSessionManager.keepAlive(targetPackage)
            return
        }

        // 6. Unprotected package without scheduled lock: update foreground tracking and return
        if (!AppSessionManager.isPackageProtected(targetPackage) &&
            !AppSessionManager.hasScheduledCandidate(targetPackage)
        ) {
            // Only update foreground package on genuine Activity windows, not transient popups/toasts
            if (isActivityEvent(targetPackage, classStr)) {
                AppSessionManager.onForegroundPackageChanged(
                    targetPackage,
                    preferences.getLockTimeout(),
                    packageName,
                    classStr
                )
            }
            return
        }

        // 7. Only trigger lock on genuine Activity windows — never dialogs, bottom sheets,
        //    notifications, quick replies, toasts, popups, or call activities.
        if (!isActivityEvent(targetPackage, classStr)) {
            if (AppSessionManager.isAppUnlocked(targetPackage)) {
                AppSessionManager.keepAlive(targetPackage)
            }
            return
        }

        serviceScope.launch {
            checkAndLockPackage(targetPackage, classStr)
        }
    }

    private fun isActivityEvent(targetPackage: String, className: CharSequence?): Boolean {
        if (className == null) return false
        val classStr = className.toString()
        if (classStr.isEmpty()) return false

        // Filter out notifications, quick replies, remote inputs, overlays, dialogs, bottom sheets, popups
        if (AppSessionManager.isNotificationOrSystemOverlay(classStr)) {
            return false
        }

        // Never lock incoming call, in-call screen, or VoIP activities (e.g. WhatsApp Call)
        if (AppSessionManager.isCallRelatedActivity(classStr)) {
            return false
        }

        // Never lock NPCI UPI PIN / payment biometric / 3DS security screens
        if (AppSessionManager.isPaymentSecurityEvent(targetPackage, classStr)) {
            return false
        }

        val lower = classStr.lowercase()
        if (lower.contains("toast") ||
            lower.contains("popupwindow") ||
            lower.contains("tooltip") ||
            lower.contains("menu")
        ) {
            return false
        }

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
            packageManager.getActivityInfo(componentName, 0)
            return true
        } catch (_: PackageManager.NameNotFoundException) {
            // Expected for non-Activity view classes
        } catch (e: Exception) {
            Log.w(TAG, "Error inspecting component info for $targetPackage", e)
        }

        // If we know the package's declared Activities and this class isn't one of them,
        // treat it as an internal view/sheet/dialog rather than a fresh Activity launch!
        if (activities.isNotEmpty()) {
            return false
        }

        return !classStr.startsWith("android.widget.") && !classStr.startsWith("android.view.")
    }

    private suspend fun checkAndLockPackage(targetPackage: String, className: String?) {
        if (targetPackage == packageName) return
        if (AppSessionManager.isTransientSystemPackage(targetPackage, className) ||
            AppSessionManager.isLauncher(targetPackage, className)
        ) {
            return
        }
        if (AppSessionManager.isInActiveShareWorkflowFor(targetPackage)) return

        val isScheduledNow = if (AppSessionManager.hasScheduledCandidate(targetPackage)) {
            repository.isPackageScheduledToLock(targetPackage)
        } else {
            false
        }
        AppSessionManager.setScheduledLockActive(targetPackage, isScheduledNow)

        if (!AppSessionManager.isPackageProtected(targetPackage)) {
            AppSessionManager.onForegroundPackageChanged(targetPackage, preferences.getLockTimeout(), packageName, className)
            return
        }

        val globalLockTimeout = preferences.getLockTimeout()
        val lockedEntity = lockedAppCache[targetPackage]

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

        AppSessionManager.onForegroundPackageChanged(targetPackage, effectiveTimeout, packageName, className)

        // Centralized anti-duplicate and authentication session guard
        if (AppSessionManager.canLaunchLockScreen(targetPackage, effectiveTimeout, packageName, className)) {
            launchLockActivity(targetPackage)
        }
    }

    private fun launchLockActivity(targetPackage: String) {
        AppSessionManager.recordLockInitiated(targetPackage)

        val intent = Intent(this, LockActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_NO_ANIMATION or
                Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            putExtra(LockActivity.EXTRA_PACKAGE_NAME, targetPackage)
        }

        @Suppress("DEPRECATION")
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

        var launched = false
        try {
            fullScreenPendingIntent.send(this, 0, null, null, null, null, activityOptions)
            launched = true
        } catch (e: Exception) {
            Log.w(TAG, "PendingIntent launch failed, trying startActivity", e)
        }

        if (!launched) {
            try {
                startActivity(intent, activityOptions)
            } catch (e: Exception) {
                Log.w(TAG, "startActivity with options failed, trying direct startActivity", e)
                try {
                    startActivity(intent)
                } catch (inner: Exception) {
                    Log.w(TAG, "Fallback startActivity failed", inner)
                    AppSessionManager.recordLockDismissed()
                }
            }
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        _isRunningFlow.value = false
        packageActivitiesCache.clear()
        lockedAppCache.clear()
        try {
            unregisterReceiver(screenReceiver)
        } catch (e: Exception) {
            Log.w(TAG, "Error unregistering screenReceiver", e)
        }
        try {
            unregisterReceiver(callReceiver)
        } catch (e: Exception) {
            Log.w(TAG, "Error unregistering callReceiver", e)
        }
        serviceScope.cancel()
    }
}
