package com.example.ui.components

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import com.example.data.model.DpFrameStyle
import com.example.data.model.FingerprintStyle
import com.example.data.model.KeypadStyle
import com.example.data.model.LockScreenConfig
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.utils.WallpaperStorageManager
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class BiometricVisualState {
    IDLE,
    SCANNING,
    SUCCESS,
    ERROR
}

/**
 * Full-bleed edge-to-edge lock screen background supporting:
 * - Personal cropped photos (global or per-app) with instant cache lookup + Coil fallback
 * - Bundled default artworks & custom preset color gradients
 * - Background brightness scaling, blur intensity, dark overlay scrim, cinematic vignette
 * - Subtle battery-friendly parallax motion modulated by [LockScreenConfig.animationIntensity]
 */
@Composable
fun LockWallpaperBackdrop(
    config: LockScreenConfig,
    targetPackage: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeFile = remember(config.wallpaperMode, config.globalWallpaperPath, config.perAppWallpapers, targetPackage) {
        config.resolveActiveWallpaperFile(targetPackage)
    }
    var loadedBitmap by remember(activeFile?.absolutePath) {
        mutableStateOf(WallpaperStorageManager.getCachedBitmap(activeFile?.absolutePath))
    }

    LaunchedEffect(activeFile?.absolutePath) {
        loadedBitmap = if (activeFile != null) {
            WallpaperStorageManager.loadSavedWallpaper(activeFile.absolutePath)
        } else {
            null
        }
    }

    val baseBg = Color(config.backgroundColor)
    val accent = Color(config.accentColor)
    val isLightSolid = config.isLightBackdrop(targetPackage)
    val animEnabled = config.effectiveAnimationsEnabled()
    val animMult = config.animationIntensity.multiplier

    val blurModifier = if (config.blurRadiusDp > 0.5f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(config.blurRadiusDp.dp)
    } else {
        Modifier
    }

    val brightness = config.backgroundBrightness.coerceIn(0.45f, 1.45f)
    val brightnessFilter = remember(brightness) {
        if (kotlin.math.abs(brightness - 1f) < 0.02f) {
            null
        } else {
            val matrix = ColorMatrix().apply {
                setToScale(brightness, brightness, brightness, 1f)
            }
            ColorFilter.colorMatrix(matrix)
        }
    }

    val ambientTransition = rememberInfiniteTransition(label = "lock_bg_ambient")
    val ambientPhase by ambientTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ambient_phase"
    )
    val effectiveShift = if (animEnabled) ((sin(ambientPhase.toDouble()).toFloat() + 1f) * 0.5f) else 0.35f
    val parallaxX = if (animEnabled) sin(ambientPhase.toDouble()).toFloat() * 9f * animMult else 0f
    val parallaxY = if (animEnabled) cos(ambientPhase.toDouble()).toFloat() * 7f * animMult else 0f
    val parallaxScale = if (animEnabled) 1f + (0.035f * animMult) else 1f

    val isAuroraDefault = activeFile == null &&
        config.preset == com.example.data.model.LockThemePreset.AMOLED_GOLD &&
        (config.defaultWallpaper == com.example.data.model.DefaultWallpaperOption.THEME_GRADIENT ||
            config.defaultWallpaper == com.example.data.model.DefaultWallpaperOption.OBSIDIAN_GOLD)
    val useColorMesh = activeFile == null && (config.defaultWallpaper.drawableRes == null || isAuroraDefault)

    val wallpaperKey = activeFile?.absolutePath ?: if (useColorMesh) "AURORA_MESH_${config.preset.name}" else config.defaultWallpaper.name

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (isAuroraDefault) Color(0xFF14183D) else baseBg)
    ) {
        Crossfade(
            targetState = Triple(wallpaperKey, loadedBitmap, activeFile),
            animationSpec = tween(durationMillis = if (animEnabled) 320 else 0),
            label = "wallpaper_crossfade"
        ) { (_, bitmap, file) ->
            when {
                bitmap != null -> {
                    val imgBmp = remember(bitmap) { bitmap.asImageBitmap() }
                    Image(
                        bitmap = imgBmp,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = brightnessFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = parallaxScale,
                                scaleY = parallaxScale,
                                translationX = parallaxX,
                                translationY = parallaxY
                            )
                            .then(blurModifier)
                    )
                }
                file != null -> {
                    val request = remember(file.absolutePath, file.lastModified()) {
                        ImageRequest.Builder(context)
                            .data(file)
                            .memoryCacheKey("${file.absolutePath}_${file.lastModified()}")
                            .diskCacheKey("${file.absolutePath}_${file.lastModified()}")
                            .build()
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = brightnessFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = parallaxScale,
                                scaleY = parallaxScale,
                                translationX = parallaxX,
                                translationY = parallaxY
                            )
                            .then(blurModifier)
                    )
                }
                !useColorMesh && config.defaultWallpaper.drawableRes != null -> {
                    Image(
                        painter = painterResource(id = config.defaultWallpaper.drawableRes),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = brightnessFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = parallaxScale,
                                scaleY = parallaxScale,
                                translationX = parallaxX,
                                translationY = parallaxY
                            )
                            .then(blurModifier)
                    )
                }
                else -> {
                    // Lush, luminous multi-bloom Aurora Color Mesh (rich, serene, comfortable on eyes)
                    val topColor = if (isAuroraDefault) Color(0xFF131A45) else baseBg
                    val midColor = if (isAuroraDefault) Color(0xFF281B59) else Color(
                        red = (baseBg.red * 0.72f + accent.red * 0.28f).coerceIn(0f, 1f),
                        green = (baseBg.green * 0.72f + accent.green * 0.28f).coerceIn(0f, 1f),
                        blue = (baseBg.blue * 0.72f + accent.blue * 0.28f).coerceIn(0f, 1f),
                        alpha = 1f
                    )
                    val bottomColor = if (isAuroraDefault) Color(0xFF0E2A47) else Color(
                        red = (baseBg.red * 0.80f + Color(config.buttonColor).red * 0.20f).coerceIn(0f, 1f),
                        green = (baseBg.green * 0.80f + Color(config.buttonColor).green * 0.20f).coerceIn(0f, 1f),
                        blue = (baseBg.blue * 0.80f + Color(config.buttonColor).blue * 0.20f).coerceIn(0f, 1f),
                        alpha = 1f
                    )
                    val bloom1 = if (isAuroraDefault) Color(0xFF8B5CF6) else accent
                    val bloom2 = if (isAuroraDefault) Color(0xFFEC4899) else Color(config.buttonColor)
                    val bloom3 = if (isAuroraDefault) Color(0xFF38BDF8) else Color(config.pinIndicatorColor)
                    val bloom4 = if (isAuroraDefault) Color(0xFF6366F1) else accent

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = if (isLightSolid) {
                                    listOf(Color(0xFFF8FAFF), Color(0xFFEEF2FF), Color(0xFFF5F3FF))
                                } else {
                                    listOf(topColor, midColor, bottomColor)
                                }
                            )
                        )
                        // Bloom 1: Top-left Radiant Violet / Primary Accent
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    bloom1.copy(alpha = if (isLightSolid) 0.20f else 0.44f),
                                    bloom1.copy(alpha = if (isLightSolid) 0.06f else 0.14f),
                                    Color.Transparent
                                ),
                                center = Offset(
                                    size.width * (0.14f + 0.18f * effectiveShift),
                                    size.height * (0.12f + 0.06f * effectiveShift)
                                ),
                                radius = size.width * 0.95f
                            )
                        )
                        // Bloom 2: Upper-right Warm Rose / Secondary Hue
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    bloom2.copy(alpha = if (isLightSolid) 0.16f else 0.34f),
                                    bloom2.copy(alpha = if (isLightSolid) 0.05f else 0.10f),
                                    Color.Transparent
                                ),
                                center = Offset(
                                    size.width * (0.90f - 0.16f * effectiveShift),
                                    size.height * (0.28f - 0.05f * effectiveShift)
                                ),
                                radius = size.width * 0.85f
                            )
                        )
                        // Bloom 3: Mid-left Luminous Sky Aqua
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    bloom3.copy(alpha = if (isLightSolid) 0.14f else 0.30f),
                                    Color.Transparent
                                ),
                                center = Offset(
                                    size.width * (0.16f + 0.12f * effectiveShift),
                                    size.height * (0.64f + 0.06f * effectiveShift)
                                ),
                                radius = size.width * 0.82f
                            )
                        )
                        // Bloom 4: Bottom-right Deep Periwinkle Glow
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    bloom4.copy(alpha = if (isLightSolid) 0.14f else 0.36f),
                                    Color.Transparent
                                ),
                                center = Offset(
                                    size.width * (0.84f - 0.18f * effectiveShift),
                                    size.height * 0.90f
                                ),
                                radius = size.width * 0.90f
                            )
                        )
                    }
                }
            }
        }

        // Pre-API 31 soft frosted veil when user enables blur on older Android versions
        val preSBlurVeil = if (config.blurRadiusDp > 0.5f && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            (config.blurRadiusDp / 24f) * 0.24f
        } else {
            0f
        }

        // Configurable scrim only over photos / bundled art so the Aurora Color Mesh stays pure & vibrant
        val totalScrimAlpha = if (useColorMesh) {
            preSBlurVeil.coerceIn(0f, 0.35f)
        } else {
            (config.overlayDimAlpha + preSBlurVeil).coerceIn(0f, 0.78f)
        }
        if (totalScrimAlpha > 0.01f && !isLightSolid) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = totalScrimAlpha))
            )
        }

        // Gentle atmospheric edge polish (never crushes background colors into harsh black)
        if (config.gradientOverlayEnabled && !isLightSolid) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color(0xFF0A0D24).copy(alpha = if (useColorMesh) 0.14f else 0.30f),
                                0.35f to Color.Transparent,
                                0.72f to Color.Transparent,
                                1.0f to Color(0xFF090C1E).copy(alpha = if (useColorMesh) 0.24f else 0.42f)
                            )
                        )
                    )
            )
        }
    }
}

