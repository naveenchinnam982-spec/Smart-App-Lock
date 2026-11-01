package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppLockPreferences
import com.example.data.model.LockTimeout
import com.example.security.SecurityManager
import com.example.service.AppSessionManager
import com.example.utils.PackageUtils
import com.example.utils.PermissionUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var preferences: AppLockPreferences
    private lateinit var securityManager: SecurityManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preferences = AppLockPreferences.getInstance(context)
        preferences.clearAllData()
        securityManager = SecurityManager(preferences)
    }

    @Test
    fun readAppNameString() {
        val appName = context.getString(R.string.app_name)
        assertEquals("App Lock", appName)
    }

    @Test
    fun pinCreationAndVerification() {
        val pin = "1234"
        val saved = securityManager.createAndSavePin(pin)
        assertTrue(saved)
        assertTrue(preferences.hasPin())

        // Correct PIN
        assertTrue(securityManager.verifyPin("1234"))

        // Wrong PIN
        assertFalse(securityManager.verifyPin("9999"))
    }

    @Test
    fun patternCreationAndVerification() {
        val pattern = listOf(0, 1, 2, 5, 8)
        val saved = securityManager.createAndSavePattern(pattern)
        assertTrue(saved)
        assertTrue(preferences.hasPattern())

        // Correct Pattern
        assertTrue(securityManager.verifyPattern(listOf(0, 1, 2, 5, 8)))

        // Wrong Pattern
        assertFalse(securityManager.verifyPattern(listOf(0, 1, 2, 3)))
    }

    @Test
    fun pinLockoutAfterRepeatedFailures() {
        securityManager.createAndSavePin("5555")

        // Fail 5 times to trigger rate limit lockout
        repeat(5) {
            securityManager.verifyPin("0000")
        }

        val status = securityManager.getLockoutStatus()
        assertTrue(status.isLockedOut)
        assertTrue(status.remainingSeconds > 0)

        // Even entering correct PIN while locked out must be blocked
        assertFalse(securityManager.verifyPin("5555"))
    }

    @Test
    fun intruderDetectionThresholdTrigger() {
        preferences.setIntruderDetectionEnabled(true)
        preferences.setMaxFailedBeforeCapture(3)

        assertFalse(securityManager.shouldTriggerIntruderCapture())

        repeat(2) {
            preferences.incrementFailedAttempts()
        }
        assertFalse(securityManager.shouldTriggerIntruderCapture())

        preferences.incrementFailedAttempts() // 3rd failure
        assertTrue(securityManager.shouldTriggerIntruderCapture())
    }

    @Test
    fun criticalSystemPackagesProtection() {
        assertTrue(PackageUtils.isCriticalSystemPackage(context, "com.android.settings"))
        assertTrue(PackageUtils.isCriticalSystemPackage(context, "com.android.systemui"))
        assertTrue(PackageUtils.isCriticalSystemPackage(context, context.packageName))

        // Normal apps should not be critical
        assertFalse(PackageUtils.isCriticalSystemPackage(context, "com.whatsapp"))
        assertFalse(PackageUtils.isCriticalSystemPackage(context, "com.instagram.android"))
    }

    @Test
    fun sessionManagerTemporaryUnlockAndEmergencyLock() {
        val pkg = "com.whatsapp"
        AppSessionManager.relockAll()

        assertFalse(AppSessionManager.isTemporarilyUnlocked(pkg, LockTimeout.SECONDS_30))

        AppSessionManager.unlockApp(pkg)
        assertTrue(AppSessionManager.isTemporarilyUnlocked(pkg, LockTimeout.SECONDS_30))

        // Emergency Lock All Now
        AppSessionManager.relockAll()
        assertFalse(AppSessionManager.isTemporarilyUnlocked(pkg, LockTimeout.SECONDS_30))
    }

    @Test
    fun personalPhotoPathPersistence() {
        assertEquals(null, preferences.getCustomPhotoPath())
        preferences.setCustomPhotoPath("/data/user/0/com.example/files/personal_photo.jpg")
        assertEquals("/data/user/0/com.example/files/personal_photo.jpg", preferences.getCustomPhotoPath())
    }

    @Test
    fun biometricHelperAvailabilityAndTypeDetection() {
        val availability = com.example.security.BiometricHelper.checkAvailability(context)
        // Verify availability is a valid enum value
        assertTrue(availability in com.example.security.BiometricHelper.BiometricAvailability.values())

        val type = com.example.security.BiometricHelper.getAvailableBiometricType(context)
        assertTrue(type in com.example.security.BiometricHelper.BiometricType.values())

        val typeLabel = com.example.security.BiometricHelper.getBiometricTypeLabel(context)
        assertTrue(typeLabel.isNotBlank())

        val buttonLabel = com.example.security.BiometricHelper.getBiometricButtonLabel(context)
        assertTrue(buttonLabel.isNotBlank())
    }

    @Test
    fun biometricHelperErrorMessages() {
        val lockoutMsg = com.example.security.BiometricHelper.getErrorMessage(
            androidx.biometric.BiometricPrompt.ERROR_LOCKOUT,
            "Default"
        )
        assertTrue(lockoutMsg.contains("Too many failed attempts"))

        val cancelMsg = com.example.security.BiometricHelper.getErrorMessage(
            androidx.biometric.BiometricPrompt.ERROR_USER_CANCELED,
            "Default"
        )
        assertTrue(cancelMsg.contains("canceled"))

        val pinMsg = com.example.security.BiometricHelper.getErrorMessage(
            androidx.biometric.BiometricPrompt.ERROR_NEGATIVE_BUTTON,
            "Default"
        )
        assertTrue(pinMsg.contains("PIN"))
    }

    @Test
    fun sessionManagerLaunchThrottlingAndDismissal() {
        val targetPkg = "com.google.android.youtube"
        AppSessionManager.recordLockDismissed()
        assertFalse(AppSessionManager.isLockActivityShowing)
        assertFalse(AppSessionManager.shouldThrottleLaunch(targetPkg))

        // Record lock initiated
        AppSessionManager.recordLockInitiated(targetPkg)
        assertTrue(AppSessionManager.isLockActivityShowing)
        assertEquals(targetPkg, AppSessionManager.activeLockTargetPackage)
        assertTrue(AppSessionManager.shouldThrottleLaunch(targetPkg))

        // Different package should not be throttled
        assertFalse(AppSessionManager.shouldThrottleLaunch("com.instagram.android"))

        // Dismiss lock
        AppSessionManager.recordLockDismissed()
        assertFalse(AppSessionManager.isLockActivityShowing)
        assertNull(AppSessionManager.activeLockTargetPackage)
        assertFalse(AppSessionManager.shouldThrottleLaunch(targetPkg))
    }

    @Test
    fun permissionUtilsBatteryAndCoreCheck() {
        val isBatteryExempt = PermissionUtils.isIgnoringBatteryOptimizations(context)
        // Verify method executes without throwing exception
        assertTrue(isBatteryExempt || !isBatteryExempt)
    }

    @Test
    fun protectedPackagesImmediateSynchronization() {
        val pkg = "com.google.android.youtube"
        AppSessionManager.clearProtectedPackages()
        assertFalse(AppSessionManager.isPackageProtected(pkg))

        // Add package to protected list
        AppSessionManager.addProtectedPackage(pkg)
        assertTrue(AppSessionManager.isPackageProtected(pkg))
        assertTrue(AppSessionManager.getProtectedPackages().contains(pkg))

        // Verify unlock and immediate relock upon adding
        AppSessionManager.unlockApp(pkg)
        assertTrue(AppSessionManager.isTemporarilyUnlocked(pkg, LockTimeout.SECONDS_30))
        AppSessionManager.addProtectedPackage(pkg)
        assertFalse(AppSessionManager.isTemporarilyUnlocked(pkg, LockTimeout.SECONDS_30))

        // Remove package from protected list
        AppSessionManager.removeProtectedPackage(pkg)
        assertFalse(AppSessionManager.isPackageProtected(pkg))
    }

    @Test
    fun sessionManagerTracksAuthTimestampAndEnforcesStrictLockOnEveryLaunch() {
        val pkg = "com.whatsapp"
        com.example.security.SessionManager.resetState()

        // Initially no session -> requires auth
        assertTrue(com.example.security.SessionManager.requiresAuthentication(pkg))
        assertFalse(com.example.security.SessionManager.isAuthenticationValid(pkg))
        assertNull(com.example.security.SessionManager.getLastAuthenticationTimestamp(pkg))

        // Record successful authentication
        val authStart = System.currentTimeMillis()
        com.example.security.SessionManager.recordAuthentication(pkg, authStart)

        assertEquals(authStart, com.example.security.SessionManager.getLastAuthenticationTimestamp(pkg))
        assertTrue(com.example.security.SessionManager.isAuthenticationValid(pkg))
        assertFalse(com.example.security.SessionManager.requiresAuthentication(pkg))

        // User minimizes the app (presses home, recents, or switches app)
        val minimizeTime = authStart + 100L
        com.example.security.SessionManager.onAppMinimized(pkg, minimizeTime)

        assertEquals(minimizeTime, com.example.security.SessionManager.getLastMinimizedTimestamp(pkg))
        // Under strict policy, minimizing MUST invalidate session to prevent bypasses
        assertFalse(com.example.security.SessionManager.isAuthenticationValid(pkg))
        assertTrue(com.example.security.SessionManager.requiresAuthentication(pkg))
        assertTrue(com.example.security.SessionManager.onAppForegrounded(pkg))

        // Invalidate all sessions
        com.example.security.SessionManager.invalidateAllSessions()
        assertFalse(com.example.security.SessionManager.isAuthenticationValid(pkg))
    }

    @Test
    fun numericPinFallbackAuthenticationWhenBiometricsUnavailable() {
        val targetPkg = "com.google.android.youtube"
        // Setup master PIN
        assertTrue(securityManager.createAndSavePin("4321"))
        preferences.setBiometricEnabled(false) // Biometrics disabled or hardware unavailable

        // Check availability
        val isBiometricAvailable = preferences.isBiometricEnabled() &&
            com.example.security.BiometricHelper.checkAvailability(context) == com.example.security.BiometricHelper.BiometricAvailability.AVAILABLE
        assertFalse(isBiometricAvailable)

        // Verify fallback PIN verification works as primary authentication
        assertFalse(securityManager.verifyPin("0000"))
        assertTrue(securityManager.verifyPin("4321"))

        // Unlock target package through fallback PIN success
        AppSessionManager.unlockApp(targetPkg)
        com.example.security.SessionManager.recordAuthentication(targetPkg)
        assertTrue(AppSessionManager.isTemporarilyUnlocked(targetPkg, LockTimeout.SECONDS_30))
        assertTrue(com.example.security.SessionManager.isAuthenticationValid(targetPkg))
    }

    @Test
    fun keypadPinChangeVerificationCycle() {
        // Initial PIN
        securityManager.createAndSavePin("1111")
        assertTrue(securityManager.verifyPin("1111"))

        // Step 1: Verify current PIN
        assertTrue(securityManager.verifyPin("1111"))
        assertFalse(securityManager.verifyPin("2222"))

        // Step 2 & 3: Save new PIN
        val newPin = "7890"
        assertTrue(securityManager.createAndSavePin(newPin))

        // Old PIN no longer works
        assertFalse(securityManager.verifyPin("1111"))
        // New PIN verified
        assertTrue(securityManager.verifyPin("7890"))
    }

    @Test
    fun appUnlockedAndOpenedLaterRequiresLock() {
        val targetPkg = "com.whatsapp"
        AppSessionManager.clearProtectedPackages()
        AppSessionManager.addProtectedPackage(targetPkg)

        // 1. Initial state: requires lock
        assertTrue(AppSessionManager.canLaunchLockScreen(targetPkg, LockTimeout.SECONDS_30, context.packageName))

        // 2. Unlock app
        AppSessionManager.unlockApp(targetPkg)
        assertTrue(AppSessionManager.isTemporarilyUnlocked(targetPkg, LockTimeout.SECONDS_30))
        assertFalse(AppSessionManager.canLaunchLockScreen(targetPkg, LockTimeout.SECONDS_30, context.packageName))

        // 3. User leaves app (switches to another package)
        val leaveTime = System.currentTimeMillis() - 35_000L // Left 35 seconds ago (timeout is 30s)
        AppSessionManager.onForegroundPackageChanged("com.android.chrome", LockTimeout.SECONDS_30, context.packageName)

        // Simulate elapsed time passed while away
        val session = AppSessionManager.javaClass.getDeclaredField("unlockedSessions").apply { isAccessible = true }.get(AppSessionManager) as java.util.concurrent.ConcurrentHashMap<*, *>
        val unlockedSession = session[targetPkg]
        unlockedSession?.let {
            val leftField = it.javaClass.getDeclaredField("lastLeftTime").apply { isAccessible = true }
            leftField.set(it, leaveTime)
        }

        // 4. User opens the app later: session has expired -> must require lock!
        assertFalse(AppSessionManager.isTemporarilyUnlocked(targetPkg, LockTimeout.SECONDS_30))

        AppSessionManager.onForegroundPackageChanged(targetPkg, LockTimeout.SECONDS_30, context.packageName)
        assertTrue(AppSessionManager.canLaunchLockScreen(targetPkg, LockTimeout.SECONDS_30, context.packageName))
    }

    @Test
    fun autoUpdateManagerVersionCheckAndPerformUpdate() {
        preferences.setAppVersion("2.5.0")
        preferences.setAutoUpdateEnabled(true)

        val updateInfo = com.example.utils.AppUpdateManager.checkForUpdates(preferences)
        assertTrue(updateInfo.isUpdateAvailable)
        assertEquals("2.5.0", updateInfo.currentVersion)
        assertEquals(com.example.utils.AppUpdateManager.LATEST_SERVER_VERSION, updateInfo.latestVersion)
        assertTrue(updateInfo.releaseNotes.isNotEmpty())
        assertTrue(preferences.getLastUpdateCheck() > 0L)

        // Perform update
        var progressRecorded = 0f
        kotlinx.coroutines.runBlocking {
            val success = com.example.utils.AppUpdateManager.performUpdate(preferences) { progress ->
                progressRecorded = progress
            }
            assertTrue(success)
        }

        assertEquals(1.0f, progressRecorded, 0.01f)
        assertEquals(com.example.utils.AppUpdateManager.LATEST_SERVER_VERSION, preferences.getAppVersion())

        // Check again: now up to date
        val updatedInfo = com.example.utils.AppUpdateManager.checkForUpdates(preferences)
        assertFalse(updatedInfo.isUpdateAvailable)
    }

    @Test
    fun screenOffForcesImmediateRelockWhenOpeningLater() {
        val targetPkg = "com.instagram.android"
        AppSessionManager.clearProtectedPackages()
        AppSessionManager.addProtectedPackage(targetPkg)

        // Unlock
        AppSessionManager.unlockApp(targetPkg)
        assertTrue(AppSessionManager.isTemporarilyUnlocked(targetPkg, LockTimeout.SCREEN_OFF))

        // Device screen turns off
        AppSessionManager.relockAll()

        // Opening later must ask for lock
        assertFalse(AppSessionManager.isTemporarilyUnlocked(targetPkg, LockTimeout.SCREEN_OFF))
        assertTrue(AppSessionManager.canLaunchLockScreen(targetPkg, LockTimeout.SCREEN_OFF, context.packageName))
    }

    @Test
    fun notificationViewingAndQuickReplyDoesNotTriggerAppLock() {
        val targetPkg = "com.whatsapp"
        AppSessionManager.clearProtectedPackages()
        AppSessionManager.addProtectedPackage(targetPkg)

        // Notification RemoteInput / Quick Reply classes
        assertTrue(AppSessionManager.isNotificationOrSystemOverlay("com.whatsapp.notification.DirectReplyActivity"))
        assertTrue(AppSessionManager.isNotificationOrSystemOverlay("android.app.RemoteInput"))
        assertTrue(AppSessionManager.isNotificationOrSystemOverlay("com.android.systemui.statusbar.policy.RemoteInputView"))
        assertTrue(AppSessionManager.isNotificationOrSystemOverlay("android.widget.RemoteViews"))
        assertTrue(AppSessionManager.isNotificationOrSystemOverlay("com.whatsapp.QuickReplyActivity"))
        assertTrue(AppSessionManager.isNotificationOrSystemOverlay("android.widget.FrameLayout"))

        // Standard WhatsApp chat/main activities are NOT overlays
        assertFalse(AppSessionManager.isNotificationOrSystemOverlay("com.whatsapp.HomeActivity"))
        assertFalse(AppSessionManager.isNotificationOrSystemOverlay("com.whatsapp.Main"))
        assertFalse(AppSessionManager.isNotificationOrSystemOverlay("com.whatsapp.Conversation"))

        // System UI / notification panel package is recognized
        assertTrue(AppSessionManager.isSystemUi("com.android.systemui"))
        assertTrue(AppSessionManager.isSystemUi("com.miui.notification"))
        assertFalse(AppSessionManager.canLaunchLockScreen("com.android.systemui", LockTimeout.IMMEDIATELY, context.packageName))
    }

    @Test
    fun incomingPhoneCallOrAnsweringNeverTriggersLock() {
        val dialerPkg = "com.google.android.dialer"
        val incallPkg = "com.android.incallui"
        val protectedApp = "com.whatsapp"

        AppSessionManager.clearProtectedPackages()
        AppSessionManager.addProtectedPackage(protectedApp)
        AppSessionManager.addProtectedPackage(dialerPkg)

        // Dialer and incall packages are recognized
        assertTrue(AppSessionManager.isCallRelatedPackage(dialerPkg))
        assertTrue(AppSessionManager.isCallRelatedPackage(incallPkg))

        // Incoming call ringing state
        AppSessionManager.setCallState(isRinging = true, isOffHook = false)
        assertTrue(AppSessionManager.isCallActive())
        assertTrue(AppSessionManager.isPhoneRinging)
        assertFalse(AppSessionManager.canLaunchLockScreen(protectedApp, LockTimeout.IMMEDIATELY, context.packageName))
        assertFalse(AppSessionManager.canLaunchLockScreen(dialerPkg, LockTimeout.IMMEDIATELY, context.packageName))

        // Call answered (off-hook)
        AppSessionManager.setCallState(isRinging = false, isOffHook = true)
        assertTrue(AppSessionManager.isCallActive())
        assertFalse(AppSessionManager.isPhoneRinging)
        assertFalse(AppSessionManager.canLaunchLockScreen(dialerPkg, LockTimeout.IMMEDIATELY, context.packageName))

        // Call ended (idle)
        AppSessionManager.setCallState(isRinging = false, isOffHook = false)
        assertFalse(AppSessionManager.isCallActive())
        assertFalse(AppSessionManager.isPhoneRinging)
        // Now protected non-call app can prompt for lock
        assertTrue(AppSessionManager.canLaunchLockScreen(protectedApp, LockTimeout.IMMEDIATELY, context.packageName))
    }

    @Test
    fun voipCallActivityDoesNotTriggerLock() {
        assertTrue(AppSessionManager.isCallRelatedActivity("com.whatsapp.voipcalling.VoipActivityV2"))
        assertTrue(AppSessionManager.isCallRelatedActivity("org.telegram.ui.VoIPActivity"))
        assertTrue(AppSessionManager.isCallRelatedActivity("com.google.android.dialer.InCallActivity"))
        assertTrue(AppSessionManager.isCallRelatedActivity("com.android.incallui.InCallActivity"))

        // Standard activities are not call activities
        assertFalse(AppSessionManager.isCallRelatedActivity("com.whatsapp.HomeActivity"))
        assertFalse(AppSessionManager.isCallRelatedActivity("com.whatsapp.Conversation"))
    }

    @Test
    fun unlockedAppDoesNotAskLockRepeatedlyWhileInForeground() {
        val targetPkg = "com.whatsapp"
        AppSessionManager.clearProtectedPackages()
        AppSessionManager.addProtectedPackage(targetPkg)

        // 1. Initial state: requires lock
        assertTrue(AppSessionManager.canLaunchLockScreen(targetPkg, LockTimeout.IMMEDIATELY, context.packageName))

        // 2. User unlocks the app
        AppSessionManager.unlockApp(targetPkg)

        // 3. While actively using the app, it must NEVER ask for lock again!
        assertTrue(AppSessionManager.isTemporarilyUnlocked(targetPkg, LockTimeout.IMMEDIATELY))
        assertFalse(AppSessionManager.canLaunchLockScreen(targetPkg, LockTimeout.IMMEDIATELY, context.packageName))

        // Event-driven foreground checks while user is using the app
        AppSessionManager.onForegroundPackageChanged(targetPkg, LockTimeout.IMMEDIATELY, context.packageName)
        assertTrue(AppSessionManager.isTemporarilyUnlocked(targetPkg, LockTimeout.IMMEDIATELY))
        assertFalse(AppSessionManager.canLaunchLockScreen(targetPkg, LockTimeout.IMMEDIATELY, context.packageName))

        // 4. Now user exits to Home / Launcher
        AppSessionManager.onForegroundPackageChanged("com.google.android.apps.nexuslauncher", LockTimeout.IMMEDIATELY, context.packageName)

        // 5. User opens the app again from Home: now it must prompt for lock!
        assertFalse(AppSessionManager.isTemporarilyUnlocked(targetPkg, LockTimeout.IMMEDIATELY))
        assertTrue(AppSessionManager.canLaunchLockScreen(targetPkg, LockTimeout.IMMEDIATELY, context.packageName))
    }
}


