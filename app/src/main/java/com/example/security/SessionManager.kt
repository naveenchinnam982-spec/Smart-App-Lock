package com.example.security

import java.util.concurrent.ConcurrentHashMap

/**
 * SessionManager tracks the last authentication timestamp per package and enforces
 * a strict 'lock on every launch' policy, preventing authentication bypasses after
 * minimizing, backgrounding, or switching away from protected applications.
 */
object SessionManager {

    // Tracks the exact millisecond when identity was verified for each package
    private val authTimestamps = ConcurrentHashMap<String, Long>()

    // Tracks the millisecond when each package was minimized, backgrounded, or exited
    private val minimizedTimestamps = ConcurrentHashMap<String, Long>()

    // Package that is currently active and in focus under a valid session
    @Volatile
    var activePackage: String? = null
        private set

    // Strict policy: when true, minimizing the app immediately invalidates the session
    @Volatile
    var isStrictLockOnEveryLaunchEnabled: Boolean = true

    /**
     * Records successful authentication for a package and begins the active session.
     */
    fun recordAuthentication(packageName: String, timestamp: Long = System.currentTimeMillis()) {
        if (packageName.isEmpty()) return
        authTimestamps[packageName] = timestamp
        minimizedTimestamps.remove(packageName)
        activePackage = packageName
    }

    /**
     * Enforces policy when a protected app is minimized, exited, or moved to background
     * (e.g., user presses Home, Back, or opens Recent Apps).
     * Prevents bypasses by invalidating the authentication session.
     */
    fun onAppMinimized(packageName: String, timestamp: Long = System.currentTimeMillis()) {
        if (packageName.isEmpty()) return
        minimizedTimestamps[packageName] = timestamp
        if (isStrictLockOnEveryLaunchEnabled) {
            authTimestamps.remove(packageName)
        }
        if (activePackage == packageName) {
            activePackage = null
        }
    }

    /**
     * Called when an app is brought to foreground.
     * Returns true if user authentication is strictly required to proceed.
     */
    fun onAppForegrounded(packageName: String): Boolean {
        return requiresAuthentication(packageName)
    }

    /**
     * Checks if a package has an active and valid authentication session.
     * Enforces strict 'lock on every launch' rules:
     * 1. App must have an authentication timestamp.
     * 2. If app was minimized after authentication timestamp, session is revoked.
     * 3. Under strict policy, session is only valid while actively in focus.
     */
    fun isAuthenticationValid(packageName: String): Boolean {
        if (packageName.isEmpty()) return false
        val authTime = authTimestamps[packageName] ?: return false
        val minTime = minimizedTimestamps[packageName]

        // Minimized after authentication occurred: strictly invalid
        if (minTime != null && minTime >= authTime) {
            return false
        }

        // Strict lock on every launch policy: only valid while actively in focus
        if (isStrictLockOnEveryLaunchEnabled) {
            return activePackage == packageName
        }

        return true
    }

    /**
     * Returns true if the package requires authentication before opening.
     */
    fun requiresAuthentication(packageName: String): Boolean {
        return !isAuthenticationValid(packageName)
    }

    /**
     * Returns the timestamp of the last successful authentication, or null.
     */
    fun getLastAuthenticationTimestamp(packageName: String): Long? {
        return authTimestamps[packageName]
    }

    /**
     * Returns the timestamp when the app was last minimized, or null.
     */
    fun getLastMinimizedTimestamp(packageName: String): Long? {
        return minimizedTimestamps[packageName]
    }

    /**
     * Explicitly revokes authentication for a package.
     */
    fun invalidateSession(packageName: String) {
        authTimestamps.remove(packageName)
        minimizedTimestamps[packageName] = System.currentTimeMillis()
        if (activePackage == packageName) {
            activePackage = null
        }
    }

    /**
     * Clears all authentication sessions (e.g. on device screen off or emergency lock).
     */
    fun invalidateAllSessions() {
        val now = System.currentTimeMillis()
        for (pkg in authTimestamps.keys) {
            minimizedTimestamps[pkg] = now
        }
        authTimestamps.clear()
        activePackage = null
    }

    /**
     * Resets internal tracking state for testing or system reset.
     */
    fun resetState() {
        authTimestamps.clear()
        minimizedTimestamps.clear()
        activePackage = null
        isStrictLockOnEveryLaunchEnabled = true
    }
}
