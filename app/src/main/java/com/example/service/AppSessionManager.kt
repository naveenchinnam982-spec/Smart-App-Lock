package com.example.service

import android.content.Context
import android.content.Intent
import com.example.data.model.LockTimeout
import java.util.concurrent.ConcurrentHashMap

data class UnlockedSession(
    val unlockTime: Long,
    @Volatile var lastActiveTime: Long,
    @Volatile var lastLeftTime: Long? = null
)

object AppSessionManager {

    private val unlockedSessions = ConcurrentHashMap<String, UnlockedSession>()
    private val protectedPackages = ConcurrentHashMap.newKeySet<String>()
    private val scheduledCandidatePackages = ConcurrentHashMap.newKeySet<String>()
    private val activeScheduledPackages = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    var isLockActivityShowing: Boolean = false

    @Volatile
    var lastLockLaunchTimestamp: Long = 0L

    @Volatile
    var activeLockTargetPackage: String? = null

    @Volatile
    var currentForegroundPackage: String? = null

    @Volatile
    var previousForegroundPackage: String? = null

    @Volatile
    var lastActiveLockedPackage: String? = null

    @Volatile
    var wasPreviousOnLauncher: Boolean = true

    @Volatile
    var lastScreenOffTimestamp: Long = 0L

    @Volatile
    var defaultLauncherPackage: String? = null

    @Volatile
    var isPhoneCallActive: Boolean = false

    @Volatile
    var isPhoneRinging: Boolean = false

    fun setCallState(isRinging: Boolean, isOffHook: Boolean) {
        isPhoneRinging = isRinging
        isPhoneCallActive = isRinging || isOffHook
        if (isPhoneCallActive) {
            // Dismiss any active lock screen immediately so user can see and answer the call!
            recordLockDismissed()
        }
    }

    fun isCallActive(): Boolean = isPhoneCallActive || isPhoneRinging

    private val knownDialerPackages = setOf(
        "com.android.phone",
        "com.android.server.telecom",
        "com.google.android.dialer",
        "com.android.incallui",
        "com.samsung.android.incallui",
        "com.samsung.android.dialer",
        "com.samsung.android.app.telephonyui",
        "com.coloros.incallui",
        "com.oppo.incallui",
        "com.vivo.incallui",
        "com.miui.incallui",
        "com.huawei.android.incallui",
        "com.oneplus.dialer",
        "com.asus.dialer",
        "com.motorola.incallui"
    )

    fun isCallRelatedPackage(packageName: String): Boolean {
        if (packageName.isEmpty()) return false
        if (knownDialerPackages.contains(packageName)) return true
        val lower = packageName.lowercase()
        return lower.contains("incallui") || lower.contains("telecom") ||
               (lower.contains("dialer") && isCallActive())
    }

    fun isCallRelatedActivity(className: String?): Boolean {
        if (className.isNullOrEmpty()) return false
        val lower = className.lowercase()
        return lower.contains("incall") ||
               lower.contains("in_call") ||
               lower.contains("voip") ||
               lower.contains("calling") ||
               lower.contains("callactivity") ||
               lower.contains("callscreen") ||
               lower.contains("incomingcall") ||
               lower.contains("answercall") ||
               lower.contains("ringing") ||
               lower.contains("callstate") ||
               lower.contains("callerid") ||
               lower.contains("phonecall")
    }

    fun isNotificationOrSystemOverlay(className: String?): Boolean {
        if (className.isNullOrEmpty()) return false
        val lower = className.lowercase()
        return lower.contains("notification") ||
               lower.contains("remoteinput") ||
               lower.contains("directreply") ||
               lower.contains("quickreply") ||
               lower.contains("inlinereply") ||
               lower.contains("replyactivity") ||
               lower.contains("replyreceiver") ||
               lower.contains("headsup") ||
               lower.contains("toast") ||
               lower.contains("popup") ||
               lower.contains("snackbar") ||
               lower.contains("remoteview") ||
               lower.contains("dialog") ||
               lower.contains("bubble") ||
               lower.contains("chathead") ||
               lower.contains("pip") ||
               lower.contains("pictureinpicture") ||
               lower.contains("trampoline") ||
               lower.contains("floating") ||
               lower.contains("overlay") ||
               lower.startsWith("android.widget.") ||
               lower.startsWith("android.view.") ||
               lower.startsWith("android.inputmethodservice.") ||
               lower.startsWith("androidx.compose.ui.")
    }

    private val knownLaunchers = setOf(
        "com.google.android.apps.nexuslauncher",
        "com.android.launcher3",
        "com.sec.android.app.launcher",
        "com.miui.home",
        "com.oppo.launcher",
        "com.huawei.android.launcher",
        "com.oneplus.launcher",
        "com.motorola.launcher3",
        "com.transsion.hilauncher"
    )

