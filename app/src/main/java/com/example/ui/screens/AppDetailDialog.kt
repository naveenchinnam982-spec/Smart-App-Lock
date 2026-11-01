package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppItem
import com.example.data.model.LockTimeout
import com.example.ui.components.AppIcon

@Composable
fun AppDetailDialog(
    app: AppItem,
    onDismiss: () -> Unit,
    onSaveSettings: (
        customTimeout: String?,
        biometricEnabled: Boolean,
        isGuestAllowed: Boolean,
        isNotificationHidden: Boolean
    ) -> Unit
) {
    var selectedTimeout by remember {
        mutableStateOf(
            if (app.customTimeout != null) LockTimeout.fromName(app.customTimeout) else null
        )
    }
    var biometricEnabled by remember { mutableStateOf(app.isBiometricEnabled) }
    var isGuestAllowed by remember { mutableStateOf(app.isGuestAllowed) }
    var isNotificationHidden by remember { mutableStateOf(app.isNotificationHidden) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(drawable = app.icon, contentDescription = app.appName, modifier = Modifier.size(36.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(text = app.appName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(text = app.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                HorizontalDivider()

                // Lock Mode / Timeout
                Text(
                    text = "App Lock Mode",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                )

                // Option: Use Global Default
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedTimeout = null }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selectedTimeout == null,
                        onClick = { selectedTimeout = null }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Use Global Setting", style = MaterialTheme.typography.bodyMedium)
                }

                listOf(
                    LockTimeout.IMMEDIATELY,
                    LockTimeout.SECONDS_30,
                    LockTimeout.MINUTE_1,
                    LockTimeout.MINUTES_5
                ).forEach { timeout ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedTimeout = timeout }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedTimeout == timeout,
                            onClick = { selectedTimeout = timeout }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(timeout.displayName, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                HorizontalDivider()

                // Biometric Auth
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Biometric Authentication", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        Text("Allow fingerprint/face unlock for this app", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = biometricEnabled, onCheckedChange = { biometricEnabled = it })
                }

                HorizontalDivider()

                // Guest Mode
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Guest Mode Access", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        Text(
                            text = if (isGuestAllowed) "Allowed during Guest Mode" else "Blocked during Guest Mode",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = isGuestAllowed, onCheckedChange = { isGuestAllowed = it })
                }

                HorizontalDivider()

                // Notification Privacy
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Notification Privacy", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        Text("Hide message text in notification previews", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = isNotificationHidden, onCheckedChange = { isNotificationHidden = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveSettings(
                        selectedTimeout?.name,
                        biometricEnabled,
                        isGuestAllowed,
                        isNotificationHidden
                    )
                    onDismiss()
                },
                modifier = Modifier.testTag("save_app_settings_button")
            ) {
                Text("Save Settings")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        shape = RoundedCornerShape(20.dp)
    )
}
