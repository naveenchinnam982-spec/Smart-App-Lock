package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager

/**
 * BroadcastReceiver for phone call state changes.
 * Ensures the app lock NEVER interrupts incoming phone calls, ringing screens,
 * or active call conversations.
 */
class CallStateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        if (action == TelephonyManager.ACTION_PHONE_STATE_CHANGED || action == "android.intent.action.PHONE_STATE") {
            val stateStr = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
            when (stateStr) {
                TelephonyManager.EXTRA_STATE_RINGING -> {
                    AppSessionManager.setCallState(isRinging = true, isOffHook = false)
                }
                TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                    AppSessionManager.setCallState(isRinging = false, isOffHook = true)
                }
                TelephonyManager.EXTRA_STATE_IDLE -> {
                    AppSessionManager.setCallState(isRinging = false, isOffHook = false)
                }
            }
        }
    }
}
