package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppLockPreferences
import com.example.data.model.UpdateManifest
import com.example.data.model.UpdateScenario
import com.example.utils.AppUpdateManager
import kotlinx.coroutines.launch
import java.io.File

/**
 * Modern Material 3 Update Notification Dialog supporting:
 * - Scenario A: Normal / Flexible update (Update Now or Remind Me Later)
 * - Scenario B: Critical / Mandatory update (Strict blocking with guided install)
 * - Live byte-progress indicator and seamless Android PackageInstaller handoff
 */
@Composable
fun UpdateNotificationDialog(
    manifest: UpdateManifest,
    scenario: UpdateScenario,
    preferences: AppLockPreferences,
    onDismiss: () -> Unit,
    onUpdateComplete: (String) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(manifest.apkSizeBytes) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var updateSuccess by remember { mutableStateOf(false) }

    val isMandatory = scenario == UpdateScenario.MANDATORY || manifest.isMandatory
    val currentVersion = preferences.getAppVersion()

    AlertDialog(
        onDismissRequest = {
            if (!isDownloading && !isMandatory) {
                onDismiss()
            }
        },
        icon = {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(
                        if (isMandatory) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.primaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isMandatory) Icons.Default.Warning else Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = if (isMandatory) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (updateSuccess) "Update Ready to Install"
                    else if (isMandatory) "Critical Security Update Required"
                    else manifest.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    textAlign = TextAlign.Center,
                    color = if (isMandatory && !updateSuccess) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                if (!updateSuccess) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isMandatory) "A critical patch is required to continue protecting your apps."
                        else "A new version of App Lock is ready for your device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Version comparison banner
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isMandatory) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isMandatory) MaterialTheme.colorScheme.error.copy(alpha = 0.3f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "INSTALLED",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "v$currentVersion",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = "➔",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "NEW VERSION",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "v${manifest.versionName}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Download size & release date tags
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Size: ${manifest.formattedSize}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(vertical = 4.dp, horizontal = 8.dp),
                            textAlign = TextAlign.Center
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Released: ${manifest.releaseDate}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp, horizontal = 8.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Release Notes / What's New section
                if (manifest.releaseNotes.isNotEmpty() && !updateSuccess && !isDownloading) {
                    Text(
                        text = "What's New in this version:",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    manifest.releaseNotes.take(4).forEach { note ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Data preservation reminder
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = Color(0xFF10B981),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Your locked apps, PIN & settings are 100% preserved.",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Download Progress Indicator
                if (isDownloading) {
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { downloadProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .height(8.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Downloading update... ${(downloadProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        val mbDownloaded = downloadedBytes / (1024.0 * 1024.0)
                        val mbTotal = totalBytes / (1024.0 * 1024.0)
                        Text(
                            text = String.format("%.1f / %.1f MB", mbDownloaded, mbTotal),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Update Success State
                if (updateSuccess) {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF10B981).copy(alpha = 0.15f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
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
                                    text = "Ready to Install",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFF10B981)
                                )
                                Text(
                                    text = "Tap 'Install Now' to complete the update without losing any data.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Error Message if any
                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            if (!updateSuccess) {
                Button(
                    onClick = {
                        isDownloading = true
                        errorMessage = null
                        coroutineScope.launch {
                            val result = AppUpdateManager.downloadApk(
                                context = context,
                                downloadUrl = manifest.downloadUrl,
                                onProgress = { progress, current, total ->
                                    downloadProgress = progress
                                    downloadedBytes = current
                                    totalBytes = total
                                },
                                expectedSha256 = manifest.apkSha256
                            )

                            isDownloading = false
                            result.onSuccess { file ->
                                downloadedFile = file
                                updateSuccess = true
                                val launchedInstaller = AppUpdateManager.installApk(context, file)
                                if (launchedInstaller) {
                                    preferences.setAppVersion(manifest.versionName)
                                    onUpdateComplete(manifest.versionName)
                                } else {
                                    errorMessage = "Allow \"Install unknown apps\" in Android Settings, then tap Install Now."
                                }
                            }.onFailure { err ->
                                errorMessage = err.message ?: "Unable to download update package over HTTPS."
                            }
                        }
                    },
                    enabled = !isDownloading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isMandatory) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("btn_update_now")
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        when {
                            errorMessage != null -> "Retry Download"
                            isMandatory -> "Update Immediately"
                            else -> "Update Now"
                        }
                    )
                }
            } else {
                Button(
                    onClick = {
                        val file = downloadedFile
                        if (file != null) {
                            val launched = AppUpdateManager.installApk(context, file)
                            if (launched) {
                                preferences.setAppVersion(manifest.versionName)
                                onUpdateComplete(manifest.versionName)
                                onDismiss()
                            } else {
                                errorMessage = "Allow \"Install unknown apps\" in Android Settings, then tap Install Now."
                            }
                        } else {
                            AppUpdateManager.launchPlayStoreUpdate(context)
                            onDismiss()
                        }
                    },
                    modifier = Modifier.testTag("btn_install_now")
                ) {
                    Text("Install Now")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (errorMessage != null && !isDownloading && !updateSuccess) {
                    TextButton(
                        onClick = { AppUpdateManager.launchPlayStoreUpdate(context) },
                        modifier = Modifier.testTag("btn_open_play_store")
                    ) {
                        Text("Play Store")
                    }
                }
                // "Remind Me Later" is only offered for optional updates (Scenario A), never for mandatory (Scenario B)
                if (!isMandatory && !isDownloading && !updateSuccess) {
                    OutlinedButton(
                        onClick = {
                            AppUpdateManager.snoozeUpdate(preferences)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("btn_remind_later")
                    ) {
                        Text("Remind Me Later")
                    }
                } else if (updateSuccess) {
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }
            }
        },
        shape = RoundedCornerShape(24.dp)
    )
}
