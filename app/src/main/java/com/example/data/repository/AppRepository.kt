package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import com.example.data.local.AppLockDatabase
import com.example.data.local.AppLockPreferences
import com.example.data.local.LockScheduleEntity
import com.example.data.local.LockedAppDao
import com.example.data.local.LockedAppEntity
import com.example.data.local.SecurityEventEntity
import com.example.data.model.AppItem
import com.example.data.model.SecurityProfile
import com.example.utils.PackageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.Calendar

class AppRepository(private val context: Context) {

    private val db = AppLockDatabase.getInstance(context)
    private val dao: LockedAppDao = db.lockedAppDao()
    val preferences: AppLockPreferences = AppLockPreferences.getInstance(context)

    val lockedAppsFlow: Flow<List<LockedAppEntity>> = dao.getAllLockedApps()
    val lockedCountFlow: Flow<Int> = dao.getLockedAppsCount()
    val schedulesFlow: Flow<List<LockScheduleEntity>> = dao.getAllSchedules()
    val securityEventsFlow: Flow<List<SecurityEventEntity>> = dao.getAllSecurityEvents()
    val securityEventsCountFlow: Flow<Int> = dao.getSecurityEventsCount()

    suspend fun getInstalledApps(): List<AppItem> = withContext(Dispatchers.IO) {
        val packageManager = context.packageManager
        val lockedEntities = dao.getAllLockedAppsSync().associateBy { it.packageName }

        // Guarantee in-memory synchronization with database state
        com.example.service.AppSessionManager.syncProtectedPackages(lockedEntities.keys)

        val seenPackages = mutableSetOf<String>()
        val appItems = mutableListOf<AppItem>()

        // 1. Query all apps with launcher activities
        val launchIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveList = packageManager.queryIntentActivities(launchIntent, 0)

        for (resolveInfo in resolveList) {
            val pkg = resolveInfo.activityInfo.packageName
            if (pkg == context.packageName) continue // Do not list self
            if (!seenPackages.add(pkg)) continue

            try {
                val appInfo = packageManager.getApplicationInfo(pkg, 0)
                val appName = packageManager.getApplicationLabel(appInfo).toString()
                val icon = resolveInfo.loadIcon(packageManager)
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val isCritical = PackageUtils.isCriticalSystemPackage(context, pkg)
                val category = PackageUtils.categorizeApp(pkg, appInfo)
                val lockedEntity = lockedEntities[pkg]

                appItems.add(
                    AppItem(
                        packageName = pkg,
                        appName = appName,
                        isLocked = lockedEntity != null,
                        isSystemApp = isSystem,
                        isCriticalSystemApp = isCritical,
                        icon = icon,
                        category = category,
                        customTimeout = lockedEntity?.customTimeout,
                        isBiometricEnabled = lockedEntity?.biometricEnabled ?: true,
                        isGuestAllowed = lockedEntity?.isGuestAllowed ?: false,
                        isNotificationHidden = lockedEntity?.isNotificationHidden ?: false
                    )
                )
            } catch (_: Exception) {
                // Application uninstalled during query
            }
        }

        // 2. Also query any installed applications to capture all user-installed applications
        try {
            val installedApps = packageManager.getInstalledApplications(0)
            for (appInfo in installedApps) {
                val pkg = appInfo.packageName
                if (pkg == context.packageName) continue
                if (PackageUtils.isCriticalSystemPackage(context, pkg)) continue
                if (seenPackages.contains(pkg)) continue

                val isUserApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0
                val hasLaunchIntent = packageManager.getLaunchIntentForPackage(pkg) != null
                if (isUserApp || hasLaunchIntent || lockedEntities.containsKey(pkg)) {
                    seenPackages.add(pkg)
                    val appName = packageManager.getApplicationLabel(appInfo).toString()
                    val icon = packageManager.getApplicationIcon(appInfo)
                    val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val category = PackageUtils.categorizeApp(pkg, appInfo)
                    val lockedEntity = lockedEntities[pkg]

                    appItems.add(
                        AppItem(
                            packageName = pkg,
                            appName = appName,
                            isLocked = lockedEntity != null,
                            isSystemApp = isSystem,
                            isCriticalSystemApp = false,
                            icon = icon,
                            category = category,
                            customTimeout = lockedEntity?.customTimeout,
                            isBiometricEnabled = lockedEntity?.biometricEnabled ?: true,
                            isGuestAllowed = lockedEntity?.isGuestAllowed ?: false,
                            isNotificationHidden = lockedEntity?.isNotificationHidden ?: false
                        )
                    )
                }
            }
        } catch (_: Exception) {
            // Ignore
        }

        // 3. Reconcile saved locked apps: keep installed ones, prune uninstalled ghost entries
        val activeLockedPackages = lockedEntities.keys.toMutableSet()
        for ((pkg, entity) in lockedEntities) {
            if (!seenPackages.contains(pkg) && pkg != context.packageName) {
                try {
                    val appInfo = packageManager.getApplicationInfo(pkg, 0)
                    seenPackages.add(pkg)
                    val appName = packageManager.getApplicationLabel(appInfo).toString()
                    val icon = packageManager.getApplicationIcon(appInfo)
                    appItems.add(
                        AppItem(
                            packageName = pkg,
                            appName = appName,
                            isLocked = true,
                            isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                            isCriticalSystemApp = false,
                            icon = icon,
                            category = PackageUtils.categorizeApp(pkg, appInfo),
                            customTimeout = entity.customTimeout,
                            isBiometricEnabled = entity.biometricEnabled,
                            isGuestAllowed = entity.isGuestAllowed,
                            isNotificationHidden = entity.isNotificationHidden
                        )
                    )
                } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
                    // Package was uninstalled — clean up stale database record so counts stay accurate
                    dao.deleteLockedApp(pkg)
                    activeLockedPackages.remove(pkg)
                    com.example.service.AppSessionManager.removeProtectedPackage(pkg)
                } catch (_: Exception) {
                    // Transient error reading package metadata — keep entry safely
                    seenPackages.add(pkg)
                    appItems.add(
                        AppItem(
                            packageName = pkg,
                            appName = entity.appName,
                            isLocked = true,
                            isSystemApp = false,
                            isCriticalSystemApp = false,
                            icon = null,
                            category = "Apps",
                            customTimeout = entity.customTimeout,
                            isBiometricEnabled = entity.biometricEnabled,
                            isGuestAllowed = entity.isGuestAllowed,
                            isNotificationHidden = entity.isNotificationHidden
                        )
                    )
                }
            }
        }

