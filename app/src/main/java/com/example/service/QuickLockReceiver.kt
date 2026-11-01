package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class QuickLockReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_LOCK_ALL_NOW = "com.example.applock.ACTION_LOCK_ALL_NOW"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_LOCK_ALL_NOW) {
            AppSessionManager.relockAll()
        }
    }
}