    fun initDefaultLauncher(context: Context) {
        try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val resolveInfo = context.packageManager.resolveActivity(intent, 0)
            defaultLauncherPackage = resolveInfo?.activityInfo?.packageName
        } catch (_: Exception) {}
    }

    fun isRecents(packageName: String): Boolean {
        if (packageName.isEmpty()) return false
        val lower = packageName.lowercase()
        return lower.contains("recents") || lower.contains("overview") || lower.contains("quickstep")
    }

    fun isLauncher(packageName: String): Boolean {
        if (packageName.isEmpty()) return true
        if (packageName == "com.android.systemui") return false
        if (defaultLauncherPackage != null && packageName == defaultLauncherPackage) return true
        if (knownLaunchers.contains(packageName)) return true
        val lower = packageName.lowercase()
        return lower.contains("launcher") || lower.contains("home") || isRecents(packageName)
    }

    fun isSystemUi(packageName: String): Boolean {
        if (packageName.isEmpty()) return false
        if (packageName == "com.android.systemui" || packageName == "android") return true
        val lower = packageName.lowercase()
        return lower.contains("systemui") ||
               lower.contains("inputmethod") ||
               lower.contains("keyboard") ||
               lower.contains("notification") ||
               lower.contains("statusbar") ||
               lower.contains("quicksettings") ||
               lower.contains("cocktailbarservice")
    }

    fun isAppUnlocked(packageName: String): Boolean {
        return unlockedSessions.containsKey(packageName)
    }

    fun syncProtectedPackages(packages: Collection<String>) {
        protectedPackages.clear()
        protectedPackages.addAll(packages)
    }

    fun syncScheduledCandidatePackages(packages: Collection<String>) {
        scheduledCandidatePackages.clear()
        scheduledCandidatePackages.addAll(packages)
        // Drop active scheduled flags for packages no longer scheduled
        activeScheduledPackages.retainAll(packages.toSet())
    }

    fun hasScheduledCandidate(packageName: String): Boolean {
        return scheduledCandidatePackages.contains(packageName)
    }

    fun setScheduledLockActive(packageName: String, active: Boolean) {
        if (active) {
            activeScheduledPackages.add(packageName)
        } else {
            activeScheduledPackages.remove(packageName)
        }
    }

    fun addProtectedPackage(packageName: String) {
        protectedPackages.add(packageName)
        relockApp(packageName, force = true)
    }

    fun removeProtectedPackage(packageName: String) {
        protectedPackages.remove(packageName)
        relockApp(packageName, force = true)
    }

    fun isPackageProtected(packageName: String): Boolean {
        if (packageName.isEmpty()) return false
        if (isLauncher(packageName) || isSystemUi(packageName) || isCallRelatedPackage(packageName)) return false
        return protectedPackages.contains(packageName) || activeScheduledPackages.contains(packageName)
    }

    fun getProtectedPackages(): Set<String> {
        return (protectedPackages + activeScheduledPackages).toSet()
    }

    fun clearProtectedPackages() {
        protectedPackages.clear()
        activeScheduledPackages.clear()
        relockAll()
    }

    fun recordLockInitiated(packageName: String) {
        lastLockLaunchTimestamp = System.currentTimeMillis()
        activeLockTargetPackage = packageName
        isLockActivityShowing = true
    }

    fun recordLockDismissed() {
        isLockActivityShowing = false
        activeLockTargetPackage = null
    }

    fun shouldThrottleLaunch(targetPackage: String): Boolean {
        if (targetPackage.isEmpty()) return true
        val now = System.currentTimeMillis()
        val elapsed = now - lastLockLaunchTimestamp
        if (isLockActivityShowing && activeLockTargetPackage == targetPackage && elapsed < 2000L) {
            return true
        }
        if (activeLockTargetPackage == targetPackage && elapsed < 1500L) {
            return true
        }
        return false
    }

    fun canLaunchLockScreen(targetPackage: String, timeout: LockTimeout, ownPackage: String): Boolean {
        if (targetPackage.isEmpty() || targetPackage == ownPackage) return false
        if (isLauncher(targetPackage) || isSystemUi(targetPackage)) return false
        if (isCallActive() || isCallRelatedPackage(targetPackage)) return false
        if (!isPackageProtected(targetPackage)) return false

        // Check if currently unlocked via valid authentication within timeout
        if (isTemporarilyUnlocked(targetPackage, timeout)) {
            return false
        }

        val now = System.currentTimeMillis()
        val elapsedSinceLastLaunch = now - lastLockLaunchTimestamp

        // Self-heal: If lock activity was initiated > 3.0s ago, reset stale flag so we never get stuck
        if (isLockActivityShowing && elapsedSinceLastLaunch > 3000L) {
            isLockActivityShowing = false
            activeLockTargetPackage = null
        }

        return !shouldThrottleLaunch(targetPackage)
    }

    fun unlockApp(packageName: String) {
        val now = System.currentTimeMillis()
        unlockedSessions[packageName] = UnlockedSession(
            unlockTime = now,
            lastActiveTime = now,
            lastLeftTime = null
        )
        lastActiveLockedPackage = packageName
        currentForegroundPackage = packageName
        previousForegroundPackage = null
        wasPreviousOnLauncher = false
        com.example.security.SessionManager.recordAuthentication(packageName, now)
        recordLockDismissed()
    }

    fun keepAlive(packageName: String) {
        unlockedSessions[packageName]?.let { session ->
            session.lastActiveTime = System.currentTimeMillis()
            session.lastLeftTime = null
        }
        lastActiveLockedPackage = packageName
    }

    fun isTemporarilyUnlocked(packageName: String, timeout: LockTimeout): Boolean {
        val session = unlockedSessions[packageName] ?: return false
        val now = System.currentTimeMillis()

        // If user left the app (minimized to launcher or switched away):
        val leftTime = session.lastLeftTime
        if (leftTime != null) {
            val maxAllowedAwayMs = when (timeout) {
                LockTimeout.IMMEDIATELY -> 0L
                LockTimeout.SECONDS_30 -> 30_000L
                LockTimeout.MINUTE_1 -> 60_000L
                LockTimeout.MINUTES_5 -> 300_000L
                LockTimeout.SCREEN_OFF -> Long.MAX_VALUE
            }
            val elapsedAway = now - leftTime
            return elapsedAway < maxAllowedAwayMs
        } else {
            // App is currently active in the foreground: user is actively using the app
            return true
        }
    }

    fun onForegroundPackageChanged(newPackage: String?, timeout: LockTimeout, ownPackage: String = "") {
        if (newPackage.isNullOrEmpty() || newPackage == ownPackage) return

        // 0. If in a call or dialer/incall UI, never relock or interfere
        if (isCallActive() || isCallRelatedPackage(newPackage)) {
            return
        }

        // 1. Handle notification shade & system UI overlays
        if (isSystemUi(newPackage)) {
            // Keep active protected app alive while notification shade or volume panel is showing
            if (!wasPreviousOnLauncher) {
                lastActiveLockedPackage?.let { activePkg ->
                    keepAlive(activePkg)
                }
            }
            return
        }

        val now = System.currentTimeMillis()

        if (newPackage != currentForegroundPackage) {
            val oldPackage = currentForegroundPackage
            previousForegroundPackage = oldPackage
            currentForegroundPackage = newPackage

            // Leaving previous package: mark its lastLeftTime
            if (oldPackage != null && oldPackage != newPackage) {
                unlockedSessions[oldPackage]?.let { oldSession ->
                    if (oldSession.lastLeftTime == null) {
                        oldSession.lastLeftTime = now
                    }
                }
                com.example.security.SessionManager.onAppMinimized(oldPackage, now)
            }

            if (isLauncher(newPackage) || isRecents(newPackage)) {
                wasPreviousOnLauncher = true
                // Only force immediate relock when configured for IMMEDIATE timeout;
                // otherwise lastLeftTime already tracks the elapsed away duration cleanly.
                if (timeout == LockTimeout.IMMEDIATELY) {
                    oldPackage?.let {
                        if (isPackageProtected(it)) {
                            relockApp(it, force = true)
                        }
                    }
                }
                lastActiveLockedPackage = null
            } else {
                wasPreviousOnLauncher = false
                if (isPackageProtected(newPackage)) {
                    val session = unlockedSessions[newPackage]
                    if (session != null) {
                        if (isTemporarilyUnlocked(newPackage, timeout)) {
                            // Valid session: refresh active time and clear leftTime!
                            session.lastActiveTime = now
                            session.lastLeftTime = null
                            lastActiveLockedPackage = newPackage
                        } else {
                            // Genuinely expired session after being away: relock
                            relockApp(newPackage, force = true)
                        }
                    }
                }
            }
        } else {
            // Same package continues in foreground: keep alive!
            if (isPackageProtected(newPackage)) {
                keepAlive(newPackage)
            }
        }
    }

    fun relockApp(packageName: String, force: Boolean = false) {
        unlockedSessions.remove(packageName)
        com.example.security.SessionManager.invalidateSession(packageName)
        if (lastActiveLockedPackage == packageName) {
            lastActiveLockedPackage = null
        }
        if (activeLockTargetPackage == packageName) {
            activeLockTargetPackage = null
            isLockActivityShowing = false
        }
    }

    fun relockAll() {
        unlockedSessions.clear()
        com.example.security.SessionManager.invalidateAllSessions()
        lastActiveLockedPackage = null
        wasPreviousOnLauncher = true
        lastScreenOffTimestamp = System.currentTimeMillis()
        recordLockDismissed()
    }
}

typealias SessionManager = com.example.security.SessionManager
