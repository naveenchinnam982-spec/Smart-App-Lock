package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "security_events")
data class SecurityEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val packageName: String,
    val appName: String,
    val failedAttempts: Int,
    val photoPath: String? = null,
    val eventType: String = "FAILED_ATTEMPT" // FAILED_ATTEMPT, INTRUDER_DETECTED
)
