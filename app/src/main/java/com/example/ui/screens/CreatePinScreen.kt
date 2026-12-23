package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.PinDots
import com.example.ui.components.PinKeypad

private enum class PinStep {
    CREATE,
    CONFIRM
}

@Composable
fun CreatePinScreen(
    onPinCreated: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var step by remember { mutableStateOf(PinStep.CREATE) }
    var targetPinLength by remember { mutableStateOf(4) }
    var firstPin by remember { mutableStateOf("") }
    var currentInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    val haptic = LocalHapticFeedback.current

    fun handleDigit(digit: String) {
        if (currentInput.length < targetPinLength) {
            errorMessage = null
            isError = false
            val newInput = currentInput + digit
            currentInput = newInput

            if (newInput.length == targetPinLength) {
                when (step) {
                    PinStep.CREATE -> {
                        firstPin = newInput
                        currentInput = ""
                        step = PinStep.CONFIRM
                    }
                    PinStep.CONFIRM -> {
                        if (newInput == firstPin) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPinCreated(newInput)
                        } else {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            isError = true
                            errorMessage = "PINs do not match. Please try again."
                            currentInput = ""
                            firstPin = ""
                            step = PinStep.CREATE
                        }
                    }
                }
            }
        }
    }

    fun handleBackspace() {
        if (currentInput.isNotEmpty()) {
            currentInput = currentInput.dropLast(1)
            errorMessage = null
            isError = false
        }
    }

    fun handleClear() {
        currentInput = ""
        errorMessage = null
        isError = false
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // Header Icon & Step Descriptions
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (step == PinStep.CREATE) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                AnimatedContent(
                    targetState = step,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "step_title"
                ) { targetStep ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (targetStep == PinStep.CREATE) "Set Master PIN" else "Confirm Master PIN",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (targetStep == PinStep.CREATE) {
                                "Set a $targetPinLength-digit PIN as your master unlock code"
                            } else {
                                "Re-enter your $targetPinLength-digit PIN to verify"
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                if (step == PinStep.CREATE) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(4, 6).forEach { lengthOption ->
                            val selected = targetPinLength == lengthOption
                            androidx.compose.material3.FilterChip(
                                selected = selected,
                                onClick = {
                                    targetPinLength = lengthOption
                                    currentInput = ""
                                    firstPin = ""
                                    errorMessage = null
                                },
                                label = { Text("$lengthOption-Digit PIN") },
                                modifier = Modifier.testTag("pin_length_${lengthOption}_chip")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Biometrics Fallback Notice Card
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Essential fallback for device restarts & biometric failures",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // PIN Dots Indicator
                PinDots(
                    pinLength = currentInput.length,
                    maxLength = targetPinLength,
                    isError = isError,
                    modifier = Modifier.testTag("pin_dots")
                )

                // Error Message if any
                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

            // Material 3 Keypad UI
            PinKeypad(
                onDigitClick = ::handleDigit,
                onBackspaceClick = ::handleBackspace,
                onClearClick = ::handleClear,
                showBiometric = false,
                isEnabled = true,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}