/**
 * Circular Personal Profile Picture (DP) — completely independent from the Background Wallpaper.
 * Loads synchronously from cache on frame 1 with async disk load + Coil fallback so uploaded
 * profile photos ALWAYS display reliably with zero flicker.
 */
@Composable
fun CircularProfileAvatar(
    config: LockScreenConfig,
    size: Dp,
    isLightBackdrop: Boolean,
    showEditBadge: Boolean = false,
    onEditClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dpFile = remember(config.profilePhotoPath) { config.resolveProfilePhotoFile() }
    var dpBitmap by remember(dpFile?.absolutePath) {
        mutableStateOf(WallpaperStorageManager.getCachedBitmap(dpFile?.absolutePath))
    }

    LaunchedEffect(dpFile?.absolutePath) {
        dpBitmap = if (dpFile != null) {
            WallpaperStorageManager.loadSavedWallpaper(dpFile.absolutePath)
        } else {
            null
        }
    }

    val borderColor = Color(config.dpBorderColor)
    val accentColor = Color(config.accentColor)
    val animEnabled = config.effectiveAnimationsEnabled()

    val glowTransition = rememberInfiniteTransition(label = "dp_glow")
    val glowPulse by glowTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dp_glow_pulse"
    )
    val effectiveGlow = if (animEnabled) glowPulse else 0.45f

    val outerSize = size + 12.dp

    Box(
        modifier = modifier
            .size(outerSize)
            .let { base ->
                if (onEditClick != null) {
                    base.clickable(
                        onClick = onEditClick,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = false, color = borderColor)
                    )
                } else {
                    base
                }
            }
            .testTag("lock_profile_dp_container"),
        contentAlignment = Alignment.Center
    ) {
        when (config.dpFrameStyle) {
            DpFrameStyle.GLOW_RING -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = this.size.minDimension / 2f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                borderColor.copy(alpha = 0.48f * effectiveGlow),
                                borderColor.copy(alpha = 0.14f * effectiveGlow),
                                Color.Transparent
                            ),
                            radius = r
                        )
                    )
                }
            }
            DpFrameStyle.DOUBLE_BORDER -> {
                Box(
                    modifier = Modifier
                        .size(size + 8.dp)
                        .clip(CircleShape)
                        .border(BorderStroke(1.2.dp, borderColor.copy(alpha = 0.65f)), CircleShape)
                )
            }
            DpFrameStyle.SOFT_SHADOW -> {
                Box(
                    modifier = Modifier
                        .size(size + 8.dp)
                        .clip(CircleShape)
                        .background(
                            if (isLightBackdrop) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.16f)
                        )
                        .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)), CircleShape)
                )
            }
            DpFrameStyle.MINIMAL_RING, DpFrameStyle.NONE -> Unit
        }

        val ringBorder = when (config.dpFrameStyle) {
            DpFrameStyle.GLOW_RING -> BorderStroke(2.4.dp, borderColor)
            DpFrameStyle.DOUBLE_BORDER -> BorderStroke(2.dp, borderColor)
            DpFrameStyle.MINIMAL_RING -> BorderStroke(1.3.dp, borderColor.copy(alpha = 0.85f))
            DpFrameStyle.SOFT_SHADOW -> BorderStroke(1.5.dp, borderColor.copy(alpha = 0.72f))
            DpFrameStyle.NONE -> null
        }

        Box(
            modifier = Modifier
                .size(size)
                .shadow(
                    elevation = if (config.dpFrameStyle == DpFrameStyle.NONE) 4.dp else 10.dp,
                    shape = CircleShape,
                    spotColor = borderColor,
                    ambientColor = borderColor
                )
                .clip(CircleShape)
                .background(
                    if (isLightBackdrop) {
                        Color.Black.copy(alpha = 0.08f)
                    } else {
                        Color.White.copy(alpha = 0.13f)
                    }
                )
                .let { m -> if (ringBorder != null) m.border(ringBorder, CircleShape) else m },
            contentAlignment = Alignment.Center
        ) {
            Crossfade(
                targetState = Pair(dpBitmap, dpFile),
                animationSpec = tween(if (animEnabled) 260 else 0),
                label = "dp_avatar_crossfade"
            ) { (bmp, file) ->
                when {
                    bmp != null -> {
                        val img = remember(bmp) { bmp.asImageBitmap() }
                        Image(
                            bitmap = img,
                            contentDescription = "Personal profile picture",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .testTag("lock_profile_dp_image")
                        )
                    }
                    file != null -> {
                        val request = remember(file.absolutePath, file.lastModified()) {
                            ImageRequest.Builder(context)
                                .data(file)
                                .memoryCacheKey("${file.absolutePath}_${file.lastModified()}")
                                .diskCacheKey("${file.absolutePath}_${file.lastModified()}")
                                .build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = "Personal profile picture",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .testTag("lock_profile_dp_image")
                        )
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            accentColor.copy(alpha = 0.28f),
                                            Color(config.backgroundColor).copy(alpha = 0.75f)
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "Default profile avatar",
                                tint = borderColor,
                                modifier = Modifier.size(size * 0.48f)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Top Section: Clean Security Shield indicator (clock/time removed per user request).
 */
@Composable
fun PremiumLockClockSection(
    config: LockScreenConfig,
    isCompact: Boolean,
    isLightBackdrop: Boolean,
    compactHeader: Boolean = false,
    modifier: Modifier = Modifier
) {
    val accentColor = Color(config.accentColor)
    val labelColor = Color(config.textColor)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = if (isLightBackdrop) {
                accentColor.copy(alpha = 0.12f)
            } else {
                Color.White.copy(alpha = 0.11f)
            },
            border = BorderStroke(
                width = 0.8.dp,
                color = if (isLightBackdrop) accentColor.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.20f)
            )
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = if (isCompact || compactHeader) 12.dp else 14.dp,
                    vertical = 5.dp
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "APP LOCK PROTECTED",
                    style = TextStyle(
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    ),
                    color = labelColor.copy(alpha = 0.90f)
                )
            }
        }
    }
}

