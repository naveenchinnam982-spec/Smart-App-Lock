package com.example.ui.screens

import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.filled.Shield
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.AnimationIntensity
import com.example.data.model.DefaultWallpaperOption
import com.example.data.model.DpFrameStyle
import com.example.data.model.FingerprintStyle
import com.example.data.model.KeypadStyle
import com.example.data.model.LockColorTarget
import com.example.data.model.LockScreenConfig
import com.example.data.model.LockThemePreset
import com.example.data.model.WallpaperMode
import com.example.ui.components.AppIcon
import com.example.ui.components.CircularProfileAvatar
import com.example.ui.components.LockWallpaperBackdrop
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import java.io.File

data class AppWallpaperEntry(
    val packageName: String,
    val appName: String,
    val icon: Drawable?,
    val isLocked: Boolean
)

/**
 * Compact live phone mockup previewing the exact LockScreenConfig in real time,
 * including background wallpaper, separate circular DP, PIN dots, glass keypad, and fingerprint.
 */
@Composable
fun LiveLockPreviewCard(
    config: LockScreenConfig,
    previewPackage: String?,
    previewAppName: String,
    previewAppIcon: Drawable?,
    pinDotCount: Int = 4,
    onOpenFullPreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLight = remember(config, previewPackage) { config.isLightBackdrop(previewPackage) }
    val textColor = Color(config.textColor)
    val accentColor = Color(config.accentColor)
    val indicatorColor = Color(config.pinIndicatorColor)
    val keypadBg = Color(config.keypadBackgroundColor)
    val keypadBorder = Color(config.keypadBorderColor)
    val fpColor = Color(config.fingerprintColor)

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(204.dp)
                .aspectRatio(9f / 18f)
                .clip(RoundedCornerShape(30.dp))
                .border(
                    BorderStroke(2.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    RoundedCornerShape(30.dp)
                )
                .clickable(onClick = onOpenFullPreview)
                .testTag("customization_live_preview_card")
        ) {
            LockWallpaperBackdrop(
                config = config,
                targetPackage = previewPackage,
                modifier = Modifier.fillMaxSize()
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Single Clean App Pill
                Surface(
                    shape = CircleShape,
                    color = if (isLight) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.24f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (previewAppIcon != null) {
                            AppIcon(
                                drawable = previewAppIcon,
                                contentDescription = previewAppName,
                                modifier = Modifier.size(12.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                        Text(
                            text = previewAppName,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Mini Circular Personal DP & PIN Dots
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (config.showProfilePhoto) {
                        CircularProfileAvatar(
                            config = config,
                            size = 74.dp,
                            isLightBackdrop = isLight,
                            showEditBadge = false
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        repeat(pinDotCount.coerceIn(4, 6)) { idx ->
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (idx < 2) indicatorColor else Color.White.copy(alpha = 0.25f))
                                    .border(0.6.dp, if (idx < 2) indicatorColor else Color.White.copy(alpha = 0.4f), CircleShape)
                            )
                        }
                    }
                }

                // Mini Glass Keypad
                val miniShape = when (config.keypadStyle) {
                    KeypadStyle.GLASS_CIRCLE, KeypadStyle.OUTLINED_MINIMAL -> CircleShape
                    KeypadStyle.FROSTED_ROUNDED -> RoundedCornerShape(8.dp)
                    KeypadStyle.SOLID_ELEVATED -> RoundedCornerShape(6.dp)
                }
                val glassAlpha = config.glassTransparency.coerceIn(0.05f, 0.55f)
                val miniFill = when (config.keypadStyle) {
                    KeypadStyle.OUTLINED_MINIMAL -> Color.Transparent
                    KeypadStyle.SOLID_ELEVATED -> keypadBg.copy(alpha = 0.85f)
                    else -> keypadBg.copy(alpha = glassAlpha)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val miniRows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
                    miniRows.forEach { r ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            r.forEach { d ->
                                Box(
                                    modifier = Modifier
                                        .size(23.dp)
                                        .clip(miniShape)
                                        .background(miniFill)
                                        .border(0.7.dp, keypadBorder, miniShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = d,
                                        fontSize = 9.5.sp,
                                        fontFamily = OutfitFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        color = textColor
                                    )
                                }
                            }
                        }
                    }
                }

                // Clean Minimal Fingerprint Circle
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(fpColor.copy(alpha = 0.16f))
                        .border(0.8.dp, fpColor.copy(alpha = 0.65f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Fingerprint,
                        contentDescription = null,
                        tint = fpColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Tap to Preview Badge
            Surface(
                shape = RoundedCornerShape(topStart = 10.dp, bottomEnd = 10.dp),
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                Text(
                    text = "LIVE",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = Color(0xFFE6C068),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun WallpaperCustomizationTab(
    config: LockScreenConfig,
    appEntries: List<AppWallpaperEntry>,
    selectedPreviewPkg: String?,
    onSelectPreviewPkg: (String?) -> Unit,
    onModeChange: (WallpaperMode) -> Unit,
    onPickGlobalPhoto: () -> Unit,
    onCropExistingGlobalPhoto: () -> Unit,
    onRestoreDefaultWallpaper: () -> Unit,
    onSelectDefaultWallpaper: (DefaultWallpaperOption) -> Unit,
    onPickAppPhoto: (AppWallpaperEntry) -> Unit,
    onResetAppPhoto: (String) -> Unit,
    onUpdateConfig: (LockScreenConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Mode Switcher: Global vs Individual
        Text(
            text = "Background Mode",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            WallpaperMode.entries.forEach { mode ->
                val selected = config.wallpaperMode == mode
                Surface(
                    onClick = { onModeChange(mode) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wallpaper_mode_${mode.name.lowercase()}"),
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (mode == WallpaperMode.GLOBAL) "Global" else "Per-App",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (mode == WallpaperMode.GLOBAL) "One wallpaper for all apps" else "Custom photo per app",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
            }
        }

        // Personal Background Wallpaper Actions (strictly independent of DP)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Background Wallpaper",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = if (!config.globalWallpaperPath.isNullOrBlank() && File(config.globalWallpaperPath).exists()) {
                                "Personal wallpaper active • Separate from Profile DP"
                            } else {
                                "Pick JPG, PNG, or WebP from your Gallery"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val globalFile = remember(config.globalWallpaperPath) {
                        config.globalWallpaperPath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
                    }
                    if (globalFile != null) {
                        val thumbContext = LocalContext.current
                        val thumbRequest = remember(globalFile.absolutePath, globalFile.lastModified()) {
                            ImageRequest.Builder(thumbContext)
                                .data(globalFile)
                                .memoryCacheKey("${globalFile.absolutePath}_${globalFile.lastModified()}")
                                .diskCacheKey("${globalFile.absolutePath}_${globalFile.lastModified()}")
                                .crossfade(true)
                                .build()
                        }
                        AsyncImage(
                            model = thumbRequest,
                            contentDescription = "Active personal wallpaper",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPickGlobalPhoto,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("choose_personal_photo_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (config.globalWallpaperPath != null) "Replace Wallpaper" else "Choose Background",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    if (!config.globalWallpaperPath.isNullOrBlank() && File(config.globalWallpaperPath).exists()) {
                        OutlinedButton(
                            onClick = onCropExistingGlobalPhoto,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("recrop_global_photo_button"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Crop,
                                contentDescription = "Crop & Position",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (config.globalWallpaperPath != null) {
                    TextButton(
                        onClick = onRestoreDefaultWallpaper,
                        modifier = Modifier.testTag("restore_default_wallpaper_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore Default Wallpaper")
                    }
                }
            }
        }

        // Background Lighting, Blur & Dim Sliders
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Background Tone & Blur",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Background Brightness", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text("${(config.backgroundBrightness * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = config.backgroundBrightness,
                    onValueChange = { onUpdateConfig(config.copy(backgroundBrightness = it)) },
                    valueRange = 0.45f..1.45f,
                    modifier = Modifier.testTag("background_brightness_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Background Blur", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text("${config.blurRadiusDp.toInt()} dp", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = config.blurRadiusDp,
                    onValueChange = { onUpdateConfig(config.copy(blurRadiusDp = it)) },
                    valueRange = 0f..24f,
                    modifier = Modifier.testTag("background_blur_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Dark Scrim Overlay", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text("${(config.overlayDimAlpha * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = config.overlayDimAlpha,
                    onValueChange = { onUpdateConfig(config.copy(overlayDimAlpha = it)) },
                    valueRange = 0f..0.75f,
                    modifier = Modifier.testTag("background_dim_slider")
                )
            }
        }

        // Default Bundled Wallpapers Carousel
        Text(
            text = "Luxury Default Wallpapers",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(DefaultWallpaperOption.entries) { option ->
                val isSelected = config.globalWallpaperPath == null && config.defaultWallpaper == option
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(86.dp)
                        .clickable { onSelectDefaultWallpaper(option) }
                        .testTag("default_wallpaper_${option.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 86.dp, height = 124.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(
                                BorderStroke(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                RoundedCornerShape(16.dp)
                            )
                            .background(Color(config.backgroundColor)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (option.drawableRes != null) {
                            Image(
                                painter = painterResource(id = option.drawableRes),
                                contentDescription = option.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = option.displayName,
                                tint = Color(config.accentColor),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = option.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Individual Per-App Wallpapers Section
        if (config.wallpaperMode == WallpaperMode.INDIVIDUAL) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Individual App Wallpapers",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = "Tap any app to assign its own unique lock wallpaper. Apps without a custom photo automatically use your Global wallpaper.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (appEntries.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Lock apps from the Apps tab to customize individual wallpapers for WhatsApp, Instagram, Gallery, YouTube, Chrome, and more.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    appEntries.forEach { entry ->
                        val customPath = config.perAppWallpapers[entry.packageName]
                        val hasCustom = !customPath.isNullOrBlank() && File(customPath).exists()
                        val isPreviewing = selectedPreviewPkg == entry.packageName

                        Surface(
                            onClick = { onSelectPreviewPkg(entry.packageName) },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isPreviewing) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = BorderStroke(
                                width = if (isPreviewing) 1.5.dp else 1.dp,
                                color = if (isPreviewing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("per_app_wallpaper_row_${entry.packageName}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppIcon(
                                    drawable = entry.icon,
                                    contentDescription = entry.appName,
                                    modifier = Modifier.size(38.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.appName,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (hasCustom) "Custom photo set" else "Using global wallpaper",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hasCustom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (hasCustom) {
                                    val appThumbFile = File(customPath!!)
                                    val thumbContext = LocalContext.current
                                    val appThumbRequest = remember(appThumbFile.absolutePath, appThumbFile.lastModified()) {
                                        ImageRequest.Builder(thumbContext)
                                            .data(appThumbFile)
                                            .memoryCacheKey("${appThumbFile.absolutePath}_${appThumbFile.lastModified()}")
                                            .diskCacheKey("${appThumbFile.absolutePath}_${appThumbFile.lastModified()}")
                                            .crossfade(true)
                                            .build()
                                    }
                                    AsyncImage(
                                        model = appThumbRequest,
                                        contentDescription = "${entry.appName} wallpaper",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    TextButton(
                                        onClick = { onResetAppPhoto(entry.packageName) },
                                        contentPadding = PaddingValues(horizontal = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Reset ${entry.appName} wallpaper",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = { onPickAppPhoto(entry) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Text(
                                        text = if (hasCustom) "Change" else "Set Photo",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dedicated, strictly independent Circular Profile Picture (DP) Studio Tab.
 * Selecting, cropping, replacing, or removing the DP never alters the Background Wallpaper.
 */
@Composable
fun ProfileDpCustomizationTab(
    config: LockScreenConfig,
    onPickProfilePhoto: () -> Unit,
    onCropExistingProfilePhoto: () -> Unit,
    onRemoveProfilePhoto: () -> Unit,
    onOpenBorderColorPicker: () -> Unit,
    onUpdateConfig: (LockScreenConfig) -> Unit
) {
    val hasCustomDp = remember(config.profilePhotoPath) { config.resolveProfilePhotoFile() != null }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProfileAvatar(
                    config = config,
                    size = 148.dp,
                    isLightBackdrop = false,
                    showEditBadge = false,
                    onEditClick = onPickProfilePhoto
                )

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Personal Profile Picture (DP)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (hasCustomDp) {
                            "Stored independently in private local storage • Never replaces wallpaper"
                        } else {
                            "Choose a separate circular photo for the center of your lock screen"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPickProfilePhoto,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("choose_profile_dp_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (hasCustomDp) "Replace DP" else "Choose Profile Photo",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    if (hasCustomDp) {
                        OutlinedButton(
                            onClick = onCropExistingProfilePhoto,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("recrop_profile_dp_button"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Crop,
                                contentDescription = "Crop & Reposition DP",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (hasCustomDp) {
                    TextButton(
                        onClick = onRemoveProfilePhoto,
                        modifier = Modifier.testTag("remove_profile_dp_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Remove Profile Picture")
                    }
                }
            }
        }

        AppearanceToggleRow(
            title = "Show Profile Picture on Lock Screen",
            subtitle = "Display circular DP above the PIN dots",
            checked = config.showProfilePhoto,
            onCheckedChange = { onUpdateConfig(config.copy(showProfilePhoto = it)) }
        )

        // Frame Style Chips
        Text(
            text = "Circular Frame Style",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(DpFrameStyle.entries) { style ->
                FilterChip(
                    selected = config.dpFrameStyle == style,
                    onClick = { onUpdateConfig(config.copy(dpFrameStyle = style)) },
                    label = { Text(style.displayName) },
                    modifier = Modifier.testTag("dp_frame_style_${style.name.lowercase()}")
                )
            }
        }

        // Direct Frame Border Color Picker Shortcut
        Surface(
            onClick = onOpenBorderColorPicker,
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dp_border_color_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(config.dpBorderColor))
                        .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Profile Frame Border Colour",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = "Customize the circular ring and soft glow tint",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = String.format("#%06X", config.dpBorderColor.toInt() and 0x00FFFFFF),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun ColorsCustomizationTab(
    config: LockScreenConfig,
    onSelectPreset: (LockThemePreset) -> Unit,
    onOpenColorPicker: (LockColorTarget) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Premium Colour Themes",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        )

        val presetRows = remember { LockThemePreset.entries.chunked(2) }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            presetRows.forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowPresets.forEach { preset ->
                        val isSelected = config.preset == preset
                        Surface(
                            onClick = { onSelectPreset(preset) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("color_preset_${preset.name.lowercase()}"),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) Color(preset.accentColor) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(preset.backgroundColor))
                                        .border(2.dp, Color(preset.accentColor), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = Color(preset.accentColor),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(Color(preset.accentColor))
                                        )
                                    }
                                }
                                Text(
                                    text = preset.displayName,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (rowPresets.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Fine-Tune Individual Colours",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LockColorTarget.entries
                .filterNot { it == LockColorTarget.CLOCK }
                .forEach { target ->
                val currentArgb = config.getColorForTarget(target)
                Surface(
                    onClick = { onOpenColorPicker(target) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("color_slot_${target.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(currentArgb))
                                .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = target.displayName,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = target.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = String.format("#%06X", currentArgb.toInt() and 0x00FFFFFF),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AppearanceCustomizationTab(
    config: LockScreenConfig,
    onUpdateConfig: (LockScreenConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // PIN Keypad Style & Glass Transparency
        Text(
            text = "PIN Keypad & Glass Surface",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(KeypadStyle.entries) { style ->
                FilterChip(
                    selected = config.keypadStyle == style,
                    onClick = { onUpdateConfig(config.copy(keypadStyle = style)) },
                    label = { Text(style.displayName) },
                    modifier = Modifier.testTag("keypad_style_${style.name.lowercase()}")
                )
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Glass Transparency", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text("${(config.glassTransparency * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = config.glassTransparency,
                    onValueChange = { onUpdateConfig(config.copy(glassTransparency = it)) },
                    valueRange = 0.05f..0.55f,
                    modifier = Modifier.testTag("glass_transparency_slider")
                )
            }
        }

        // Fingerprint Style
        Text(
            text = "Fingerprint Style",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(FingerprintStyle.entries) { style ->
                FilterChip(
                    selected = config.fingerprintStyle == style,
                    onClick = { onUpdateConfig(config.copy(fingerprintStyle = style)) },
                    label = { Text(style.displayName) },
                    modifier = Modifier.testTag("fingerprint_style_${style.name.lowercase()}")
                )
            }
        }

        // Animation Intensity
        Text(
            text = "Motion & Animation Intensity",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimationIntensity.entries.forEach { intensity ->
                FilterChip(
                    selected = config.animationIntensity == intensity,
                    onClick = {
                        onUpdateConfig(
                            config.copy(
                                animationIntensity = intensity,
                                animationsEnabled = intensity != AnimationIntensity.OFF
                            )
                        )
                    },
                    label = { Text(intensity.displayName) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("animation_intensity_${intensity.name.lowercase()}")
                )
            }
        }

        AppearanceToggleRow(
            title = "Cinematic Gradient Vignette",
            subtitle = "Soft top and bottom shadow for crisp profile photo and keypad contrast",
            checked = config.gradientOverlayEnabled,
            onCheckedChange = { onUpdateConfig(config.copy(gradientOverlayEnabled = it)) }
        )
    }
}

@Composable
private fun AppearanceToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
