package com.example.data.model

import android.graphics.drawable.Drawable

data class AppItem(
    val packageName: String,
    val appName: String,
    val isLocked: Boolean,
    val isSystemApp: Boolean = false,
    val isCriticalSystemApp: Boolean = false,
    val icon: Drawable? = null,
    val category: String = "Other",
    val customTimeout: String? = null,
    val isBiometricEnabled: Boolean = true,
    val isGuestAllowed: Boolean = false,
    val isNotificationHidden: Boolean = false
)
