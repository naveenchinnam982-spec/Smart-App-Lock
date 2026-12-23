package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.local.AppLockDatabase
import com.example.data.local.AppLockPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Restores protected app state and restarts monitoring after device reboot or app update
 * whenever user setup is complete and protection is enabled.
 */
class BootReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "BootReceiver"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == "com.htc.intent.action.QUICKBOOT_POWERON"
        ) {
            val appContext = context.applicationContext
            val preferences = AppLockPreferences.getInstance(appContext)
            if (!preferences.isSetupCompleted() || !preferences.isServiceEnabled()) {
                return
            }

            // Ensure fresh sessions on boot and restore persisted protected apps from Room DB
            AppSessionManager.relockAll()
            AppSessionManager.initSystemPackages(appContext)

            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val dao = AppLockDatabase.getInstance(appContext).lockedAppDao()
                    val lockedPkgs = dao.getAllLockedAppsSync().map { it.packageName }
                    val schedulePkgs = dao.getActiveSchedules().map { it.packageName }
                    AppSessionManager.syncProtectedPackages(lockedPkgs)
                    AppSessionManager.syncScheduledCandidatePackages(schedulePkgs)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed restoring protected packages on $action", e)
                } finally {
                    try {
                        AppMonitorService.start(appContext)
                    } catch (e: Exception) {
                        Log.w(TAG, "Unable to start AppMonitorService on $action", e)
                    }
                    pendingResult?.finish()
                }
            }
        }
    }
}
