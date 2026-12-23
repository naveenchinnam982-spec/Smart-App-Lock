package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.LockColorTarget
import com.example.data.model.LockScreenConfig
import com.example.data.repository.AppRepository
import com.example.security.SecurityManager
import com.example.ui.components.ColorPickerDialog
import com.example.ui.components.LockScreenView
import com.example.ui.components.WallpaperCropDialog
import com.example.utils.WallpaperStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class CropTargetKind {
    GLOBAL_WALLPAPER,
    PER_APP_WALLPAPER,
    PROFILE_DP
}

private data class CropRequest(
    val sourceUri: Uri?,
    val existingPath: String?,
    val kind: CropTargetKind,
    val targetPackage: String?,
    val targetLabel: String
)

private data class PickerRequest(
    val kind: CropTargetKind,
    val targetPackage: String?,
    val targetLabel: String
)

/**
 * Full Lock Screen Customization Studio allowing users to configure:
 * - Background Wallpapers (Global or Individual per-app) with 9:16 crop/zoom/pan, brightness, blur & dim
 * - Completely separate Circular Profile Picture (DP) with 1:1 circular crop, 5 frame styles & border colour
 * - 14 curated colour themes + 10 fine-grained HSV colour pickers
 * - Clock style, Date display, PIN keypad style, Glass transparency, Fingerprint style & Animation intensity
 * - Live mini preview, interactive full-screen preview, Apply, and Reset to Default.
 */
