package com.example.service

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.view.inputmethod.InputMethodManager
import com.example.data.model.LockTimeout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Tracks a single protected app's active authentication session using monotonic elapsedRealtime
 * timestamps so timeout calculations remain accurate across device sleep, NTP adjustments,
 * and manual clock changes.
 */
data class UnlockedSession(
    val unlockTimeMs: Long,
    @Volatile var lastActiveTimeMs: Long,
    @Volatile var lastLeftTimeMs: Long? = null
)

/**
 * Centralized, thread-safe App Lock state manager.
 *
 * Responsibilities:
 * - Enforces One-Time Authentication Per App Session: once a protected app is unlocked,
 *   all internal pages, tabs, settings, dialogs, keyboards, and Activity transitions stay
 *   unlocked without re-prompting.
 * - Uses monotonic time (`SystemClock.elapsedRealtime()`) for all re-lock timeout timers
 *   (Immediately, 30s, 1m, 5m, Screen Off) so timers survive device sleep and cannot be
 *   bypassed by changing the system clock.
 * - Maintains independent per-package authentication sessions when switching between multiple
 *   protected applications.
 * - Ignores notification shade, keyboards/IMEs, permission prompts, photo pickers,
 *   Android Sharesheet / ACTION_SEND share targets, and UPI/NPCI payment security screens.
 */
object AppSessionManager {

    private const val TAG = "AppSessionManager"

    private val unlockedSessions = ConcurrentHashMap<String, UnlockedSession>()
    private val protectedPackages = ConcurrentHashMap.newKeySet<String>()
    private val scheduledCandidatePackages = ConcurrentHashMap.newKeySet<String>()
    private val activeScheduledPackages = ConcurrentHashMap.newKeySet<String>()
    private val installedImePackages = ConcurrentHashMap.newKeySet<String>()

    private val _packageChangeVersionFlow = MutableStateFlow(0)
    val packageChangeVersionFlow: StateFlow<Int> = _packageChangeVersionFlow.asStateFlow()

    fun notifyPackagesChanged() {
        _packageChangeVersionFlow.value = _packageChangeVersionFlow.value + 1
    }

    // Brief grace window when bouncing through an unrecognized non-launcher helper back to the SAME app
    private const val NON_LAUNCHER_TRANSIENT_GRACE_MS = 1_500L

    // Window after Android Sharesheet opens during which a share-target Activity belongs to the share workflow
    private const val SHARE_HANDOFF_WINDOW_MS = 12_000L

    // Injectable monotonic clock (defaults to SystemClock.elapsedRealtime) for deterministic testing
    @Volatile
    internal var monotonicClock: () -> Long = { SystemClock.elapsedRealtime() }

    internal fun resetMonotonicClock() {
        monotonicClock = { SystemClock.elapsedRealtime() }
    }

    private fun nowMonotonic(): Long = monotonicClock()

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

    /** Monotonic timestamp when screen last turned off or sessions were globally locked. */
    @Volatile
    var lastScreenOffTimestamp: Long = 0L

    /** Wall-clock timestamp used strictly for UsageStatsManager.queryEvents() time filtering. */
    @Volatile
    var lastScreenOffWallTimeMs: Long = 0L

    @Volatile
    var defaultLauncherPackage: String? = null

    @Volatile
    var isPhoneCallActive: Boolean = false

    @Volatile
    var isPhoneRinging: Boolean = false

    // Share workflow tracking (e.g., PhonePe -> Sharesheet -> WhatsApp ContactPicker / ShareActivity)
    @Volatile
    var isSharesheetActive: Boolean = false

    @Volatile
    var lastSharesheetTimestamp: Long = 0L

    @Volatile
    var shareOriginPackage: String? = null

    @Volatile
    var activeShareTargetPackage: String? = null

    @Volatile
    var activeShareStartedTimestamp: Long = 0L

