package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.utils.WallpaperStorageManager
import kotlinx.coroutines.launch

/**
 * Interactive full-screen photo crop, zoom, and pan dialog supporting both:
 * - Full-screen 9:16 Background Wallpapers (saved to `lock_wallpapers/`)
 * - Circular 1:1 Profile Pictures / DP (saved separately to `lock_dp/`)
 *
 * Decodes JPG/JPEG/PNG/WebP/HEIC safely off the main thread and saves the exact framed crop
 * directly into app-private storage upon Apply click.
 */
@Composable
fun WallpaperCropDialog(
    sourceUri: Uri?,
    existingFilePath: String?,
    targetKey: String,
    targetLabel: String,
    previousFilePath: String?,
    onDismiss: () -> Unit,
    onApplied: (savedPath: String) -> Unit,
    isCircularCrop: Boolean = false
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var decodedBitmap by remember(sourceUri, existingFilePath) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(sourceUri, existingFilePath) { mutableStateOf<String?>(null) }
    var isLoading by remember(sourceUri, existingFilePath) { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    var zoom by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var frameSizePx by remember { mutableStateOf(IntSize(1, 1)) }
    var showLockGuides by remember { mutableStateOf(true) }

    LaunchedEffect(sourceUri, existingFilePath) {
        isLoading = true
        loadError = null
        val bmp = when {
            sourceUri != null -> WallpaperStorageManager.decodeUriSafely(context, sourceUri)
            !existingFilePath.isNullOrBlank() -> WallpaperStorageManager.loadSavedWallpaper(existingFilePath)
            else -> null
        }
        decodedBitmap = bmp
        if (bmp == null) {
            loadError = "Unable to open the selected image. Please try another JPG, PNG, or WebP photo."
        }
        isLoading = false
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF07080B))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { if (!isSaving) onDismiss() },
                        modifier = Modifier.testTag("crop_cancel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cancel",
                            tint = Color.White
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (isCircularCrop) "Crop Profile Picture" else "Crop & Position",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = targetLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }

                    if (!isCircularCrop) {
                        IconButton(
                            onClick = { showLockGuides = !showLockGuides },
                            modifier = Modifier.testTag("crop_toggle_guides_button")
                        ) {
                            Icon(
                                imageVector = if (showLockGuides) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = if (showLockGuides) "Hide lock guides" else "Show lock guides",
                                tint = Color.White
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(48.dp))
                    }
                }

                // Crop Viewport: Circular 1:1 for Profile DP or 9:16 for Lock Wallpaper
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val frameShape = if (isCircularCrop) CircleShape else RoundedCornerShape(28.dp)
                    val frameModifier = if (isCircularCrop) {
                        Modifier
                            .fillMaxWidth(0.84f)
                            .aspectRatio(1f)
                            .clip(CircleShape)
                            .background(Color(0xFF10131A))
                            .border(
                                BorderStroke(2.5.dp, Color(0xFFE6C068)),
                                CircleShape
                            )
                            .clipToBounds()
                            .onSizeChanged { frameSizePx = it }
                    } else {
                        Modifier
                            .aspectRatio(9f / 16f)
                            .clip(frameShape)
                            .background(Color(0xFF10131A))
                            .border(
                                BorderStroke(1.5.dp, Color.White.copy(alpha = 0.35f)),
                                frameShape
                            )
                            .clipToBounds()
                            .onSizeChanged { frameSizePx = it }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = frameModifier,
                            contentAlignment = Alignment.Center
                        ) {
                            val frameW = frameSizePx.width.toFloat().coerceAtLeast(1f)
                            val frameH = frameSizePx.height.toFloat().coerceAtLeast(1f)

                            when {
                                isLoading -> {
                                    CircularProgressIndicator(color = Color(0xFFE6C068))
                                }
                                loadError != null -> {
                                    Text(
                                        text = loadError!!,
                                        color = Color.White.copy(alpha = 0.85f),
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(24.dp)
                                    )
                                }
                                decodedBitmap != null -> {
                                    val bmp = decodedBitmap!!
                                    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .pointerInput(bmp, frameW, frameH) {
                                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                                    val newZoom = (zoom * gestureZoom).coerceIn(1f, 4.5f)
                                                    val maxPanX = (frameW * (newZoom - 1f) / 2f) + frameW * 0.35f
                                                    val maxPanY = (frameH * (newZoom - 1f) / 2f) + frameH * 0.35f
                                                    zoom = newZoom
                                                    offsetX = (offsetX + pan.x).coerceIn(-maxPanX, maxPanX)
                                                    offsetY = (offsetY + pan.y).coerceIn(-maxPanY, maxPanY)
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            bitmap = imageBitmap,
                                            contentDescription = if (isCircularCrop) "Profile picture crop preview" else "Wallpaper crop preview",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer(
                                                    scaleX = zoom,
                                                    scaleY = zoom,
                                                    translationX = offsetX,
                                                    translationY = offsetY
                                                )
                                        )

                                        // Optional Lock Screen Layout Guide Overlay (wallpaper mode, no clock)
                                        if (!isCircularCrop && showLockGuides) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            colors = listOf(
                                                                Color.Black.copy(alpha = 0.28f),
                                                                Color.Transparent,
                                                                Color.Black.copy(alpha = 0.45f)
                                                            )
                                                        )
                                                    )
                                                    .padding(vertical = 20.dp, horizontal = 18.dp)
                                            ) {
                                                Text(
                                                    text = "Pinch to zoom • Drag to position",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White.copy(alpha = 0.80f),
                                                    modifier = Modifier.align(Alignment.TopCenter)
                                                )

                                                // Circular DP silhouette hint
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .padding(bottom = 60.dp)
                                                        .size(58.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.White.copy(alpha = 0.14f))
                                                        .border(1.2.dp, Color.White.copy(alpha = 0.42f), CircleShape)
                                                )

                                                // Keypad silhouette hint
                                                Column(
                                                    modifier = Modifier.align(Alignment.BottomCenter),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                                ) {
                                                    repeat(3) {
                                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                            repeat(3) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .size(26.dp)
                                                                        .clip(CircleShape)
                                                                        .background(Color.White.copy(alpha = 0.14f))
                                                                        .border(0.8.dp, Color.White.copy(alpha = 0.3f), CircleShape)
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
                        }

                        if (isCircularCrop) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Pinch to zoom • Drag to center your portrait",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }
                }

                // Controls Panel
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF141720),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ZoomOut,
                                contentDescription = "Zoom out",
                                tint = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(20.dp)
                            )
                            Slider(
                                value = zoom,
                                onValueChange = { zoom = it },
                                valueRange = 1f..4.5f,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("crop_zoom_slider"),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFFE6C068),
                                    activeTrackColor = Color(0xFFE6C068),
                                    inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                                )
                            )
                            Icon(
                                imageVector = Icons.Default.ZoomIn,
                                contentDescription = "Zoom in",
                                tint = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = {
                                    zoom = 1f
                                    offsetX = 0f
                                    offsetY = 0f
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White.copy(alpha = 0.1f),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("crop_reset_position_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text("Reset", color = Color.White, fontWeight = FontWeight.Medium)
                                }
                            }

                            Button(
                                onClick = {
                                    val bmp = decodedBitmap
                                    if (bmp != null && !isSaving) {
                                        isSaving = true
                                        loadError = null
                                        val w = frameSizePx.width.toFloat().coerceAtLeast(1f)
                                        val h = frameSizePx.height.toFloat().coerceAtLeast(1f)
                                        val panXFraction = (offsetX / w).coerceIn(-0.6f, 0.6f)
                                        val panYFraction = (offsetY / h).coerceIn(-0.6f, 0.6f)
                                        coroutineScope.launch {
                                            val saved = if (isCircularCrop) {
                                                WallpaperStorageManager.saveCroppedDpBitmap(
                                                    context = context,
                                                    sourceBitmap = bmp,
                                                    zoom = zoom,
                                                    panXFraction = panXFraction,
                                                    panYFraction = panYFraction,
                                                    previousPath = previousFilePath
                                                )
                                            } else {
                                                WallpaperStorageManager.saveCroppedBitmap(
                                                    context = context,
                                                    sourceBitmap = bmp,
                                                    targetKey = targetKey,
                                                    zoom = zoom,
                                                    panXFraction = panXFraction,
                                                    panYFraction = panYFraction,
                                                    targetAspectRatio = 9f / 16f,
                                                    previousPath = previousFilePath
                                                )
                                            }
                                            isSaving = false
                                            if (saved != null) {
                                                onApplied(saved.absolutePath)
                                            } else {
                                                loadError = if (isCircularCrop) {
                                                    "Could not save cropped profile picture."
                                                } else {
                                                    "Could not save cropped wallpaper."
                                                }
                                            }
                                        }
                                    }
                                },
                                enabled = decodedBitmap != null && !isSaving,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("crop_apply_wallpaper_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFE6C068),
                                    contentColor = Color(0xFF14110A)
                                )
                            ) {
                                if (isSaving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color(0xFF14110A)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Saving...", fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isCircularCrop) "Apply Profile Photo" else "Apply Wallpaper",
                                        fontWeight = FontWeight.Bold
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
