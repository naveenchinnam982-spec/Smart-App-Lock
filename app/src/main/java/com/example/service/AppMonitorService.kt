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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppLockDatabase
import com.example.data.local.AppLockPreferences
import com.example.data.local.LockedAppEntity
import com.example.data.model.LockTimeout
import com.example.data.repository.AppRepository
import com.example.ui.LockActivity
import com.example.ui.PermissionActivity
import com.example.utils.PermissionUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class AppMonitorService : Service() {

    data class ForegroundComponent(
        val packageName: String,
        val className: String?
    )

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
    private var lastReportedPermissionWarning: Boolean = false
    private val lockedAppCache = ConcurrentHashMap<String, LockedAppEntity>()

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    AppSessionManager.onScreenOff()
                }
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> {
                    // Keyguard/interactive checks handle resume cleanly
                }
            }
        }
    }

    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val pkg = intent.data?.schemeSpecificPart ?: return
            val isReplacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)

            when (action) {
                Intent.ACTION_PACKAGE_REMOVED,
                Intent.ACTION_PACKAGE_FULLY_REMOVED -> {
                    if (!isReplacing) {
                        serviceScope.launch(Dispatchers.IO) {
                            try {
                                val removedEntity = lockedAppCache.remove(pkg) ?: db.lockedAppDao().getLockedApp(pkg)
                                db.lockedAppDao().deleteLockedApp(pkg)
                                AppSessionManager.removeProtectedPackage(pkg)
                                AppSessionManager.initSystemPackages(this@AppMonitorService)
                                AppSessionManager.notifyPackagesChanged()
                                if (removedEntity != null) {
                                    repository.logSecurityEvent(
                                        packageName = pkg,
                                        appName = removedEntity.appName,
                                        failedAttempts = 0,
                                        eventType = "PROTECTED_APP_REMOVED"
                                    )
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "Failed cleaning up removed package $pkg", e)
                            }
                        }
                    }
                }
                Intent.ACTION_PACKAGE_ADDED,
                Intent.ACTION_PACKAGE_REPLACED -> {
                    serviceScope.launch(Dispatchers.IO) {
                        try {
                            AppSessionManager.initSystemPackages(this@AppMonitorService)
                            AppSessionManager.notifyPackagesChanged()
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed refreshing system packages after change to $pkg", e)
                        }
                    }
                }
            }
        }
    }

    private val callReceiver = CallStateReceiver()

    companion object {
        private const val TAG = "AppMonitorService"
        const val NOTIFICATION_CHANNEL_ID = "app_lock_protection_channel"
        const val NOTIFICATION_LOCK_OVERLAY_CHANNEL_ID = "app_lock_security_overlay_channel"
        const val NOTIFICATION_ID = 1001
        const val NOTIFICATION_LOCK_OVERLAY_ID = 2002

        private val _isRunningFlow = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunningFlow.asStateFlow()

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, AppMonitorService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to start foreground monitoring service", e)
            }
        }

        fun stop(context: Context) {
            try {
                val intent = Intent(context, AppMonitorService::class.java)
                context.stopService(intent)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to stop foreground monitoring service", e)
            }
        }

        /**
         * Resolves the true currently resumed foreground component from a chronological list of
         * Activity lifecycle events. Tracks per-(packageName, className) state so an older Activity's
         * ACTIVITY_STOPPED/PAUSED event inside the same app NEVER erases the app's active foreground status.
         */
        internal fun resolveForegroundComponent(
            events: List<Triple<Int, String, String?>>,
            timestamps: List<Long>
        ): ForegroundComponent? {
            val activeComponents = LinkedHashMap<Pair<String, String?>, Long>()
            for (i in events.indices) {
                val (eventType, pkg, cls) = events[i]
                val ts = timestamps[i]
                if (pkg.isEmpty()) continue
                val key = Pair(pkg, cls)
                when (eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED, 1 -> {
                        activeComponents[key] = ts
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED,
                    2, 23 -> {
                        val existingTs = activeComponents[key]
                        if (existingTs != null && ts >= existingTs) {
                            activeComponents.remove(key)
                        }
                    }
                }
            }
            val latest = activeComponents.entries.maxByOrNull { it.value } ?: return null
            return ForegroundComponent(latest.key.first, latest.key.second)
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        _isRunningFlow.value = true

        preferences = AppLockPreferences.getInstance(this)
        db = AppLockDatabase.getInstance(this)
        repository = AppRepository(this)
        usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        AppSessionManager.initSystemPackages(this)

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
            val packageFilter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_FULLY_REMOVED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            ContextCompat.registerReceiver(
                this,
                packageChangeReceiver,
                packageFilter,
                ContextCompat.RECEIVER_EXPORTED
            )
        } catch (e: Exception) {
            Log.w(TAG, "Unable to register package change receiver", e)
        }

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

        createNotificationChannels()
        val missingPermissions = !PermissionUtils.areCorePermissionsGranted(this)
        lastReportedPermissionWarning = missingPermissions
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                buildForegroundNotification(missingPermissions),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, buildForegroundNotification(missingPermissions))
        }

        serviceScope.launch(Dispatchers.IO) {
            try {
                val initialEntities = db.lockedAppDao().getAllLockedAppsSync()
                lockedAppCache.clear()
                initialEntities.forEach { lockedAppCache[it.packageName] = it }
                AppSessionManager.syncProtectedPackages(initialEntities.map { it.packageName })
            } catch (e: Exception) {
                Log.w(TAG, "Initial protected package sync failed", e)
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
        isRunning = false
        _isRunningFlow.value = false
        try {
            unregisterReceiver(screenStateReceiver)
        } catch (e: Exception) {
            Log.w(TAG, "Error unregistering screenStateReceiver", e)
        }
        try {
            unregisterReceiver(packageChangeReceiver)
        } catch (e: Exception) {
            Log.w(TAG, "Error unregistering packageChangeReceiver", e)
        }
        try {
            unregisterReceiver(callReceiver)
        } catch (e: Exception) {
            Log.w(TAG, "Error unregistering callReceiver", e)
        }
        monitorJob?.cancel()
        serviceScope.cancel()
    }

    private fun startMonitoring() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            while (isActive) {
                try {
                    val hasPermissions = PermissionUtils.areCorePermissionsGranted(this@AppMonitorService)
                    val isWarning = !hasPermissions
                    if (isWarning != lastReportedPermissionWarning) {
                        lastReportedPermissionWarning = isWarning
                        try {
                            notificationManager.notify(
                                NOTIFICATION_ID,
                                buildForegroundNotification(missingPermissions = isWarning)
                            )
                        } catch (e: Exception) {
                            Log.w(TAG, "Unable to refresh service notification", e)
                        }
                        if (isWarning) {
                            serviceScope.launch(Dispatchers.IO) {
                                try {
                                    repository.logSecurityEvent(
                                        packageName = packageName,
                                        appName = "Protection Degraded (Permissions Revoked)",
                                        failedAttempts = 0,
                                        eventType = "PROTECTION_DEGRADED"
                                    )
                                } catch (e: Exception) {
                                    Log.w(TAG, "Failed logging tamper event", e)
                                }
                            }
                        }
                    }

                    val hasProtectedApps = AppSessionManager.getProtectedPackages().isNotEmpty()
                    val interval = when {
                        AppAccessibilityService.isRunning -> 2500L
                        !powerManager.isInteractive || !hasPermissions || !hasProtectedApps || AppSessionManager.isLockActivityShowing -> 3000L
                        else -> 650L
                    }
                    delay(interval)
                    checkForegroundApp()
                } catch (e: Exception) {
                    Log.w(TAG, "Monitor cycle error", e)
                    delay(1500L)
                }
            }
        }
    }

    private suspend fun checkForegroundApp() {
        if (!preferences.isServiceEnabled()) return

        // When Accessibility Service is active, it handles real-time window events with zero polling overhead.
        if (AppAccessibilityService.isRunning) return

        // Never lock while a phone call is incoming or in progress
        if (AppSessionManager.isCallActive()) return

        if (!powerManager.isInteractive) {
            AppSessionManager.onScreenOff()
            return
        }

        if (keyguardManager.isKeyguardLocked) return

        if (!PermissionUtils.hasUsageAccessPermission(this)) return

        val component = getForegroundComponent() ?: return
        val foregroundPkg = component.packageName
        val classStr = component.className

        // Never lock App Lock itself
        if (foregroundPkg == packageName) return

        // Never lock phone/dialer or in-call UI
        if (AppSessionManager.isCallRelatedPackage(foregroundPkg) ||
            AppSessionManager.isCallRelatedActivity(classStr)
        ) {
            return
        }

        // Android Sharesheet / Chooser / Resolver: preserve origin app and record share handoff
        if (AppSessionManager.isSharesheetEvent(foregroundPkg, classStr)) {
            AppSessionManager.recordSharesheetOpened(AppSessionManager.currentForegroundPackage)
            return
        }

        // Transient system UI, keyboards/IMEs, permission prompts, photo pickers,
        // and NPCI/UPI payment security screens: keep active unlocked app alive!
        if (AppSessionManager.isTransientSystemPackage(foregroundPkg, classStr) ||
            AppSessionManager.isPaymentSecurityEvent(foregroundPkg, classStr)
        ) {
            AppSessionManager.keepAliveActiveApp()
            return
        }

        // Home Launcher or Recents
        if (AppSessionManager.isLauncher(foregroundPkg, classStr)) {
            AppSessionManager.onForegroundPackageChanged(
                foregroundPkg,
                preferences.getLockTimeout(),
                packageName,
                classStr
            )
            return
        }

        // Active Share Workflow (e.g., PhonePe -> Sharesheet -> WhatsApp ContactPicker): do not interrupt
        if (AppSessionManager.shouldAllowShareWorkflow(foregroundPkg, classStr)) {
            AppSessionManager.onForegroundPackageChanged(
                foregroundPkg,
                preferences.getLockTimeout(),
                packageName,
                classStr
            )
            return
        }

        // Fast-path: already-unlocked app staying in foreground (internal navigation across pages/tabs)
        if (foregroundPkg == AppSessionManager.currentForegroundPackage &&
            AppSessionManager.isAppUnlocked(foregroundPkg)
        ) {
            AppSessionManager.keepAlive(foregroundPkg)
            return
        }

        // Check active time schedules if candidate exists
        if (AppSessionManager.hasScheduledCandidate(foregroundPkg)) {
            val isScheduledNow = repository.isPackageScheduledToLock(foregroundPkg)
            AppSessionManager.setScheduledLockActive(foregroundPkg, isScheduledNow)
        }

        if (!AppSessionManager.isPackageProtected(foregroundPkg)) {
            AppSessionManager.onForegroundPackageChanged(
                foregroundPkg,
                preferences.getLockTimeout(),
                packageName,
                classStr
            )
            return
        }

        val lockedEntity = lockedAppCache[foregroundPkg]
        if (preferences.isGuestModeEnabled() && lockedEntity?.isGuestAllowed == true) {
            return
        }

        val effectiveTimeout = if (preferences.isMaximumSecurityMode()) {
            LockTimeout.IMMEDIATELY
        } else if (!lockedEntity?.customTimeout.isNullOrEmpty()) {
            LockTimeout.fromName(lockedEntity?.customTimeout)
        } else {
            preferences.getLockTimeout()
        }

        AppSessionManager.onForegroundPackageChanged(foregroundPkg, effectiveTimeout, packageName, classStr)

        if (AppSessionManager.canLaunchLockScreen(foregroundPkg, effectiveTimeout, packageName, classStr)) {
            launchLockActivity(foregroundPkg)
        }
    }

    private fun getForegroundComponent(): ForegroundComponent? {
        if (keyguardManager.isKeyguardLocked) return null

        val nowWall = System.currentTimeMillis()
        val screenOffWall = AppSessionManager.lastScreenOffWallTimeMs
        val startTime = maxOf(nowWall - 10_000L, screenOffWall)
        if (startTime >= nowWall) return null

        try {
            val usageEvents = usageStatsManager.queryEvents(startTime, nowWall)
            val eventTriples = ArrayList<Triple<Int, String, String?>>()
            val timestamps = ArrayList<Long>()
            val event = UsageEvents.Event()

            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(event)
                if (event.timeStamp < screenOffWall) continue
                val type = event.eventType
                if (type == UsageEvents.Event.ACTIVITY_RESUMED ||
                    type == UsageEvents.Event.ACTIVITY_PAUSED ||
                    type == UsageEvents.Event.ACTIVITY_STOPPED ||
                    type == 1 || type == 2 || type == 23
                ) {
                    val pkg = event.packageName ?: continue
                    eventTriples.add(Triple(type, pkg, event.className))
                    timestamps.add(event.timeStamp)
                }
            }

            val resolved = resolveForegroundComponent(eventTriples, timestamps)
            if (resolved != null) {
                lastForegroundPackage = resolved.packageName
                return resolved
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error querying UsageEvents", e)
        }

        return null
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
            NOTIFICATION_LOCK_OVERLAY_ID,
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
                launched = true
            } catch (e: Exception) {
                Log.w(TAG, "startActivity with options failed, trying direct startActivity", e)
                try {
                    startActivity(intent)
                    launched = true
                } catch (inner: Exception) {
                    Log.w(TAG, "startActivity launch failed, falling back to full-screen intent", inner)
                }
            }
        }

        if (!launched) {
            try {
                val appLabel = repository.getAppDisplayName(targetPackage)
                val fullScreenNotification = NotificationCompat.Builder(this, NOTIFICATION_LOCK_OVERLAY_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentTitle("Application Locked")
                    .setContentText("Authenticate to continue to $appLabel")
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setFullScreenIntent(fullScreenPendingIntent, true)
                    .setAutoCancel(true)
                    .build()

                notificationManager.notify(NOTIFICATION_LOCK_OVERLAY_ID, fullScreenNotification)
            } catch (e: Exception) {
                Log.w(TAG, "Full-screen fallback notification failed", e)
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

    private fun buildForegroundNotification(missingPermissions: Boolean = false): Notification {
        val launchIntent = if (missingPermissions) {
            Intent(this, PermissionActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        } else {
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            if (missingPermissions) 1 else 0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val contentText = if (missingPermissions) {
            "Protection degraded: Tap to restore Usage Access & Overlay permissions"
        } else {
            "Privacy protection is active"
        }

        val builder = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle(if (missingPermissions) "App Lock — Action Required" else "App Lock")
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setPriority(if (missingPermissions) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setShowWhen(false)
            .setSilent(!missingPermissions)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)

        if (missingPermissions) {
            builder.addAction(
                R.drawable.ic_launcher_foreground,
                "Restore Protection",
                pendingIntent
            )
        }

        return builder.build()
    }
}