/**
 * Secure animated PIN indicators supporting 4 or 6 digits: never reveals plaintext digits.
 */
@Composable
fun PremiumPinIndicators(
    pinLength: Int,
    maxLength: Int,
    indicatorColor: Color,
    isError: Boolean,
    isSuccess: Boolean,
    isLightBackdrop: Boolean,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(isError) {
        if (isError && animationsEnabled) {
            shakeOffset.animateTo(-14f, tween(34))
            shakeOffset.animateTo(14f, tween(34))
            shakeOffset.animateTo(-10f, tween(34))
            shakeOffset.animateTo(10f, tween(34))
            shakeOffset.animateTo(0f, tween(34))
        }
    }

    val errorRed = Color(0xFFFF5A5F)
    val successGreen = Color(0xFF10B981)
    val emptyOutline = if (isLightBackdrop) Color(0xFF0F172A).copy(alpha = 0.30f) else Color.White.copy(alpha = 0.38f)
    val emptyFill = if (isLightBackdrop) Color(0xFF0F172A).copy(alpha = 0.06f) else Color.White.copy(alpha = 0.11f)
    val dotSpacing = if (maxLength >= 6) 13.dp else 18.dp
    val dotSize = if (maxLength >= 6) 14.dp else 16.dp

    Row(
        modifier = modifier
            .offset(x = shakeOffset.value.dp)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(dotSpacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until maxLength) {
            val isFilled = i < pinLength
            val scale by animateFloatAsState(
                targetValue = when {
                    isSuccess -> 1.28f
                    isFilled -> 1.22f
                    else -> 1f
                },
                animationSpec = if (animationsEnabled) {
                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                } else {
                    tween(0)
                },
                label = "prem_pin_scale_$i"
            )
            val dotColor by animateColorAsState(
                targetValue = when {
                    isSuccess -> successGreen
                    isError -> errorRed
                    isFilled -> indicatorColor
                    else -> emptyFill
                },
                animationSpec = tween(if (animationsEnabled) 150 else 0),
                label = "prem_pin_color_$i"
            )
            val borderColor by animateColorAsState(
                targetValue = when {
                    isSuccess -> successGreen
                    isError -> errorRed
                    isFilled -> indicatorColor
                    else -> emptyOutline
                },
                animationSpec = tween(if (animationsEnabled) 150 else 0),
                label = "prem_pin_border_$i"
            )

            Box(
                modifier = Modifier
                    .size(dotSize)
                    .scale(scale)
                    .shadow(
                        elevation = if (isFilled || isSuccess) 8.dp else 0.dp,
                        shape = CircleShape,
                        spotColor = dotColor,
                        ambientColor = dotColor
                    )
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(BorderStroke(1.5.dp, borderColor), CircleShape)
            )
        }
    }
}

