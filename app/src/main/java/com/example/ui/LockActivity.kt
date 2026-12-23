package com.example.ui

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.example.MainActivity
import com.example.data.local.AppLockPreferences
import com.example.data.model.AuthMethod
import com.example.data.repository.AppRepository
import com.example.security.BiometricHelper
import com.example.security.IntruderCaptureHelper
import com.example.security.SecurityManager
import com.example.service.AppMonitorService
import com.example.service.AppSessionManager
import com.example.ui.components.LockScreenView
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.launch

/**
 * Secure overlay activity shown when launching a protected application whose session
 * is locked or expired.
 *
 * Implements immediate, reliable, single-shot AndroidX BiometricPrompt auto-launch
 * once the activity is genuinely resumed and focused in the foreground, with full
 * PIN/Pattern fallback and zero authentication bypasses.
 */
class LockActivity : FragmentActivity() {

    companion object {
        private const val TAG = "LockActivity"
        const val EXTRA_PACKAGE_NAME = "extra_target_package_name"
        const val EXTRA_FORCE_SHOW = "extra_force_show"

        // In-process verified handoff token: only set by LockActivity AFTER real PIN/Biometric unlock.
        @Volatile
        var verifiedOpenStudioAfterUnlock: Boolean = false
    }

    private lateinit var preferences: AppLockPreferences
    private lateinit var repository: AppRepository
    private lateinit var securityManager: SecurityManager

    private var targetPackage by mutableStateOf<String?>(null)
    private var biometricFeedback by mutableStateOf<String?>(null)
    private var isBiometricAuthenticating by mutableStateOf(false)
    private var perAppBiometricEnabled by mutableStateOf(true)
    private var perAppPrefLoaded = false
    private var isDecoyBlockingAuth = false
    private var openStudioAfterUnlock = false

    private var activeBiometricPrompt: BiometricPrompt? = null
    private var isUnlockedSuccessfully = false
    private var biometricPromptedForPkg: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Prevent screenshots, screen recording, and recent task thumbnail leakage
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        enableEdgeToEdge()

        preferences = AppLockPreferences.getInstance(this)
        repository = AppRepository(this)
        securityManager = SecurityManager(preferences)

        val pkg = savedInstanceState?.getString(EXTRA_PACKAGE_NAME)
            ?: intent.getStringExtra(EXTRA_PACKAGE_NAME)

        if (shouldAutoDismissTarget(pkg, intent.getBooleanExtra(EXTRA_FORCE_SHOW, false))) {
            finishSafely()
            return
        }

        targetPackage = pkg
        biometricFeedback = null
        biometricPromptedForPkg = null
        perAppPrefLoaded = false
        openStudioAfterUnlock = false
        isDecoyBlockingAuth = preferences.isFakeCrashScreenEnabled()
        AppSessionManager.recordLockInitiated(pkg!!)

        loadPerAppBiometricPreference(pkg)

