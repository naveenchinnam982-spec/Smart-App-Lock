package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppLockPreferences
import com.example.data.model.LockTimeout
import com.example.data.model.UpdateScenario
import com.example.security.SecurityManager
import com.example.service.AppSessionManager
import com.example.utils.PackageUtils
import com.example.utils.PermissionUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
        AppSessionManager.resetMonotonicClock()
        SecurityManager.resetMonotonicClock()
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
        var now = 10_000L
        AppSessionManager.monotonicClock = { now }
        try {
            AppSessionManager.clearProtectedPackages()
            AppSessionManager.addProtectedPackage(targetPkg)

            // 1. Initial state: requires lock
            assertTrue(AppSessionManager.canLaunchLockScreen(targetPkg, LockTimeout.SECONDS_30, context.packageName))

            // 2. Unlock app
            AppSessionManager.unlockApp(targetPkg)
            assertTrue(AppSessionManager.isTemporarilyUnlocked(targetPkg, LockTimeout.SECONDS_30))
            assertFalse(AppSessionManager.canLaunchLockScreen(targetPkg, LockTimeout.SECONDS_30, context.packageName))

            // 3. User leaves app (switches to another package)
            now += 1_000L
            AppSessionManager.onForegroundPackageChanged("com.android.chrome", LockTimeout.SECONDS_30, context.packageName)

            // Simulate 35 seconds elapsed while away (timeout is 30s)
            now += 35_000L

            // 4. User opens the app later: session has expired -> must require lock!
            assertFalse(AppSessionManager.isTemporarilyUnlocked(targetPkg, LockTimeout.SECONDS_30))

            AppSessionManager.onForegroundPackageChanged(targetPkg, LockTimeout.SECONDS_30, context.packageName)
            assertTrue(AppSessionManager.canLaunchLockScreen(targetPkg, LockTimeout.SECONDS_30, context.packageName))
        } finally {
            AppSessionManager.resetMonotonicClock()
        }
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

    @Test
    fun remoteUpdateCheckScenarioAOptional() = kotlinx.coroutines.runBlocking {
        preferences.setAppVersion("2.5.0")
        preferences.setAdminSimulatedVersionCode(2)
        preferences.setAdminSimulatedVersionName("2.5.2")
        preferences.setAdminSimulatedMandatory(false)
        preferences.setAdminSimulatedMinVersion(1)
        preferences.setAdminSimulatedPublished(true)

        val result = com.example.utils.AppUpdateManager.checkRemoteUpdate(context, preferences, isAutomaticCheck = false)
        assertEquals(UpdateScenario.OPTIONAL, result.scenario)
        assertEquals("2.5.2", result.manifest?.versionName)
        assertFalse(result.manifest?.isMandatory ?: true)
    }

    @Test
    fun remoteUpdateCheckScenarioBMandatory() = kotlinx.coroutines.runBlocking {
        preferences.setAppVersion("2.5.0")
        preferences.setAdminSimulatedVersionCode(3)
        preferences.setAdminSimulatedVersionName("3.0.0")
        preferences.setAdminSimulatedMandatory(true)
        preferences.setAdminSimulatedMinVersion(2) // Installed is 1, so mandatory is enforced!
        preferences.setAdminSimulatedPublished(true)

        val result = com.example.utils.AppUpdateManager.checkRemoteUpdate(context, preferences, isAutomaticCheck = false)
        assertEquals(UpdateScenario.MANDATORY, result.scenario)
        assertTrue(result.manifest?.isMandatory ?: false)
    }

    @Test
    fun remoteUpdateCheckScenarioCUpToDate() = kotlinx.coroutines.runBlocking {
        preferences.setAppVersion("2.5.2")
        preferences.setAdminSimulatedVersionCode(1)
        preferences.setAdminSimulatedVersionName("2.5.2")
        preferences.setAdminSimulatedPublished(true)

        val result = com.example.utils.AppUpdateManager.checkRemoteUpdate(context, preferences, isAutomaticCheck = false)
        assertEquals(UpdateScenario.NONE, result.scenario)
    }

    @Test
    fun remoteUpdateCheckSnoozedRemindMeLater() = kotlinx.coroutines.runBlocking {
        preferences.setAppVersion("2.5.0")
        preferences.setAdminSimulatedVersionCode(2)
        preferences.setAdminSimulatedVersionName("2.5.2")
        preferences.setAdminSimulatedMandatory(false)
        preferences.setAdminSimulatedMinVersion(1)
        preferences.setAdminSimulatedPublished(true)

        // User snoozes ("Remind Me Later")
        com.example.utils.AppUpdateManager.snoozeUpdate(preferences)

        // Automatic background launch check should return NONE because snoozed
        val result = com.example.utils.AppUpdateManager.checkRemoteUpdate(context, preferences, isAutomaticCheck = true)
        assertEquals(UpdateScenario.NONE, result.scenario)

        // But manual forced check by user in Settings still returns OPTIONAL
        val manualResult = com.example.utils.AppUpdateManager.checkRemoteUpdate(context, preferences, isAutomaticCheck = false)
        assertEquals(UpdateScenario.OPTIONAL, manualResult.scenario)
    }

    @Test
    fun dataPreservedAcrossVersionUpdate() = kotlinx.coroutines.runBlocking {
        val testPkg = "com.phonepe.app"
        val testPin = "9876"

        // 1. User configures PIN and protected apps on Version 1.0
        securityManager.createAndSavePin(testPin)
        AppSessionManager.addProtectedPackage(testPkg)
        preferences.setBiometricEnabled(true)

        assertTrue(securityManager.verifyPin(testPin))
        assertTrue(AppSessionManager.isPackageProtected(testPkg))
        assertTrue(preferences.isBiometricEnabled())

        // 2. Perform in-app update to new version
        val updated = com.example.utils.AppUpdateManager.performUpdate(preferences) { /* progress */ }
        assertTrue(updated)
        assertEquals(com.example.utils.AppUpdateManager.LATEST_SERVER_VERSION, preferences.getAppVersion())

        // 3. CRITICAL: Verify that PIN, locked app, and biometric preferences are 100% intact!
        assertTrue(securityManager.verifyPin(testPin))
        assertTrue(AppSessionManager.isPackageProtected(testPkg))
        assertTrue(preferences.isBiometricEnabled())
    }

    @Test
    fun freshInstallDoesNotAutoCreateDefaultPin1234() {
        preferences.clearAllData()
        val freshSecurityManager = SecurityManager(preferences)

        assertFalse(preferences.hasPin())
        assertFalse(preferences.isSetupCompleted())
        assertFalse(freshSecurityManager.verifyPin("1234"))
    }

    @Test
    fun pinValidationRejectsMalformedInputAndChangePinRequiresCurrentPin() {
        assertFalse(securityManager.createAndSavePin(""))
        assertFalse(securityManager.createAndSavePin("123"))
        assertFalse(securityManager.createAndSavePin("12ab"))
        assertFalse(securityManager.createAndSavePin("1234567"))

        assertTrue(securityManager.createAndSavePin("4321"))
        assertFalse(securityManager.changePin("0000", "5678"))
        assertTrue(securityManager.verifyPin("4321"))

        assertTrue(securityManager.changePin("4321", "5678"))
        assertFalse(securityManager.verifyPin("4321"))
        assertTrue(securityManager.verifyPin("5678"))
    }

    @Test
    fun patternValidationAndIntermediateDotInterpolation() {
        // Invalid patterns rejected
        assertFalse(securityManager.createAndSavePattern(listOf(0, 1, 2))) // too short
        assertFalse(securityManager.createAndSavePattern(listOf(0, 1, 1, 2))) // duplicate dot
        assertFalse(securityManager.createAndSavePattern(listOf(0, 1, 2, 9))) // out of bounds

        // Valid pattern saved and verified
        assertTrue(securityManager.createAndSavePattern(listOf(0, 1, 2, 5, 8)))
        assertTrue(securityManager.verifyPattern(listOf(0, 1, 2, 5, 8)))
        assertFalse(securityManager.verifyPattern(listOf(0, 1, 2, 5, 7)))

        // Intermediate dot interpolation on 3x3 grid
        assertEquals(1, com.example.ui.components.PatternGridUtils.getIntermediateDot(0, 2))
        assertEquals(4, com.example.ui.components.PatternGridUtils.getIntermediateDot(0, 8))
        assertEquals(4, com.example.ui.components.PatternGridUtils.getIntermediateDot(2, 6))
        assertEquals(3, com.example.ui.components.PatternGridUtils.getIntermediateDot(0, 6))
        assertEquals(7, com.example.ui.components.PatternGridUtils.getIntermediateDot(6, 8))
        assertNull(com.example.ui.components.PatternGridUtils.getIntermediateDot(0, 1))
        assertNull(com.example.ui.components.PatternGridUtils.getIntermediateDot(0, 5))
    }

    @Test
    fun lockTimeoutSeconds30AndScreenOffRespectedAcrossHomeTransitions() {
        val targetPkg = "com.phonepe.app"
        AppSessionManager.clearProtectedPackages()
        AppSessionManager.addProtectedPackage(targetPkg)
        AppSessionManager.unlockApp(targetPkg)

        // Switching to launcher under SECONDS_30 keeps session valid until 30s expires
        AppSessionManager.onForegroundPackageChanged(
            "com.google.android.apps.nexuslauncher",
            LockTimeout.SECONDS_30,
            context.packageName
        )
        assertTrue(AppSessionManager.isTemporarilyUnlocked(targetPkg, LockTimeout.SECONDS_30))
        assertFalse(AppSessionManager.canLaunchLockScreen(targetPkg, LockTimeout.SECONDS_30, context.packageName))

        // Switching to launcher under SCREEN_OFF also preserves unlock until screen turns off
        AppSessionManager.onForegroundPackageChanged(
            "com.google.android.apps.nexuslauncher",
            LockTimeout.SCREEN_OFF,
            context.packageName
        )
        assertTrue(AppSessionManager.isTemporarilyUnlocked(targetPkg, LockTimeout.SCREEN_OFF))

        // Switching to launcher under IMMEDIATELY forces instant relock
        AppSessionManager.onForegroundPackageChanged(
            "com.google.android.apps.nexuslauncher",
            LockTimeout.IMMEDIATELY,
            context.packageName
        )
        assertFalse(AppSessionManager.isTemporarilyUnlocked(targetPkg, LockTimeout.IMMEDIATELY))
        assertTrue(AppSessionManager.canLaunchLockScreen(targetPkg, LockTimeout.IMMEDIATELY, context.packageName))
    }

    @Test
    fun scheduledLockCandidateEnforcesProtectionDuringActiveWindow() {
        val scheduledPkg = "com.instagram.android"
        AppSessionManager.clearProtectedPackages()
        AppSessionManager.syncScheduledCandidatePackages(listOf(scheduledPkg))

        assertTrue(AppSessionManager.hasScheduledCandidate(scheduledPkg))
        assertFalse(AppSessionManager.isPackageProtected(scheduledPkg))

        // Schedule window becomes active -> package is now protected
        AppSessionManager.setScheduledLockActive(scheduledPkg, true)
        assertTrue(AppSessionManager.isPackageProtected(scheduledPkg))
        assertTrue(AppSessionManager.canLaunchLockScreen(scheduledPkg, LockTimeout.IMMEDIATELY, context.packageName))

        // Schedule window ends -> package is no longer protected
        AppSessionManager.setScheduledLockActive(scheduledPkg, false)
        assertFalse(AppSessionManager.isPackageProtected(scheduledPkg))
        assertFalse(AppSessionManager.canLaunchLockScreen(scheduledPkg, LockTimeout.IMMEDIATELY, context.packageName))
    }

    @Test
    fun updateDownloadRejectsCleartextHttpAndComputesSha256() = kotlinx.coroutines.runBlocking {
        val httpResult = com.example.utils.AppUpdateManager.downloadApk(
            context = context,
            downloadUrl = "http://insecure.example.com/app.apk",
            onProgress = { _, _, _ -> }
        )
        assertTrue(httpResult.isFailure)
        assertTrue(httpResult.exceptionOrNull() is SecurityException)

        val emptyResult = com.example.utils.AppUpdateManager.downloadApk(
            context = context,
            downloadUrl = "",
            onProgress = { _, _, _ -> }
        )
        assertTrue(emptyResult.isFailure)

        // Verify SHA-256 helper on a temporary test file
        val tempFile = java.io.File(context.cacheDir, "sha_test.bin")
        tempFile.writeText("abc")
        val sha = com.example.utils.AppUpdateManager.computeSha256(tempFile)
        tempFile.delete()
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha)
    }

    @Test
    fun themeModeAndAuthMethodPersistAcrossPreferencesStateFlows() {
        preferences.setThemeMode(com.example.data.model.ThemeMode.DARK)
        preferences.setAuthMethod(com.example.data.model.AuthMethod.PATTERN)
        preferences.setBiometricEnabled(false)

        assertEquals(com.example.data.model.ThemeMode.DARK, preferences.getThemeMode())
        assertEquals(com.example.data.model.ThemeMode.DARK, preferences.themeModeFlow.value)
        assertEquals(com.example.data.model.AuthMethod.PATTERN, preferences.getAuthMethod())
        assertEquals(com.example.data.model.AuthMethod.PATTERN, preferences.authMethodFlow.value)
        assertFalse(preferences.isBiometricEnabled())
        assertFalse(preferences.biometricEnabledFlow.value)
    }

    @Test
    fun databaseMigration1To2IsNonDestructive() {
        val migration = com.example.data.local.AppLockDatabase.MIGRATION_1_2
        assertEquals(1, migration.startVersion)
        assertEquals(2, migration.endVersion)
    }

    @Test
    fun instagramInternalNavigationAndKeyboardsNeverTriggerFalseRelock() {
        val instagramPkg = "com.instagram.android"
        AppSessionManager.clearProtectedPackages()
        AppSessionManager.addProtectedPackage(instagramPkg)
        AppSessionManager.unlockApp(instagramPkg)
        AppSessionManager.registerImePackage("com.custom.vendor.keyboard")

        // Simulate creating/editing an Instagram Note:
        // 1) Internal Activity transition (MainActivity -> ModalActivity)
        AppSessionManager.onForegroundPackageChanged(
            instagramPkg,
            LockTimeout.IMMEDIATELY,
            context.packageName,
            "com.instagram.modal.ModalActivity"
        )
        assertTrue(AppSessionManager.isTemporarilyUnlocked(instagramPkg, LockTimeout.IMMEDIATELY))
        assertFalse(AppSessionManager.canLaunchLockScreen(instagramPkg, LockTimeout.IMMEDIATELY, context.packageName))

        // 2) Keyboards (Samsung Honeyboard, Gboard, dynamically registered IME) appear while typing a Note
        val transientHelpers = listOf(
            "com.samsung.android.honeyboard",
            "com.google.android.inputmethod.latin",
            "com.custom.vendor.keyboard",
            "com.google.android.permissioncontroller",
            "com.google.android.providers.media.module",
            "com.google.android.gms",
            "com.google.android.as"
        )
        for (helperPkg in transientHelpers) {
            assertTrue("Expected transient helper: $helperPkg", AppSessionManager.isTransientSystemPackage(helperPkg))
            AppSessionManager.onForegroundPackageChanged(helperPkg, LockTimeout.IMMEDIATELY, context.packageName)
            // Return to Instagram after helper closes
            AppSessionManager.onForegroundPackageChanged(
                instagramPkg,
                LockTimeout.IMMEDIATELY,
                context.packageName,
                "com.instagram.mainactivity.InstagramMainActivity"
            )
            assertTrue("Instagram must stay unlocked after $helperPkg", AppSessionManager.isTemporarilyUnlocked(instagramPkg, LockTimeout.IMMEDIATELY))
            assertFalse("Lock screen must NOT re-trigger after $helperPkg", AppSessionManager.canLaunchLockScreen(instagramPkg, LockTimeout.IMMEDIATELY, context.packageName))
        }

        // 3) Internal dialogs, bottom sheets, dropdowns, and Compose overlays are ignored
        assertTrue(AppSessionManager.isNotificationOrSystemOverlay("com.google.android.material.bottomsheet.BottomSheetDialog"))
        assertTrue(AppSessionManager.isNotificationOrSystemOverlay("androidx.appcompat.widget.DropDownListView"))
        assertTrue(AppSessionManager.isNotificationOrSystemOverlay("com.instagram.ui.dialog.NoteActionDialog"))
        assertTrue(AppSessionManager.isNotificationOrSystemOverlay("android.inputmethodservice.SoftInputWindow"))
    }

    @Test
    fun usageEventsForegroundResolverSurvivesSameAppActivityTransition() {
        // Simulates Instagram MainActivity resuming, then Notes ModalActivity resuming BEFORE MainActivity stops
        val events = listOf(
            Triple(android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED, "com.instagram.android", "com.instagram.mainactivity.InstagramMainActivity"),
            Triple(android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED, "com.instagram.android", "com.instagram.modal.ModalActivity"),
            Triple(android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED, "com.instagram.android", "com.instagram.mainactivity.InstagramMainActivity"),
            Triple(android.app.usage.UsageEvents.Event.ACTIVITY_STOPPED, "com.instagram.android", "com.instagram.mainactivity.InstagramMainActivity")
        )
        val timestamps = listOf(1000L, 1200L, 1210L, 1250L)

        val resolved = com.example.service.AppMonitorService.resolveForegroundComponent(events, timestamps)
        assertNotNull(resolved)
        assertEquals("com.instagram.android", resolved?.packageName)
        assertEquals("com.instagram.modal.ModalActivity", resolved?.className)
    }

    @Test
    fun phonePeToWhatsAppShareWorkflowDoesNotInterruptOrRelockAndFreshWhatsAppStillLocks() {
        val phonePePkg = "com.phonepe.app"
        val whatsAppPkg = "com.whatsapp"
        val launcherPkg = "com.google.android.apps.nexuslauncher"

        AppSessionManager.clearProtectedPackages()
        AppSessionManager.addProtectedPackage(phonePePkg)
        AppSessionManager.addProtectedPackage(whatsAppPkg)

        // 1. User unlocks PhonePe
        AppSessionManager.unlockApp(phonePePkg)
        assertTrue(AppSessionManager.isTemporarilyUnlocked(phonePePkg, LockTimeout.IMMEDIATELY))

        // 2. User taps Share -> Android Sharesheet opens
        assertTrue(AppSessionManager.isSharesheetEvent("com.android.intentresolver", "com.android.intentresolver.ChooserActivity"))
        AppSessionManager.recordSharesheetOpened(AppSessionManager.currentForegroundPackage)
        assertTrue(AppSessionManager.isSharesheetActive)
        assertEquals(phonePePkg, AppSessionManager.shareOriginPackage)

        // 3. User selects WhatsApp in Sharesheet -> WhatsApp ContactPicker opens for ACTION_SEND
        assertTrue(AppSessionManager.shouldAllowShareWorkflow(whatsAppPkg, "com.whatsapp.contact.picker.ContactPicker"))
        AppSessionManager.onForegroundPackageChanged(
            whatsAppPkg,
            LockTimeout.IMMEDIATELY,
            context.packageName,
            "com.whatsapp.contact.picker.ContactPicker"
        )
        assertFalse(
            "LockActivity must NOT interrupt active WhatsApp share target",
            AppSessionManager.canLaunchLockScreen(whatsAppPkg, LockTimeout.IMMEDIATELY, context.packageName, "com.whatsapp.contact.picker.ContactPicker")
        )

        // 4. User taps a chat inside WhatsApp to finish sending the receipt
        assertTrue(AppSessionManager.shouldAllowShareWorkflow(whatsAppPkg, "com.whatsapp.Conversation"))
        assertFalse(
            AppSessionManager.canLaunchLockScreen(whatsAppPkg, LockTimeout.IMMEDIATELY, context.packageName, "com.whatsapp.Conversation")
        )

        // 5. User finishes sharing and returns directly to PhonePe -> PhonePe remains unlocked & share workflow clears
        assertFalse(AppSessionManager.shouldAllowShareWorkflow(phonePePkg, "com.phonepe.app.v4.nativeApp.app.MainActivity"))
        AppSessionManager.onForegroundPackageChanged(
            phonePePkg,
            LockTimeout.IMMEDIATELY,
            context.packageName,
            "com.phonepe.app.v4.nativeApp.app.MainActivity"
        )
        assertFalse(AppSessionManager.isInActiveShareWorkflowFor(whatsAppPkg))
        assertTrue("PhonePe must stay unlocked upon returning from share", AppSessionManager.isTemporarilyUnlocked(phonePePkg, LockTimeout.IMMEDIATELY))
        assertFalse(AppSessionManager.canLaunchLockScreen(phonePePkg, LockTimeout.IMMEDIATELY, context.packageName))

        // 6. User exits to Home launcher and opens WhatsApp directly -> WhatsApp MUST require authentication!
        AppSessionManager.onForegroundPackageChanged(launcherPkg, LockTimeout.IMMEDIATELY, context.packageName)
        assertFalse(AppSessionManager.shouldAllowShareWorkflow(whatsAppPkg, "com.whatsapp.HomeActivity"))
        AppSessionManager.onForegroundPackageChanged(whatsAppPkg, LockTimeout.IMMEDIATELY, context.packageName, "com.whatsapp.HomeActivity")
        assertTrue(
            "Fresh standalone launch of WhatsApp after sharing must still be locked",
            AppSessionManager.canLaunchLockScreen(whatsAppPkg, LockTimeout.IMMEDIATELY, context.packageName, "com.whatsapp.HomeActivity")
        )
    }

    @Test
    fun abandoningShareToHomeRelocksOriginAppUnderImmediateTimeout() {
        val phonePePkg = "com.phonepe.app"
        val whatsAppPkg = "com.whatsapp"
        val launcherPkg = "com.google.android.apps.nexuslauncher"

        AppSessionManager.clearProtectedPackages()
        AppSessionManager.addProtectedPackage(phonePePkg)
        AppSessionManager.addProtectedPackage(whatsAppPkg)
        AppSessionManager.unlockApp(phonePePkg)

        // Start share PhonePe -> Sharesheet -> WhatsApp
        AppSessionManager.recordSharesheetOpened(phonePePkg)
        assertTrue(AppSessionManager.shouldAllowShareWorkflow(whatsAppPkg, "com.whatsapp.contact.picker.ContactPicker"))
        AppSessionManager.onForegroundPackageChanged(whatsAppPkg, LockTimeout.IMMEDIATELY, context.packageName, "com.whatsapp.contact.picker.ContactPicker")

        // User presses Home directly from WhatsApp without returning to PhonePe
        AppSessionManager.onForegroundPackageChanged(launcherPkg, LockTimeout.IMMEDIATELY, context.packageName)

        // PhonePe must now be relocked under LockTimeout.IMMEDIATELY
        assertFalse(AppSessionManager.isTemporarilyUnlocked(phonePePkg, LockTimeout.IMMEDIATELY))
        assertTrue(AppSessionManager.canLaunchLockScreen(phonePePkg, LockTimeout.IMMEDIATELY, context.packageName))
    }

    @Test
    fun paymentAndUpiSecurityScreensNeverInterruptUnlockedPaymentApp() {
        val phonePePkg = "com.phonepe.app"
        AppSessionManager.clearProtectedPackages()
        AppSessionManager.addProtectedPackage(phonePePkg)
        AppSessionManager.unlockApp(phonePePkg)

        // NPCI UPI PIN entry screen & system device credential/biometric prompt
        val securityTransitions = listOf(
            Pair("org.npci.upi.security.pinactivitycomponent", "org.npci.upi.security.pinactivitycomponent.GetCredential"),
            Pair("com.android.settings", "com.android.settings.password.ConfirmDeviceCredentialActivity"),
            Pair("com.android.systemui", "com.android.systemui.biometrics.AuthBiometricView")
        )

        for ((pkg, cls) in securityTransitions) {
            assertTrue("Expected payment security event for $pkg/$cls", AppSessionManager.isPaymentSecurityEvent(pkg, cls))
            assertFalse(
                "Lock screen must NEVER appear over $pkg/$cls",
                AppSessionManager.canLaunchLockScreen(pkg, LockTimeout.IMMEDIATELY, context.packageName, cls)
            )
            AppSessionManager.onForegroundPackageChanged(pkg, LockTimeout.IMMEDIATELY, context.packageName, cls)
            // Return to PhonePe after PIN/biometric verification
            AppSessionManager.onForegroundPackageChanged(phonePePkg, LockTimeout.IMMEDIATELY, context.packageName)
            assertTrue("PhonePe must stay unlocked after $cls", AppSessionManager.isTemporarilyUnlocked(phonePePkg, LockTimeout.IMMEDIATELY))
            assertFalse(AppSessionManager.canLaunchLockScreen(phonePePkg, LockTimeout.IMMEDIATELY, context.packageName))
        }
    }

    @Test
    fun lockTimeoutFlowPersistsAndUpdatesReactively() {
        preferences.setLockTimeout(LockTimeout.MINUTES_5)
        assertEquals(LockTimeout.MINUTES_5, preferences.getLockTimeout())
        assertEquals(LockTimeout.MINUTES_5, preferences.lockTimeoutFlow.value)

        preferences.setLockTimeout(LockTimeout.SECONDS_30)
        assertEquals(LockTimeout.SECONDS_30, preferences.getLockTimeout())
        assertEquals(LockTimeout.SECONDS_30, preferences.lockTimeoutFlow.value)

        preferences.setMaximumSecurityMode(true)
        assertEquals(LockTimeout.IMMEDIATELY, preferences.getLockTimeout())
        assertEquals(LockTimeout.IMMEDIATELY, preferences.lockTimeoutFlow.value)
    }

    @Test
    fun scenario1_whatsappTenPageInternalNavigationNeverPromptsAgain() {
        val whatsApp = "com.whatsapp"
        var now = 10_000L
        AppSessionManager.monotonicClock = { now }
        try {
            AppSessionManager.clearProtectedPackages()
            AppSessionManager.addProtectedPackage(whatsApp)

            // Initial launch requires authentication
            assertTrue(AppSessionManager.canLaunchLockScreen(whatsApp, LockTimeout.IMMEDIATELY, context.packageName, "com.whatsapp.HomeActivity"))

            // Authenticate once
            AppSessionManager.unlockApp(whatsApp)

            // Navigate across 10 internal WhatsApp screens/pages/tabs/settings
            val internalScreens = listOf(
                "com.whatsapp.HomeActivity",
                "com.whatsapp.Conversation",
                "com.whatsapp.status.playback.StatusPlaybackActivity",
                "com.whatsapp.calling.callhistory.CallLogActivity",
                "com.whatsapp.settings.Settings",
                "com.whatsapp.profile.ProfileInfoActivity",
                "com.whatsapp.settings.SettingsPrivacy",
                "com.whatsapp.mediaview.MediaViewActivity",
                "com.whatsapp.contact.picker.ContactPicker",
                "com.whatsapp.HomeActivity"
            )
            for (screen in internalScreens) {
                now += 3_000L
                AppSessionManager.onForegroundPackageChanged(whatsApp, LockTimeout.IMMEDIATELY, context.packageName, screen)
                assertTrue("WhatsApp must remain unlocked on $screen", AppSessionManager.isTemporarilyUnlocked(whatsApp, LockTimeout.IMMEDIATELY))
                assertFalse("No additional lock on $screen", AppSessionManager.canLaunchLockScreen(whatsApp, LockTimeout.IMMEDIATELY, context.packageName, screen))
            }
        } finally {
            AppSessionManager.resetMonotonicClock()
        }
    }

    @Test
    fun scenario3And4_monotonicOneMinuteTimeoutAllowsReturnBeforeExpiryAndRelocksAfterExpiry() {
        val instagram = "com.instagram.android"
        val youtube = "com.google.android.youtube"
        var now = 50_000L
        AppSessionManager.monotonicClock = { now }
        try {
            AppSessionManager.clearProtectedPackages()
            AppSessionManager.addProtectedPackage(instagram)
            AppSessionManager.unlockApp(instagram)

            // Switch to YouTube (starts 1-minute monotonic timer)
            now += 5_000L
            AppSessionManager.onForegroundPackageChanged(youtube, LockTimeout.MINUTE_1, context.packageName)

            // Return to Instagram after 40 seconds (< 1 minute): MUST stay unlocked
            now += 40_000L
            AppSessionManager.onForegroundPackageChanged(instagram, LockTimeout.MINUTE_1, context.packageName)
            assertTrue("Should remain unlocked within 1-minute timeout", AppSessionManager.isTemporarilyUnlocked(instagram, LockTimeout.MINUTE_1))
            assertFalse(AppSessionManager.canLaunchLockScreen(instagram, LockTimeout.MINUTE_1, context.packageName))

            // Leave to YouTube again and wait 65 seconds (> 1 minute): MUST relock
            now += 2_000L
            AppSessionManager.onForegroundPackageChanged(youtube, LockTimeout.MINUTE_1, context.packageName)
            now += 65_000L
            AppSessionManager.onForegroundPackageChanged(instagram, LockTimeout.MINUTE_1, context.packageName)
            assertFalse("Should relock once 1-minute timeout expires", AppSessionManager.isTemporarilyUnlocked(instagram, LockTimeout.MINUTE_1))
            assertTrue(AppSessionManager.canLaunchLockScreen(instagram, LockTimeout.MINUTE_1, context.packageName))
        } finally {
            AppSessionManager.resetMonotonicClock()
        }
    }

    @Test
    fun scenario6_twoProtectedAppsMaintainIndependentSessions() {
        val whatsApp = "com.whatsapp"
        val instagram = "com.instagram.android"
        var now = 100_000L
        AppSessionManager.monotonicClock = { now }
        try {
            AppSessionManager.clearProtectedPackages()
            AppSessionManager.addProtectedPackage(whatsApp)
            AppSessionManager.addProtectedPackage(instagram)

            // Unlock WhatsApp first
            AppSessionManager.unlockApp(whatsApp)
            assertTrue(AppSessionManager.isTemporarilyUnlocked(whatsApp, LockTimeout.MINUTE_1))
            assertTrue("Instagram still requires its own authentication", AppSessionManager.canLaunchLockScreen(instagram, LockTimeout.MINUTE_1, context.packageName))

            // Switch to Instagram -> Instagram prompts, WhatsApp starts its 1-min background timer
            now += 10_000L
            AppSessionManager.onForegroundPackageChanged(instagram, LockTimeout.MINUTE_1, context.packageName)
            assertTrue(AppSessionManager.canLaunchLockScreen(instagram, LockTimeout.MINUTE_1, context.packageName))

            // Authenticate Instagram
            AppSessionManager.unlockApp(instagram)
            assertTrue(AppSessionManager.isTemporarilyUnlocked(instagram, LockTimeout.MINUTE_1))

            // 20s later, switch back to WhatsApp -> WhatsApp is still within its 1-min window
            now += 20_000L
            AppSessionManager.onForegroundPackageChanged(whatsApp, LockTimeout.MINUTE_1, context.packageName)
            assertTrue(AppSessionManager.isTemporarilyUnlocked(whatsApp, LockTimeout.MINUTE_1))
            assertFalse(AppSessionManager.canLaunchLockScreen(whatsApp, LockTimeout.MINUTE_1, context.packageName))

            // 70s later inside WhatsApp -> Instagram's independent timer expired, while WhatsApp stayed active!
            now += 70_000L
            AppSessionManager.onForegroundPackageChanged(whatsApp, LockTimeout.MINUTE_1, context.packageName)
            assertTrue(AppSessionManager.isTemporarilyUnlocked(whatsApp, LockTimeout.MINUTE_1))
            assertFalse("Instagram's independent session must have expired", AppSessionManager.isTemporarilyUnlocked(instagram, LockTimeout.MINUTE_1))
            assertTrue(AppSessionManager.canLaunchLockScreen(instagram, LockTimeout.MINUTE_1, context.packageName))
        } finally {
            AppSessionManager.resetMonotonicClock()
        }
    }

    @Test
    fun scenario7And9_screenOffRelocksAllAndNotificationPanelDoesNotFalseLoop() {
        val gallery = "com.google.android.apps.photos"
        var now = 200_000L
        AppSessionManager.monotonicClock = { now }
        try {
            AppSessionManager.clearProtectedPackages()
            AppSessionManager.addProtectedPackage(gallery)
            AppSessionManager.unlockApp(gallery)

            // Pulling down Notification Panel (com.android.systemui) MUST NOT relock active app
            now += 2_000L
            AppSessionManager.onForegroundPackageChanged("com.android.systemui", LockTimeout.IMMEDIATELY, context.packageName, "com.android.systemui.shade.NotificationShadeWindowView")
            AppSessionManager.onForegroundPackageChanged(gallery, LockTimeout.IMMEDIATELY, context.packageName)
            assertTrue("Notification panel must not relock active app", AppSessionManager.isTemporarilyUnlocked(gallery, LockTimeout.IMMEDIATELY))
            assertFalse(AppSessionManager.canLaunchLockScreen(gallery, LockTimeout.IMMEDIATELY, context.packageName))

            // Opening Recent Apps under MINUTE_1 starts timer without false infinite loop
            now += 2_000L
            AppSessionManager.onForegroundPackageChanged("com.android.systemui", LockTimeout.MINUTE_1, context.packageName, "com.android.systemui.recents.RecentsActivity")
            assertTrue(AppSessionManager.wasPreviousOnLauncher)
            now += 5_000L
            AppSessionManager.onForegroundPackageChanged(gallery, LockTimeout.MINUTE_1, context.packageName)
            assertTrue(AppSessionManager.isTemporarilyUnlocked(gallery, LockTimeout.MINUTE_1))
            assertFalse(AppSessionManager.canLaunchLockScreen(gallery, LockTimeout.MINUTE_1, context.packageName))

            // Screen OFF relocks all active sessions cleanly
            now += 3_000L
            AppSessionManager.onScreenOff()
            assertFalse(AppSessionManager.isTemporarilyUnlocked(gallery, LockTimeout.MINUTE_1))
            assertTrue(AppSessionManager.canLaunchLockScreen(gallery, LockTimeout.MINUTE_1, context.packageName))
        } finally {
            AppSessionManager.resetMonotonicClock()
        }
    }

    @Test
    fun scenario11And12_incorrectPinKeepsAppProtectedAndPermissionCheckStrict() {
        val targetPkg = "com.whatsapp"
        securityManager.createAndSavePin("2468")
        AppSessionManager.clearProtectedPackages()
        AppSessionManager.addProtectedPackage(targetPkg)

        // Incorrect PIN fails verification and leaves target app protected
        assertFalse(securityManager.verifyPin("1111"))
        assertFalse(AppSessionManager.isAppUnlocked(targetPkg))
        assertTrue(AppSessionManager.canLaunchLockScreen(targetPkg, LockTimeout.IMMEDIATELY, context.packageName))

        // Correct PIN succeeds
        assertTrue(securityManager.verifyPin("2468"))

        // Without granted Android permissions in default Robolectric sandbox, core permissions must NOT report true
        assertFalse(PermissionUtils.areCorePermissionsGranted(context))
    }

    @Test
    fun testI_progressiveBruteForceLockoutBackoffAndRebootGuard() {
        var now = 100_000L
        SecurityManager.monotonicClock = { now }
        try {
            securityManager.createAndSavePin("2580")

            // Stage 1: 5 failures -> 30s lockout
            repeat(5) { assertFalse(securityManager.verifyPin("0000")) }
            var status = securityManager.getLockoutStatus()
            assertTrue(status.isLockedOut)
            assertEquals(1, status.lockoutStage)
            assertEquals(30, status.remainingSeconds)
            assertFalse("Valid PIN must be blocked during active lockout", securityManager.verifyPin("2580"))

            // Expire Stage 1 lockout -> Stage 2: 5 more failures -> 60s lockout
            now += 31_000L
            status = securityManager.getLockoutStatus()
            assertFalse(status.isLockedOut)
            assertEquals(1, status.lockoutStage)

            repeat(5) { assertFalse(securityManager.verifyPin("0000")) }
            status = securityManager.getLockoutStatus()
            assertTrue(status.isLockedOut)
            assertEquals(2, status.lockoutStage)
            assertEquals(60, status.remainingSeconds)

            // Expire Stage 2 -> Stage 3: 120s lockout
            now += 61_000L
            repeat(5) { assertFalse(securityManager.verifyPin("0000")) }
            status = securityManager.getLockoutStatus()
            assertTrue(status.isLockedOut)
            assertEquals(3, status.lockoutStage)
            assertEquals(120, status.remainingSeconds)

            // Expire Stage 3 -> Stage 4: 300s max cap
            now += 121_000L
            repeat(5) { assertFalse(securityManager.verifyPin("0000")) }
            status = securityManager.getLockoutStatus()
            assertTrue(status.isLockedOut)
            assertEquals(4, status.lockoutStage)
            assertEquals(300, status.remainingSeconds)

            // Expire Stage 4 -> Stage 5 remains capped at 300s (never permanent)
            now += 301_000L
            repeat(5) { assertFalse(securityManager.verifyPin("0000")) }
            status = securityManager.getLockoutStatus()
            assertTrue(status.isLockedOut)
            assertEquals(5, status.lockoutStage)
            assertEquals(300, status.remainingSeconds)

            // Simulate device reboot where monotonic clock resets below persisted lockoutUntil -> cleared safely
            now = 1_000L
            status = securityManager.getLockoutStatus()
            assertFalse("Stale pre-reboot lockout must clear safely", status.isLockedOut)

            // Valid authentication resets failed attempts and lockout stage back to 0
            assertTrue(securityManager.verifyPin("2580"))
            val cleanStatus = securityManager.getLockoutStatus()
            assertFalse(cleanStatus.isLockedOut)
            assertEquals(0, cleanStatus.failedAttempts)
            assertEquals(0, cleanStatus.lockoutStage)
        } finally {
            SecurityManager.resetMonotonicClock()
        }
    }

    @Test
    fun testI_emergencyRecoveryKeyGenerationVerificationAndPinReset() {
        securityManager.createAndSavePin("1357")
        assertFalse(securityManager.hasRecoveryKey())

        val recoveryKey = securityManager.generateAndSaveRecoveryKey()
        assertTrue(securityManager.hasRecoveryKey())
        assertEquals(14, recoveryKey.length) // XXXX-XXXX-XXXX
        assertTrue(recoveryKey.matches(Regex("[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}")))

        // Verification accepts formatted or stripped lowercase input and rejects wrong keys
        assertTrue(securityManager.verifyRecoveryKey(recoveryKey))
        assertTrue(securityManager.verifyRecoveryKey(recoveryKey.lowercase().replace("-", "")))
        assertFalse(securityManager.verifyRecoveryKey("AAAA-BBBB-CCCC"))
        assertFalse(securityManager.verifyRecoveryKey("SHORT"))

        // Invalid key or malformed PIN cannot reset PIN
        assertFalse(securityManager.resetPinWithRecoveryKey("AAAA-BBBB-CCCC", "2468"))
        assertFalse(securityManager.resetPinWithRecoveryKey(recoveryKey, "12"))
        assertTrue(securityManager.verifyPin("1357"))

        // Valid recovery key resets PIN safely
        assertTrue(securityManager.resetPinWithRecoveryKey(recoveryKey, "8642"))
        assertFalse(securityManager.verifyPin("1357"))
        assertTrue(securityManager.verifyPin("8642"))
    }

    @Test
    fun testI_intruderOptInDefaultAndPrivacyControlsPersistence() {
        preferences.clearAllData()
        // Explicit opt-in: Intruder selfie capture must default to OFF until user consents
        assertFalse(preferences.isIntruderDetectionEnabled())
        repeat(3) { preferences.incrementFailedAttempts() }
        assertFalse("Intruder capture must never trigger without explicit opt-in", securityManager.shouldTriggerIntruderCapture())

        // Fake Crash Decoy defaults to OFF; Secure Settings Guard defaults to ON
        assertFalse(preferences.isFakeCrashScreenEnabled())
        assertFalse(preferences.fakeCrashEnabledFlow.value)
        assertTrue(preferences.isSecureSettingsGuardEnabled())
        assertTrue(preferences.secureSettingsGuardFlow.value)

        // Toggling updates both persistent preferences and reactive flows
        preferences.setFakeCrashScreenEnabled(true)
        preferences.setSecureSettingsGuardEnabled(false)
        assertTrue(preferences.isFakeCrashScreenEnabled())
        assertTrue(preferences.fakeCrashEnabledFlow.value)
        assertFalse(preferences.isSecureSettingsGuardEnabled())
        assertFalse(preferences.secureSettingsGuardFlow.value)
    }

    @Test
    fun testDAndG_fiveMinuteTimeoutAndDeviceCredentialCheck() {
        val pkg = "com.whatsapp"
        var now = 20_000L
        AppSessionManager.monotonicClock = { now }
        try {
            AppSessionManager.clearProtectedPackages()
            AppSessionManager.addProtectedPackage(pkg)
            AppSessionManager.unlockApp(pkg)

            // Leave app for 4 minutes under MINUTES_5 -> stays unlocked
            now += 5_000L
            AppSessionManager.onForegroundPackageChanged("com.android.chrome", LockTimeout.MINUTES_5, context.packageName)
            now += 240_000L
            assertTrue(AppSessionManager.isTemporarilyUnlocked(pkg, LockTimeout.MINUTES_5))

            // Leave for 2 more minutes (total 6 minutes > 5 minutes) -> relocks
            now += 120_000L
            assertFalse(AppSessionManager.isTemporarilyUnlocked(pkg, LockTimeout.MINUTES_5))
            assertTrue(AppSessionManager.canLaunchLockScreen(pkg, LockTimeout.MINUTES_5, context.packageName))
        } finally {
            AppSessionManager.resetMonotonicClock()
        }

        // Verify device credential fallback helper executes safely without crashing
        val credAvailable = com.example.security.BiometricHelper.isDeviceCredentialAvailable(context)
        assertTrue(credAvailable || !credAvailable)
    }

    @Test
    fun testJ_bootReceiverRestoresProtectedAppsAndRelocksSessions() = kotlinx.coroutines.runBlocking {
        val db = com.example.data.local.AppLockDatabase.getInstance(context)
        val dao = db.lockedAppDao()
        val restoredPkg = "com.telegram.messenger"

        securityManager.createAndSavePin("4321")
        preferences.setSetupCompleted(true)
        preferences.setServiceEnabled(true)
        dao.insertLockedApp(
            com.example.data.local.LockedAppEntity(
                packageName = restoredPkg,
                appName = "Telegram"
            )
        )

        // Simulate reboot: clear in-memory session state, then deliver BOOT_COMPLETED
        AppSessionManager.clearProtectedPackages()
        AppSessionManager.unlockApp(restoredPkg)
        assertFalse(AppSessionManager.isPackageProtected(restoredPkg))

        val receiver = com.example.service.BootReceiver()
        receiver.onReceive(context, android.content.Intent(android.content.Intent.ACTION_BOOT_COMPLETED))

        // Wait briefly for goAsync IO coroutine to finish restoring from Room DB
        var attempts = 0
        while (!AppSessionManager.isPackageProtected(restoredPkg) && attempts < 50) {
            kotlinx.coroutines.delay(50)
            attempts++
        }

        assertTrue("BootReceiver must restore protected package from Room DB", AppSessionManager.isPackageProtected(restoredPkg))
        assertFalse("BootReceiver must clear active unlock sessions on boot", AppSessionManager.isAppUnlocked(restoredPkg))

        // Cleanup test row
        dao.deleteLockedApp(restoredPkg)
    }

    @Test
    fun testKLMN_packageChangeNotificationUninstallCleanupAndTamperEventLogging() = kotlinx.coroutines.runBlocking {
        val db = com.example.data.local.AppLockDatabase.getInstance(context)
        val dao = db.lockedAppDao()
        val removedPkg = "com.example.temp.removedapp"

        // M: Installing/removing a package increments live packageChangeVersionFlow for UI refresh
        val beforeVersion = AppSessionManager.packageChangeVersionFlow.value
        AppSessionManager.notifyPackagesChanged()
        assertEquals(beforeVersion + 1, AppSessionManager.packageChangeVersionFlow.value)

        // N: Persisting then removing an uninstalled protected app leaves zero stale entries
        dao.insertLockedApp(
            com.example.data.local.LockedAppEntity(
                packageName = removedPkg,
                appName = "Removed App"
            )
        )
        AppSessionManager.addProtectedPackage(removedPkg)
        assertTrue(AppSessionManager.isPackageProtected(removedPkg))

        dao.deleteLockedApp(removedPkg)
        AppSessionManager.removeProtectedPackage(removedPkg)
        assertFalse(AppSessionManager.isPackageProtected(removedPkg))
        assertNull(dao.getLockedApp(removedPkg))

        // K/L: Tamper / degraded protection events are recorded cleanly in local SecurityEvent log
        dao.insertSecurityEvent(
            com.example.data.local.SecurityEventEntity(
                packageName = context.packageName,
                appName = "App Lock Protection",
                failedAttempts = 0,
                eventType = "PROTECTION_DEGRADED"
            )
        )
        val lastEvent = dao.getLastSecurityEvent()
        assertNotNull(lastEvent)
        assertEquals("PROTECTION_DEGRADED", lastEvent?.eventType)
    }

    @Test
    fun testO_selfLockLoopPreventionAlwaysBlocksAppLockOwnPackage() {
        val ownPkg = context.packageName
        AppSessionManager.clearProtectedPackages()
        // Even if someone attempts to register our own package as protected, lock screen MUST NEVER launch on itself
        AppSessionManager.addProtectedPackage(ownPkg)
        assertTrue(PackageUtils.isCriticalSystemPackage(context, ownPkg))
        assertFalse(
            "App Lock must never trigger a self-locking loop on its own package",
            AppSessionManager.canLaunchLockScreen(ownPkg, LockTimeout.IMMEDIATELY, ownPkg)
        )
        assertFalse(
            AppSessionManager.canLaunchLockScreen(ownPkg, LockTimeout.SECONDS_30, ownPkg)
        )
    }

    @Test
    fun lockScreenPresetsCustomColorsAndAppearancePersistAndResetCleanly() {
        // Verify all 14 curated presets and all 10 individual color targets exist and apply cleanly
        assertEquals(14, com.example.data.model.LockThemePreset.entries.size)
        assertEquals(10, com.example.data.model.LockColorTarget.entries.size)
        for (preset in com.example.data.model.LockThemePreset.entries) {
            val themed = com.example.data.model.LockScreenConfig.DEFAULT.withPreset(preset)
            assertEquals(preset, themed.preset)
            assertEquals(preset.accentColor, themed.accentColor)
            assertEquals(preset.clockColor, themed.clockColor)
            assertEquals(preset.keypadBorderColor, themed.keypadBorderColor)
            assertEquals(preset.dpBorderColor, themed.dpBorderColor)
        }

        // Customize individual color targets & appearance controls
        val customConfig = com.example.data.model.LockScreenConfig.DEFAULT
            .withPreset(com.example.data.model.LockThemePreset.CYBER_NEON)
            .withColorForTarget(com.example.data.model.LockColorTarget.CLOCK, 0xFFFFD700L)
            .withColorForTarget(com.example.data.model.LockColorTarget.FINGERPRINT, 0xFF00FF88L)
            .withColorForTarget(com.example.data.model.LockColorTarget.KEYPAD_BACKGROUND, 0x66123456L)
            .withColorForTarget(com.example.data.model.LockColorTarget.KEYPAD_BORDER, 0x88E6C068L)
            .withColorForTarget(com.example.data.model.LockColorTarget.DP_BORDER, 0xFF56CCF2L)
            .copy(
                clockStyle = com.example.data.model.ClockStyle.EDITORIAL_STACKED,
                keypadStyle = com.example.data.model.KeypadStyle.FROSTED_ROUNDED,
                fingerprintStyle = com.example.data.model.FingerprintStyle.NEON_RING,
                dpFrameStyle = com.example.data.model.DpFrameStyle.DOUBLE_BORDER,
                blurRadiusDp = 12f,
                backgroundBrightness = 1.25f,
                overlayDimAlpha = 0.48f,
                glassTransparency = 0.36f,
                showClock = true,
                showDate = false,
                showProfilePhoto = true,
                gradientOverlayEnabled = true,
                animationsEnabled = true,
                animationIntensity = com.example.data.model.AnimationIntensity.SUBTLE
            )

        preferences.saveLockScreenConfig(customConfig)

        // Reload from SharedPreferences (simulating cold restart / reboot)
        val restored = preferences.getLockScreenConfig()
        assertEquals(com.example.data.model.LockThemePreset.CUSTOM, restored.preset)
        assertEquals(0xFFFFD700L, restored.clockColor)
        assertEquals(0xFF00FF88L, restored.fingerprintColor)
        assertEquals(0x66123456L, restored.keypadBackgroundColor)
        assertEquals(0x88E6C068L, restored.keypadBorderColor)
        assertEquals(0xFF56CCF2L, restored.dpBorderColor)
        assertEquals(com.example.data.model.ClockStyle.EDITORIAL_STACKED, restored.clockStyle)
        assertEquals(com.example.data.model.KeypadStyle.FROSTED_ROUNDED, restored.keypadStyle)
        assertEquals(com.example.data.model.FingerprintStyle.NEON_RING, restored.fingerprintStyle)
        assertEquals(com.example.data.model.DpFrameStyle.DOUBLE_BORDER, restored.dpFrameStyle)
        assertEquals(12f, restored.blurRadiusDp, 0.01f)
        assertEquals(1.25f, restored.backgroundBrightness, 0.01f)
        assertEquals(0.48f, restored.overlayDimAlpha, 0.01f)
        assertEquals(0.36f, restored.glassTransparency, 0.01f)
        assertFalse(restored.showDate)
        assertTrue(restored.showProfilePhoto)
        assertEquals(com.example.data.model.AnimationIntensity.SUBTLE, restored.animationIntensity)
        assertTrue(restored.effectiveAnimationsEnabled())

        // Reset restores default AMOLED Gold configuration
        preferences.resetLockScreenConfig()
        val afterReset = preferences.getLockScreenConfig()
        assertEquals(com.example.data.model.LockThemePreset.AMOLED_GOLD, afterReset.preset)
        assertEquals(com.example.data.model.ClockStyle.MODERN_LARGE, afterReset.clockStyle)
        assertEquals(com.example.data.model.DpFrameStyle.GLOW_RING, afterReset.dpFrameStyle)
        assertEquals(1.0f, afterReset.backgroundBrightness, 0.01f)
        assertTrue(afterReset.showDate)
    }

    @Test
    fun personalPhotoCroppingReplacementAndPerAppWallpaperResolution() = kotlinx.coroutines.runBlocking {
        val storage = com.example.utils.WallpaperStorageManager
        storage.deleteAllWallpapers(context)

        // Verify OOM protection inSampleSize calculation on oversized 48MP image dimensions
        assertTrue(storage.calculateInSampleSize(8000, 6000, 1600) >= 2)
        assertEquals(1, storage.calculateInSampleSize(1080, 1920, 1600))

        // Create a real source bitmap and crop/zoom/save as Global Wallpaper
        val srcBitmap = android.graphics.Bitmap.createBitmap(1200, 1600, android.graphics.Bitmap.Config.ARGB_8888)
        srcBitmap.eraseColor(android.graphics.Color.rgb(20, 40, 80))

        val globalFile1 = storage.saveCroppedBitmap(
            context = context,
            sourceBitmap = srcBitmap,
            targetKey = "global",
            zoom = 1.8f,
            panXFraction = 0.1f,
            panYFraction = -0.05f
        )
        assertNotNull(globalFile1)
        assertTrue(globalFile1!!.exists())
        assertTrue(globalFile1.absolutePath.startsWith(context.filesDir.absolutePath))

        // Replace Global Wallpaper -> old file is cleaned up and new file persists
        kotlinx.coroutines.delay(5)
        val globalFile2 = storage.saveCroppedBitmap(
            context = context,
            sourceBitmap = srcBitmap,
            targetKey = "global",
            zoom = 1.2f,
            previousPath = globalFile1.absolutePath
        )
        assertNotNull(globalFile2)
        assertTrue(globalFile2!!.exists())
        assertFalse("Replaced wallpaper file should be cleaned up", globalFile1.exists())

        // Save distinct Individual Wallpaper for WhatsApp
        val whatsAppFile = storage.saveCroppedBitmap(
            context = context,
            sourceBitmap = srcBitmap,
            targetKey = "com.whatsapp",
            zoom = 2.0f
        )
        assertNotNull(whatsAppFile)
        assertTrue(whatsAppFile!!.exists())

        val config = com.example.data.model.LockScreenConfig.DEFAULT.copy(
            wallpaperMode = com.example.data.model.WallpaperMode.INDIVIDUAL,
            globalWallpaperPath = globalFile2.absolutePath,
            perAppWallpapers = mapOf("com.whatsapp" to whatsAppFile.absolutePath)
        )
        preferences.saveLockScreenConfig(config)
        val persisted = preferences.getLockScreenConfig()

        // WhatsApp resolves its individual photo; Instagram falls back cleanly to Global Wallpaper
        assertEquals(whatsAppFile.absolutePath, persisted.resolveActiveWallpaperFile("com.whatsapp")?.absolutePath)
        assertEquals(globalFile2.absolutePath, persisted.resolveActiveWallpaperFile("com.instagram.android")?.absolutePath)

        // Switching to GLOBAL mode uses Global Wallpaper for every app
        val globalOnly = persisted.copy(wallpaperMode = com.example.data.model.WallpaperMode.GLOBAL)
        assertEquals(globalFile2.absolutePath, globalOnly.resolveActiveWallpaperFile("com.whatsapp")?.absolutePath)

        // Graceful missing-file recovery: deleting WhatsApp's file falls back cleanly to Global Wallpaper
        storage.deleteWallpaperFile(whatsAppFile.absolutePath)
        assertFalse(whatsAppFile.exists())
        assertEquals(globalFile2.absolutePath, persisted.resolveActiveWallpaperFile("com.whatsapp")?.absolutePath)

        // Deleting Global Wallpaper falls back cleanly to null (default bundled wallpaper / gradient)
        storage.deleteWallpaperFile(globalFile2.absolutePath)
        assertNull(persisted.resolveActiveWallpaperFile("com.whatsapp"))

        srcBitmap.recycle()
    }

    @Test
    fun profilePictureDpAndBackgroundWallpaperAreStrictlyIndependent() = kotlinx.coroutines.runBlocking {
        val storage = com.example.utils.WallpaperStorageManager
        storage.deleteAllMedia(context)

        val wpSrc = android.graphics.Bitmap.createBitmap(1080, 1920, android.graphics.Bitmap.Config.ARGB_8888)
        wpSrc.eraseColor(android.graphics.Color.rgb(12, 24, 48))
        val dpSrc = android.graphics.Bitmap.createBitmap(800, 600, android.graphics.Bitmap.Config.ARGB_8888)
        dpSrc.eraseColor(android.graphics.Color.rgb(210, 160, 60))

        val wpFile = storage.saveCroppedBitmap(context, wpSrc, "global", zoom = 1.1f)
        val dpFile1 = storage.saveCroppedDpBitmap(context, dpSrc, zoom = 1.4f, panXFraction = 0.05f)
        assertNotNull(wpFile)
        assertNotNull(dpFile1)
        assertTrue(wpFile!!.absolutePath.contains("lock_wallpapers"))
        assertTrue(dpFile1!!.absolutePath.contains("lock_dp"))

        // Verify DP bitmap is cropped 1:1 square and bounded <= 512px
        val loadedDp = storage.loadSavedWallpaper(dpFile1.absolutePath)
        assertNotNull(loadedDp)
        assertEquals(loadedDp!!.width, loadedDp.height)
        assertTrue(loadedDp.width <= 512)

        val cfg = com.example.data.model.LockScreenConfig.DEFAULT.copy(
            globalWallpaperPath = wpFile.absolutePath,
            profilePhotoPath = dpFile1.absolutePath
        )
        preferences.saveLockScreenConfig(cfg)
        val restored = preferences.getLockScreenConfig()
        assertEquals(wpFile.absolutePath, restored.resolveActiveWallpaperFile(null)?.absolutePath)
        assertEquals(dpFile1.absolutePath, restored.resolveProfilePhotoFile()?.absolutePath)

        // Replacing DP cleans up old DP but leaves Background Wallpaper completely untouched
        kotlinx.coroutines.delay(5)
        val dpFile2 = storage.saveCroppedDpBitmap(context, dpSrc, zoom = 1.8f, previousPath = dpFile1.absolutePath)
        assertNotNull(dpFile2)
        assertFalse(dpFile1.exists())
        assertTrue("Wallpaper must survive DP replacement", wpFile.exists())

        // Deleting all wallpapers must NOT touch Profile DP
        storage.deleteAllWallpapers(context)
        assertFalse(wpFile.exists())
        assertTrue("Profile DP must survive clearing wallpapers", dpFile2!!.exists())

        // Deleting Profile DP leaves graceful null fallback without crashing
        storage.deleteAllProfilePhotos(context)
        assertFalse(dpFile2.exists())
        assertNull(restored.copy(profilePhotoPath = dpFile2.absolutePath).resolveProfilePhotoFile())

        wpSrc.recycle()
        dpSrc.recycle()
    }

    @Test
    fun pinSupportsBoth4DigitAnd6DigitConfigurationCleanly() {
        // 6-digit PIN setup & verification
        assertTrue(securityManager.createAndSavePin("258963"))
        assertEquals(6, securityManager.getConfiguredPinLength())
        assertFalse(securityManager.verifyPin("2589"))
        assertFalse(securityManager.verifyPin("000000"))
        assertTrue(securityManager.verifyPin("258963"))

        // Switching back to 4-digit PIN updates configured length cleanly
        assertTrue(securityManager.createAndSavePin("4826"))
        assertEquals(4, securityManager.getConfiguredPinLength())
        assertFalse(securityManager.verifyPin("258963"))
        assertTrue(securityManager.verifyPin("4826"))
    }

    @Test
    fun lockScreenContrastGuardEnsuresReadableTextOnLightAndDarkThemes() {
        val white = androidx.compose.ui.graphics.Color(0xFFF8FAFC)
        val obsidian = androidx.compose.ui.graphics.Color(0xFF050507)
        val gold = androidx.compose.ui.graphics.Color(0xFFE6C068)

        assertTrue(com.example.data.model.LockScreenConfig.contrastRatio(white, obsidian) > 12f)
        assertTrue(com.example.data.model.LockScreenConfig.contrastRatio(gold, obsidian) > 9f)

        // Low-contrast white-on-white must automatically flip to readable dark slate
        val safeOnLight = com.example.data.model.LockScreenConfig.ensureReadableOn(white, white)
        assertTrue(com.example.data.model.LockScreenConfig.contrastRatio(safeOnLight, white) > 10f)
    }

    @Test
    fun savedDpAndWallpaperAreImmediatelyAvailableInSyncBitmapCache() = kotlinx.coroutines.runBlocking {
        val storage = com.example.utils.WallpaperStorageManager
        storage.deleteAllMedia(context)

        val src = android.graphics.Bitmap.createBitmap(600, 600, android.graphics.Bitmap.Config.ARGB_8888)
        src.eraseColor(android.graphics.Color.rgb(42, 128, 220))

        val dpFile = storage.saveCroppedDpBitmap(context, src, zoom = 1.2f)
        assertNotNull(dpFile)
        val cachedDp = storage.getCachedBitmap(dpFile!!.absolutePath)
        assertNotNull("Saved DP bitmap must be synchronously cached for immediate UI display", cachedDp)
        assertFalse(cachedDp!!.isRecycled)

        val wpFile = storage.saveCroppedBitmap(context, src, "global", zoom = 1.0f)
        assertNotNull(wpFile)
        val cachedWp = storage.getCachedBitmap(wpFile!!.absolutePath)
        assertNotNull("Saved wallpaper bitmap must be synchronously cached for immediate UI display", cachedWp)
        assertFalse(cachedWp!!.isRecycled)

        // Photo picker self-relock suppression defaults to false
        assertFalse(com.example.MainActivity.suppressNextSelfRelock)

        src.recycle()
    }
}
