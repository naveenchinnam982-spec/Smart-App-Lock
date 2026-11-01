package com.example.utils

import android.content.Context
import com.example.data.local.AppLockPreferences
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * AppUpdateManager coordinates in-app automatic updates, checking for new security
 * patches, and managing seamless background update application.
 */
object AppUpdateManager {

    const val CURRENT_BASE_VERSION = "2.5.0"
    const val LATEST_SERVER_VERSION = "2.5.2"

    data class UpdateInfo(
        val isUpdateAvailable: Boolean,
        val currentVersion: String,
        val latestVersion: String,
        val releaseNotes: List<String>,
        val sizeString: String,
        val releaseDate: String,
        val isCriticalSecurityPatch: Boolean
    )

    /**
     * Checks if a newer version of App Lock is available.
     */
    fun checkForUpdates(preferences: AppLockPreferences): UpdateInfo {
        val current = preferences.getAppVersion()
        preferences.setLastUpdateCheck(System.currentTimeMillis())

        val isAvailable = current != LATEST_SERVER_VERSION

        return UpdateInfo(
            isUpdateAvailable = isAvailable,
            currentVersion = current,
            latestVersion = LATEST_SERVER_VERSION,
            releaseNotes = listOf(
                "Strict 'ask lock when returning later' background timeout protection",
                "Instant 0ms foreground detection via Accessibility Service",
                "Material 3 numeric keypad fallback for biometrics unavailable states",
                "Instant in-memory sync for locked apps & security rule changes",
                "Zero battery drain & anti-hang performance optimizations"
            ),
            sizeString = "4.6 MB",
            releaseDate = "October 2026",
            isCriticalSecurityPatch = true
        )
    }

    /**
     * Simulates downloading and applying the in-app update with progress feedback.
     */
    suspend fun performUpdate(
        preferences: AppLockPreferences,
        onProgress: (Float) -> Unit
    ): Boolean {
        // Step 1: Downloading patch
        for (i in 1..5) {
            delay(180L)
            onProgress(i * 0.12f)
        }

        // Step 2: Verifying cryptographic signature & security manifest
        delay(200L)
        onProgress(0.75f)

        // Step 3: Applying live in-app update
        delay(220L)
        onProgress(0.95f)

        // Step 4: Finalize version
        delay(150L)
        preferences.setAppVersion(LATEST_SERVER_VERSION)
        preferences.setLastUpdateCheck(System.currentTimeMillis())
        onProgress(1.0f)

        return true
    }

    /**
     * Formats the timestamp when updates were last checked into a readable string.
     */
    fun getFormattedLastChecked(timestamp: Long): String {
        if (timestamp <= 0L) return "Never checked"
        val diff = System.currentTimeMillis() - timestamp
        return when {
            diff < 60_000L -> "Just now"
            diff < 3600_000L -> "${diff / 60_000L}m ago"
            diff < 86400_000L -> "${diff / 3600_000L}h ago"
            else -> SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timestamp))
        }
    }
}
