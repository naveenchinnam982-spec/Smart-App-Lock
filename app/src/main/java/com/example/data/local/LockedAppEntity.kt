package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "locked_apps")
data class LockedAppEntity(
    @PrimaryKey
    val packageName: String,
    val appName: String,
    val lockedAt: Long = System.currentTimeMillis(),
    val customTimeout: String? = null,
    val biometricEnabled: Boolean = true,
    val isGuestAllowed: Boolean = false,
    val isNotificationHidden: Boolean = false
)
