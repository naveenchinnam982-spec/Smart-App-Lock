package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import com.example.data.local.AppLockPreferences
import com.example.data.model.AuthMethod
import com.example.security.BiometricHelper
import com.example.security.SecurityManager
import com.example.ui.components.AnimatedFingerprintSection
import com.example.ui.components.BiometricVisualState
import com.example.ui.components.CircularProfileAvatar
import com.example.ui.components.LockWallpaperBackdrop
import com.example.ui.components.PatternPad
import com.example.ui.components.PremiumGlassPinKeypad
import com.example.ui.components.PremiumLockClockSection
import com.example.ui.components.PremiumPinIndicators
import com.example.ui.theme.OutfitFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * In-app authentication gate protecting access to App Lock itself (Dashboard, App List, Settings).
 * Renders the user's personalized lock screen wallpaper, circular DP, dynamic colors,
 * 4-or-6-digit PIN verification, immediate BiometricPrompt, and Emergency Recovery Key reset.
 */
@Composable
fun AppAuthGateScreen(
    activity: FragmentActivity,
    preferences: AppLockPreferences,
    securityManager: SecurityManager,
    onAuthenticated: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val config by preferences.lockScreenConfigFlow.collectAsState()
    val isLightBackdrop = remember(config) { config.isLightBackdrop(null) }
    val animEnabled = config.effectiveAnimationsEnabled()
    val textColor = Color(config.textColor)
    val accentColor = Color(config.accentColor)
    val indicatorColor = Color(config.pinIndicatorColor)

    val requiredPinLength = remember { securityManager.getConfiguredPinLength() }
    val authMethod = remember { preferences.getAuthMethod() }
    val hasPattern = remember { preferences.hasPattern() }
    val hasPin = remember { preferences.hasPin() }
    val hasRecoveryKey = remember { securityManager.hasRecoveryKey() }

    val defaultUsePattern = (authMethod == AuthMethod.PATTERN || authMethod == AuthMethod.BIOMETRIC_PATTERN) && hasPattern
    var usePatternMode by rememberSaveable { mutableStateOf(defaultUsePattern) }

    val biometricHardwareReady = remember(context) { BiometricHelper.isBiometricAvailable(context) }
    val deviceCredentialReady = remember(context) { BiometricHelper.isDeviceCredentialAvailable(context) }
    val biometricAllowed = preferences.isBiometricEnabled() && biometricHardwareReady

    var pinInput by rememberSaveable { mutableStateOf("") }
    var isVerifying by remember { mutableStateOf(false) }
    var isSuccessAnim by remember { mutableStateOf(false) }
    var isBiometricScanning by remember { mutableStateOf(false) }
    var isError by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lockoutStatus by remember { mutableStateOf(securityManager.getLockoutStatus()) }
    var countdownSeconds by remember { mutableIntStateOf(lockoutStatus.remainingSeconds) }
    var autoTriggeredBiometric by rememberSaveable { mutableStateOf(false) }
    var showRecoveryDialog by remember { mutableStateOf(false) }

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

    fun triggerBiometric(): Boolean {
        if (lockoutStatus.isLockedOut || isVerifying || isSuccessAnim) return false
        if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            activity.supportFragmentManager.isStateSaved
        ) {
            return false
        }
        val availability = BiometricHelper.checkAvailability(activity)
        if (availability != BiometricHelper.BiometricAvailability.AVAILABLE) {
            errorMessage = availability.message
            return false
        }
        isBiometricScanning = true
        val prompt = BiometricHelper.authenticate(
            activity = activity,
            title = "Unlock App Lock",
            subtitle = "Verify your identity to manage App Lock settings",
            negativeButtonText = if (usePatternMode) "Use Pattern" else "Use PIN",
            onSuccess = {
                isBiometricScanning = false
                isSuccessAnim = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                coroutineScope.launch {
                    if (animEnabled) delay(150L)
                    onAuthenticated()
                }
            },
            onError = { code, err ->
                isBiometricScanning = false
                if (code != androidx.biometric.BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    code != androidx.biometric.BiometricPrompt.ERROR_USER_CANCELED
                ) {
                    errorMessage = BiometricHelper.getErrorMessage(code, err)
                }
            },
            onFailed = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                errorMessage = "Fingerprint not recognized. Try again or use ${if (usePatternMode) "Pattern" else "PIN"}."
            }
        )
        if (prompt == null) {
            isBiometricScanning = false
            return false
        }
        return true
    }

    fun triggerDeviceCredentialFallback() {
        if (lockoutStatus.isLockedOut || isVerifying || isSuccessAnim) return
        BiometricHelper.authenticateWithDeviceCredentialFallback(
            activity = activity,
            title = "Unlock App Lock",
            subtitle = "Authenticate with your device screen lock",
            onSuccess = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onAuthenticated()
            },
            onError = { code, err ->
                if (code != androidx.biometric.BiometricPrompt.ERROR_USER_CANCELED) {
                    errorMessage = BiometricHelper.getErrorMessage(code, err)
                }
            }
        )
    }

    LaunchedEffect(biometricAllowed) {
        if (biometricAllowed && !autoTriggeredBiometric && !lockoutStatus.isLockedOut) {
            delay(100L)
            if (triggerBiometric()) {
                autoTriggeredBiometric = true
            }
        }
    }

    fun verifyPinNow(pinToVerify: String) {
        if (lockoutStatus.isLockedOut || isVerifying || isSuccessAnim) return
        if (pinToVerify.length < 4) {
            isError = true
            errorMessage = "Enter your $requiredPinLength-digit PIN."
            return
        }
        isVerifying = true
        coroutineScope.launch {
            val isValid = withContext(Dispatchers.Default) {
                securityManager.verifyPin(pinToVerify)
            }
            isVerifying = false
            if (isValid) {
                isSuccessAnim = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (animEnabled) delay(150L)
                onAuthenticated()
            } else {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                isError = true
                pinInput = ""
                val status = securityManager.getLockoutStatus()
                lockoutStatus = status
                errorMessage = if (status.isLockedOut) {
                    countdownSeconds = status.remainingSeconds
                    "Too many failed attempts (Level ${status.lockoutStage}). Try again in $countdownSeconds s."
                } else {
                    "Incorrect PIN. ${status.attemptsUntilNextLockout} attempt${if (status.attemptsUntilNextLockout == 1) "" else "s"} remaining."
                }
            }
        }
    }

    fun handlePinDigit(digit: String) {
        if (lockoutStatus.isLockedOut || isVerifying || isSuccessAnim) return
        if (pinInput.length < requiredPinLength) {
            isError = false
            errorMessage = null
            val updated = pinInput + digit
            pinInput = updated
            if (updated.length == requiredPinLength) {
                verifyPinNow(updated)
            }
        }
    }

    fun handlePatternComplete(pattern: List<Int>) {
        if (lockoutStatus.isLockedOut || isVerifying || isSuccessAnim) return
        if (pattern.size < 4) {
            isError = true
            errorMessage = "Connect at least 4 dots"
            return
        }
        isVerifying = true
        coroutineScope.launch {
            val isValid = withContext(Dispatchers.Default) {
                securityManager.verifyPattern(pattern)
            }
            isVerifying = false
            if (isValid) {
                isSuccessAnim = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (animEnabled) delay(150L)
                onAuthenticated()
            } else {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                isError = true
                val status = securityManager.getLockoutStatus()
                lockoutStatus = status
                errorMessage = if (status.isLockedOut) {
                    countdownSeconds = status.remainingSeconds
                    "Too many failed attempts (Level ${status.lockoutStage}). Try again in $countdownSeconds s."
                } else {
                    "Incorrect pattern. ${status.attemptsUntilNextLockout} attempt${if (status.attemptsUntilNextLockout == 1) "" else "s"} remaining."
                }
            }
        }
    }

    val biometricVisualState = when {
        isSuccessAnim -> BiometricVisualState.SUCCESS
        isBiometricScanning -> BiometricVisualState.SCANNING
        isError -> BiometricVisualState.ERROR
        else -> BiometricVisualState.IDLE
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("app_auth_gate_screen"),
        contentAlignment = Alignment.Center
    ) {
        LockWallpaperBackdrop(
            config = config,
            targetPackage = null,
            modifier = Modifier.fillMaxSize()
        )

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
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = if (isCompactHeight) 8.dp else 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // TOP: Single Clean App Lock Glass Pill
                Surface(
                    shape = CircleShape,
                    color = if (isLightBackdrop) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(
                        0.9.dp,
                        if (isLightBackdrop) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.24f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "App Lock",
                            tint = accentColor,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = "App Lock",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            ),
                            color = textColor
                        )
                    }
                }

                // MIDDLE: Big Clean Circular Personal DP + Prompt + PIN Dots
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (config.showProfilePhoto) {
                        CircularProfileAvatar(
                            config = config,
                            size = dpSize,
                            isLightBackdrop = isLightBackdrop,
                            showEditBadge = false
                        )
                        Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 12.dp))
                    }

                    Text(
                        text = when {
                            isSuccessAnim -> "Unlocked"
                            isVerifying -> "Verifying..."
                            usePatternMode -> "Draw Pattern"
                            else -> "Enter PIN"
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            letterSpacing = 0.3.sp
                        ),
                        color = if (isSuccessAnim) Color(0xFF10B981) else textColor.copy(alpha = 0.88f)
                    )

                    AnimatedVisibility(
                        visible = lockoutStatus.isLockedOut,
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
                                modifier = Modifier.padding(10.dp),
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
                                    text = "Too many attempts. Locked for $countdownSeconds s.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                        }
                    }

                    if (!usePatternMode) {
                        Spacer(modifier = Modifier.height(4.dp))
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
                                modifier = Modifier.testTag("gate_pin_dots")
                            )
                        }
                    }

                    if (!lockoutStatus.isLockedOut && errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xB37F1D1D),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Text(
                                text = errorMessage!!,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // LOWER MIDDLE & BOTTOM: Keypad, Fingerprint & Recovery
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (usePatternMode) {
                        PatternPad(
                            onPatternComplete = ::handlePatternComplete,
                            isError = isError,
                            isEnabled = !lockoutStatus.isLockedOut && !isVerifying && !isSuccessAnim,
                            modifier = Modifier.fillMaxWidth(0.84f)
                        )
                    } else {
                        PremiumGlassPinKeypad(
                            config = config,
                            keySize = keySize,
                            rowSpacing = keySpacing,
                            isEnabled = !lockoutStatus.isLockedOut && !isVerifying && !isSuccessAnim,
                            isLightBackdrop = isLightBackdrop,
                            onDigitClick = ::handlePinDigit,
                            onBackspaceClick = {
                                if (pinInput.isNotEmpty() && !isVerifying) {
                                    pinInput = pinInput.dropLast(1)
                                    isError = false
                                    errorMessage = null
                                }
                            },
                            canConfirm = pinInput.length >= 4,
                            onConfirmClick = { verifyPinNow(pinInput) },
                            onClearClick = {
                                if (!isVerifying) {
                                    pinInput = ""
                                    isError = false
                                    errorMessage = null
                                }
                            }
                        )
                    }

                    if (biometricAllowed) {
                        AnimatedFingerprintSection(
                            config = config,
                            visualState = biometricVisualState,
                            isLightBackdrop = isLightBackdrop,
                            isEnabled = !lockoutStatus.isLockedOut && !isVerifying && !isSuccessAnim,
                            onClick = { triggerBiometric() }
                        )
                    } else if (preferences.isBiometricEnabled() && deviceCredentialReady) {
                        OutlinedButton(
                            onClick = { triggerDeviceCredentialFallback() },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.65f)),
                            modifier = Modifier.testTag("gate_device_credential_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Key,
                                contentDescription = "Device Screen Lock",
                                tint = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Use Device Screen Lock", color = textColor)
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasPin && hasPattern) {
                            TextButton(
                                onClick = {
                                    usePatternMode = !usePatternMode
                                    pinInput = ""
                                    isError = false
                                    errorMessage = null
                                },
                                modifier = Modifier.testTag("gate_switch_method_button")
                            ) {
                                Text(
                                    text = if (usePatternMode) "Use PIN" else "Use Pattern",
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentColor
                                )
                            }
                        }

                        if (hasRecoveryKey) {
                            TextButton(
                                onClick = { showRecoveryDialog = true },
                                modifier = Modifier.testTag("gate_emergency_recovery_button")
                            ) {
                                Text(
                                    text = "Forgot PIN? Recovery Key",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = textColor.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRecoveryDialog) {
        EmergencyRecoveryResetDialog(
            securityManager = securityManager,
            onDismiss = { showRecoveryDialog = false },
            onRecovered = {
                showRecoveryDialog = false
                onAuthenticated()
            }
        )
    }
}

@Composable
private fun EmergencyRecoveryResetDialog(
    securityManager: SecurityManager,
    onDismiss: () -> Unit,
    onRecovered: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var recoveryKeyInput by remember { mutableStateOf("") }
    var newPinInput by remember { mutableStateOf("") }
    var confirmPinInput by remember { mutableStateOf("") }
    var isWorking by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Default.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        },
        title = { Text("Emergency PIN Recovery", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter the 12-character Emergency Recovery Key you saved in Settings to verify ownership and set a new 4- or 6-digit PIN.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = recoveryKeyInput,
                    onValueChange = {
                        recoveryKeyInput = it.uppercase()
                        errorText = null
                    },
                    label = { Text("Recovery Key (XXXX-XXXX-XXXX)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recovery_key_input")
                )
                OutlinedTextField(
                    value = newPinInput,
                    onValueChange = {
                        if (it.length <= 6 && it.all(Char::isDigit)) {
                            newPinInput = it
                            errorText = null
                        }
                    },
                    label = { Text("New 4- or 6-Digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recovery_new_pin_input")
                )
                OutlinedTextField(
                    value = confirmPinInput,
                    onValueChange = {
                        if (it.length <= 6 && it.all(Char::isDigit)) {
                            confirmPinInput = it
                            errorText = null
                        }
                    },
                    label = { Text("Confirm New PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recovery_confirm_pin_input")
                )
                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isWorking,
                onClick = {
                    if ((newPinInput.length != 4 && newPinInput.length != 6) || newPinInput != confirmPinInput) {
                        errorText = "Enter and confirm a matching 4-digit or 6-digit PIN."
                        return@Button
                    }
                    isWorking = true
                    coroutineScope.launch {
                        val success = withContext(Dispatchers.Default) {
                            securityManager.resetPinWithRecoveryKey(recoveryKeyInput, newPinInput)
                        }
                        isWorking = false
                        if (success) {
                            onRecovered()
                        } else {
                            errorText = "Recovery Key did not match. Please verify and try again."
                        }
                    }
                },
                modifier = Modifier.testTag("recovery_confirm_button")
            ) {
                Text(if (isWorking) "Verifying..." else "Reset PIN")
            }
        },
        dismissButton = {
            TextButton(enabled = !isWorking, onClick = onDismiss) {
                Text("Cancel")
            }
        },
        shape = RoundedCornerShape(20.dp)
    )
}
