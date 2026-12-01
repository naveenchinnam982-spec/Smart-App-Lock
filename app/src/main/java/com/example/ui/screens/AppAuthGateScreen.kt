package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.example.data.local.AppLockPreferences
import com.example.data.model.AuthMethod
import com.example.security.BiometricHelper
import com.example.security.SecurityManager
import com.example.ui.components.PatternPad
import com.example.ui.components.PinDots
import com.example.ui.components.PinKeypad
import kotlinx.coroutines.delay

/**
 * In-app authentication gate protecting access to App Lock itself (Dashboard, App List, Settings).
 * Prevents unauthorized users from opening App Lock to disable protection or unlock apps.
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

    val authMethod = remember { preferences.getAuthMethod() }
    val hasPattern = remember { preferences.hasPattern() }
    val hasPin = remember { preferences.hasPin() }

    val defaultUsePattern = (authMethod == AuthMethod.PATTERN || authMethod == AuthMethod.BIOMETRIC_PATTERN) && hasPattern
    var usePatternMode by remember { mutableStateOf(defaultUsePattern) }

    val biometricHardwareReady = remember(context) { BiometricHelper.isBiometricAvailable(context) }
    val biometricAllowed = preferences.isBiometricEnabled() && biometricHardwareReady

    var pinInput by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lockoutStatus by remember { mutableStateOf(securityManager.getLockoutStatus()) }
    var countdownSeconds by remember { mutableIntStateOf(lockoutStatus.remainingSeconds) }
    var autoTriggeredBiometric by remember { mutableStateOf(false) }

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

    fun triggerBiometric() {
        if (lockoutStatus.isLockedOut) return
        val availability = BiometricHelper.checkAvailability(activity)
        if (availability != BiometricHelper.BiometricAvailability.AVAILABLE) {
            errorMessage = availability.message
            return
        }
        BiometricHelper.authenticate(
            activity = activity,
            title = "Unlock App Lock",
            subtitle = "Verify your identity to manage App Lock settings",
            negativeButtonText = if (usePatternMode) "Use Pattern" else "Use PIN",
            onSuccess = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onAuthenticated()
            },
            onError = { code, err ->
                if (code != androidx.biometric.BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    code != androidx.biometric.BiometricPrompt.ERROR_USER_CANCELED
                ) {
                    errorMessage = BiometricHelper.getErrorMessage(code, err)
                }
            },
            onFailed = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                errorMessage = "Biometric not recognized. Try again or use ${if (usePatternMode) "Pattern" else "PIN"}."
            }
        )
    }

    LaunchedEffect(biometricAllowed) {
        if (biometricAllowed && !autoTriggeredBiometric && !lockoutStatus.isLockedOut) {
            autoTriggeredBiometric = true
            delay(250L)
            triggerBiometric()
        }
    }

    fun handlePinDigit(digit: String) {
        if (lockoutStatus.isLockedOut) return
        if (pinInput.length < 4) {
            isError = false
            errorMessage = null
            val updated = pinInput + digit
            pinInput = updated
            if (updated.length == 4) {
                if (securityManager.verifyPin(updated)) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onAuthenticated()
                } else {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    isError = true
                    pinInput = ""
                    val status = securityManager.getLockoutStatus()
                    lockoutStatus = status
                    errorMessage = if (status.isLockedOut) {
                        countdownSeconds = status.remainingSeconds
                        "Too many failed attempts. Try again in $countdownSeconds s."
                    } else {
                        "Incorrect PIN. Please try again."
                    }
                }
            }
        }
    }

    fun handlePatternComplete(pattern: List<Int>) {
        if (lockoutStatus.isLockedOut) return
        if (pattern.size < 4) {
            isError = true
            errorMessage = "Connect at least 4 dots"
            return
        }
        if (securityManager.verifyPattern(pattern)) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onAuthenticated()
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            isError = true
            val status = securityManager.getLockoutStatus()
            lockoutStatus = status
            errorMessage = if (status.isLockedOut) {
                countdownSeconds = status.remainingSeconds
                "Too many failed attempts. Try again in $countdownSeconds s."
            } else {
                "Incorrect pattern. Please try again."
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("app_auth_gate_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Spacer(modifier = Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = "App Lock Security",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Unlock App Lock",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (usePatternMode) {
                        "Draw your security pattern to access App Lock"
                    } else {
                        "Enter your master PIN to access App Lock"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(12.dp))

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
                                .padding(12.dp),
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
                                text = "Too many attempts. Locked for $countdownSeconds s.",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                if (!usePatternMode) {
                    PinDots(
                        pinLength = pinInput.length,
                        maxLength = 4,
                        isError = isError,
                        modifier = Modifier.testTag("gate_pin_dots")
                    )
                }

                if (!lockoutStatus.isLockedOut && errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }

            if (usePatternMode) {
                PatternPad(
                    onPatternComplete = ::handlePatternComplete,
                    isError = isError,
                    isEnabled = !lockoutStatus.isLockedOut,
                    modifier = Modifier.fillMaxWidth(0.9f)
                )
            } else {
                PinKeypad(
                    onDigitClick = ::handlePinDigit,
                    onBackspaceClick = {
                        if (pinInput.isNotEmpty()) {
                            pinInput = pinInput.dropLast(1)
                            isError = false
                            errorMessage = null
                        }
                    },
                    onClearClick = {
                        pinInput = ""
                        isError = false
                        errorMessage = null
                    },
                    onBiometricClick = if (biometricAllowed) ({ triggerBiometric() }) else null,
                    showBiometric = biometricAllowed,
                    isEnabled = !lockoutStatus.isLockedOut
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (biometricAllowed && usePatternMode) {
                    OutlinedButton(
                        onClick = { triggerBiometric() },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.testTag("gate_biometric_button")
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
                            text = if (usePatternMode) "Use PIN Instead" else "Use Pattern Instead",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
