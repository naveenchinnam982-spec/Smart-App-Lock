package com.example.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.AppLockPreferences
import com.example.data.model.AuthMethod
import com.example.data.repository.AppRepository
import com.example.security.BiometricHelper
import com.example.security.IntruderCaptureHelper
import com.example.security.SecurityManager
import com.example.service.AppSessionManager
import com.example.ui.components.PinDots
import android.graphics.drawable.Drawable
import androidx.compose.material3.TextButton
import com.example.ui.components.AppIcon
import com.example.ui.components.PatternPad
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LockActivity : FragmentActivity() {

    companion object {
        const val EXTRA_PACKAGE_NAME = "extra_target_package_name"
        const val EXTRA_FORCE_SHOW = "extra_force_show"
    }

    private lateinit var preferences: AppLockPreferences
    private lateinit var repository: AppRepository
    private lateinit var securityManager: SecurityManager
    private var targetPackage by mutableStateOf<String?>(null)
    private var biometricFeedback by mutableStateOf<String?>(null)
    private var perAppBiometricEnabled by mutableStateOf(true)
    private var activeBiometricPrompt: androidx.biometric.BiometricPrompt? = null
    private var isUnlockedSuccessfully = false
    private var biometricPromptedForPkg: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Anti-Bypass: Prevent screenshots, screen recording, and recent task thumbnails
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        // Show over lockscreen and turn screen on if device is locked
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

        val pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME)
        // If target app is missing, self-referential, launcher, system UI, call-related, or call is active, dismiss immediately
        if (pkg.isNullOrEmpty() || pkg == packageName || AppSessionManager.isLauncher(pkg) ||
            AppSessionManager.isSystemUi(pkg) || AppSessionManager.isCallRelatedPackage(pkg) || AppSessionManager.isCallActive()) {
            finish()
            overridePendingTransition(0, android.R.anim.fade_out)
            return
        }
        val forceShow = intent.getBooleanExtra(EXTRA_FORCE_SHOW, false)
        if (!forceShow && (!AppSessionManager.isPackageProtected(pkg) || AppSessionManager.isTemporarilyUnlocked(pkg, preferences.getLockTimeout()))) {
            finish()
            overridePendingTransition(0, android.R.anim.fade_out)
            return
        }

        targetPackage = pkg
        biometricFeedback = null
        biometricPromptedForPkg = null
        AppSessionManager.recordLockInitiated(pkg)

        // Load per-app biometric setting cleanly from Room DB
        lifecycleScope.launch {
            val entity = repository.getLockedAppEntity(pkg)
            perAppBiometricEnabled = entity?.biometricEnabled ?: true
        }

        setContent {
            MyApplicationTheme(themeMode = preferences.getThemeMode()) {
                LockScreenContent(
                    targetPkg = targetPackage,
                    securityManager = securityManager,
                    preferences = preferences,
                    perAppBiometricEnabled = perAppBiometricEnabled,
                    externalFeedback = biometricFeedback,
                    onClearExternalFeedback = { biometricFeedback = null },
                    onSuccessUnlock = {
                        completeUnlock()
                    },
                    onTriggerBiometric = { usePattern ->
                        handleBiometricRequest(usePattern)
                    },
                    onFailedAttempt = { count ->
                        handleFailedAuthentication(count)
                    },
                    onBackPressed = {
                        handleBypassAttempt()
                    }
                )
            }
        }
    }

    private fun completeUnlock() {
        val pkg = targetPackage ?: return
        isUnlockedSuccessfully = true
        vibrateSuccess()
        AppSessionManager.unlockApp(pkg)
        com.example.security.SessionManager.recordAuthentication(pkg)
        AppSessionManager.recordLockDismissed()
        try {
            val nm = getSystemService(android.app.NotificationManager::class.java)
            nm?.cancel(com.example.service.AppMonitorService.NOTIFICATION_LOCK_OVERLAY_ID)
        } catch (_: Exception) {}
        finish()
        overridePendingTransition(0, android.R.anim.fade_out)
    }

    override fun onStart() {
        super.onStart()
        AppSessionManager.isLockActivityShowing = true
        targetPackage?.let { AppSessionManager.activeLockTargetPackage = it }
    }

    override fun onResume() {
        super.onResume()
        if (AppSessionManager.isCallActive() || (targetPackage != null && AppSessionManager.isCallRelatedPackage(targetPackage!!))) {
            finish()
            overridePendingTransition(0, android.R.anim.fade_out)
            return
        }
        AppSessionManager.isLockActivityShowing = true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newTarget = intent.getStringExtra(EXTRA_PACKAGE_NAME)
        if (newTarget.isNullOrEmpty() || newTarget == packageName || AppSessionManager.isLauncher(newTarget) ||
            AppSessionManager.isSystemUi(newTarget) || AppSessionManager.isCallRelatedPackage(newTarget) || AppSessionManager.isCallActive()) {
            finish()
            overridePendingTransition(0, android.R.anim.fade_out)
            return
        }
        val forceShow = intent.getBooleanExtra(EXTRA_FORCE_SHOW, false)
        if (!forceShow && (!AppSessionManager.isPackageProtected(newTarget) || AppSessionManager.isTemporarilyUnlocked(newTarget, preferences.getLockTimeout()))) {
            finish()
            overridePendingTransition(0, android.R.anim.fade_out)
            return
        }
        targetPackage = newTarget
        biometricFeedback = null
        biometricPromptedForPkg = null
        AppSessionManager.recordLockInitiated(newTarget)
        lifecycleScope.launch {
            val entity = repository.getLockedAppEntity(newTarget)
            perAppBiometricEnabled = entity?.biometricEnabled ?: true
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isUnlockedSuccessfully || isFinishing || isDestroyed) return
        // Anti-Bypass: When user leaves or switches away from lock screen (e.g. Home or Recents),
        // redirect to Home safely so protected app is never displayed without authorization
        handleBypassAttempt()
    }

    override fun onPause() {
        super.onPause()
        activeBiometricPrompt?.cancelAuthentication()
        activeBiometricPrompt = null
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            AppSessionManager.recordLockDismissed()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        activeBiometricPrompt?.cancelAuthentication()
        activeBiometricPrompt = null
        AppSessionManager.recordLockDismissed()
    }

    /**
     * Initiates real BiometricPrompt authentication when hardware and enrollment are available.
     * SECURITY: Never unlocks when biometrics are unavailable or disabled.
     */
    private fun handleBiometricRequest(usePattern: Boolean) {
        if (!preferences.isBiometricEnabled() || !perAppBiometricEnabled) {
            biometricFeedback = "Biometric unlock is disabled for this app."
            return
        }
        val availability = BiometricHelper.checkAvailability(this)
        if (availability == BiometricHelper.BiometricAvailability.AVAILABLE) {
            biometricFeedback = null
            triggerBiometricAuth(usePattern)
        } else {
            // SECURITY: Reject bypass! Show clear guidance to use PIN/Pattern instead.
            biometricFeedback = "${availability.message}. Please use your ${if (usePattern) "Pattern" else "PIN"}."
        }
    }

    private fun vibrateSuccess() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator?.vibrate(
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(80)
                }
            }
        } catch (_: Exception) {}
    }

    private fun triggerBiometricAuth(usePattern: Boolean) {
        val pkg = targetPackage ?: return
        val appName = repository.getAppDisplayName(pkg)

        activeBiometricPrompt?.cancelAuthentication()
        activeBiometricPrompt = BiometricHelper.authenticate(
            activity = this,
            title = "Unlock $appName",
            subtitle = "Verify your identity to open $appName",
            negativeButtonText = if (usePattern) "Use Pattern" else "Use PIN",
            confirmationRequired = false,
            onSuccess = {
                completeUnlock()
            },
            onError = { errorCode, errString ->
                if (errorCode == androidx.biometric.BiometricPrompt.ERROR_LOCKOUT ||
                    errorCode == androidx.biometric.BiometricPrompt.ERROR_LOCKOUT_PERMANENT
                ) {
                    biometricFeedback = BiometricHelper.getErrorMessage(errorCode, errString)
                    handleFailedAuthentication(preferences.getFailedAttempts() + 1)
                } else if (errorCode != androidx.biometric.BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    errorCode != androidx.biometric.BiometricPrompt.ERROR_USER_CANCELED
                ) {
                    biometricFeedback = BiometricHelper.getErrorMessage(errorCode, errString)
                }
            },
            onFailed = {
                vibrateError()
                biometricFeedback = "Biometric not recognized. Try again or use ${if (usePattern) "Pattern" else "PIN"}."
                handleFailedAuthentication(preferences.getFailedAttempts() + 1)
            }
        )
    }

    private fun handleFailedAuthentication(failedCount: Int) {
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

    private fun handleBypassAttempt() {
        if (isUnlockedSuccessfully || isFinishing || isDestroyed) return
        // Anti-Bypass: Send user safely to Android Home launcher instead of showing protected app
        AppSessionManager.recordLockDismissed()
        try {
            val nm = getSystemService(android.app.NotificationManager::class.java)
            nm?.cancel(com.example.service.AppMonitorService.NOTIFICATION_LOCK_OVERLAY_ID)
        } catch (_: Exception) {}
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
        overridePendingTransition(0, android.R.anim.fade_out)
    }

    private fun vibrateError() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(200)
                }
            }
        } catch (_: Exception) {}
    }

    @Composable
    private fun LockScreenContent(
        targetPkg: String?,
        securityManager: SecurityManager,
        preferences: AppLockPreferences,
        perAppBiometricEnabled: Boolean,
        externalFeedback: String?,
        onClearExternalFeedback: () -> Unit,
        onSuccessUnlock: () -> Unit,
        onTriggerBiometric: (usePattern: Boolean) -> Unit,
        onFailedAttempt: (Int) -> Unit,
        onBackPressed: () -> Unit
    ) {
        val context = LocalContext.current
        val haptic = LocalHapticFeedback.current

        BackHandler {
            onBackPressed()
        }

        val authMethod = remember { preferences.getAuthMethod() }
        val hasPattern = remember { preferences.hasPattern() }
        val hasPin = remember { preferences.hasPin() }
        val defaultUsePattern = (authMethod == AuthMethod.PATTERN || authMethod == AuthMethod.BIOMETRIC_PATTERN) && hasPattern

        var usePatternMode by remember(targetPkg) { mutableStateOf(defaultUsePattern) }
        var pinInput by remember(targetPkg) { mutableStateOf("") }
        var isError by remember(targetPkg) { mutableStateOf(false) }
        var errorMessage by remember(targetPkg) { mutableStateOf<String?>(null) }
        var lockoutStatus by remember { mutableStateOf(securityManager.getLockoutStatus()) }
        var countdownSeconds by remember { mutableIntStateOf(lockoutStatus.remainingSeconds) }

        // Resolve real locked application icon & name asynchronously
        var lockedAppName by remember(targetPkg) { mutableStateOf("Protected App") }
        var lockedAppIcon by remember(targetPkg) { mutableStateOf<Drawable?>(null) }

        LaunchedEffect(targetPkg) {
            if (!targetPkg.isNullOrEmpty()) {
                withContext(Dispatchers.IO) {
                    lockedAppName = repository.getAppDisplayName(targetPkg)
                    lockedAppIcon = try {
                        context.packageManager.getApplicationIcon(targetPkg)
                    } catch (_: Exception) {
                        null
                    }
                }
            }
        }

        // Determine personal photo model from user custom saved file or bundled asset
        val customPhotoPath = preferences.getCustomPhotoPath()
        val photoModel: Any = remember(customPhotoPath) {
            val savedFile = File(context.filesDir, "personal_photo.jpg")
            if (savedFile.exists()) {
                savedFile
            } else if (!customPhotoPath.isNullOrEmpty() && File(customPhotoPath).exists()) {
                File(customPhotoPath)
            } else {
                R.drawable.personal_photo
            }
        }

        LaunchedEffect(lockoutStatus.isLockedOut) {
            if (lockoutStatus.isLockedOut) {
                countdownSeconds = lockoutStatus.remainingSeconds
                while (countdownSeconds > 0) {
                    delay(1000L)
                    countdownSeconds -= 1
                }
                lockoutStatus = securityManager.getLockoutStatus()
                isError = false
                errorMessage = null
            }
        }

        fun executePinVerify(pinToVerify: String) {
            if (lockoutStatus.isLockedOut) return
            onClearExternalFeedback()
            val isMatch = securityManager.verifyPin(pinToVerify)
            if (isMatch) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSuccessUnlock()
            } else {
                isError = true
                pinInput = ""
                val newStatus = securityManager.getLockoutStatus()
                lockoutStatus = newStatus
                onFailedAttempt(newStatus.failedAttempts)
                if (newStatus.isLockedOut) {
                    countdownSeconds = newStatus.remainingSeconds
                    errorMessage = "Too many attempts. Cooldown: $countdownSeconds s"
                } else {
                    errorMessage = "Incorrect PIN"
                }
            }
        }

        fun executePatternVerify(pattern: List<Int>) {
            if (lockoutStatus.isLockedOut) return
            onClearExternalFeedback()
            if (pattern.size < 4) {
                isError = true
                errorMessage = "Connect at least 4 dots"
                return
            }
            val isMatch = securityManager.verifyPattern(pattern)
            if (isMatch) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSuccessUnlock()
            } else {
                isError = true
                val newStatus = securityManager.getLockoutStatus()
                lockoutStatus = newStatus
                onFailedAttempt(newStatus.failedAttempts)
                if (newStatus.isLockedOut) {
                    countdownSeconds = newStatus.remainingSeconds
                    errorMessage = "Too many attempts. Cooldown: $countdownSeconds s"
                } else {
                    errorMessage = "Incorrect Pattern"
                }
            }
        }

        fun handlePinDigit(digit: String) {
            if (lockoutStatus.isLockedOut) return
            onClearExternalFeedback()
            if (pinInput.length < 4) {
                isError = false
                errorMessage = null
                val updated = pinInput + digit
                pinInput = updated

                // Automatic immediate unlock upon entering complete correct PIN
                if (updated.length == 4) {
                    executePinVerify(updated)
                }
            }
        }

        fun handlePinBackspace() {
            if (lockoutStatus.isLockedOut) return
            if (pinInput.isNotEmpty()) {
                pinInput = pinInput.dropLast(1)
                isError = false
                errorMessage = null
            }
        }

        val biometricHardwareReady = remember(context) { BiometricHelper.isBiometricAvailable(context) }
        val hasBiometrics = preferences.isBiometricEnabled() && perAppBiometricEnabled && biometricHardwareReady

        // Trigger BiometricPrompt at most ONCE per lock launch when hardware & settings allow
        LaunchedEffect(targetPkg, hasBiometrics) {
            if (hasBiometrics && targetPkg != null && biometricPromptedForPkg != targetPkg && !lockoutStatus.isLockedOut) {
                biometricPromptedForPkg = targetPkg
                delay(280L)
                if (!isFinishing && !isDestroyed && !isUnlockedSuccessfully) {
                    onTriggerBiometric(usePatternMode)
                }
            }
        }

        // Subtle slow ambient background lighting
        val infiniteTransition = rememberInfiniteTransition(label = "ambient_glow")
        val glowOffset by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "glow_anim"
        )

        val backgroundBrush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF060911),
                Color(0xFF091224),
                Color(0xFF050810)
            )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush)
        ) {
            // Dynamic breathing ambient glow Canvas with multiple light sources
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF0284C7).copy(alpha = 0.10f + 0.06f * glowOffset),
                            Color.Transparent
                        ),
                        center = Offset(size.width * (0.35f + 0.3f * glowOffset), size.height * 0.20f),
                        radius = size.width * 0.8f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF6366F1).copy(alpha = 0.07f + 0.05f * (1f - glowOffset)),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.7f, size.height * 0.75f),
                        radius = size.width * 0.65f
                    )
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // ==========================================
                // 1. TOP CENTER LOCK ICON WITH BREATHING HALO
                // ==========================================
                val lockPulseTransition = rememberInfiniteTransition(label = "lock_pulse")
                val lockHaloScale by lockPulseTransition.animateFloat(
                    initialValue = 0.94f,
                    targetValue = 1.16f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(2200, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "lock_halo_scale"
                )
                val lockHaloAlpha by lockPulseTransition.animateFloat(
                    initialValue = 0.16f,
                    targetValue = 0.38f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(2200, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "lock_halo_alpha"
                )

                Box(
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Pulsing outer halo
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .scale(lockHaloScale)
                            .clip(CircleShape)
                            .background(Color(0xFF0284C7).copy(alpha = lockHaloAlpha))
                    )
                    // Core Lock Icon Box
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF091E3A))
                            .border(BorderStroke(1.2.dp, Color(0xFF38BDF8).copy(alpha = 0.6f)), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Lock Icon",
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // ==========================================
                // 2. PERSONAL PHOTO WITH ANIMATED NEON BORDER
                // ==========================================
                val photoInfiniteTransition = rememberInfiniteTransition(label = "photo_neon_pulse")
                val photoNeonAlpha by photoInfiniteTransition.animateFloat(
                    initialValue = 0.15f,
                    targetValue = 0.45f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(2500, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "photo_neon_alpha"
                )
                val photoBorderColor1 by photoInfiniteTransition.animateColor(
                    initialValue = Color(0xFF38BDF8),
                    targetValue = Color(0xFF818CF8),
                    animationSpec = infiniteRepeatable(
                        animation = tween(3000, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "p_color_1"
                )
                val photoBorderColor2 by photoInfiniteTransition.animateColor(
                    initialValue = Color(0xFF818CF8),
                    targetValue = Color(0xFF0284C7),
                    animationSpec = infiniteRepeatable(
                        animation = tween(3000, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "p_color_2"
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    // Soft glowing aura behind photo card
                    Box(
                        modifier = Modifier
                            .size(126.dp)
                            .clip(RoundedCornerShape(32.dp))
                            .background(Color(0xFF0284C7).copy(alpha = photoNeonAlpha))
                    )

                    Card(
                        modifier = Modifier
                            .size(114.dp)
                            .testTag("lock_personal_photo_card"),
                        shape = RoundedCornerShape(26.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                        border = BorderStroke(
                            width = 2.5.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    photoBorderColor1,
                                    photoBorderColor2,
                                    Color(0xFF38BDF8)
                                )
                            )
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "Personal Photo",
                                tint = Color(0xFF64748B),
                                modifier = Modifier.size(54.dp)
                            )
                            AsyncImage(
                                model = photoModel,
                                contentDescription = "CHINNAM NAVEEN",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(24.dp))
                                    .testTag("lock_personal_photo_image")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // ==========================================
                // 3. LOCKED APPLICATION IDENTITY & STATUS
                // ==========================================
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Actual Protected App Icon + Name Pill
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF0F1E36).copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f)),
                        modifier = Modifier.testTag("locked_app_identity_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            AppIcon(
                                drawable = lockedAppIcon,
                                contentDescription = lockedAppName,
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = lockedAppName,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp
                                    ),
                                    color = Color.White
                                )
                                Text(
                                    text = "App is Locked",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    ),
                                    color = Color(0xFF38BDF8)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    if (hasBiometrics) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onTriggerBiometric(usePatternMode) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("biometric_hint_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = "Biometric Sensor",
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (usePatternMode) "Touch fingerprint or draw pattern" else "Touch fingerprint or enter PIN",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = Color(0xFF94A3B8),
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        Text(
                            text = if (usePatternMode) "Draw your pattern to unlock" else "Enter your PIN to unlock",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = Color(0xFF94A3B8),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }

                    // Lockout Warning Card
                    AnimatedVisibility(
                        visible = lockoutStatus.isLockedOut,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Too many attempts. Cooldown: $countdownSeconds s",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    if (!usePatternMode) {
                        // 4 PIN indicator dots with animated pop and error shake
                        AnimatedLockPinDots(
                            pinLength = pinInput.length,
                            maxLength = 4,
                            isError = isError,
                            modifier = Modifier.testTag("lock_pin_dots")
                        )
                    }

                    val displayedError = if (!lockoutStatus.isLockedOut) (errorMessage ?: externalFeedback) else null
                    if (displayedError != null) {
                        Text(
                            text = displayedError,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFFF87171),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // ==========================================
                // 4. PATTERN PAD OR NUMERIC KEYPAD
                // ==========================================
                if (usePatternMode) {
                    PatternPad(
                        onPatternComplete = ::executePatternVerify,
                        isError = isError,
                        isEnabled = !lockoutStatus.isLockedOut,
                        modifier = Modifier.fillMaxWidth(0.86f)
                    )

                    if (hasBiometrics) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = { onTriggerBiometric(true) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            modifier = Modifier.testTag("use_fingerprint_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = "Biometric Unlock",
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(BiometricHelper.getBiometricButtonLabel(context))
                        }
                    }
                } else {
                    LockScreenNumericKeypad(
                        onDigitClick = ::handlePinDigit,
                        onBackspaceClick = ::handlePinBackspace,
                        onClearClick = {
                            pinInput = ""
                            isError = false
                            errorMessage = null
                            onClearExternalFeedback()
                        },
                        onFingerprintClick = { onTriggerBiometric(false) },
                        hasBiometrics = hasBiometrics,
                        isEnabled = !lockoutStatus.isLockedOut
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // ==========================================
                    // 5. LARGE BLUE UNLOCK BUTTON WITH SHIMMER ANIMATION
                    // ==========================================
                    val unlockShimmerTransition = rememberInfiniteTransition(label = "unlock_shimmer")
                    val unlockShimmerOffset by unlockShimmerTransition.animateFloat(
                        initialValue = -1.2f,
                        targetValue = 2.2f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 2800, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "unlock_shimmer_val"
                    )

                    var isUnlockPressed by remember { mutableStateOf(false) }
                    val unlockButtonScale by animateFloatAsState(
                        targetValue = if (isUnlockPressed) 0.96f else 1.0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "unlock_btn_scale"
                    )

                    val unlockGradient = Brush.linearGradient(
                        colors = if (!lockoutStatus.isLockedOut) {
                            listOf(
                                Color(0xFF0284C7),
                                Color(0xFF38BDF8),
                                Color(0xFF0284C7)
                            )
                        } else {
                            listOf(Color(0xFF1E293B), Color(0xFF1E293B))
                        },
                        start = Offset(unlockShimmerOffset * 500f, 0f),
                        end = Offset((unlockShimmerOffset + 1f) * 500f, 100f)
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .scale(unlockButtonScale)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (!lockoutStatus.isLockedOut) unlockGradient else Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF1E293B))))
                            .border(
                                BorderStroke(
                                    1.2.dp,
                                    if (!lockoutStatus.isLockedOut) Color(0xFF38BDF8).copy(alpha = 0.6f)
                                    else Color(0xFF334155).copy(alpha = 0.4f)
                                ),
                                RoundedCornerShape(16.dp)
                            )
                            .pointerInput(lockoutStatus.isLockedOut) {
                                if (!lockoutStatus.isLockedOut) {
                                    detectTapGestures(
                                        onPress = {
                                            isUnlockPressed = true
                                            tryAwaitRelease()
                                            isUnlockPressed = false
                                        },
                                        onTap = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (pinInput.length == 4) {
                                                executePinVerify(pinInput)
                                            } else {
                                                isError = true
                                                errorMessage = "Enter 4-digit PIN"
                                            }
                                        }
                                    )
                                }
                            }
                            .testTag("lock_unlock_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.LockOpen,
                                contentDescription = null,
                                tint = if (!lockoutStatus.isLockedOut) Color.White else Color(0xFF64748B),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Unlock",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    letterSpacing = 0.5.sp
                                ),
                                color = if (!lockoutStatus.isLockedOut) Color.White else Color(0xFF64748B)
                            )
                        }
                    }
                }

                // Allow switching between PIN and Pattern if both credentials are configured
                if (hasPin && hasPattern) {
                    TextButton(
                        onClick = {
                            usePatternMode = !usePatternMode
                            pinInput = ""
                            isError = false
                            errorMessage = null
                            onClearExternalFeedback()
                        },
                        modifier = Modifier.testTag("lock_switch_auth_mode_button")
                    ) {
                        Text(
                            text = if (usePatternMode) "Use PIN Instead" else "Use Pattern Instead",
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    /**
     * Animated PIN Indicator Dots with Pop Scaling and Physical Error Shake
     */
    @Composable
    private fun AnimatedLockPinDots(
        pinLength: Int,
        maxLength: Int = 4,
        isError: Boolean = false,
        modifier: Modifier = Modifier
    ) {
        val shakeOffset = remember { Animatable(0f) }

        LaunchedEffect(isError) {
            if (isError) {
                shakeOffset.animateTo(-16f, tween(40))
                shakeOffset.animateTo(16f, tween(40))
                shakeOffset.animateTo(-12f, tween(40))
                shakeOffset.animateTo(12f, tween(40))
                shakeOffset.animateTo(-6f, tween(35))
                shakeOffset.animateTo(6f, tween(35))
                shakeOffset.animateTo(0f, tween(35))
            }
        }

        Row(
            modifier = modifier
                .offset(x = shakeOffset.value.dp)
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (i in 0 until maxLength) {
                val isFilled = i < pinLength
                val dotScale by animateFloatAsState(
                    targetValue = if (isFilled) 1.28f else 1.0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "dot_scale_$i"
                )
                val dotColor by animateColorAsState(
                    targetValue = when {
                        isError -> Color(0xFFEF4444)
                        isFilled -> Color(0xFF38BDF8)
                        else -> Color(0xFF334155)
                    },
                    animationSpec = tween(150),
                    label = "dot_color_$i"
                )

                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .scale(dotScale)
                        .shadow(
                            elevation = if (isFilled) 6.dp else 0.dp,
                            shape = CircleShape,
                            spotColor = if (isError) Color.Red else Color(0xFF38BDF8)
                        )
                        .clip(CircleShape)
                        .background(dotColor)
                        .border(
                            BorderStroke(
                                1.2.dp,
                                if (isError) Color(0xFFF87171)
                                else if (isFilled) Color(0xFF7DD3FC)
                                else Color(0xFF475569)
                            ),
                            CircleShape
                        )
                )
            }
        }
    }

    private data class LockKey(val digit: String, val letters: String)

    @Composable
    private fun LockScreenNumericKeypad(
        onDigitClick: (String) -> Unit,
        onBackspaceClick: () -> Unit,
        onClearClick: () -> Unit,
        onFingerprintClick: () -> Unit,
        hasBiometrics: Boolean,
        isEnabled: Boolean,
        modifier: Modifier = Modifier
    ) {
        val haptic = LocalHapticFeedback.current

        val rows = listOf(
            listOf(LockKey("1", ""), LockKey("2", "ABC"), LockKey("3", "DEF")),
            listOf(LockKey("4", "GHI"), LockKey("5", "JKL"), LockKey("6", "MNO")),
            listOf(LockKey("7", "PQRS"), LockKey("8", "TUV"), LockKey("9", "WXYZ"))
        )

        Column(
            modifier = modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Rows 1-3
            rows.forEach { rowKeys ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowKeys.forEach { key ->
                        LockKeypadButton(
                            key = key,
                            isEnabled = isEnabled,
                            onClick = {
                                if (isEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDigitClick(key.digit)
                                }
                            }
                        )
                    }
                }
            }

            // Bottom Row: [ Fingerprint / Clear Fallback ] [ 0 ] [ ⌫ Backspace ]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Bottom-Left: Fingerprint (if available) or Clear "C" Button (when biometrics unavailable)
                if (hasBiometrics) {
                    var isFpPressed by remember { mutableStateOf(false) }
                    val fpScale by animateFloatAsState(
                        targetValue = if (isFpPressed) 0.90f else 1.0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "fp_scale_press"
                    )

                    val fpRadarTransition = rememberInfiniteTransition(label = "fp_radar")
                    val radarScale by fpRadarTransition.animateFloat(
                        initialValue = 0.95f,
                        targetValue = 1.35f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1800, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "radar_scale"
                    )
                    val radarAlpha by fpRadarTransition.animateFloat(
                        initialValue = 0.40f,
                        targetValue = 0.0f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1800, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "radar_alpha"
                    )

                    Box(contentAlignment = Alignment.Center) {
                        // Pulsing Radar Ring
                        if (isEnabled) {
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .scale(radarScale)
                                    .clip(CircleShape)
                                    .border(BorderStroke(1.5.dp, Color(0xFF38BDF8).copy(alpha = radarAlpha)), CircleShape)
                            )
                        }

                        Surface(
                            modifier = Modifier
                                .size(68.dp)
                                .scale(fpScale)
                                .clip(CircleShape)
                                .pointerInput(isEnabled) {
                                    if (isEnabled) {
                                        detectTapGestures(
                                            onPress = {
                                                isFpPressed = true
                                                tryAwaitRelease()
                                                isFpPressed = false
                                            },
                                            onTap = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onFingerprintClick()
                                            }
                                        )
                                    }
                                }
                                .testTag("use_fingerprint_button"),
                            shape = CircleShape,
                            color = if (isEnabled) Color(0xFF1E293B) else Color(0xFF0F172A),
                            border = BorderStroke(
                                1.2.dp,
                                if (isFpPressed) Color(0xFF38BDF8) else Color(0xFF334155).copy(alpha = 0.6f)
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Fingerprint,
                                    contentDescription = "Fingerprint",
                                    tint = if (isEnabled) Color(0xFF38BDF8) else Color(0xFF64748B),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                } else {
                    // Fallback Clear "C" key when biometrics are unavailable
                    var isClearPressed by remember { mutableStateOf(false) }
                    val clearScale by animateFloatAsState(
                        targetValue = if (isClearPressed) 0.90f else 1.0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "clear_scale_press"
                    )

                    Surface(
                        modifier = Modifier
                            .size(68.dp)
                            .scale(clearScale)
                            .clip(CircleShape)
                            .pointerInput(isEnabled) {
                                if (isEnabled) {
                                    detectTapGestures(
                                        onPress = {
                                            isClearPressed = true
                                            tryAwaitRelease()
                                            isClearPressed = false
                                        },
                                        onTap = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onClearClick()
                                        }
                                    )
                                }
                            }
                            .testTag("lock_clear_button"),
                        shape = CircleShape,
                        color = if (isEnabled) Color(0xFF1E293B) else Color(0xFF0F172A),
                        border = BorderStroke(1.2.dp, if (isClearPressed) Color(0xFF38BDF8) else Color(0xFF334155).copy(alpha = 0.6f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "C",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (isEnabled) Color(0xFF94A3B8) else Color(0xFF475569)
                            )
                        }
                    }
                }

                // Bottom-Center: 0
                LockKeypadButton(
                    key = LockKey("0", "+"),
                    isEnabled = isEnabled,
                    onClick = {
                        if (isEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDigitClick("0")
                        }
                    }
                )

                // Bottom-Right: Backspace with Press Animation
                var isBackspacePressed by remember { mutableStateOf(false) }
                val backspaceScale by animateFloatAsState(
                    targetValue = if (isBackspacePressed) 0.90f else 1.0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "bs_scale_press"
                )

                Surface(
                    modifier = Modifier
                        .size(68.dp)
                        .scale(backspaceScale)
                        .clip(CircleShape)
                        .pointerInput(isEnabled) {
                            if (isEnabled) {
                                detectTapGestures(
                                    onPress = {
                                        isBackspacePressed = true
                                        tryAwaitRelease()
                                        isBackspacePressed = false
                                    },
                                    onTap = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onBackspaceClick()
                                    }
                                )
                            }
                        }
                        .testTag("lock_keypad_backspace"),
                    shape = CircleShape,
                    color = if (isEnabled) Color(0xFF1E293B) else Color(0xFF0F172A),
                    border = BorderStroke(
                        1.2.dp,
                        if (isBackspacePressed) Color(0xFF38BDF8) else Color(0xFF334155).copy(alpha = 0.6f)
                    )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Backspace,
                            contentDescription = "Backspace",
                            tint = if (isEnabled) Color.White else Color(0xFF64748B),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun LockKeypadButton(
        key: LockKey,
        isEnabled: Boolean,
        onClick: () -> Unit
    ) {
        var isPressed by remember { mutableStateOf(false) }
        val buttonScale by animateFloatAsState(
            targetValue = if (isPressed) 0.90f else 1.0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "btn_scale_${key.digit}"
        )
        val borderColor by animateColorAsState(
            targetValue = if (isPressed) Color(0xFF38BDF8) else Color(0xFF334155).copy(alpha = 0.6f),
            label = "btn_border_${key.digit}"
        )

        Surface(
            modifier = Modifier
                .size(68.dp)
                .scale(buttonScale)
                .clip(CircleShape)
                .pointerInput(isEnabled) {
                    if (isEnabled) {
                        detectTapGestures(
                            onPress = {
                                isPressed = true
                                tryAwaitRelease()
                                isPressed = false
                            },
                            onTap = { onClick() }
                        )
                    }
                }
                .testTag("pin_key_${key.digit}"),
            shape = CircleShape,
            color = if (isEnabled) Color(0xFF1E293B) else Color(0xFF0F172A),
            border = BorderStroke(1.2.dp, borderColor)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = key.digit,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (isEnabled) Color.White else Color(0xFF64748B)
                )
                if (key.letters.isNotEmpty()) {
                    Text(
                        text = key.letters,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 1.sp
                        ),
                        color = if (isEnabled) Color(0xFF94A3B8) else Color(0xFF475569)
                    )
                }
            }
        }
    }
}