        com.example.service.AppSessionManager.syncProtectedPackages(activeLockedPackages)

        // Sort alphabetically for clean, consistent browsing
        appItems.sortedBy { it.appName.lowercase() }
    }

    fun getAppDisplayName(packageName: String): String {
        return try {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }.ifBlank { "Protected App" }
        }
    }

    suspend fun setAppLocked(appItem: AppItem, locked: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (appItem.isCriticalSystemApp && locked) {
            return@withContext false
        }
        if (locked) {
            dao.insertLockedApp(
                LockedAppEntity(
                    packageName = appItem.packageName,
                    appName = appItem.appName,
                    customTimeout = appItem.customTimeout,
                    biometricEnabled = appItem.isBiometricEnabled,
                    isGuestAllowed = appItem.isGuestAllowed,
                    isNotificationHidden = appItem.isNotificationHidden
                )
            )
            com.example.service.AppSessionManager.addProtectedPackage(appItem.packageName)
            try {
                com.example.service.AppMonitorService.start(context)
            } catch (_: Exception) {}
        } else {
            dao.deleteLockedApp(appItem.packageName)
            com.example.service.AppSessionManager.removeProtectedPackage(appItem.packageName)
        }
        true
    }

    suspend fun updateAppCustomSettings(
        packageName: String,
        customTimeout: String?,
        biometricEnabled: Boolean,
        isGuestAllowed: Boolean,
        isNotificationHidden: Boolean
    ) = withContext(Dispatchers.IO) {
        val existing = dao.getLockedApp(packageName)
        if (existing != null) {
            dao.updateLockedApp(
                existing.copy(
                    customTimeout = customTimeout,
                    biometricEnabled = biometricEnabled,
                    isGuestAllowed = isGuestAllowed,
                    isNotificationHidden = isNotificationHidden
                )
            )
        }
    }

    suspend fun lockAllInstalledApps() = withContext(Dispatchers.IO) {
        val apps = getInstalledApps()
        for (app in apps) {
            if (!app.isCriticalSystemApp && !app.isLocked) {
                setAppLocked(app, true)
            }
        }
    }

    suspend fun unlockAllInstalledApps() = withContext(Dispatchers.IO) {
        dao.clearAll()
        com.example.service.AppSessionManager.clearProtectedPackages()
    }

    suspend fun clearAllLockedApps() = unlockAllInstalledApps()

    suspend fun isPackageLocked(packageName: String): Boolean = withContext(Dispatchers.IO) {
        if (dao.isAppLocked(packageName)) return@withContext true
        return@withContext isPackageScheduledToLock(packageName)
    }

    suspend fun getLockedAppEntity(packageName: String): LockedAppEntity? = withContext(Dispatchers.IO) {
        dao.getLockedApp(packageName)
    }

    // --- Schedules ---

    suspend fun isPackageScheduledToLock(packageName: String): Boolean = withContext(Dispatchers.IO) {
        val activeSchedules = dao.getActiveSchedules().filter { it.packageName == packageName }
        if (activeSchedules.isEmpty()) return@withContext false

        val now = Calendar.getInstance()
        val currentDay = now.get(Calendar.DAY_OF_WEEK) // 1=Sunday, 7=Saturday
        val currentMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)

        for (schedule in activeSchedules) {
            val days = schedule.daysOfWeek.split(",").mapNotNull { it.trim().toIntOrNull() }
            if (days.contains(currentDay)) {
                val startMins = schedule.startHour * 60 + schedule.startMinute
                val endMins = schedule.endHour * 60 + schedule.endMinute

                val isInRange = if (startMins <= endMins) {
                    currentMinutes in startMins..endMins
                } else {
                    // Overnights (e.g. 22:00 to 07:00)
                    currentMinutes >= startMins || currentMinutes <= endMins
                }
                if (isInRange) return@withContext true
            }
        }
        false
    }

    suspend fun addSchedule(schedule: LockScheduleEntity) = withContext(Dispatchers.IO) {
        dao.insertSchedule(schedule)
    }

    suspend fun deleteSchedule(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteSchedule(id)
    }

    suspend fun toggleSchedule(id: Long, enabled: Boolean) = withContext(Dispatchers.IO) {
        dao.setScheduleEnabled(id, enabled)
    }

    // --- Security Events ---

    suspend fun logSecurityEvent(
        packageName: String,
        appName: String,
        failedAttempts: Int,
        photoPath: String? = null,
        eventType: String = "FAILED_ATTEMPT"
    ) = withContext(Dispatchers.IO) {
        dao.insertSecurityEvent(
            SecurityEventEntity(
                timestamp = System.currentTimeMillis(),
                packageName = packageName,
                appName = appName,
                failedAttempts = failedAttempts,
                photoPath = photoPath,
                eventType = eventType
            )
        )
    }

    suspend fun clearSecurityHistory() = withContext(Dispatchers.IO) {
        dao.clearAllSecurityEvents()
    }

    suspend fun getLastSecurityEvent(): SecurityEventEntity? = withContext(Dispatchers.IO) {
        dao.getLastSecurityEvent()
    }

    // --- Security Profiles ---

    suspend fun applySecurityProfile(profile: SecurityProfile) = withContext(Dispatchers.IO) {
        preferences.setActiveProfile(profile)
        val allApps = getInstalledApps()

        when (profile) {
            SecurityProfile.PERSONAL -> {
                for (app in allApps) {
                    if (app.isCriticalSystemApp) continue
                    val shouldLock = app.category in listOf("Social", "Messaging", "Media", "Finance")
                    setAppLocked(app, shouldLock)
                }
            }
            SecurityProfile.WORK -> {
                for (app in allApps) {
                    if (app.isCriticalSystemApp) continue
                    val shouldLock = app.category in listOf("Social", "Messaging", "Media")
                    setAppLocked(app, shouldLock)
                }
            }
            SecurityProfile.NIGHT -> {
                for (app in allApps) {
                    if (app.isCriticalSystemApp) continue
                    val shouldLock = app.category in listOf("Social", "Messaging", "Media", "Browser")
                    setAppLocked(app, shouldLock)
                }
            }
            SecurityProfile.MAXIMUM_SECURITY -> {
                for (app in allApps) {
                    if (!app.isCriticalSystemApp) {
                        setAppLocked(app, true)
                    }
                }
            }
        }
    }
}