        setContent {
            val themeMode by preferences.themeModeFlow.collectAsState()
            MyApplicationTheme(themeMode = themeMode) {
                LockScreenView(
                    targetPkg = targetPackage,
                    repository = repository,
                    securityManager = securityManager,
                    preferences = preferences,
                    perAppBiometricEnabled = perAppBiometricEnabled,
                    isBiometricAuthenticating = isBiometricAuthenticating,
                    externalFeedback = biometricFeedback,
                    onClearExternalFeedback = { biometricFeedback = null },
                    onSuccessUnlock = { completeUnlock() },
                    onTriggerBiometric = { usePattern -> handleBiometricRequest(usePattern) },
                    onAutoBiometricReady = { _ ->
                        // Decoy dismissed or UI ready -> attempt single-shot biometric immediately
                        isDecoyBlockingAuth = false
                        scheduleImmediateBiometricLaunch()
                    },
                    onFailedAttempt = { count -> handleFailedAuthentication(count) },
                    onBackPressed = { handleBackNavigation() },
                    onEditProfilePhotoClick = null,
                    onChooseBackgroundClick = null
                )
            }
        }
    }

    private fun shouldAutoDismissTarget(pkg: String?, forceShow: Boolean): Boolean {
        if (pkg.isNullOrEmpty() || pkg == packageName) return true
        if (AppSessionManager.isLauncher(pkg) ||
            AppSessionManager.isTransientSystemPackage(pkg) ||
            AppSessionManager.isCallRelatedPackage(pkg) ||
            AppSessionManager.isCallActive() ||
            AppSessionManager.isInActiveShareWorkflowFor(pkg)
        ) {
            return true
        }
        if (!forceShow &&
            (!AppSessionManager.isPackageProtected(pkg) ||
                AppSessionManager.isTemporarilyUnlocked(pkg, preferences.getLockTimeout()))
        ) {
            return true
        }
        return false
    }

    private fun loadPerAppBiometricPreference(pkg: String) {
        lifecycleScope.launch {
            val entity = try {
                repository.getLockedAppEntity(pkg)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to read per-app settings for $pkg", e)
                null
            }
            perAppBiometricEnabled = entity?.biometricEnabled ?: true
            perAppPrefLoaded = true
            scheduleImmediateBiometricLaunch()
        }
    }

    private fun isDefaultPatternMode(): Boolean {
        val method = preferences.getAuthMethod()
        return (method == AuthMethod.PATTERN || method == AuthMethod.BIOMETRIC_PATTERN) &&
            preferences.hasPattern()
    }

    /**
     * Immediately triggers the real AndroidX BiometricPrompt once the lock activity is
     * resumed & attached in the foreground — at most once per lock launch, with zero loops.
     */
    private fun scheduleImmediateBiometricLaunch() {
        val decor = window?.decorView ?: return
        decor.post { maybeAutoLaunchBiometric() }
    }

    private fun maybeAutoLaunchBiometric() {
        val activePkg = targetPackage ?: return
        if (biometricPromptedForPkg == activePkg) return
        if (!perAppPrefLoaded || isDecoyBlockingAuth) return
        if (isFinishing || isDestroyed || isUnlockedSuccessfully) return
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        if (supportFragmentManager.isStateSaved) return
        if (!preferences.isBiometricEnabled() || !perAppBiometricEnabled) return
        if (securityManager.getLockoutStatus().isLockedOut) return
        if (!BiometricHelper.isBiometricAvailable(this)) return

        val launched = triggerBiometricAuth(isDefaultPatternMode())
        if (launched) {
            // Only mark as prompted AFTER BiometricPrompt actually started, preventing race misses
            biometricPromptedForPkg = activePkg
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        targetPackage?.let { outState.putString(EXTRA_PACKAGE_NAME, it) }
    }

    private fun finishSafely() {
        if (isFinishing || isDestroyed) return
        cancelActiveBiometric()
        finish()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, android.R.anim.fade_out)
            } else {
                @Suppress("DEPRECATION")
                overridePendingTransition(0, android.R.anim.fade_out)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Transition override skipped", e)
        }
    }

    private fun cancelActiveBiometric() {
        try {
            activeBiometricPrompt?.cancelAuthentication()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to cancel active biometric prompt", e)
        }
        activeBiometricPrompt = null
        isBiometricAuthenticating = false
    }

    private fun completeUnlock() {
        if (isUnlockedSuccessfully || isFinishing || isDestroyed) return
        val pkg = targetPackage ?: return
        isUnlockedSuccessfully = true
        cancelActiveBiometric()
        vibrateSuccess()
        AppSessionManager.unlockApp(pkg)
        AppSessionManager.recordLockDismissed()
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.cancel(AppMonitorService.NOTIFICATION_LOCK_OVERLAY_ID)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to clear lock notification", e)
        }
        if (openStudioAfterUnlock) {
            verifiedOpenStudioAfterUnlock = true
            try {
                val studioIntent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(studioIntent)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to launch Lock Screen Studio after unlock", e)
            }
        }
        finishSafely()
    }

    override fun onStart() {
        super.onStart()
        if (!isUnlockedSuccessfully) {
            AppSessionManager.isLockActivityShowing = true
            targetPackage?.let { AppSessionManager.activeLockTargetPackage = it }
        }
    }

    override fun onResume() {
        super.onResume()
        val pkg = targetPackage
        if (isUnlockedSuccessfully ||
            AppSessionManager.isCallActive() ||
            (pkg != null && (AppSessionManager.isCallRelatedPackage(pkg) || AppSessionManager.isInActiveShareWorkflowFor(pkg)))
        ) {
            finishSafely()
            return
        }
        AppSessionManager.isLockActivityShowing = true
        scheduleImmediateBiometricLaunch()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            scheduleImmediateBiometricLaunch()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newTarget = intent.getStringExtra(EXTRA_PACKAGE_NAME)
        val forceShow = intent.getBooleanExtra(EXTRA_FORCE_SHOW, false)
        if (shouldAutoDismissTarget(newTarget, forceShow)) {
            finishSafely()
            return
        }
        if (newTarget == targetPackage && !isUnlockedSuccessfully) {
            return
        }
        isUnlockedSuccessfully = false
        targetPackage = newTarget
        biometricFeedback = null
        biometricPromptedForPkg = null
        perAppPrefLoaded = false
        openStudioAfterUnlock = false
        isDecoyBlockingAuth = preferences.isFakeCrashScreenEnabled()
        AppSessionManager.recordLockInitiated(newTarget!!)
        loadPerAppBiometricPreference(newTarget)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        cancelActiveBiometric()
    }

    override fun onPause() {
        super.onPause()
        cancelActiveBiometric()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            AppSessionManager.recordLockDismissed()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cancelActiveBiometric()
        if (!isChangingConfigurations) {
            AppSessionManager.recordLockDismissed()
        }
    }

    private fun handleBiometricRequest(usePattern: Boolean) {
        if (!preferences.isBiometricEnabled() || !perAppBiometricEnabled) {
            biometricFeedback = "Fingerprint unlock is disabled for this app."
            return
        }
        val availability = BiometricHelper.checkAvailability(this)
        if (availability == BiometricHelper.BiometricAvailability.AVAILABLE) {
            biometricFeedback = null
            triggerBiometricAuth(usePattern)
        } else {
            // Never bypass authentication when biometrics are unavailable
            biometricFeedback = "${availability.message}. Please use your ${if (usePattern) "Pattern" else "PIN"}."
        }
    }

    private fun triggerBiometricAuth(usePattern: Boolean): Boolean {
        if (isFinishing || isDestroyed || isUnlockedSuccessfully ||
            supportFragmentManager.isStateSaved ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        ) {
            return false
        }
        val pkg = targetPackage ?: return false
        val appName = repository.getAppDisplayName(pkg)

        cancelActiveBiometric()
        isBiometricAuthenticating = true

        activeBiometricPrompt = BiometricHelper.authenticate(
            activity = this,
            title = "Unlock $appName",
            subtitle = "Authenticate with Fingerprint to continue",
            negativeButtonText = if (usePattern) "Use Pattern" else "Use PIN",
            confirmationRequired = false,
            onSuccess = {
                isBiometricAuthenticating = false
                completeUnlock()
            },
            onError = { errorCode, errString ->
                isBiometricAuthenticating = false
                if (isFinishing || isDestroyed || isUnlockedSuccessfully) return@authenticate
                if (errorCode == BiometricPrompt.ERROR_LOCKOUT ||
                    errorCode == BiometricPrompt.ERROR_LOCKOUT_PERMANENT
                ) {
                    biometricFeedback = BiometricHelper.getErrorMessage(errorCode, errString)
                    handleFailedAuthentication(preferences.getFailedAttempts() + 1)
                } else if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    errorCode != BiometricPrompt.ERROR_USER_CANCELED
                ) {
                    biometricFeedback = BiometricHelper.getErrorMessage(errorCode, errString)
                }
            },
            onFailed = {
                if (isFinishing || isDestroyed || isUnlockedSuccessfully) return@authenticate
                vibrateError()
                biometricFeedback = "Fingerprint not recognized. Try again or use ${if (usePattern) "Pattern" else "PIN"}."
                handleFailedAuthentication(preferences.getFailedAttempts() + 1)
            }
        )
        if (activeBiometricPrompt == null) {
            isBiometricAuthenticating = false
            return false
        }
        return true
    }

    private fun handleFailedAuthentication(failedCount: Int) {
        if (isFinishing || isDestroyed || isUnlockedSuccessfully) return
        vibrateError()
        val pkg = targetPackage ?: "unknown"
        val resolvedAppName = if (pkg == "unknown") "Protected App" else repository.getAppDisplayName(pkg)

        val shouldCapture = securityManager.shouldTriggerIntruderCapture()
        if (shouldCapture && IntruderCaptureHelper.hasCameraPermission(this)) {
            IntruderCaptureHelper.captureIntruderPhoto(
                context = this,
                lifecycleOwner = this,
                onPhotoCaptured = { photoFile ->
                    lifecycleScope.launch {
                        repository.logSecurityEvent(
                            packageName = pkg,
                            appName = resolvedAppName,
                            failedAttempts = failedCount,
                            photoPath = photoFile.absolutePath,
                            eventType = "INTRUDER_DETECTED"
                        )
                    }
                },
                onError = {
                    lifecycleScope.launch {
                        repository.logSecurityEvent(
                            packageName = pkg,
                            appName = resolvedAppName,
                            failedAttempts = failedCount,
                            photoPath = null,
                            eventType = "FAILED_ATTEMPT"
                        )
                    }
                }
            )
        } else {
            lifecycleScope.launch {
                repository.logSecurityEvent(
                    packageName = pkg,
                    appName = resolvedAppName,
                    failedAttempts = failedCount,
                    photoPath = null,
                    eventType = "FAILED_ATTEMPT"
                )
            }
        }
    }

    private fun handleBackNavigation() {
        if (isUnlockedSuccessfully || isFinishing || isDestroyed) return
        AppSessionManager.recordLockDismissed()
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.cancel(AppMonitorService.NOTIFICATION_LOCK_OVERLAY_ID)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to clear lock notification on back", e)
        }
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(homeIntent)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to navigate to Home on back", e)
        }
        finishSafely()
    }

    private fun vibrateSuccess() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(60)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Success vibration unavailable", e)
        }
    }

    private fun vibrateError() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(180)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error vibration unavailable", e)
        }
    }
}
