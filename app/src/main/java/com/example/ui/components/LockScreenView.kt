package com.example.ui.components

import android.graphics.drawable.Drawable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppLockPreferences
import com.example.data.model.AuthMethod
import com.example.data.model.LockScreenConfig
import com.example.data.repository.AppRepository
import com.example.security.BiometricHelper
import com.example.security.SecurityManager
import com.example.ui.theme.OutfitFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Premium Personalized Full-Screen App Lock Interface:
 * - FULL-BLEED WALLPAPER: Personal photo / per-app photo / luxury artwork with brightness, blur & parallax
 * - TOP: Digital clock & date + Protected app icon/name + subtle security shield
 * - MIDDLE: Separate circular personal DP (with small edit badge), PIN instruction, 4-or-6-dot indicators
 * - LOWER MIDDLE: Circular glass numeric keypad with Delete & Confirm/Unlock (or PatternPad)
 * - BOTTOM: Prominent Fingerprint authentication button + "Choose Background" shortcut
 */
@Composable
fun LockScreenView(
    targetPkg: String?,
    repository: AppRepository,
    securityManager: SecurityManager,
    preferences: AppLockPreferences,
    perAppBiometricEnabled: Boolean,
    isBiometricAuthenticating: Boolean,
    externalFeedback: String?,
    onClearExternalFeedback: () -> Unit,
    onSuccessUnlock: () -> Unit,
    onTriggerBiometric: (usePattern: Boolean) -> Unit,
    onAutoBiometricReady: (usePattern: Boolean) -> Unit,
    onFailedAttempt: (Int) -> Unit,
    onBackPressed: () -> Unit,
    modifier: Modifier = Modifier,
    configOverride: LockScreenConfig? = null,
    isPreviewMode: Boolean = false,
    previewAppName: String? = null,
    onEditProfilePhotoClick: (() -> Unit)? = null,
    onChooseBackgroundClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val persistedConfig by preferences.lockScreenConfigFlow.collectAsState()
    val config = configOverride ?: persistedConfig
    val isLightBackdrop = remember(config, targetPkg) { config.isLightBackdrop(targetPkg) }
    val animEnabled = config.effectiveAnimationsEnabled()

    val textColor = Color(config.textColor)
    val accentColor = Color(config.accentColor)
    val indicatorColor = Color(config.pinIndicatorColor)
    val buttonColor = Color(config.buttonColor)

    BackHandler(enabled = !isPreviewMode) {
        onBackPressed()
    }

    val requiredPinLength = remember { securityManager.getConfiguredPinLength() }
    val authMethod = remember { preferences.getAuthMethod() }
    val hasPattern = remember { preferences.hasPattern() }
    val hasPin = remember { preferences.hasPin() }
    val defaultUsePattern = !isPreviewMode &&
        (authMethod == AuthMethod.PATTERN || authMethod == AuthMethod.BIOMETRIC_PATTERN) &&
        hasPattern

    var usePatternMode by rememberSaveable(targetPkg) { mutableStateOf(defaultUsePattern) }
    var pinInput by rememberSaveable(targetPkg) { mutableStateOf("") }
    var showDecoyScreen by rememberSaveable(targetPkg) {
        mutableStateOf(!isPreviewMode && preferences.isFakeCrashScreenEnabled())
    }
    var isVerifying by remember(targetPkg) { mutableStateOf(false) }
    var isSuccessAnim by remember(targetPkg) { mutableStateOf(false) }
    var isError by remember(targetPkg) { mutableStateOf(false) }
    var errorMessage by remember(targetPkg) { mutableStateOf<String?>(null) }
    var lockoutStatus by remember { mutableStateOf(securityManager.getLockoutStatus()) }
    var countdownSeconds by remember { mutableIntStateOf(lockoutStatus.remainingSeconds) }
    var contentEntered by remember { mutableStateOf(!animEnabled) }

    LaunchedEffect(Unit) {
        contentEntered = true
    }

    val entranceAlpha by animateFloatAsState(
        targetValue = if (contentEntered) 1f else 0f,
        animationSpec = tween(durationMillis = if (animEnabled) 260 else 0),
        label = "lock_entrance_alpha"
    )
    val entranceSlide by animateFloatAsState(
        targetValue = if (contentEntered) 0f else 18f,
        animationSpec = tween(durationMillis = if (animEnabled) 280 else 0),
        label = "lock_entrance_slide"
    )

    var lockedAppName by remember(targetPkg, previewAppName) {
        mutableStateOf(previewAppName ?: "Protected App")
    }
    var lockedAppIcon by remember(targetPkg) { mutableStateOf<Drawable?>(null) }

    LaunchedEffect(targetPkg, previewAppName) {
        if (!targetPkg.isNullOrEmpty()) {
            withContext(Dispatchers.IO) {
                val resolvedName = previewAppName ?: repository.getAppDisplayName(targetPkg)
                val resolvedIcon = try {
                    context.packageManager.getApplicationIcon(targetPkg)
                } catch (_: Exception) {
                    null
                }
                lockedAppName = resolvedName
                lockedAppIcon = resolvedIcon
            }
        }
    }

    LaunchedEffect(lockoutStatus.isLockedOut) {
        if (!isPreviewMode && lockoutStatus.isLockedOut) {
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

    val isBusy = isVerifying || isBiometricAuthenticating || isSuccessAnim

    fun executePinVerify(pinToVerify: String) {
        if (isPreviewMode) {
            isSuccessAnim = true
            coroutineScope.launch {
                delay(450L)
                isSuccessAnim = false
                pinInput = ""
            }
            return
        }
        if (pinToVerify.length < 4) {
            isError = true
            errorMessage = "Enter your $requiredPinLength-digit PIN."
            return
        }
        if (lockoutStatus.isLockedOut || isVerifying || isSuccessAnim) return
        onClearExternalFeedback()
        isVerifying = true
        coroutineScope.launch {
            val isMatch = withContext(Dispatchers.Default) {
                securityManager.verifyPin(pinToVerify)
            }
            isVerifying = false
            if (isMatch) {
                isSuccessAnim = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (animEnabled) delay(160L)
                onSuccessUnlock()
            } else {
                isError = true
                pinInput = ""
                val newStatus = securityManager.getLockoutStatus()
                lockoutStatus = newStatus
                onFailedAttempt(newStatus.failedAttempts)
                if (newStatus.isLockedOut) {
                    countdownSeconds = newStatus.remainingSeconds
                    errorMessage = "Too many failed attempts (Level ${newStatus.lockoutStage}). Wait $countdownSeconds s."
                } else {
                    val remaining = newStatus.attemptsUntilNextLockout.coerceAtLeast(1)
                    errorMessage = "Incorrect PIN. $remaining attempt${if (remaining == 1) "" else "s"} before temporary lockout."
                }
            }
        }
    }

    fun executePatternVerify(pattern: List<Int>) {
        if (isPreviewMode || lockoutStatus.isLockedOut || isVerifying || isSuccessAnim) return
        onClearExternalFeedback()
        if (pattern.size < 4) {
            isError = true
            errorMessage = "Connect at least 4 dots"
            return
        }
        isVerifying = true
        coroutineScope.launch {
            val isMatch = withContext(Dispatchers.Default) {
                securityManager.verifyPattern(pattern)
            }
            isVerifying = false
            if (isMatch) {
                isSuccessAnim = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (animEnabled) delay(160L)
                onSuccessUnlock()
            } else {
                isError = true
                val newStatus = securityManager.getLockoutStatus()
                lockoutStatus = newStatus
                onFailedAttempt(newStatus.failedAttempts)
                if (newStatus.isLockedOut) {
                    countdownSeconds = newStatus.remainingSeconds
                    errorMessage = "Too many failed attempts. Wait $countdownSeconds s."
                } else {
                    errorMessage = "Incorrect pattern. Try again."
                }
            }
        }
    }

    fun handlePinDigit(digit: String) {
        if ((!isPreviewMode && lockoutStatus.isLockedOut) || isVerifying || isSuccessAnim) return
        onClearExternalFeedback()
        if (pinInput.length < requiredPinLength) {
            isError = false
            errorMessage = null
            val updated = pinInput + digit
            pinInput = updated
            if (updated.length == requiredPinLength) {
                executePinVerify(updated)
            }
        }
    }

    fun handlePinBackspace() {
        if ((!isPreviewMode && lockoutStatus.isLockedOut) || isVerifying || isSuccessAnim) return
        if (pinInput.isNotEmpty()) {
            pinInput = pinInput.dropLast(1)
            isError = false
            errorMessage = null
        }
    }

    val biometricHardwareReady = remember(context) { BiometricHelper.isBiometricAvailable(context) }
    val hasBiometrics = isPreviewMode ||
        (preferences.isBiometricEnabled() && perAppBiometricEnabled && biometricHardwareReady)

    val biometricVisualState = when {
        isSuccessAnim -> BiometricVisualState.SUCCESS
        isBiometricAuthenticating -> BiometricVisualState.SCANNING
        externalFeedback != null && externalFeedback.contains("not recognized", ignoreCase = true) -> BiometricVisualState.ERROR
        else -> BiometricVisualState.IDLE
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        // FULL-BLEED IMMERSIVE WALLPAPER / PRESET BACKDROP
        LockWallpaperBackdrop(
            config = config,
            targetPackage = targetPkg,
            modifier = Modifier.fillMaxSize()
        )

        if (showDecoyScreen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(24.dp)
                    .testTag("fake_crash_decoy_screen"),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier.widthIn(max = 380.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isLightBackdrop) Color.White.copy(alpha = 0.94f) else Color(0xE6141720)
                    ),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = accentColor.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = "PRIVACY DECOY SHIELD",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                ),
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Privacy Decoy Notice",
                            tint = Color(0xFFFF5A5F),
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "$lockedAppName paused",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = textColor,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Access to this application is paused by App Lock Privacy Decoy. The app has not crashed—authenticate to continue.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = {
                                showDecoyScreen = false
                                onAutoBiometricReady(usePatternMode)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("decoy_proceed_to_auth_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = buttonColor)
                        ) {
                            Text("Authenticate to Open", fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = onBackPressed,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("decoy_close_button")
                        ) {
                            Text("Close App", color = textColor.copy(alpha = 0.8f))
                        }
                    }
                }
            }
            return@Box
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            val isCompactHeight = maxHeight < 700.dp
            val keySize = when {
                maxHeight < 600.dp -> 54.dp
                isCompactHeight -> 60.dp
                maxHeight < 780.dp -> 64.dp
                else -> 68.dp
            }
            val keySpacing = if (isCompactHeight) 8.dp else 10.dp
            val dpSize = when {
                maxHeight < 600.dp -> 112.dp
                isCompactHeight -> 136.dp
                maxHeight < 780.dp -> 156.dp
                else -> 172.dp
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 440.dp)
                    .graphicsLayer(
                        alpha = entranceAlpha,
                        translationY = entranceSlide
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = if (isCompactHeight) 8.dp else 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // ==========================================================
                // TOP: Single Clean Protected App Glass Pill
                // ==========================================================
                Surface(
                    shape = CircleShape,
                    color = if (isLightBackdrop) {
                        Color.Black.copy(alpha = 0.06f)
                    } else {
                        Color.White.copy(alpha = 0.14f)
                    },
                    border = BorderStroke(
                        width = 0.9.dp,
                        color = if (isLightBackdrop) {
                            Color.Black.copy(alpha = 0.12f)
                        } else {
                            Color.White.copy(alpha = 0.24f)
                        }
                    ),
                    modifier = Modifier.testTag("locked_app_identity_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        AppIcon(
                            drawable = lockedAppIcon,
                            contentDescription = lockedAppName,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = lockedAppName,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            ),
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // ==========================================================
                // MIDDLE: Big Clean Circular Personal DP + Prompt + PIN Dots
                // ==========================================================
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (config.showProfilePhoto) {
                        CircularProfileAvatar(
                            config = config,
                            size = dpSize,
                            isLightBackdrop = isLightBackdrop,
                            showEditBadge = false,
                            onEditClick = null
                        )
                        Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 12.dp))
                    }

                    Text(
                        text = when {
                            isSuccessAnim -> "Unlocked"
                            isVerifying -> "Verifying..."
                            isBiometricAuthenticating -> "Verifying..."
                            usePatternMode -> "Draw Pattern"
                            else -> "Enter PIN"
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            letterSpacing = 0.3.sp
                        ),
                        color = if (isSuccessAnim) Color(0xFF10B981) else textColor.copy(alpha = 0.88f),
                        textAlign = TextAlign.Center
                    )

                    // Progressive Brute-Force Lockout Card
                    AnimatedVisibility(
                        visible = !isPreviewMode && lockoutStatus.isLockedOut,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xCC7F1D1D),
                            border = BorderStroke(1.dp, Color(0xFFFF5A5F).copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = Color(0xFFFCA5A5),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Too many attempts (Level ${lockoutStatus.lockoutStage}). Try again in $countdownSeconds s.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                            }
                        }
                    }

                    if (!usePatternMode) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (isVerifying) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.4.dp,
                                    color = accentColor
                                )
                            } else {
                                PremiumPinIndicators(
                                    pinLength = pinInput.length,
                                    maxLength = requiredPinLength,
                                    indicatorColor = indicatorColor,
                                    isError = isError,
                                    isSuccess = isSuccessAnim,
                                    isLightBackdrop = isLightBackdrop,
                                    animationsEnabled = animEnabled,
                                    modifier = Modifier.testTag("lock_pin_dots")
                                )
                            }
                        }
                    }

                    val displayedFeedback = if (!isPreviewMode && !lockoutStatus.isLockedOut) {
                        errorMessage ?: externalFeedback
                    } else null
                    val isFeedbackError = errorMessage != null ||
                        (externalFeedback?.contains("not recognized", ignoreCase = true) == true) ||
                        (externalFeedback?.contains("disabled", ignoreCase = true) == true)

                    AnimatedVisibility(
                        visible = displayedFeedback != null,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isFeedbackError) Color(0xB87F1D1D) else Color(0x99111827),
                            border = BorderStroke(
                                0.8.dp,
                                if (isFeedbackError) Color(0xFFFF5A5F).copy(alpha = 0.5f) else accentColor.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Text(
                                text = displayedFeedback.orEmpty(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // ==========================================================
                // LOWER MIDDLE: Premium Circular Numeric Keypad / PatternPad
                // ==========================================================
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (usePatternMode) {
                        PatternPad(
                            onPatternComplete = ::executePatternVerify,
                            isError = isError,
                            isEnabled = (isPreviewMode || !lockoutStatus.isLockedOut) && !isBusy,
                            modifier = Modifier.fillMaxWidth(0.84f)
                        )
                    } else {
                        PremiumGlassPinKeypad(
                            config = config,
                            keySize = keySize,
                            rowSpacing = keySpacing,
                            isEnabled = (isPreviewMode || !lockoutStatus.isLockedOut) && !isBusy,
                            isLightBackdrop = isLightBackdrop,
                            onDigitClick = ::handlePinDigit,
                            onBackspaceClick = ::handlePinBackspace,
                            canConfirm = pinInput.length >= 4,
                            onConfirmClick = { executePinVerify(pinInput) },
                            onClearClick = {
                                pinInput = ""
                                isError = false
                                errorMessage = null
                                onClearExternalFeedback()
                            }
                        )
                    }
                }

                // ==========================================================
                // BOTTOM: Minimal Fingerprint Button & Pattern Switcher (if both configured)
                // ==========================================================
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (hasBiometrics) {
                        AnimatedFingerprintSection(
                            config = config,
                            visualState = biometricVisualState,
                            isLightBackdrop = isLightBackdrop,
                            isEnabled = (isPreviewMode || !lockoutStatus.isLockedOut) && !isVerifying && !isSuccessAnim,
                            onClick = {
                                if (!isPreviewMode) {
                                    onTriggerBiometric(usePatternMode)
                                }
                            }
                        )
                    }

                    if (!isPreviewMode && hasPin && hasPattern) {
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
                                text = if (usePatternMode) "Use PIN" else "Use Pattern",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = accentColor
                            )
                        }
                    }
                }
            }
        }
    }
}