private data class GlassKeypadItem(val digit: String, val letters: String)

/**
 * Premium Glassmorphism PIN Keypad supporting 4 visual styles, custom glass transparency,
 * custom key borders, touch glow/spring scale, haptic feedback, Backspace, and Confirm/Unlock.
 */
@Composable
fun PremiumGlassPinKeypad(
    config: LockScreenConfig,
    keySize: Dp,
    rowSpacing: Dp,
    isEnabled: Boolean,
    isLightBackdrop: Boolean,
    onDigitClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    onConfirmClick: () -> Unit = {},
    canConfirm: Boolean = false,
    onClearClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val rows = remember {
        listOf(
            listOf(GlassKeypadItem("1", ""), GlassKeypadItem("2", "ABC"), GlassKeypadItem("3", "DEF")),
            listOf(GlassKeypadItem("4", "GHI"), GlassKeypadItem("5", "JKL"), GlassKeypadItem("6", "MNO")),
            listOf(GlassKeypadItem("7", "PQRS"), GlassKeypadItem("8", "TUV"), GlassKeypadItem("9", "WXYZ"))
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(rowSpacing)
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowItems.forEach { item ->
                    GlassKeySurface(
                        config = config,
                        size = keySize,
                        isEnabled = isEnabled,
                        isLightBackdrop = isLightBackdrop,
                        testTagName = "pin_key_${item.digit}",
                        accessibilityLabel = "Key ${item.digit}",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDigitClick(item.digit)
                        }
                    ) { textColor ->
                        Text(
                            text = item.digit,
                            style = TextStyle(
                                fontFamily = OutfitFontFamily,
                                fontSize = if (keySize < 60.dp) 23.sp else 27.sp,
                                fontWeight = FontWeight.Normal
                            ),
                            color = textColor
                        )
                    }
                }
            }
        }

        // Bottom row: [ Backspace ] [ 0 ] [ Confirm/Unlock ✓ ]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassKeySurface(
                config = config,
                size = keySize,
                isEnabled = isEnabled,
                isLightBackdrop = isLightBackdrop,
                isSecondary = true,
                testTagName = "lock_keypad_backspace",
                accessibilityLabel = "Delete last digit",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onBackspaceClick()
                }
            ) { textColor ->
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Backspace",
                    tint = textColor,
                    modifier = Modifier.size(21.dp)
                )
            }

            GlassKeySurface(
                config = config,
                size = keySize,
                isEnabled = isEnabled,
                isLightBackdrop = isLightBackdrop,
                testTagName = "pin_key_0",
                accessibilityLabel = "Key 0",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDigitClick("0")
                }
            ) { textColor ->
                Text(
                    text = "0",
                    style = TextStyle(
                        fontFamily = OutfitFontFamily,
                        fontSize = if (keySize < 60.dp) 23.sp else 27.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    color = textColor
                )
            }

            GlassKeySurface(
                config = config,
                size = keySize,
                isEnabled = isEnabled,
                isLightBackdrop = isLightBackdrop,
                isConfirmAction = canConfirm,
                isSecondary = !canConfirm,
                testTagName = "lock_keypad_confirm",
                accessibilityLabel = if (canConfirm) "Confirm and unlock" else "Clear PIN",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (canConfirm) {
                        onConfirmClick()
                    } else {
                        onClearClick()
                    }
                }
            ) { textColor ->
                val btnColor = Color(config.buttonColor)
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Confirm PIN",
                    tint = if (canConfirm) {
                        LockScreenConfig.ensureReadableOn(Color(0xFF0A0A0A), btnColor)
                    } else {
                        textColor.copy(alpha = 0.45f)
                    },
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun GlassKeySurface(
    config: LockScreenConfig,
    size: Dp,
    isEnabled: Boolean,
    isLightBackdrop: Boolean,
    testTagName: String,
    accessibilityLabel: String,
    isSecondary: Boolean = false,
    isConfirmAction: Boolean = false,
    onClick: () -> Unit,
    content: @Composable (textColor: Color) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val animEnabled = config.effectiveAnimationsEnabled()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && animEnabled) 0.90f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "glass_key_$testTagName"
    )

    val accentColor = Color(config.accentColor)
    val buttonColor = Color(config.buttonColor)
    val baseKeypadColor = Color(config.keypadBackgroundColor)
    val customBorderColor = Color(config.keypadBorderColor)
    val glassAlpha = config.glassTransparency.coerceIn(0.05f, 0.55f)
    val textColor = Color(config.textColor).let { c ->
        if (isEnabled) c else c.copy(alpha = 0.35f)
    }

    val keyShape = when (config.keypadStyle) {
        KeypadStyle.GLASS_CIRCLE, KeypadStyle.OUTLINED_MINIMAL -> CircleShape
        KeypadStyle.FROSTED_ROUNDED -> RoundedCornerShape(22.dp)
        KeypadStyle.SOLID_ELEVATED -> RoundedCornerShape(18.dp)
    }

    val fillColor = when {
        isConfirmAction -> {
            if (isPressed) buttonColor.copy(alpha = 0.80f) else buttonColor
        }
        config.keypadStyle == KeypadStyle.GLASS_CIRCLE -> {
            val baseRgb = if (baseKeypadColor.alpha < 0.04f) {
                if (isLightBackdrop) Color.Black else Color.White
            } else {
                baseKeypadColor
            }
            val effectiveAlpha = if (isSecondary) (glassAlpha * 0.72f).coerceIn(0.04f, 0.45f) else glassAlpha
            if (isPressed) accentColor.copy(alpha = (glassAlpha + 0.20f).coerceAtMost(0.55f))
            else baseRgb.copy(alpha = effectiveAlpha)
        }
        config.keypadStyle == KeypadStyle.FROSTED_ROUNDED -> {
            val effectiveAlpha = (glassAlpha + 0.12f).coerceIn(0.14f, 0.65f)
            if (isPressed) accentColor.copy(alpha = (effectiveAlpha + 0.15f).coerceAtMost(0.75f))
            else baseKeypadColor.copy(alpha = if (isSecondary) effectiveAlpha * 0.78f else effectiveAlpha)
        }
        config.keypadStyle == KeypadStyle.OUTLINED_MINIMAL -> {
            if (isPressed) accentColor.copy(alpha = 0.24f) else Color.Transparent
        }
        else -> {
            val solid = baseKeypadColor.copy(alpha = 0.88f)
            if (isPressed) accentColor.copy(alpha = 0.85f) else solid
        }
    }

    val borderStroke = when {
        isConfirmAction -> BorderStroke(1.5.dp, buttonColor.copy(alpha = 0.95f))
        config.keypadStyle == KeypadStyle.OUTLINED_MINIMAL -> BorderStroke(
            width = if (isPressed) 1.8.dp else 1.2.dp,
            color = if (isPressed) accentColor else customBorderColor.copy(alpha = maxOf(customBorderColor.alpha, 0.45f))
        )
        else -> BorderStroke(
            width = if (isPressed) 1.6.dp else 1.0.dp,
            color = if (isPressed) accentColor else customBorderColor
        )
    }

    val glowElevation = when {
        isPressed && animEnabled -> 10.dp
        isConfirmAction -> 8.dp
        else -> 0.dp
    }

    Surface(
        modifier = Modifier
            .size(size)
            .scale(scale)
            .shadow(
                elevation = glowElevation,
                shape = keyShape,
                spotColor = if (isConfirmAction) buttonColor else accentColor,
                ambientColor = if (isConfirmAction) buttonColor else accentColor
            )
            .clip(keyShape)
            .clickable(
                enabled = isEnabled,
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = accentColor),
                onClick = onClick
            )
            .semantics { contentDescription = accessibilityLabel }
            .testTag(testTagName),
        shape = keyShape,
        color = fillColor,
        border = borderStroke,
        tonalElevation = if (config.keypadStyle == KeypadStyle.SOLID_ELEVATED) 4.dp else 0.dp
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            content(textColor)
        }
    }
}

