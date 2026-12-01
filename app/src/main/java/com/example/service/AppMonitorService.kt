package com.example.service

import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppLockDatabase
import com.example.data.local.AppLockPreferences
import com.example.data.model.LockTimeout
import com.example.data.repository.AppRepository
import com.example.ui.LockActivity
import com.example.utils.PermissionUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AppMonitorService : Service() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Default + serviceJob)

    private lateinit var preferences: AppLockPreferences
    private lateinit var db: AppLockDatabase
    private lateinit var repository: AppRepository
    private lateinit var usageStatsManager: UsageStatsManager
    private lateinit var powerManager: PowerManager
    private lateinit var keyguardManager: KeyguardManager
    private lateinit var notificationManager: NotificationManager

    private var monitorJob: Job? = null
    private var lastForegroundPackage: String? = null

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    AppSessionManager.relockAll()
                }
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> {
                    // Update keyguard / interaction state
                }
            }
        }
    }

    private val callReceiver = CallStateReceiver()

    companion object {
        const val NOTIFICATION_CHANNEL_ID = "app_lock_protection_channel"
        const val NOTIFICATION_LOCK_OVERLAY_CHANNEL_ID = "app_lock_security_overlay_channel"
        const val NOTIFICATION_ID = 1001
        const val NOTIFICATION_LOCK_OVERLAY_ID = 2002
        private const val CHECK_INTERVAL_MS = 250L

        fun start(context: Context) {
            val intent = Intent(context, AppMonitorService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, AppMonitorService::class.java)
            context.stopService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        preferences = AppLockPreferences.getInstance(this)
        db = AppLockDatabase.getInstance(this)
        repository = AppRepository(this)
        usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        AppSessionManager.initDefaultLauncher(this)

        val screenFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this,
            screenStateReceiver,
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

        createNotificationChannels()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                buildForegroundNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, buildForegroundNotification())
        }

        // Initialize in-memory protected packages synchronously via IO
        serviceScope.launch(Dispatchers.IO) {
            try {
                val initialList = db.lockedAppDao().getAllLockedAppsSync().map { it.packageName }
                AppSessionManager.syncProtectedPackages(initialList)
            } catch (_: Exception) {}
        }

        // Keep AppSessionManager in-memory registry synchronized with database in real-time
        serviceScope.launch {
            db.lockedAppDao().getAllLockedApps().collect { list ->
                AppSessionManager.syncProtectedPackages(list.map { it.packageName })
            }
        }

        // Keep scheduled app lock candidates synchronized
        serviceScope.launch {
            db.lockedAppDao().getAllSchedules().collect { schedules ->
                val enabledPkgs = schedules.filter { it.isEnabled }.map { it.packageName }
                AppSessionManager.syncScheduledCandidatePackages(enabledPkgs)
            }
        }

        startMonitoring()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!preferences.isServiceEnabled()) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(screenStateReceiver)
        } catch (_: Exception) {}
        try {
            unregisterReceiver(callReceiver)
        } catch (_: Exception) {}
        monitorJob?.cancel()
        serviceScope.cancel()
    }

    private fun startMonitoring() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            while (isActive) {
                try {
                    // Adaptive battery-friendly polling:
                    // - Accessibility active: low-overhead 2000ms heartbeat (Accessibility handles 0ms detection)
                    // - Usage Access revoked or screen off: slow 3000ms backoff to conserve battery
                    // - Active Usage Access fallback: 500ms responsive interval
                    val interval = when {
                        AppAccessibilityService.isRunning -> 2000L
                        !powerManager.isInteractive || !PermissionUtils.hasUsageAccessPermission(this@AppMonitorService) -> 3000L
                        else -> 500L
                    }
                    delay(interval)
                    checkForegroundApp()
                } catch (e: Exception) {
                    android.util.Log.w("AppMonitorService", "Monitor cycle error", e)
                    delay(1500L)
                }
            }
        }
    }

    private suspend fun checkForegroundApp() {
        if (!preferences.isServiceEnabled()) {
            return
        }

        // When Accessibility Service is active, it receives 0ms real-time window events.
        // Avoid polling delayed UsageStatsManager events that can conflict or cause race conditions.
        if (AppAccessibilityService.isRunning) {
            return
        }

        // Never lock while a phone call is incoming or in progress
        if (AppSessionManager.isCallActive()) {
            return
        }

        if (!powerManager.isInteractive) {
            AppSessionManager.relockAll()
            return
        }

        // If phone lockscreen (keyguard) is active, do not trigger app lock
        if (keyguardManager.isKeyguardLocked) {
            return
        }

        if (!PermissionUtils.hasUsageAccessPermission(this)) {
            return
        }

        val foregroundPkg = getForegroundPackage() ?: return

        // Never lock self
        if (foregroundPkg == packageName) {
            return
        }

        // Never lock phone/dialer or in-call UI
        if (AppSessionManager.isCallRelatedPackage(foregroundPkg)) {
            return
        }

        // Never lock system UI or launcher
        if (AppSessionManager.isSystemUi(foregroundPkg) || AppSessionManager.isLauncher(foregroundPkg)) {
            AppSessionManager.onForegroundPackageChanged(foregroundPkg, preferences.getLockTimeout(), packageName)
            return
        }

        // Check active time schedules if candidate exists
        if (AppSessionManager.hasScheduledCandidate(foregroundPkg)) {
            val isScheduledNow = repository.isPackageScheduledToLock(foregroundPkg)
            AppSessionManager.setScheduledLockActive(foregroundPkg, isScheduledNow)
        }

        // Check if package is actually protected (explicitly locked or scheduled now)
        if (!AppSessionManager.isPackageProtected(foregroundPkg)) {
            AppSessionManager.onForegroundPackageChanged(foregroundPkg, preferences.getLockTimeout(), packageName)
            return
        }

        // Check Guest Mode whitelist
        val lockedEntity = db.lockedAppDao().getLockedApp(foregroundPkg)
        if (preferences.isGuestModeEnabled() && lockedEntity?.isGuestAllowed == true) {
            return
        }

        // Determine effective timeout for this app
        val effectiveTimeout = if (preferences.isMaximumSecurityMode()) {
            LockTimeout.IMMEDIATELY
        } else if (!lockedEntity?.customTimeout.isNullOrEmpty()) {
            LockTimeout.fromName(lockedEntity?.customTimeout)
        } else {
            preferences.getLockTimeout()
        }

        AppSessionManager.onForegroundPackageChanged(foregroundPkg, effectiveTimeout, packageName)

        // Centralized anti-duplicate and authentication session guard
        if (AppSessionManager.canLaunchLockScreen(foregroundPkg, effectiveTimeout, packageName)) {
            launchLockActivity(foregroundPkg)
        }
    }

    private fun getForegroundPackage(): String? {
        if (keyguardManager.isKeyguardLocked) return null

        val now = System.currentTimeMillis()
        val screenOffTs = AppSessionManager.lastScreenOffTimestamp
        val startTime = maxOf(now - 10_000L, screenOffTs)
        if (startTime >= now) return null

        try {
            val events = usageStatsManager.queryEvents(startTime, now)
            var currentTopPackage: String? = null
            var latestTimestamp = 0L
            val event = UsageEvents.Event()

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.timeStamp < screenOffTs) continue

                val eventType = event.eventType
                // Strictly only ACTIVITY_RESUMED (1) represents a real foreground activity!
                // NEVER include event 7 (USER_INTERACTION), 12 (NOTIFICATION_INTERRUPTION), etc.,
                // which fire when notifications are seen, touched, or replied to without opening the app!
                if (eventType == UsageEvents.Event.ACTIVITY_RESUMED || eventType == 1) {
                    if (event.timeStamp >= latestTimestamp) {
                        currentTopPackage = event.packageName
                        latestTimestamp = event.timeStamp
                    }
                } else if (eventType == UsageEvents.Event.ACTIVITY_PAUSED ||
                    eventType == UsageEvents.Event.ACTIVITY_STOPPED ||
                    eventType == 2 || eventType == 23
                ) {
                    if (event.packageName == currentTopPackage && event.timeStamp >= latestTimestamp) {
                        currentTopPackage = null
                        latestTimestamp = event.timeStamp
                    }
                }
            }

            if (!currentTopPackage.isNullOrEmpty()) {
                lastForegroundPackage = currentTopPackage
                return currentTopPackage
            }
        } catch (_: Exception) {}

        return null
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
            NOTIFICATION_LOCK_OVERLAY_ID,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // Layer 1: Direct PendingIntent launch with background activity start permission
        var launched = false
        try {
            fullScreenPendingIntent.send(this, 0, null, null, null, null, activityOptions)
            launched = true
        } catch (e: Exception) {
            android.util.Log.w("AppMonitorService", "PendingIntent launch failed, trying startActivity", e)
        }

        // Layer 2: Standard startActivity fallback only if Layer 1 failed
        if (!launched) {
            try {
                startActivity(intent, activityOptions)
                launched = true
            } catch (_: Exception) {
                try {
                    startActivity(intent)
                    launched = true
                } catch (e: Exception) {
                    android.util.Log.w("AppMonitorService", "startActivity launch failed, falling back to full-screen intent", e)
                }
            }
        }

        // Layer 3: High-priority full-screen intent notification fallback only if direct launches failed
        if (!launched) {
            try {
                val appLabel = try {
                    val info = packageManager.getApplicationInfo(targetPackage, 0)
                    packageManager.getApplicationLabel(info).toString()
                } catch (_: Exception) {
                    "Protected App"
                }
                val fullScreenNotification = NotificationCompat.Builder(this, NOTIFICATION_LOCK_OVERLAY_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentTitle("App Locked")
                    .setContentText("Verify identity to open $appLabel")
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setFullScreenIntent(fullScreenPendingIntent, true)
                    .setAutoCancel(true)
                    .build()

                notificationManager.notify(NOTIFICATION_LOCK_OVERLAY_ID, fullScreenNotification)
            } catch (e: Exception) {
                android.util.Log.w("AppMonitorService", "Full-screen fallback notification failed", e)
                AppSessionManager.recordLockDismissed()
            }
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)

            val protectionChannel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "App Lock Protection Service",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Required system background service for App Lock"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            manager?.createNotificationChannel(protectionChannel)

            val overlayChannel = NotificationChannel(
                NOTIFICATION_LOCK_OVERLAY_CHANNEL_ID,
                "Security Lock Screen",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Displays the security lock screen when opening protected apps"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            manager?.createNotificationChannel(overlayChannel)
        }
    }

    private fun buildForegroundNotification(): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("App Lock")
            .setContentText("Privacy protection is active")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setShowWhen(false)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }
}
