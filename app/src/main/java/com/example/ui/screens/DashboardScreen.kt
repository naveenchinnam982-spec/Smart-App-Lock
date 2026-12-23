package com.example.ui.screens

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.LockedAppEntity
import com.example.data.local.SecurityEventEntity
import com.example.data.model.SecurityProfile
import com.example.data.model.ThemeMode
import com.example.data.repository.AppRepository
import com.example.security.BiometricHelper
import com.example.service.AppAccessibilityService
import com.example.service.AppMonitorService
import com.example.service.AppSessionManager
import com.example.ui.components.AppIcon
import com.example.utils.PermissionUtils
import com.example.data.model.UpdateCheckResult
import com.example.data.model.UpdateScenario
import com.example.ui.components.UpdateNotificationDialog
import com.example.utils.AppUpdateManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    repository: AppRepository,
    onNavigateToAddApps: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToPermissions: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToSchedules: () -> Unit,
    onNavigateToGuestMode: () -> Unit,
    onNavigateToPrivacyCenter: () -> Unit,
    onNavigateToNotificationPrivacy: () -> Unit,
    onNavigateToLockCustomization: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val preferences = repository.preferences

    val lockedAppsCount by repository.lockedCountFlow.collectAsState(initial = 0)
    val lockedAppsList by repository.lockedAppsFlow.collectAsState(initial = emptyList())
    val failedAttemptsCount by repository.securityEventsCountFlow.collectAsState(initial = 0)
    val isServiceActive by preferences.isServiceActiveFlow.collectAsState()
    val activeProfile by preferences.activeProfileFlow.collectAsState()
    val isGuestModeActive by preferences.isGuestModeFlow.collectAsState()
    val isMaxSecurityActive by preferences.isMaxSecurityFlow.collectAsState()
    val customPhotoPath by preferences.customPhotoPathFlow.collectAsState()
    val isBiometricEnabled by preferences.biometricEnabledFlow.collectAsState()
    val authMethod by preferences.authMethodFlow.collectAsState()
    val themeMode by preferences.themeModeFlow.collectAsState()
    val lockScreenConfig by preferences.lockScreenConfigFlow.collectAsState()
    val isMonitorServiceRunning by AppMonitorService.isRunningFlow.collectAsState()
    val isAccessibilityRunning by AppAccessibilityService.isRunningFlow.collectAsState()
    val packageChangeVersion by AppSessionManager.packageChangeVersionFlow.collectAsState()

    var lastEvent by remember { mutableStateOf<SecurityEventEntity?>(null) }
    var totalProtectableApps by remember { mutableStateOf(0) }
    var dashboardSearchQuery by remember { mutableStateOf("") }
    var hasUsageAccess by remember { mutableStateOf(PermissionUtils.hasUsageAccessPermission(context)) }
    var hasOverlay by remember { mutableStateOf(PermissionUtils.hasOverlayPermission(context)) }
    var hasCorePermissions by remember {
        mutableStateOf(PermissionUtils.areCorePermissionsGranted(context))
    }
    var hasAccessibility by remember {
        mutableStateOf(PermissionUtils.isAccessibilityServiceEnabled(context))
    }
    var isBiometricAvailable by remember {
        mutableStateOf(BiometricHelper.isBiometricAvailable(context))
    }

    var showEmergencyLockConfirm by remember { mutableStateOf(false) }
    var showDisableProtectionConfirm by remember { mutableStateOf(false) }
    var showMaxSecurityConfirm by remember { mutableStateOf(false) }
    var showAppearanceDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var emergencyLockSuccessBanner by remember { mutableStateOf(false) }
    var pendingUpdateResult by remember { mutableStateOf<UpdateCheckResult?>(null) }

    val unprotectedAppsCount = (totalProtectableApps - lockedAppsCount).coerceAtLeast(0)

    val dateFormatter = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    var pendingDashboardDpUri by remember { mutableStateOf<android.net.Uri?>(null) }

    // Android Photo Picker launcher to select or update personal DP safely (synced to Dashboard + Lock Screen)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingDashboardDpUri = uri
        }
    }

    // Resolve active DP: prefer LockScreenConfig.profilePhotoPath, then legacy customPhotoPath, then bundled default
    val activeDpFile = remember(lockScreenConfig.profilePhotoPath, customPhotoPath) {
        lockScreenConfig.resolveProfilePhotoFile()
            ?: customPhotoPath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
    }
    val photoModel = remember(activeDpFile?.absolutePath, activeDpFile?.lastModified()) {
        if (activeDpFile != null) {
            coil.request.ImageRequest.Builder(context)
                .data(activeDpFile)
                .memoryCacheKey("${activeDpFile.absolutePath}_${activeDpFile.lastModified()}")
                .diskCacheKey("${activeDpFile.absolutePath}_${activeDpFile.lastModified()}")
                .crossfade(true)
                .build()
        } else {
            R.drawable.personal_photo
        }
    }

    fun refreshState() {
        coroutineScope.launch {
            hasUsageAccess = PermissionUtils.hasUsageAccessPermission(context)
            hasOverlay = PermissionUtils.hasOverlayPermission(context)
            hasAccessibility = PermissionUtils.isAccessibilityServiceEnabled(context)
            hasCorePermissions = PermissionUtils.areCorePermissionsGranted(context)
            isBiometricAvailable = BiometricHelper.isBiometricAvailable(context)
            lastEvent = repository.getLastSecurityEvent()
            totalProtectableApps = try {
                repository.getInstalledApps().count { !it.isCriticalSystemApp }
            } catch (_: Exception) {
                totalProtectableApps
            }
            if ((hasUsageAccess || hasAccessibility) && isServiceActive) {
                AppMonitorService.start(context)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(packageChangeVersion) {
        refreshState()
    }

    LaunchedEffect(Unit) {
        refreshState()
        if (preferences.isAutoUpdateEnabled()) {
            val updateRes = AppUpdateManager.checkRemoteUpdate(
                context = context,
                preferences = preferences,
                isAutomaticCheck = true
            )
            if (updateRes.scenario == UpdateScenario.OPTIONAL || updateRes.scenario == UpdateScenario.MANDATORY) {
                pendingUpdateResult = updateRes
            }
        }
    }

    // Security Status calculation
    val (statusLabel, statusColor, statusIndicator) = when {
        !hasCorePermissions -> Triple("Attention Required", MaterialTheme.colorScheme.error, "⚠️")
        !isServiceActive -> Triple("Protection Paused", Color(0xFFF59E0B), "⏸️")
        isMaxSecurityActive -> Triple("Maximum Security", Color(0xFF6366F1), "🛡️")
        lockedAppsCount == 0 -> Triple("No Apps Locked", Color(0xFFF59E0B), "⚠️")
        else -> Triple("Protected", Color(0xFF10B981), "🟢")
    }

    val biometricActive = isBiometricEnabled && isBiometricAvailable
    val securityLevel = when {
        !hasCorePermissions || !isServiceActive -> "Low"
        isMaxSecurityActive -> "Maximum"
        biometricActive && lockedAppsCount >= 4 -> "High"
        else -> "Standard"
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        bottomBar = {
            // Section 6: Bottom Navigation
            NavigationBar(
                modifier = Modifier.testTag("bottom_navigation_bar"),
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                NavigationBarItem(
                    selected = true,
                    onClick = { /* Already on Home / Dashboard */ },
                    icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                    label = { Text("Home", fontWeight = FontWeight.SemiBold) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.testTag("nav_item_home")
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onNavigateToAddApps,
                    icon = { Icon(Icons.Default.Apps, contentDescription = "Apps") },
                    label = { Text("Apps") },
                    colors = NavigationBarItemDefaults.colors(
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag("nav_item_apps")
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onNavigateToHistory,
                    icon = { Icon(Icons.Default.History, contentDescription = "History") },
                    label = { Text("History") },
                    colors = NavigationBarItemDefaults.colors(
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag("nav_item_history")
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onNavigateToSettings,
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                    label = { Text("Settings") },
                    colors = NavigationBarItemDefaults.colors(
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag("nav_item_settings")
                )
            }
        }
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .statusBarsPadding()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "App Lock",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onNavigateToPrivacyCenter,
                        modifier = Modifier.testTag("privacy_center_icon_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PrivacyTip,
                            contentDescription = "Privacy Center",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onNavigateToSettings,
                        modifier = Modifier.testTag("settings_icon_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Scrollable Content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Success banner after Emergency Lock
                AnimatedVisibility(
                    visible = emergencyLockSuccessBanner,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "All active app sessions locked successfully.",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { emergencyLockSuccessBanner = false },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Dismiss", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                // Permission Warning Banner if missing
                if (!hasCorePermissions) {
                    Card(
                        onClick = onNavigateToPermissions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_permission_warning_banner"),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Protection Degraded — Permissions Missing",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = "Tap to restore Usage Access and Overlay permissions.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                } else if (isServiceActive && !isMonitorServiceRunning && !isAccessibilityRunning) {
                    // Tamper / Service Termination Recovery Banner
                    Card(
                        onClick = { AppMonitorService.start(context) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_service_recovery_banner"),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Monitoring Service Interrupted",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "Tap to restart background protection immediately.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }

                // ==========================================
                // SECTION 1: PERSONAL PHOTO HEADER CARD
                // ==========================================
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("personal_photo_card"),
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 22.dp, bottom = 20.dp, start = 20.dp, end = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Personal Photo in a large modern rounded card (tap directly to change — no camera badge overlay)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(210.dp)
                                .shadow(
                                    elevation = 10.dp,
                                    shape = RoundedCornerShape(30.dp),
                                    clip = false
                                )
                                .clip(RoundedCornerShape(30.dp))
                                .clickable {
                                    com.example.MainActivity.suppressNextSelfRelock = true
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("edit_photo_button")
                        ) {
                            Card(
                                shape = RoundedCornerShape(30.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(
                                    3.dp,
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.tertiary
                                        )
                                    )
                                ),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                AsyncImage(
                                    model = photoModel,
                                    contentDescription = "Personal Photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(27.dp))
                                        .testTag("personal_photo_image")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // App Lock Title & Subtitle as requested
                        Text(
                            text = "🔒 App Lock",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Your privacy is protected",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // ==========================================
                // SECTION 2: APP LOCK OPTION (MASTER SWITCH)
                // ==========================================
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_lock_control_card"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isServiceActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isServiceActive) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isServiceActive) Icons.Default.Lock else Icons.Default.LockOpen,
                                    contentDescription = null,
                                    tint = if (isServiceActive) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "App Lock",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 17.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                if (isServiceActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                                else MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                                            )
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (isServiceActive) "ON" else "OFF",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = if (isServiceActive) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.error
                                            )
                                        )
                                    }
                                }
                                Text(
                                    text = "Protect your applications",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Large ON/OFF Switch with safety confirmation when turning OFF
                        Switch(
                            checked = isServiceActive,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    preferences.setServiceEnabled(true)
                                    if (hasCorePermissions) {
                                        AppMonitorService.start(context)
                                    } else {
                                        onNavigateToPermissions()
                                    }
                                } else {
                                    // Clearly warn before disabling protection
                                    showDisableProtectionConfirm = true
                                }
                            },
                            modifier = Modifier.testTag("app_lock_master_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.primary,
                                checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }

                // ==========================================
                // SECTION 3: ACTION BUTTONS (PART 20)
                // ==========================================
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { showEmergencyLockConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("lock_all_apps_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = Color.White
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LockReset,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "🔒 LOCK ALL APPS",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onNavigateToAddApps,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("btn_manage_apps"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "📱 Apps",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        OutlinedButton(
                            onClick = onNavigateToHistory,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("btn_security"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary)
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "🛡 Security",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        OutlinedButton(
                            onClick = onNavigateToSettings,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("btn_settings"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "⚙ Settings",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                // ==========================================
                // SECTION 4: SECURITY STATUS CARD
                // ==========================================
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("security_status_card"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp)
                    ) {
                        Text(
                            text = "SECURITY STATUS",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "$statusIndicator $statusLabel",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Text(
                                text = "Level: $securityLevel",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Row 1: Protected vs Unprotected Applications
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DashboardMetricChip(
                                label = "Protected Apps",
                                value = "$lockedAppsCount",
                                valueColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("metric_protected_apps"),
                                onClick = onNavigateToAddApps
                            )
                            DashboardMetricChip(
                                label = "Unprotected Apps",
                                value = "$unprotectedAppsCount",
                                valueColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("metric_unprotected_apps"),
                                onClick = onNavigateToAddApps
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Row 2: Monitoring Service, Fingerprint & Permissions Status
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val monitoringLabel = when {
                                !hasCorePermissions -> "Needs Permissions"
                                !isServiceActive -> "Paused"
                                isAccessibilityRunning -> "Running (Instant)"
                                isMonitorServiceRunning -> "Running (Usage)"
                                else -> "Standby"
                            }
                            DashboardMetricChip(
                                label = "Monitoring Service",
                                value = monitoringLabel,
                                valueColor = if (isServiceActive && hasCorePermissions && (isAccessibilityRunning || isMonitorServiceRunning)) {
                                    Color(0xFF10B981)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("metric_monitoring_status"),
                                onClick = onNavigateToPermissions
                            )
                            DashboardMetricChip(
                                label = "Fingerprint",
                                value = when {
                                    !isBiometricAvailable -> "Unavailable"
                                    isBiometricEnabled -> "Enabled"
                                    else -> "Disabled"
                                },
                                valueColor = if (biometricActive) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("metric_fingerprint_status"),
                                onClick = onNavigateToSettings
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        DashboardMetricChip(
                            label = "Permissions Status",
                            value = if (hasCorePermissions) {
                                "Granted (Overlay + ${if (hasAccessibility) "Accessibility" else "Usage Access"})"
                            } else {
                                val missing = buildList {
                                    if (!hasUsageAccess && !hasAccessibility) add("Usage Access")
                                    if (!hasOverlay) add("Overlay")
                                }.joinToString(" & ")
                                "Missing: $missing — Tap to fix"
                            },
                            valueColor = if (hasCorePermissions) Color(0xFF10B981) else MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("metric_permissions_status"),
                            onClick = onNavigateToPermissions
                        )
                    }
                }

                // ==========================================
                // RECENT SECURITY ACTIVITY CARD
                // ==========================================
                Card(
                    onClick = onNavigateToHistory,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recent_security_activity_card"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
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
                                .background(
                                    if (lastEvent != null) MaterialTheme.colorScheme.errorContainer
                                    else Color(0xFF10B981).copy(alpha = 0.15f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (lastEvent != null) Icons.Default.History else Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = if (lastEvent != null) MaterialTheme.colorScheme.error else Color(0xFF10B981),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Recent Security Activity",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = lastEvent?.let { evt ->
                                    "${evt.appName} • ${dateFormatter.format(Date(evt.timestamp))}"
                                } ?: "No unauthorized attempts or tamper alerts recorded",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // ==========================================
                // SECTION 5: PROTECTED APPS PREVIEW + SEARCH
                // ==========================================
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("protected_apps_preview_card"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Protected Apps",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            TextButton(
                                onClick = onNavigateToAddApps,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("view_all_apps_button")
                            ) {
                                Text(
                                    text = "View All →",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (lockedAppsList.isEmpty()) {
                            // Friendly empty state
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LockOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "No applications locked yet",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = onNavigateToAddApps,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Choose Apps to Lock")
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = dashboardSearchQuery,
                                onValueChange = { dashboardSearchQuery = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dashboard_search_input"),
                                placeholder = { Text("Search protected apps...") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = {
                                    if (dashboardSearchQuery.isNotEmpty()) {
                                        IconButton(onClick = { dashboardSearchQuery = "" }) {
                                            Icon(
                                                imageVector = Icons.Default.Clear,
                                                contentDescription = "Clear search",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            val previewApps = remember(lockedAppsList, dashboardSearchQuery) {
                                val filtered = if (dashboardSearchQuery.isBlank()) {
                                    lockedAppsList
                                } else {
                                    lockedAppsList.filter {
                                        it.appName.contains(dashboardSearchQuery, ignoreCase = true) ||
                                            it.packageName.contains(dashboardSearchQuery, ignoreCase = true)
                                    }
                                }
                                filtered.take(5)
                            }
                            if (previewApps.isEmpty()) {
                                Text(
                                    text = "No protected apps match \"$dashboardSearchQuery\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    previewApps.forEach { lockedApp ->
                                        ProtectedAppPreviewRow(
                                            lockedApp = lockedApp,
                                            context = context
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // ==========================================
                // PROTECTION SUITE & PROFILES
                // ==========================================
                Column {
                    Text(
                        text = "Security Profiles",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SecurityProfile.entries) { profile ->
                            FilterChip(
                                selected = activeProfile == profile,
                                onClick = {
                                    if (profile == SecurityProfile.MAXIMUM_SECURITY) {
                                        showMaxSecurityConfirm = true
                                    } else {
                                        coroutineScope.launch {
                                            repository.applySecurityProfile(profile)
                                        }
                                    }
                                },
                                label = { Text(profile.displayName) },
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "Protection Suite",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                DashboardNavTile(
                    title = "Choose Apps to Lock",
                    subtitle = "Manage protected apps & per-app lock timing",
                    icon = Icons.Default.Add,
                    onClick = onNavigateToAddApps,
                    tag = "tile_add_apps"
                )

                DashboardNavTile(
                    title = "Security History & Intruder Logs",
                    subtitle = "View failed attempts and front-camera snapshots ($failedAttemptsCount events)",
                    icon = Icons.Default.History,
                    onClick = onNavigateToHistory,
                    tag = "tile_history"
                )

                DashboardNavTile(
                    title = "Scheduled App Lock",
                    subtitle = "Automate lock times for bedtime or focus hours",
                    icon = Icons.Default.Schedule,
                    onClick = onNavigateToSchedules,
                    tag = "tile_schedules"
                )

                DashboardNavTile(
                    title = "Guest Mode",
                    subtitle = if (isGuestModeActive) "Active (Whitelist permitted)" else "Inactive",
                    icon = Icons.Default.Group,
                    onClick = onNavigateToGuestMode,
                    tag = "tile_guest_mode"
                )

                DashboardNavTile(
                    title = "Notification Privacy",
                    subtitle = "Redact private message previews on lock screen",
                    icon = Icons.Default.NotificationsActive,
                    onClick = onNavigateToNotificationPrivacy,
                    tag = "tile_notification_privacy"
                )

                DashboardNavTile(
                    title = "Lock Screen Studio",
                    subtitle = "${lockScreenConfig.preset.displayName} • Personal photos, per-app wallpapers & colors",
                    icon = Icons.Default.Wallpaper,
                    onClick = onNavigateToLockCustomization,
                    tag = "tile_lock_customization"
                )

                DashboardNavTile(
                    title = "Appearance",
                    subtitle = "App Theme: ${themeMode.displayName}",
                    icon = Icons.Default.DarkMode,
                    onClick = { showAppearanceDialog = true },
                    tag = "tile_appearance"
                )

                DashboardNavTile(
                    title = "About App Lock",
                    subtitle = "Version ${preferences.getAppVersion()} • Zero-cloud on-device protection",
                    icon = Icons.Default.Info,
                    onClick = { showAboutDialog = true },
                    tag = "tile_about"
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Confirmation dialog before turning OFF App Lock protection as required in Section 2
    if (showDisableProtectionConfirm) {
        AlertDialog(
            onDismissRequest = { showDisableProtectionConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text("Disable App Lock Protection?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Are you sure you want to turn off App Lock? Protected applications will no longer require authentication until you turn protection back on.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        preferences.setServiceEnabled(false)
                        AppMonitorService.stop(context)
                        showDisableProtectionConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Turn Off Protection")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisableProtectionConfirm = false }) {
                    Text("Cancel")
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Emergency Lock Confirmation Modal
    if (showEmergencyLockConfirm) {
        AlertDialog(
            onDismissRequest = { showEmergencyLockConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.LockReset,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text("Lock All Apps Now?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "This will immediately terminate all active authentication sessions and require authentication again for every protected application upon opening.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        AppSessionManager.relockAll()
                        showEmergencyLockConfirm = false
                        emergencyLockSuccessBanner = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Lock All Apps Immediately")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmergencyLockConfirm = false }) {
                    Text("Cancel")
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Maximum Security Confirmation Modal
    if (showMaxSecurityConfirm) {
        AlertDialog(
            onDismissRequest = { showMaxSecurityConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text("Enable Maximum Security?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Maximum Security mode locks all installed applications immediately, disables temporary unlock sessions (apps lock instantly on exit), and deactivates Guest Mode.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            repository.applySecurityProfile(SecurityProfile.MAXIMUM_SECURITY)
                            AppSessionManager.relockAll()
                            showMaxSecurityConfirm = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Enable Maximum Security")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMaxSecurityConfirm = false }) {
                    Text("Cancel")
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Quick Appearance (Theme Mode) Dialog
    if (showAppearanceDialog) {
        AlertDialog(
            onDismissRequest = { showAppearanceDialog = false },
            title = { Text("Appearance", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    preferences.setThemeMode(mode)
                                    showAppearanceDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = themeMode == mode,
                                onClick = {
                                    preferences.setThemeMode(mode)
                                    showAppearanceDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = mode.displayName,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAppearanceDialog = false }) { Text("Close") }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // About App Lock Dialog
    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text("About App Lock", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Version ${preferences.getAppVersion()}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "App Lock protects your personal applications with salted PBKDF2-HMAC-SHA256 hashing, Android Keystore encryption, real Android BiometricPrompt authentication, and smart one-time session locking.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "All credentials, schedules, and security logs remain strictly on your device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showAboutDialog = false }) { Text("OK") }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // In-App Automatic Update Notification Dialog (Scenario A or Scenario B)
    if (pendingUpdateResult?.manifest != null && pendingUpdateResult?.scenario != UpdateScenario.NONE) {
        UpdateNotificationDialog(
            manifest = pendingUpdateResult!!.manifest!!,
            scenario = pendingUpdateResult!!.scenario,
            preferences = preferences,
            onDismiss = { pendingUpdateResult = null },
            onUpdateComplete = {
                pendingUpdateResult = null
            }
        )
    }

    // Circular Profile Photo (DP) Cropper triggered from Dashboard camera button
    pendingDashboardDpUri?.let { uri ->
        com.example.ui.components.WallpaperCropDialog(
            sourceUri = uri,
            existingFilePath = null,
            targetKey = "dp",
            targetLabel = "Profile Picture (DP)",
            previousFilePath = lockScreenConfig.profilePhotoPath,
            isCircularCrop = true,
            onDismiss = { pendingDashboardDpUri = null },
            onApplied = { savedPath ->
                val updated = lockScreenConfig.copy(
                    profilePhotoPath = savedPath,
                    showProfilePhoto = true
                )
                preferences.saveLockScreenConfig(updated)
                preferences.setCustomPhotoPath(savedPath)
                pendingDashboardDpUri = null
            }
        )
    }
}

@Composable
private fun DashboardMetricChip(
    label: String,
    value: String,
    valueColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ProtectedAppPreviewRow(
    lockedApp: LockedAppEntity,
    context: Context
) {
    val pm = context.packageManager
    var appIconDrawable by remember { mutableStateOf<Drawable?>(null) }

    LaunchedEffect(lockedApp.packageName) {
        withContext(Dispatchers.IO) {
            try {
                appIconDrawable = pm.getApplicationIcon(lockedApp.packageName)
            } catch (_: Exception) {
                // Ignore missing package
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(
            drawable = appIconDrawable,
            contentDescription = lockedApp.appName,
            modifier = Modifier.size(34.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = lockedApp.appName,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(6.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "Locked",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun DashboardNavTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    tag: String
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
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
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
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