/**
 * Animated Fingerprint Authentication Section with pulsing concentric halo, glowing scan progress ring,
 * success burst, and error pulse — triggers the real Android BiometricPrompt.
 */
@Composable
fun AnimatedFingerprintSection(
    config: LockScreenConfig,
    visualState: BiometricVisualState,
    isLightBackdrop: Boolean,
    isEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val baseColor = Color(config.fingerprintColor)
    val accentColor = Color(config.accentColor)
    val animEnabled = config.effectiveAnimationsEnabled()
    val activeColor by animateColorAsState(
        targetValue = when (visualState) {
            BiometricVisualState.SUCCESS -> Color(0xFF10B981)
            BiometricVisualState.ERROR -> Color(0xFFFF5A5F)
            BiometricVisualState.SCANNING -> accentColor
            BiometricVisualState.IDLE -> baseColor
        },
        animationSpec = tween(220),
        label = "fp_state_color"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "fp_pulse")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (visualState == BiometricVisualState.SCANNING) 950 else 2100,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "fp_halo_progress"
    )
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fp_scan_sweep"
    )

    val iconScale by animateFloatAsState(
        targetValue = when (visualState) {
            BiometricVisualState.SUCCESS -> 1.15f
            BiometricVisualState.SCANNING -> 1.06f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "fp_icon_scale"
    )

    val label = when (visualState) {
        BiometricVisualState.SCANNING -> "Scanning fingerprint..."
        BiometricVisualState.SUCCESS -> "Verified"
        BiometricVisualState.ERROR -> "Tap to retry fingerprint"
        BiometricVisualState.IDLE -> "Touch Fingerprint to Unlock"
    }

    if (config.fingerprintStyle == FingerprintStyle.GLASS_BADGE) {
        Surface(
            onClick = {
                if (isEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                }
            },
            enabled = isEnabled,
            shape = RoundedCornerShape(26.dp),
            color = if (isLightBackdrop) activeColor.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.13f),
            border = BorderStroke(1.2.dp, activeColor.copy(alpha = 0.60f)),
            modifier = modifier
                .height(50.dp)
                .testTag("use_fingerprint_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (visualState == BiometricVisualState.SUCCESS) Icons.Default.Check else Icons.Default.Fingerprint,
                    contentDescription = "Use Fingerprint",
                    tint = activeColor,
                    modifier = Modifier
                        .size(24.dp)
                        .scale(iconScale)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(config.textColor)
                )
            }
        }
        return
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .clickable(
                    enabled = isEnabled,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onClick()
                    }
                )
                .semantics { contentDescription = "Use Fingerprint" }
                .testTag("use_fingerprint_button"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f

                if (animEnabled && config.fingerprintStyle != FingerprintStyle.MINIMAL_ICON) {
                    val pulseR = maxR * (0.62f + 0.36f * pulseProgress)
                    drawCircle(
                        color = activeColor.copy(alpha = (1f - pulseProgress) * 0.40f * config.animationIntensity.multiplier),
                        radius = pulseR,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            activeColor.copy(alpha = if (config.fingerprintStyle == FingerprintStyle.NEON_RING) 0.36f else 0.24f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = maxR * 0.88f
                    )
                )

                if (config.fingerprintStyle == FingerprintStyle.NEON_RING || config.fingerprintStyle == FingerprintStyle.PULSING_HALO) {
                    drawCircle(
                        color = activeColor.copy(alpha = if (config.fingerprintStyle == FingerprintStyle.NEON_RING) 0.78f else 0.42f),
                        radius = maxR * 0.72f,
                        center = center,
                        style = Stroke(width = if (config.fingerprintStyle == FingerprintStyle.NEON_RING) 2.2.dp.toPx() else 1.3.dp.toPx())
                    )
                }

                if (visualState == BiometricVisualState.SCANNING && animEnabled) {
                    val arcInset = maxR * 0.20f
                    val arcSize = size.minDimension - arcInset * 2f
                    drawArc(
                        color = activeColor,
                        startAngle = sweepAngle,
                        sweepAngle = 110f,
                        useCenter = false,
                        topLeft = Offset(arcInset, arcInset),
                        size = androidx.compose.ui.geometry.Size(arcSize, arcSize),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            Icon(
                imageVector = if (visualState == BiometricVisualState.SUCCESS) Icons.Default.Check else Icons.Default.Fingerprint,
                contentDescription = null,
                tint = if (isEnabled) activeColor else activeColor.copy(alpha = 0.4f),
                modifier = Modifier
                    .size(32.dp)
                    .scale(iconScale)
            )
        }

        val statusLabel = when (visualState) {
            BiometricVisualState.SCANNING -> "Scanning..."
            BiometricVisualState.SUCCESS -> "Unlocked"
            BiometricVisualState.ERROR -> "Try again"
            BiometricVisualState.IDLE -> null
        }
        if (statusLabel != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.3.sp
                ),
                color = Color(config.textColor).copy(alpha = 0.80f),
                textAlign = TextAlign.Center
            )
        }
    }
}
