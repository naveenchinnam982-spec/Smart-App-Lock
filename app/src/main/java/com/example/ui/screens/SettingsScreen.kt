package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import com.example.service.AppMonitorService
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.example.utils.AppUpdateManager
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.PinDots
import com.example.ui.components.PinKeypad
import com.example.data.local.AppLockPreferences
import com.example.data.model.AuthMethod
import com.example.data.model.LockTimeout
import com.example.data.model.ThemeMode
import com.example.data.repository.AppRepository
import com.example.security.BiometricHelper
import com.example.security.IntruderCaptureHelper
import com.example.security.SecurityManager
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    repository: AppRepository,
    securityManager: SecurityManager,
    onNavigateBack: () -> Unit,
    onNavigateToAppList: () -> Unit,
    onNavigateToCreatePattern: () -> Unit,
    onResetCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val preferences = repository.preferences
    val coroutineScope = rememberCoroutineScope()

    var isBiometricEnabled by remember { mutableStateOf(preferences.isBiometricEnabled()) }
    var currentTimeout by remember { mutableStateOf(preferences.getLockTimeout()) }
    val themeMode by preferences.themeModeFlow.collectAsState()
    val authMethod by preferences.authMethodFlow.collectAsState()

    var isIntruderDetectionActive by remember { mutableStateOf(preferences.isIntruderDetectionEnabled()) }
    var maxFailedThreshold by remember { mutableIntStateOf(preferences.getMaxFailedBeforeCapture()) }

    var showChangePinDialog by remember { mutableStateOf(false) }
    var showAuthMethodDialog by remember { mutableStateOf(false) }
    var showTimeoutDialog by remember { mutableStateOf(false) }
    var showThresholdDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    var isAutoUpdateEnabled by remember { mutableStateOf(preferences.isAutoUpdateEnabled()) }
    var appVersion by remember { mutableStateOf(preferences.getAppVersion()) }
    var lastCheckedTime by remember { mutableStateOf(preferences.getLastUpdateCheck()) }

    val biometricAvailability = BiometricHelper.checkAvailability(context)

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // App Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Security Settings",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Scrollable Settings Sections
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // SECTION: Authentication Method
                SettingsSectionHeader("Authentication Method")

                SettingsItem(
                    title = "Lock Type",
                    subtitle = authMethod.displayName,
                    icon = Icons.Default.Security,
                    onClick = { showAuthMethodDialog = true },
                    tag = "auth_method_item"
                )

                SettingsItem(
                    title = "Change PIN",
                    subtitle = "Verify old PIN and set a new 4-digit code",
                    icon = Icons.Default.Key,
                    onClick = { showChangePinDialog = true },
                    tag = "change_pin_item"
                )

                SettingsItem(
                    title = if (preferences.hasPattern()) "Change Pattern" else "Set Security Pattern",
                    subtitle = if (preferences.hasPattern()) "Modify existing 3x3 unlock pattern" else "Create a pattern for fast unlock",
                    icon = Icons.Default.Gesture,
                    onClick = onNavigateToCreatePattern,
                    tag = "set_pattern_item"
                )

                SettingsToggleItem(
                    title = "Biometric Authentication",
                    subtitle = when (biometricAvailability) {
                        BiometricHelper.BiometricAvailability.AVAILABLE -> "Fast fingerprint unlock enabled"
                        BiometricHelper.BiometricAvailability.NOT_ENROLLED -> "Fingerprint scanner & device biometrics enabled"
                        else -> "Fingerprint sensor unlock enabled"
                    },
                    icon = Icons.Default.Fingerprint,
                    checked = isBiometricEnabled,
                    enabled = true,
                    onCheckedChange = { checked ->
                        isBiometricEnabled = checked
                        preferences.setBiometricEnabled(checked)
                    },
                    tag = "biometric_toggle_item"
                )

                Spacer(modifier = Modifier.height(10.dp))

                // SECTION: Re-Lock Timing
                SettingsSectionHeader("App Lock Timing")

                SettingsItem(
                    title = "Re-Lock Timeout",
                    subtitle = currentTimeout.displayName,
                    icon = Icons.Default.LockClock,
                    onClick = { showTimeoutDialog = true },
                    tag = "lock_timeout_item"
                )

                SettingsItem(
                    title = "Manage Locked Apps",
                    subtitle = "Configure individual apps and permissions",
                    icon = Icons.Default.Shield,
                    onClick = onNavigateToAppList,
                    tag = "manage_apps_item"
                )

                Spacer(modifier = Modifier.height(10.dp))

                // SECTION: Intruder Detection
                SettingsSectionHeader("Intruder Detection")

                SettingsToggleItem(
                    title = "Intruder Selfie Capture",
                    subtitle = if (IntruderCaptureHelper.hasCameraPermission(context)) {
                        "Captures front-camera photo after repeated wrong attempts"
                    } else {
                        "Requires camera permission to capture photo"
                    },
                    icon = Icons.Default.CameraAlt,
                    checked = isIntruderDetectionActive,
                    enabled = true,
                    onCheckedChange = { checked ->
                        isIntruderDetectionActive = checked
                        preferences.setIntruderDetectionEnabled(checked)
                    },
                    tag = "intruder_detection_toggle"
                )

                SettingsItem(
                    title = "Capture Threshold",
                    subtitle = "Capture after $maxFailedThreshold failed attempts",
                    icon = Icons.Default.CameraAlt,
                    onClick = { showThresholdDialog = true },
                    tag = "threshold_item"
                )

                Spacer(modifier = Modifier.height(10.dp))

                // SECTION: Phone Notification Control
                SettingsSectionHeader("Notification Panel Control")

                SettingsItem(
                    title = "Hide App Lock from Notification Panel",
                    subtitle = "Tap to open system settings and turn off the persistent notification while keeping protection active",
                    icon = Icons.Default.NotificationsOff,
                    onClick = {
                        try {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    putExtra(Settings.EXTRA_CHANNEL_ID, AppMonitorService.NOTIFICATION_CHANNEL_ID)
                                }
                                context.startActivity(intent)
                            } else {
                                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                                context.startActivity(intent)
                            }
                        } catch (_: Exception) {
                            try {
                                val intent = Intent(Settings.ACTION_SETTINGS)
                                context.startActivity(intent)
                            } catch (_: Exception) {}
                        }
                    },
                    tag = "hide_notification_item"
                )

                Spacer(modifier = Modifier.height(10.dp))

                // SECTION: Appearance
                SettingsSectionHeader("Appearance")

                SettingsItem(
                    title = "Theme Mode",
                    subtitle = themeMode.displayName,
                    icon = Icons.Default.DarkMode,
                    onClick = { showThemeDialog = true },
                    tag = "theme_mode_item"
                )

                Spacer(modifier = Modifier.height(10.dp))

                // SECTION: Recovery & Data
                SettingsSectionHeader("Recovery & Danger Zone")

                SettingsItem(
                    title = "Forgot PIN / Reset App Lock",
                    subtitle = "Wipes local PIN and resets database configuration safely",
                    icon = Icons.Default.RestartAlt,
                    iconColor = MaterialTheme.colorScheme.error,
                    onClick = { showResetDialog = true },
                    tag = "reset_app_item"
                )

                Spacer(modifier = Modifier.height(10.dp))

                // SECTION: App Updates & Auto-Sync
                SettingsSectionHeader("App Updates & Auto-Sync")

                SettingsToggleItem(
                    title = "Automatic Updates",
                    subtitle = "Automatically check and install the latest App Lock updates in background",
                    icon = Icons.Default.SystemUpdate,
                    checked = isAutoUpdateEnabled,
                    enabled = true,
                    onCheckedChange = { checked ->
                        isAutoUpdateEnabled = checked
                        preferences.setAutoUpdateEnabled(checked)
                    },
                    tag = "auto_update_toggle"
                )

                SettingsItem(
                    title = "Check for Updates",
                    subtitle = "Version $appVersion • Last checked: ${AppUpdateManager.getFormattedLastChecked(lastCheckedTime)}",
                    icon = Icons.Default.SystemUpdate,
                    onClick = { showUpdateDialog = true },
                    tag = "check_update_item"
                )

                Spacer(modifier = Modifier.height(10.dp))

                // SECTION: Share & Community
                SettingsSectionHeader("Share & Community")

                SettingsItem(
                    title = "↗ Share App",
                    subtitle = "Share App Lock with your friends",
                    icon = Icons.Default.Share,
                    onClick = {
                        try {
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Try this App Lock application — a simple and secure way to protect your apps."
                                )
                                type = "text/plain"
                            }
                            val shareIntent = Intent.createChooser(sendIntent, "Share App Lock")
                            context.startActivity(shareIntent)
                        } catch (_: Exception) {}
                    },
                    tag = "share_app_item"
                )

                Spacer(modifier = Modifier.height(10.dp))

                // About Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    )
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "App Lock Pro v1.2",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "A zero-cloud, strictly on-device privacy suite. All credentials, intruder evidence, and protection rules remain encrypted and stored locally.",
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(30.dp))
            }
        }
    }

    // Auth Method Dialog (Requirement #2)
    if (showAuthMethodDialog) {
        AlertDialog(
            onDismissRequest = { showAuthMethodDialog = false },
            title = { Text("Choose Authentication Method", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    AuthMethod.entries.forEach { method ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    preferences.setAuthMethod(method)
                                    showAuthMethodDialog = false
                                    if ((method == AuthMethod.PATTERN || method == AuthMethod.BIOMETRIC_PATTERN) && !preferences.hasPattern()) {
                                        onNavigateToCreatePattern()
                                    }
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = authMethod == method,
                                onClick = {
                                    preferences.setAuthMethod(method)
                                    showAuthMethodDialog = false
                                    if ((method == AuthMethod.PATTERN || method == AuthMethod.BIOMETRIC_PATTERN) && !preferences.hasPattern()) {
                                        onNavigateToCreatePattern()
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(method.displayName, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
                                Text(method.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAuthMethodDialog = false }) {
                    Text("Cancel")
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Change PIN Dialog
    if (showChangePinDialog) {
        ChangePinDialog(
            securityManager = securityManager,
            onDismiss = { showChangePinDialog = false },
            onSuccess = { showChangePinDialog = false }
        )
    }

    // Lock Timeout Selector Dialog
    if (showTimeoutDialog) {
        AlertDialog(
            onDismissRequest = { showTimeoutDialog = false },
            title = { Text("Re-Lock Timeout", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    LockTimeout.entries.forEach { timeout ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    currentTimeout = timeout
                                    preferences.setLockTimeout(timeout)
                                    showTimeoutDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = currentTimeout == timeout,
                                onClick = {
                                    currentTimeout = timeout
                                    preferences.setLockTimeout(timeout)
                                    showTimeoutDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(timeout.displayName, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
                                Text(timeout.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showTimeoutDialog = false }) {
                    Text("Cancel")
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Intruder Threshold Dialog (Requirement #8: 3, 5, 10 attempts)
    if (showThresholdDialog) {
        AlertDialog(
            onDismissRequest = { showThresholdDialog = false },
            title = { Text("Failed Attempt Threshold", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    listOf(3, 5, 10).forEach { count ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    maxFailedThreshold = count
                                    preferences.setMaxFailedBeforeCapture(count)
                                    showThresholdDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = maxFailedThreshold == count,
                                onClick = {
                                    maxFailedThreshold = count
                                    preferences.setMaxFailedBeforeCapture(count)
                                    showThresholdDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("$count incorrect attempts", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showThresholdDialog = false }) { Text("Cancel") }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Theme Mode Dialog
    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Theme Mode", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    preferences.setThemeMode(mode)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = themeMode == mode, onClick = {
                                preferences.setThemeMode(mode)
                                showThemeDialog = false
                            })
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(mode.displayName, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showThemeDialog = false }) { Text("Cancel") }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Reset App Dialog
    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            icon = {
                Icon(Icons.Default.RestartAlt, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(32.dp))
            },
            title = { Text("Reset App Lock?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Resetting App Lock will erase your PIN, Pattern, and clear all locked application records. You can set up a new credentials from scratch.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            repository.clearAllLockedApps()
                            preferences.clearAllData()
                            showResetDialog = false
                            onResetCompleted()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Erase & Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("Cancel") }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // App Update Dialog
    if (showUpdateDialog) {
        AppUpdateDialog(
            preferences = preferences,
            onDismiss = { showUpdateDialog = false },
            onVersionUpdated = { newVersion ->
                appVersion = newVersion
                lastCheckedTime = preferences.getLastUpdateCheck()
            }
        )
    }
}

@Composable
private fun SettingsSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 0.5.sp
        ),
        modifier = Modifier.padding(vertical = 4.dp)
    )
}

@Composable
private fun SettingsItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconColor: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
    tag: String
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag(tag),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsToggleItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag(tag),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange
            )
        }
    }
}

private enum class ChangePinStep(val title: String, val subtitle: String, val stepLabel: String) {
    VERIFY_OLD("Verify Current PIN", "Enter your current 4-digit PIN", "Step 1 of 3"),
    ENTER_NEW("Set New PIN", "Enter a new 4-digit numeric PIN", "Step 2 of 3"),
    CONFIRM_NEW("Confirm New PIN", "Re-enter your new PIN to confirm", "Step 3 of 3")
}

@Composable
fun ChangePinDialog(
    securityManager: SecurityManager,
    onDismiss: () -> Unit,
    onSuccess: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var step by remember { mutableStateOf(ChangePinStep.VERIFY_OLD) }
    var currentInput by remember { mutableStateOf("") }
    var newPinDraft by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    fun handleDigit(digit: String) {
        if (currentInput.length < 4) {
            errorMessage = null
            isError = false
            val updated = currentInput + digit
            currentInput = updated

            if (updated.length == 4) {
                when (step) {
                    ChangePinStep.VERIFY_OLD -> {
                        val isValid = securityManager.verifyPin(updated)
                        if (isValid) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentInput = ""
                            step = ChangePinStep.ENTER_NEW
                        } else {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            isError = true
                            errorMessage = "Current PIN is incorrect"
                            currentInput = ""
                        }
                    }
                    ChangePinStep.ENTER_NEW -> {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        newPinDraft = updated
                        currentInput = ""
                        step = ChangePinStep.CONFIRM_NEW
                    }
                    ChangePinStep.CONFIRM_NEW -> {
                        if (updated == newPinDraft) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            securityManager.createAndSavePin(updated)
                            onSuccess()
                        } else {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            isError = true
                            errorMessage = "New PINs do not match. Try again."
                            currentInput = ""
                            newPinDraft = ""
                            step = ChangePinStep.ENTER_NEW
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = step.stepLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = step.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    textAlign = TextAlign.Center
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = step.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Card(
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = "Master fallback when biometrics are unavailable",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                PinDots(
                    pinLength = currentInput.length,
                    maxLength = 4,
                    isError = isError,
                    modifier = Modifier.testTag("change_pin_dots")
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                PinKeypad(
                    onDigitClick = ::handleDigit,
                    onBackspaceClick = ::handleBackspace,
                    onClearClick = ::handleClear,
                    showBiometric = false,
                    isEnabled = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("change_pin_cancel_button")
            ) {
                Text("Cancel")
            }
        },
        shape = RoundedCornerShape(24.dp)
    )
}

@Composable
fun AppUpdateDialog(
    preferences: AppLockPreferences,
    onDismiss: () -> Unit,
    onVersionUpdated: (String) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var isChecking by remember { mutableStateOf(true) }
    var updateInfo by remember { mutableStateOf<AppUpdateManager.UpdateInfo?>(null) }
    var isUpdating by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableStateOf(0f) }
    var updateSuccess by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(600L)
        val info = AppUpdateManager.checkForUpdates(preferences)
        updateInfo = info
        isChecking = false
    }

    AlertDialog(
        onDismissRequest = { if (!isUpdating) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Default.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = if (isChecking) "Checking for Updates..."
                       else if (updateSuccess) "Update Successful!"
                       else if (updateInfo?.isUpdateAvailable == true) "New Version Available"
                       else "App Lock is Up to Date",
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isChecking) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)))
                    Text(
                        text = "Contacting update channel and checking for new security definitions...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                } else if (updateSuccess) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "App Lock has been automatically updated to v${AppUpdateManager.LATEST_SERVER_VERSION}!",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                } else if (updateInfo?.isUpdateAvailable == true) {
                    val info = updateInfo!!
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Version ${info.latestVersion} (${info.releaseDate})",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Download size: ${info.sizeString} • Critical Security Patch",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Text(
                        text = "What's New in this update:",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )

                    info.releaseNotes.forEach { note ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (isUpdating) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { updateProgress },
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                        )
                        Text(
                            text = "Downloading & applying update... ${(updateProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "You are on the latest version",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Version ${preferences.getAppVersion()} is up to date with real-time automatic protection.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!isChecking && !updateSuccess && updateInfo?.isUpdateAvailable == true && !isUpdating) {
                Button(
                    onClick = {
                        isUpdating = true
                        coroutineScope.launch {
                            AppUpdateManager.performUpdate(
                                preferences = preferences,
                                onProgress = { updateProgress = it }
                            )
                            isUpdating = false
                            updateSuccess = true
                            onVersionUpdated(AppUpdateManager.LATEST_SERVER_VERSION)
                        }
                    },
                    modifier = Modifier.testTag("apply_update_button")
                ) {
                    Text("Update Now")
                }
            } else if (updateSuccess || updateInfo?.isUpdateAvailable == false) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("update_done_button")
                ) {
                    Text("Done")
                }
            }
        },
        dismissButton = {
            if (!isUpdating && !updateSuccess && updateInfo?.isUpdateAvailable == true) {
                TextButton(onClick = onDismiss) {
                    Text("Later")
                }
            }
        },
        shape = RoundedCornerShape(20.dp)
    )
}