@Composable
fun LockScreenCustomizationScreen(
    repository: AppRepository,
    securityManager: SecurityManager,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val preferences = repository.preferences
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val savedConfig by preferences.lockScreenConfigFlow.collectAsState()
    val lockedApps by repository.lockedAppsFlow.collectAsState(initial = emptyList())
    val configuredPinLen = remember { securityManager.getConfiguredPinLength() }

    var draftConfig by remember { mutableStateOf(savedConfig) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0=Background, 1=Profile DP, 2=Colors, 3=Style
    var selectedPreviewPkg by rememberSaveable { mutableStateOf<String?>(null) }

    var appEntries by remember { mutableStateOf<List<AppWallpaperEntry>>(emptyList()) }
    var activeCropRequest by remember { mutableStateOf<CropRequest?>(null) }
    // Use rememberSaveable primitives so Activity recreation during Android Photo Picker never drops the target
    var pendingPickerKindName by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPickerPkg by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPickerLabel by rememberSaveable { mutableStateOf<String?>(null) }
    var activeColorTarget by remember { mutableStateOf<LockColorTarget?>(null) }
    var showFullScreenPreview by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(savedConfig.profilePhotoPath, savedConfig.globalWallpaperPath) {
        if (draftConfig.profilePhotoPath != savedConfig.profilePhotoPath ||
            draftConfig.globalWallpaperPath != savedConfig.globalWallpaperPath
        ) {
            draftConfig = draftConfig.copy(
                profilePhotoPath = savedConfig.profilePhotoPath,
                showProfilePhoto = savedConfig.showProfilePhoto,
                globalWallpaperPath = savedConfig.globalWallpaperPath
            )
        }
    }

    LaunchedEffect(lockedApps) {
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val lockedSet = lockedApps.map { it.packageName }.toSet()
            val featuredPackages = listOf(
                "com.whatsapp",
                "com.instagram.android",
                "com.google.android.apps.photos",
                "com.sec.android.gallery3d",
                "com.google.android.youtube",
                "com.android.chrome"
            )
            val entries = mutableListOf<AppWallpaperEntry>()
            val seen = mutableSetOf<String>()

            lockedApps.forEach { entity ->
                if (seen.add(entity.packageName)) {
                    val icon = try { pm.getApplicationIcon(entity.packageName) } catch (_: Exception) { null }
                    entries.add(AppWallpaperEntry(entity.packageName, entity.appName, icon, isLocked = true))
                }
            }
            featuredPackages.forEach { pkg ->
                if (seen.add(pkg)) {
                    try {
                        val appInfo = pm.getApplicationInfo(pkg, 0)
                        val name = pm.getApplicationLabel(appInfo).toString()
                        val icon = pm.getApplicationIcon(appInfo)
                        entries.add(AppWallpaperEntry(pkg, name, icon, isLocked = pkg in lockedSet))
                    } catch (_: Exception) {
                    }
                }
            }
            appEntries = entries
            if (selectedPreviewPkg == null && entries.isNotEmpty()) {
                selectedPreviewPkg = entries.first().packageName
            }
        }
    }

    // Real Android Photo Picker (Zero broad storage permissions — Play Policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val kindName = pendingPickerKindName
        val pkg = pendingPickerPkg
        val label = pendingPickerLabel
        pendingPickerKindName = null
        pendingPickerPkg = null
        pendingPickerLabel = null
        val kind = kindName?.let {
            runCatching { CropTargetKind.valueOf(it) }.getOrNull()
        }
        if (uri != null && kind != null) {
            activeCropRequest = CropRequest(
                sourceUri = uri,
                existingPath = null,
                kind = kind,
                targetPackage = pkg,
                targetLabel = label ?: if (kind == CropTargetKind.PROFILE_DP) "Circular Profile Picture (DP)" else "Background Wallpaper"
            )
        }
    }

    fun launchGlobalWallpaperPicker() {
        com.example.MainActivity.suppressNextSelfRelock = true
        pendingPickerKindName = CropTargetKind.GLOBAL_WALLPAPER.name
        pendingPickerPkg = null
        pendingPickerLabel = "Global Background Wallpaper"
        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    fun launchProfileDpPicker() {
        com.example.MainActivity.suppressNextSelfRelock = true
        pendingPickerKindName = CropTargetKind.PROFILE_DP.name
        pendingPickerPkg = null
        pendingPickerLabel = "Circular Profile Picture (DP)"
        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    val previewEntry = remember(selectedPreviewPkg, appEntries) {
        appEntries.firstOrNull { it.packageName == selectedPreviewPkg }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("customization_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Text(
                            text = "Lock Screen Studio",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        )
                        Text(
                            text = "Background, Profile DP, colours & glass keypad",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(
                    onClick = { showResetConfirm = true },
                    modifier = Modifier.testTag("customization_reset_icon_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = "Reset to Default"
                    )
                }
            }
        },
        bottomBar = {
            Surface(
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showFullScreenPreview = true },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("customization_preview_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Preview", fontWeight = FontWeight.SemiBold)
                    }

                    Button(
                        onClick = {
                            preferences.saveLockScreenConfig(draftConfig)
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Lock screen theme applied!")
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("customization_apply_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Apply", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Scaled Lock Screen Preview
            LiveLockPreviewCard(
                config = draftConfig,
                previewPackage = selectedPreviewPkg,
                previewAppName = previewEntry?.appName ?: "WhatsApp",
                previewAppIcon = previewEntry?.icon,
                pinDotCount = configuredPinLen,
                onOpenFullPreview = { showFullScreenPreview = true }
            )

            // 4 Studio Tabs: Background | Profile DP | Colors | Style
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StudioTabButton(
                    label = "Wallpaper",
                    icon = Icons.Default.Wallpaper,
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    tag = "studio_tab_wallpaper",
                    modifier = Modifier.weight(1f)
                )
                StudioTabButton(
                    label = "Profile DP",
                    icon = Icons.Default.AccountCircle,
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    tag = "studio_tab_profile_dp",
                    modifier = Modifier.weight(1f)
                )
                StudioTabButton(
                    label = "Colors",
                    icon = Icons.Default.Palette,
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    tag = "studio_tab_colors",
                    modifier = Modifier.weight(1f)
                )
                StudioTabButton(
                    label = "Style",
                    icon = Icons.Default.Tune,
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    tag = "studio_tab_appearance",
                    modifier = Modifier.weight(1f)
                )
            }

            when (selectedTab) {
                0 -> WallpaperCustomizationTab(
                    config = draftConfig,
                    appEntries = appEntries,
                    selectedPreviewPkg = selectedPreviewPkg,
                    onSelectPreviewPkg = { selectedPreviewPkg = it },
                    onModeChange = { mode ->
                        draftConfig = draftConfig.copy(wallpaperMode = mode)
                    },
                    onPickGlobalPhoto = { launchGlobalWallpaperPicker() },
                    onCropExistingGlobalPhoto = {
                        draftConfig.globalWallpaperPath?.let { path ->
                            activeCropRequest = CropRequest(
                                sourceUri = null,
                                existingPath = path,
                                kind = CropTargetKind.GLOBAL_WALLPAPER,
                                targetPackage = null,
                                targetLabel = "Global Background Wallpaper"
                            )
                        }
                    },
                    onRestoreDefaultWallpaper = {
                        // Only deletes wallpaper; never touches Profile DP
                        WallpaperStorageManager.deleteWallpaperFile(draftConfig.globalWallpaperPath)
                        draftConfig = draftConfig.copy(globalWallpaperPath = null)
                        preferences.saveLockScreenConfig(draftConfig)
                    },
                    onSelectDefaultWallpaper = { option ->
                        draftConfig = draftConfig.copy(
                            globalWallpaperPath = null,
                            defaultWallpaper = option
                        )
                    },
                    onPickAppPhoto = { entry ->
                        com.example.MainActivity.suppressNextSelfRelock = true
                        selectedPreviewPkg = entry.packageName
                        pendingPickerKindName = CropTargetKind.PER_APP_WALLPAPER.name
                        pendingPickerPkg = entry.packageName
                        pendingPickerLabel = "${entry.appName} Wallpaper"
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onResetAppPhoto = { pkg ->
                        val oldPath = draftConfig.perAppWallpapers[pkg]
                        WallpaperStorageManager.deleteWallpaperFile(oldPath)
                        val updatedMap = draftConfig.perAppWallpapers.toMutableMap().apply { remove(pkg) }
                        draftConfig = draftConfig.copy(perAppWallpapers = updatedMap)
                        preferences.saveLockScreenConfig(draftConfig)
                    },
                    onUpdateConfig = { draftConfig = it }
                )

                1 -> ProfileDpCustomizationTab(
                    config = draftConfig,
                    onPickProfilePhoto = { launchProfileDpPicker() },
                    onCropExistingProfilePhoto = {
                        draftConfig.profilePhotoPath?.let { path ->
                            activeCropRequest = CropRequest(
                                sourceUri = null,
                                existingPath = path,
                                kind = CropTargetKind.PROFILE_DP,
                                targetPackage = null,
                                targetLabel = "Circular Profile Picture (DP)"
                            )
                        }
                    },
                    onRemoveProfilePhoto = {
                        // Only deletes DP; never touches Background Wallpaper
                        WallpaperStorageManager.deleteWallpaperFile(draftConfig.profilePhotoPath)
                        draftConfig = draftConfig.copy(profilePhotoPath = null)
                        preferences.saveLockScreenConfig(draftConfig)
                        preferences.setCustomPhotoPath(null)
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Profile picture removed")
                        }
                    },
                    onOpenBorderColorPicker = {
                        activeColorTarget = LockColorTarget.DP_BORDER
                    },
                    onUpdateConfig = { draftConfig = it }
                )

                2 -> ColorsCustomizationTab(
                    config = draftConfig,
                    onSelectPreset = { preset ->
                        draftConfig = draftConfig.withPreset(preset, applyRecommendedWallpaper = true)
                    },
                    onOpenColorPicker = { target ->
                        activeColorTarget = target
                    }
                )

                3 -> AppearanceCustomizationTab(
                    config = draftConfig,
                    onUpdateConfig = { draftConfig = it }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Interactive Crop, Zoom & Pan Dialog (9:16 Wallpaper OR 1:1 Circular Profile DP)
    activeCropRequest?.let { req ->
        val isDp = req.kind == CropTargetKind.PROFILE_DP
        val prevPath = when (req.kind) {
            CropTargetKind.PROFILE_DP -> draftConfig.profilePhotoPath
            CropTargetKind.GLOBAL_WALLPAPER -> draftConfig.globalWallpaperPath
            CropTargetKind.PER_APP_WALLPAPER -> req.targetPackage?.let { draftConfig.perAppWallpapers[it] }
        }
        WallpaperCropDialog(
            sourceUri = req.sourceUri,
            existingFilePath = req.existingPath,
            targetKey = req.targetPackage ?: if (isDp) "dp" else "global",
            targetLabel = req.targetLabel,
            previousFilePath = prevPath,
            isCircularCrop = isDp,
            onDismiss = { activeCropRequest = null },
            onApplied = { savedPath ->
                draftConfig = when (req.kind) {
                    CropTargetKind.PROFILE_DP -> {
                        draftConfig.copy(profilePhotoPath = savedPath, showProfilePhoto = true)
                    }
                    CropTargetKind.GLOBAL_WALLPAPER -> {
                        draftConfig.copy(globalWallpaperPath = savedPath)
                    }
                    CropTargetKind.PER_APP_WALLPAPER -> {
                        val pkg = req.targetPackage
                        if (pkg != null) {
                            val updatedMap = draftConfig.perAppWallpapers.toMutableMap().apply {
                                put(pkg, savedPath)
                            }
                            draftConfig.copy(perAppWallpapers = updatedMap)
                        } else {
                            draftConfig
                        }
                    }
                }
                preferences.saveLockScreenConfig(draftConfig)
                if (req.kind == CropTargetKind.PROFILE_DP) {
                    preferences.setCustomPhotoPath(savedPath)
                }
                activeCropRequest = null
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(
                        if (isDp) "Profile picture saved!" else "Background wallpaper saved!"
                    )
                }
            }
        )
    }

    // Interactive HSV Color Picker Dialog
    activeColorTarget?.let { target ->
        ColorPickerDialog(
            title = target.displayName,
            initialArgb = draftConfig.getColorForTarget(target),
            allowAlpha = target == LockColorTarget.KEYPAD_BACKGROUND || target == LockColorTarget.KEYPAD_BORDER,
            onDismiss = { activeColorTarget = null },
            onColorSelected = { argb ->
                draftConfig = draftConfig.withColorForTarget(target, argb)
                activeColorTarget = null
            }
        )
    }

    // Full-Screen Interactive Lock Screen Preview Dialog
    if (showFullScreenPreview) {
        Dialog(
            onDismissRequest = { showFullScreenPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                LockScreenView(
                    targetPkg = selectedPreviewPkg,
                    repository = repository,
                    securityManager = securityManager,
                    preferences = preferences,
                    perAppBiometricEnabled = true,
                    isBiometricAuthenticating = false,
                    externalFeedback = null,
                    onClearExternalFeedback = {},
                    onSuccessUnlock = { showFullScreenPreview = false },
                    onTriggerBiometric = {},
                    onAutoBiometricReady = {},
                    onFailedAttempt = {},
                    onBackPressed = { showFullScreenPreview = false },
                    configOverride = draftConfig,
                    isPreviewMode = true,
                    previewAppName = previewEntry?.appName ?: "WhatsApp",
                    onEditProfilePhotoClick = null,
                    onChooseBackgroundClick = null
                )

                Surface(
                    onClick = { showFullScreenPreview = false },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                        .testTag("close_fullscreen_preview_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Preview",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Exit Preview",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    // Reset to Default Confirmation
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            shape = RoundedCornerShape(22.dp),
            icon = {
                Icon(
                    imageVector = Icons.Default.RestartAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Reset Lock Screen Theme?", fontWeight = FontWeight.Bold) },
            text = {
                Text("This restores the default Aurora Twilight colourful theme, removes your custom background wallpapers and profile picture, and resets all colour and motion settings.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        WallpaperStorageManager.deleteAllMedia(context)
                        preferences.resetLockScreenConfig()
                        preferences.setCustomPhotoPath(null)
                        draftConfig = LockScreenConfig.DEFAULT
                        showResetConfirm = false
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Restored default lock screen theme")
                        }
                    },
                    modifier = Modifier.testTag("confirm_reset_theme_button")
                ) {
                    Text("Reset to Default")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StudioTabButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = modifier
            .height(48.dp)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.5.sp
                ),
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
