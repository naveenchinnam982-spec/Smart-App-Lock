package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppLockPreferences
import com.example.utils.AppUpdateManager

/**
 * Developer & Administrator Update Console
 * Allows the developer to publish new versions, update changelog/release notes,
 * toggle optional vs mandatory update status, set minimum supported version,
 * and test Scenarios A, B, and C in real-time.
 */
@Composable
fun AdminUpdateConsoleDialog(
    preferences: AppLockPreferences,
    onDismiss: () -> Unit,
    onManifestUpdated: () -> Unit
) {
    var selectedPreset by remember { mutableIntStateOf(0) } // 0 = Custom, 1 = Scenario A, 2 = Scenario B, 3 = Scenario C

    var versionName by remember {
        mutableStateOf(preferences.getAdminSimulatedVersionName() ?: AppUpdateManager.LATEST_SERVER_VERSION)
    }
    var versionCodeText by remember {
        mutableStateOf((preferences.getAdminSimulatedVersionCode() ?: AppUpdateManager.LATEST_SERVER_VERSION_CODE).toString())
    }
    var minVersionText by remember {
        mutableStateOf((preferences.getAdminSimulatedMinVersion() ?: 1).toString())
    }
    var isMandatory by remember {
        mutableStateOf(preferences.getAdminSimulatedMandatory() ?: false)
    }
    var isPublished by remember {
        mutableStateOf(preferences.isAdminSimulatedPublished())
    }
    var releaseNotesText by remember {
        val notes = preferences.getAdminSimulatedReleaseNotes() ?: listOf(
            "1-Tap 'Protect UPI & Privacy Apps' quick lock for PhonePe, GPay, Paytm",
            "Zero continuous relock loop: unlocked apps ask for lock exactly once",
            "Instant 0ms foreground detection via Accessibility Service",
            "Performance and stability enhancements"
        )
        mutableStateOf(notes.joinToString("\n"))
    }
    var customUrl by remember {
        mutableStateOf(preferences.getCustomUpdateUrl() ?: "")
    }
    var urlError by remember { mutableStateOf<String?>(null) }

    var successNotice by remember { mutableStateOf(false) }

    fun applyPreset(preset: Int) {
        selectedPreset = preset
        when (preset) {
            1 -> { // Scenario A: Normal / Optional Update
                versionName = "1.2.0"
                versionCodeText = "2"
                minVersionText = "1"
                isMandatory = false
                isPublished = true
                releaseNotesText = "1-Tap 'Protect UPI & Privacy Apps' quick lock\nZero continuous relock loop\nSecurity improvements"
            }
            2 -> { // Scenario B: Critical / Mandatory Update
                versionName = "2.0.0"
                versionCodeText = "3"
                minVersionText = "3" // Forces mandatory because installed is 1
                isMandatory = true
                isPublished = true
                releaseNotesText = "CRITICAL: Urgent security patch required\nIncompatible older version upgrade\nCore protection engine update"
            }
            3 -> { // Scenario C: No Update Available (Up to Date)
                versionName = preferences.getAppVersion()
                versionCodeText = "1"
                minVersionText = "1"
                isMandatory = false
                isPublished = true
                releaseNotesText = "All features up to date"
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.AdminPanelSettings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "Developer & Admin Update Console",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Publish and test new application versions, release notes, and update behaviors without rebuild.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Quick Scenario Preset Chips
                Text(
                    text = "Quick Test Scenarios:",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedPreset == 1,
                        onClick = { applyPreset(1) },
                        label = { Text("Scenario A\n(Optional)", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = selectedPreset == 2,
                        onClick = { applyPreset(2) },
                        label = { Text("Scenario B\n(Critical)", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = selectedPreset == 3,
                        onClick = { applyPreset(3) },
                        label = { Text("Scenario C\n(Up to date)", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Version Name & Code
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = versionName,
                        onValueChange = { versionName = it; selectedPreset = 0 },
                        label = { Text("Version Name") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = versionCodeText,
                        onValueChange = { versionCodeText = it; selectedPreset = 0 },
                        label = { Text("Version Code") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                // Min Supported Version
                OutlinedTextField(
                    value = minVersionText,
                    onValueChange = { minVersionText = it; selectedPreset = 0 },
                    label = { Text("Min Supported Version Code") },
                    supportingText = { Text("If installed < this, update becomes Mandatory") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                // Mandatory Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mandatory Update",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Forces user to update immediately before opening app",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isMandatory,
                        onCheckedChange = { isMandatory = it; selectedPreset = 0 },
                        colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.error)
                    )
                }

                // Update Availability Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Update Published Status",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Toggle off to disable an incorrectly published update",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isPublished,
                        onCheckedChange = { isPublished = it; selectedPreset = 0 }
                    )
                }

                // Release Notes Input
                OutlinedTextField(
                    value = releaseNotesText,
                    onValueChange = { releaseNotesText = it; selectedPreset = 0 },
                    label = { Text("Release Notes (one bullet per line)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 5
                )

                // Optional Custom HTTPS Update Manifest URL
                OutlinedTextField(
                    value = customUrl,
                    onValueChange = {
                        customUrl = it
                        selectedPreset = 0
                        urlError = null
                    },
                    label = { Text("Remote Server URL (HTTPS)") },
                    placeholder = { Text("https://my-server.com/update_manifest.json") },
                    isError = urlError != null,
                    supportingText = {
                        Text(urlError ?: "Optional HTTPS endpoint to pull live JSON updates")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                if (successNotice) {
                    Card(
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF10B981).copy(alpha = 0.15f))
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Update manifest published successfully!",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFF10B981)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedUrl = customUrl.trim()
                    if (trimmedUrl.isNotEmpty() && !trimmedUrl.startsWith("https://")) {
                        urlError = "Remote update URL must start with https://"
                        successNotice = false
                        return@Button
                    }
                    urlError = null
                    val code = versionCodeText.toIntOrNull() ?: 2
                    val minCode = minVersionText.toIntOrNull() ?: 1
                    val notesList = releaseNotesText.split("\n").filter { it.isNotBlank() }

                    preferences.setAdminSimulatedVersionCode(code)
                    preferences.setAdminSimulatedVersionName(versionName)
                    preferences.setAdminSimulatedMinVersion(minCode)
                    preferences.setAdminSimulatedMandatory(isMandatory)
                    preferences.setAdminSimulatedReleaseNotes(notesList)
                    preferences.setAdminSimulatedPublished(isPublished)
                    preferences.setCustomUpdateUrl(trimmedUrl.takeIf { it.isNotBlank() })
                    preferences.setLastUpdateCheck(0L) // Reset last check to trigger immediate refresh

                    successNotice = true
                    onManifestUpdated()
                },
                modifier = Modifier.testTag("btn_publish_update")
            ) {
                Text("Publish & Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(
                    onClick = {
                        preferences.setAdminSimulatedVersionCode(null)
                        preferences.setAdminSimulatedVersionName(null)
                        preferences.setAdminSimulatedMinVersion(null)
                        preferences.setAdminSimulatedMandatory(null)
                        preferences.setAdminSimulatedReleaseNotes(null)
                        preferences.setAdminSimulatedPublished(true)
                        preferences.setCustomUpdateUrl(null)
                        preferences.setLastUpdateCheck(0L)
                        onManifestUpdated()
                        onDismiss()
                    }
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset", fontSize = 12.sp)
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        },
        shape = RoundedCornerShape(24.dp)
    )
}