    fun setCallState(isRinging: Boolean, isOffHook: Boolean) {
        isPhoneRinging = isRinging
        isPhoneCallActive = isRinging || isOffHook
        if (isPhoneCallActive) {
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

    private val knownKeyboardPackages = setOf(
        "com.google.android.inputmethod.latin",
        "com.samsung.android.honeyboard",
        "com.sec.android.inputmethod",
        "com.touchtype.swiftkey",
        "com.microsoft.swiftkey",
        "com.google.android.apps.inputmethod.hindi",
        "com.touchpal.keyboard",
        "com.syntellia.fleksy.keyboard",
        "com.emoji.keyboard.touchpal",
        "com.jb.emoji.gokeyboard",
        "com.bobble.keyboard",
        "com.miui.inputmethod",
        "com.xiaomi.inputmethod",
        "com.baidu.input_mi",
        "com.sohu.inputmethod.sogou.xiaomi",
        "com.iflytek.inputmethod.miui",
        "com.vivo.inputmethod",
        "com.oppo.inputmethod"
    )

    private val knownTransientSystemPackages = setOf(
        "android",
        "com.android.systemui",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.intentresolver",
        "com.google.android.gms",
        "com.google.android.as",
        "com.google.android.ext.services",
        "com.google.android.providers.media.module",
        "com.android.providers.media.module",
        "com.android.documentsui",
        "com.google.android.documentsui",
        "com.android.keychain",
        "com.android.credentialmanager",
        "com.android.captiveportallogin",
        "com.samsung.android.samsungpassautofill",
        "com.samsung.android.biometrics.app.setting",
        "com.samsung.android.app.cocktailbarservice",
        "com.samsung.android.app.sharelive",
        "com.miui.resolver",
        "com.oplus.chooser",
        "com.coloros.chooser",
        "com.vivo.permissionmanager",
        "com.lbe.security.miui"
    )

    private val knownSharesheetPackages = setOf(
        "com.android.intentresolver",
        "com.samsung.android.app.sharelive",
        "com.miui.resolver",
        "com.oplus.chooser",
        "com.coloros.chooser",
        "com.vivo.share"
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

    fun isSharesheetEvent(packageName: String?, className: String?): Boolean {
        val pkg = packageName.orEmpty()
        if (knownSharesheetPackages.contains(pkg)) return true
        val lowerPkg = pkg.lowercase()
        if (lowerPkg.contains("intentresolver") || lowerPkg.contains("sharelive")) return true

        if (!className.isNullOrEmpty()) {
            val lowerClass = className.lowercase()
            if (lowerClass.contains("chooseractivity") ||
                lowerClass.contains("resolveractivity") ||
                lowerClass.contains("sharesheet") ||
                lowerClass.contains("hwresolveractivity") ||
                (pkg == "android" && (lowerClass.contains("chooser") || lowerClass.contains("resolver")))
            ) {
                return true
            }
        }
        return false
    }

    fun isShareTargetActivity(className: String?): Boolean {
        if (className.isNullOrEmpty()) return false
        val lower = className.lowercase()
        return lower.contains("contactpicker") ||
            lower.contains("multiplecontactpicker") ||
            lower.contains("shareactivity") ||
            lower.contains("shareto") ||
            lower.contains("directshare") ||
            lower.contains("sendactivity") ||
            lower.contains("forwardactivity") ||
            lower.contains("mediacomposer") ||
            lower.contains("shareexternal") ||
            lower.contains("externalshare") ||
            lower.contains("sharehandler") ||
            lower.contains("shareintent") ||
            lower.contains("choosertarget")
    }

    fun isPaymentSecurityEvent(packageName: String?, className: String?): Boolean {
        val pkg = packageName.orEmpty().lowercase()
        if (pkg.startsWith("org.npci.") || pkg.startsWith("com.npci.")) return true
        if (pkg.contains("biometrics") || pkg.contains("credentialmanager") || pkg == "com.android.keychain") {
            return true
        }
        if (!className.isNullOrEmpty()) {
            val lower = className.lowercase()
            if (lower.contains("org.npci.") ||
                lower.contains("getcredential") ||
                lower.contains("pinactivitycomponent") ||
                lower.contains("upipin") ||
                lower.contains("confirmdevicecredential") ||
                lower.contains("confirmlockpassword") ||
                lower.contains("confirmlockpattern") ||
                lower.contains("confirmlockpin") ||
                lower.contains("biometricprompt") ||
                lower.contains("biometricactivity") ||
                lower.contains("biometrics.") ||
                lower.contains("authbiometric") ||
                lower.contains("threeds") ||
                lower.contains("acsactivity")
            ) {
                return true
            }
        }
        return false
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
            lower.contains("bottomsheet") ||
            lower.contains("modalsheet") ||
            lower.contains("dropdown") ||
            lower.contains("tooltip") ||
            lower.contains("bubble") ||
            lower.contains("chathead") ||
            lower.contains("pip") ||
            lower.contains("pictureinpicture") ||
            lower.contains("trampoline") ||
            lower.contains("floating") ||
            lower.contains("overlay") ||
            lower.contains("autofill") ||
            lower.contains("softinput") ||
            lower.contains("inputmethod") ||
            lower.startsWith("android.widget.") ||
            lower.startsWith("android.view.") ||
            lower.startsWith("android.inputmethodservice.") ||
            lower.startsWith("androidx.compose.ui.") ||
            lower.startsWith("androidx.appcompat.widget.") ||
            lower.startsWith("com.google.android.material.bottomsheet.")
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
        "com.transsion.hilauncher",
        "com.realme.launcher",
        "com.bbk.launcher2",
        "com.vivo.launcher",
        "com.teslacoilsw.launcher",
        "com.microsoft.launcher"
    )

    fun initDefaultLauncher(context: Context) {
        initSystemPackages(context)
    }

    /**
     * Dynamically discovers the default Home launcher and all enabled Android IME (keyboard)
     * packages on this device so keyboards and system components never trigger false relocks.
     */
    fun initSystemPackages(context: Context) {
        try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val resolveInfo = context.packageManager.resolveActivity(intent, 0)
            defaultLauncherPackage = resolveInfo?.activityInfo?.packageName
        } catch (e: Exception) {
            Log.w(TAG, "Unable to resolve default launcher package", e)
        }

        try {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            val enabledImes = imm?.enabledInputMethodList ?: emptyList()
            installedImePackages.clear()
            for (ime in enabledImes) {
                val pkg = ime.packageName
                if (!pkg.isNullOrEmpty()) {
                    installedImePackages.add(pkg)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query enabled input methods", e)
        }
    }

    fun registerImePackage(packageName: String) {
        if (packageName.isNotEmpty()) {
            installedImePackages.add(packageName)
        }
    }

    fun isImePackage(packageName: String): Boolean {
        if (packageName.isEmpty()) return false
        if (installedImePackages.contains(packageName) || knownKeyboardPackages.contains(packageName)) {
            return true
        }
        val lower = packageName.lowercase()
        return lower.contains("inputmethod") ||
            lower.contains("keyboard") ||
            lower.contains("honeyboard") ||
            lower.contains("swiftkey") ||
            lower.contains("gboard")
    }

    fun isRecents(packageName: String, className: String? = null): Boolean {
        if (packageName.isEmpty()) return false
        val lowerPkg = packageName.lowercase()
        if (lowerPkg.contains("recents") || lowerPkg.contains("overview") || lowerPkg.contains("quickstep")) {
            return true
        }
        if (!className.isNullOrEmpty()) {
            val lowerCls = className.lowercase()
            if (lowerCls.contains("recentsactivity") || lowerCls.contains("overviewactivity")) {
                return true
            }
        }
        return false
    }

    fun isLauncher(packageName: String, className: String? = null): Boolean {
        if (packageName.isEmpty()) return true
        if (packageName == "com.android.systemui") {
            return isRecents(packageName, className)
        }
        if (defaultLauncherPackage != null && packageName == defaultLauncherPackage) return true
        if (knownLaunchers.contains(packageName)) return true
        val lower = packageName.lowercase()
        return lower.contains("launcher") || lower.contains("home") || isRecents(packageName, className)
    }

    fun isSystemUi(packageName: String): Boolean {
        if (packageName.isEmpty()) return false
        if (packageName == "com.android.systemui" || packageName == "android") return true
        if (isImePackage(packageName)) return true
        val lower = packageName.lowercase()
        return lower.contains("systemui") ||
            lower.contains("notification") ||
            lower.contains("statusbar") ||
            lower.contains("quicksettings") ||
            lower.contains("cocktailbarservice")
    }

    fun isTransientSystemPackage(packageName: String, className: String? = null): Boolean {
        if (packageName.isEmpty()) return false
        if (isRecents(packageName, className)) return false
        if (isSystemUi(packageName)) return true
        if (knownTransientSystemPackages.contains(packageName)) return true
        val lower = packageName.lowercase()
        return lower.contains("permissioncontroller") ||
            lower.contains("packageinstaller") ||
            lower.contains("intentresolver") ||
            lower.contains("documentsui") ||
            lower.contains("photopicker") ||
            lower.contains("autofill") ||
            lower.contains("biometrics") ||
            lower.contains("credentialmanager") ||
            lower.startsWith("org.npci.") ||
            lower.startsWith("com.npci.")
    }

    fun recordSharesheetOpened(originPackage: String?) {
        val now = nowMonotonic()
        isSharesheetActive = true
        lastSharesheetTimestamp = now
        val resolvedOrigin = originPackage?.takeIf {
            it.isNotEmpty() && !isLauncher(it) && !isTransientSystemPackage(it)
        } ?: lastActiveLockedPackage
        if (resolvedOrigin != null) {
            shareOriginPackage = resolvedOrigin
            keepAlive(resolvedOrigin)
        }
    }

    fun shouldAllowShareWorkflow(targetPackage: String, className: String?): Boolean {
        if (targetPackage.isEmpty()) return false
        val now = nowMonotonic()

        if (activeShareTargetPackage == targetPackage) {
            if (now - activeShareStartedTimestamp < 120_000L) {
                return true
            } else {
                clearShareWorkflow()
                return false
            }
        }

        val withinHandoffWindow = isSharesheetActive && (now - lastSharesheetTimestamp <= SHARE_HANDOFF_WINDOW_MS)
        if (withinHandoffWindow && shareOriginPackage != null && targetPackage != shareOriginPackage) {
            isSharesheetActive = false
            activeShareTargetPackage = targetPackage
            activeShareStartedTimestamp = now
            return true
        }

        val hasNonLauncherOrigin = currentForegroundPackage != null &&
            currentForegroundPackage != targetPackage &&
            !isLauncher(currentForegroundPackage!!) &&
            !isTransientSystemPackage(currentForegroundPackage!!)
        if (hasNonLauncherOrigin && isShareTargetActivity(className)) {
            shareOriginPackage = currentForegroundPackage
            activeShareTargetPackage = targetPackage
            activeShareStartedTimestamp = now
            return true
        }

        return false
    }

    fun isInActiveShareWorkflowFor(targetPackage: String): Boolean {
        return activeShareTargetPackage == targetPackage
    }

    fun clearShareWorkflow() {
        isSharesheetActive = false
        activeShareTargetPackage = null
        activeShareStartedTimestamp = 0L
        shareOriginPackage = null
    }

    fun keepAliveActiveApp() {
        if (!wasPreviousOnLauncher) {
            lastActiveLockedPackage?.let { activePkg ->
                keepAlive(activePkg)
            }
            currentForegroundPackage?.let { currentPkg ->
                if (unlockedSessions.containsKey(currentPkg)) {
                    keepAlive(currentPkg)
                }
            }
        }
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
        if (isLauncher(packageName) || isTransientSystemPackage(packageName) || isCallRelatedPackage(packageName)) {
            return false
        }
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
        lastLockLaunchTimestamp = nowMonotonic()
        activeLockTargetPackage = packageName
        isLockActivityShowing = true
    }

    fun recordLockDismissed() {
        isLockActivityShowing = false
        activeLockTargetPackage = null
    }

    fun shouldThrottleLaunch(targetPackage: String): Boolean {
        if (targetPackage.isEmpty()) return true
        if (lastLockLaunchTimestamp <= 0L) return false
        val now = nowMonotonic()
        val elapsed = now - lastLockLaunchTimestamp
        if (isLockActivityShowing && activeLockTargetPackage == targetPackage && elapsed < 2000L) {
            return true
        }
        if (activeLockTargetPackage == targetPackage && elapsed < 1500L) {
            return true
        }
        return false
    }

    fun canLaunchLockScreen(
        targetPackage: String,
        timeout: LockTimeout,
        ownPackage: String,
        className: String? = null
    ): Boolean {
        if (targetPackage.isEmpty() || targetPackage == ownPackage) return false
        if (isLauncher(targetPackage, className) || isTransientSystemPackage(targetPackage, className)) return false
        if (isCallActive() || isCallRelatedPackage(targetPackage)) return false
        if (isPaymentSecurityEvent(targetPackage, className)) return false
        if (isInActiveShareWorkflowFor(targetPackage)) return false
        if (!isPackageProtected(targetPackage)) return false

        // Active unlocked session (still in foreground or within configured timeout)
        if (isTemporarilyUnlocked(targetPackage, timeout)) {
            return false
        }

        val now = nowMonotonic()
        val elapsedSinceLastLaunch = now - lastLockLaunchTimestamp

        // Self-heal stale lock flag after 3 seconds so monitoring never stalls
        if (isLockActivityShowing && elapsedSinceLastLaunch > 3000L) {
            isLockActivityShowing = false
            activeLockTargetPackage = null
        }

        return !shouldThrottleLaunch(targetPackage)
    }

    fun unlockApp(packageName: String) {
        val now = nowMonotonic()
        unlockedSessions[packageName] = UnlockedSession(
            unlockTimeMs = now,
            lastActiveTimeMs = now,
            lastLeftTimeMs = null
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
            session.lastActiveTimeMs = nowMonotonic()
            session.lastLeftTimeMs = null
        }
        if (isPackageProtected(packageName)) {
            lastActiveLockedPackage = packageName
        }
    }

    /**
     * Checks whether [packageName] currently has a valid authentication session under [timeout].
     * Uses monotonic `elapsedRealtime` so timeout calculations remain exact across sleep and clock changes.
     */
    fun isTemporarilyUnlocked(packageName: String, timeout: LockTimeout): Boolean {
        val session = unlockedSessions[packageName] ?: return false
        val now = nowMonotonic()

        val leftTime = session.lastLeftTimeMs
        if (leftTime != null) {
            val maxAllowedAwayMs = when (timeout) {
                LockTimeout.IMMEDIATELY -> 0L
                LockTimeout.SECONDS_30 -> 30_000L
                LockTimeout.MINUTE_1 -> 60_000L
                LockTimeout.MINUTES_5 -> 300_000L
                LockTimeout.SCREEN_OFF -> Long.MAX_VALUE
            }
            val elapsedAway = now - leftTime
            return elapsedAway in 0 until maxAllowedAwayMs
        } else {
            // App is actively in the foreground: stays unlocked for the entire session
            return true
        }
    }

    fun onForegroundPackageChanged(
        newPackage: String?,
        timeout: LockTimeout,
        ownPackage: String = "",
        className: String? = null
    ) {
        if (newPackage.isNullOrEmpty() || newPackage == ownPackage) return

        // 0. Never interfere with incoming or active phone calls
        if (isCallActive() || isCallRelatedPackage(newPackage)) {
            return
        }

        // 1. Android Sharesheet: preserve origin app session and track share handoff
        if (isSharesheetEvent(newPackage, className)) {
            recordSharesheetOpened(currentForegroundPackage)
            return
        }

        // 2. Transient system UI (notification panel, quick settings, keyboards/IMEs,
        //    permission prompts, photo pickers, payment security screens):
        //    Keep current unlocked app alive — NEVER mark it as left!
        if (isTransientSystemPackage(newPackage, className) || isPaymentSecurityEvent(newPackage, className)) {
            keepAliveActiveApp()
            return
        }

        val now = nowMonotonic()

        if (newPackage != currentForegroundPackage) {
            val oldPackage = currentForegroundPackage

            // Returning from an active share target directly back to the share origin
            if (activeShareTargetPackage != null &&
                oldPackage == activeShareTargetPackage &&
                newPackage == shareOriginPackage
            ) {
                clearShareWorkflow()
                previousForegroundPackage = oldPackage
                currentForegroundPackage = newPackage
                wasPreviousOnLauncher = false
                if (unlockedSessions.containsKey(newPackage)) {
                    keepAlive(newPackage)
                }
                return
            }

            // Leaving an active share target to Launcher or a third app ends the share workflow
            val abandonedShareOrigin = if (activeShareTargetPackage != null && newPackage != activeShareTargetPackage) {
                val origin = shareOriginPackage
                clearShareWorkflow()
                origin
            } else {
                null
            }

            if (isSharesheetActive && now - lastSharesheetTimestamp > SHARE_HANDOFF_WINDOW_MS) {
                isSharesheetActive = false
            }

            previousForegroundPackage = oldPackage
            currentForegroundPackage = newPackage

            // Mark previous package as exited (starts its independent monotonic timeout clock)
            if (oldPackage != null && oldPackage != newPackage) {
                val isPreservedShareOrigin = (oldPackage == shareOriginPackage && activeShareTargetPackage == newPackage)
                if (!isPreservedShareOrigin) {
                    unlockedSessions[oldPackage]?.let { oldSession ->
                        if (oldSession.lastLeftTimeMs == null) {
                            oldSession.lastLeftTimeMs = now
                        }
                    }
                    com.example.security.SessionManager.onAppMinimized(oldPackage, now)
                }
            }

            if (abandonedShareOrigin != null && abandonedShareOrigin != newPackage) {
                unlockedSessions[abandonedShareOrigin]?.let { originSession ->
                    if (originSession.lastLeftTimeMs == null) {
                        originSession.lastLeftTimeMs = now
                    }
                }
                com.example.security.SessionManager.onAppMinimized(abandonedShareOrigin, now)
            }

            if (isLauncher(newPackage, className) || isRecents(newPackage, className)) {
                wasPreviousOnLauncher = true
                clearShareWorkflow()
                if (timeout == LockTimeout.IMMEDIATELY) {
                    oldPackage?.let {
                        if (isPackageProtected(it)) {
                            relockApp(it, force = true)
                        }
                    }
                    abandonedShareOrigin?.let {
                        if (isPackageProtected(it)) {
                            relockApp(it, force = true)
                        }
                    }
                }
                lastActiveLockedPackage = null
            } else {
                val cameFromLauncher = wasPreviousOnLauncher
                wasPreviousOnLauncher = false
                if (isPackageProtected(newPackage)) {
                    val session = unlockedSessions[newPackage]
                    if (session != null) {
                        val leftTime = session.lastLeftTimeMs
                        val withinNonLauncherGrace = !cameFromLauncher &&
                            leftTime != null &&
                            (now - leftTime) in 0 until NON_LAUNCHER_TRANSIENT_GRACE_MS

                        if (isTemporarilyUnlocked(newPackage, timeout) || withinNonLauncherGrace) {
                            session.lastActiveTimeMs = now
                            session.lastLeftTimeMs = null
                            lastActiveLockedPackage = newPackage
                        } else {
                            // Session genuinely expired after being away: relock cleanly
                            relockApp(newPackage, force = true)
                        }
                    }
                }
            }
        } else {
            // Same package remains in foreground (internal pages, tabs, settings, profile, dialogs):
            // NEVER relock — keep session active!
            if (isPackageProtected(newPackage)) {
                keepAlive(newPackage)
            }
        }
    }

    /**
     * Handles device screen-off event. Relocks all active sessions so when the phone is locked
     * and unlocked again, protected apps require fresh authentication according to policy.
     */
    fun onScreenOff() {
        relockAll()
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
        if (activeShareTargetPackage == packageName) {
            clearShareWorkflow()
        }
    }

    fun relockAll() {
        unlockedSessions.clear()
        com.example.security.SessionManager.invalidateAllSessions()
        lastActiveLockedPackage = null
        currentForegroundPackage = null
        previousForegroundPackage = null
        wasPreviousOnLauncher = true
        lastScreenOffTimestamp = nowMonotonic()
        lastScreenOffWallTimeMs = System.currentTimeMillis()
        clearShareWorkflow()
        recordLockDismissed()
    }
}

typealias SessionManager = com.example.security.SessionManager
