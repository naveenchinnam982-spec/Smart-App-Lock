package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Color as AndroidColor

private val QuickColorSwatches = listOf(
    0xFFE6C068L, // Champagne Gold
    0xFF56CCF2L, // Sky Cyan
    0xFFC084FCL, // Royal Purple
    0xFF34D399L, // Emerald
    0xFFF2A7B5L, // Rose Gold
    0xFFFF8C42L, // Sunset Orange
    0xFF00F5D4L, // Cyber Neon
    0xFFFF2E93L, // Magenta Pulse
    0xFFF8FAFCL, // Pure White
    0xFF050507L, // AMOLED Black
    0xFF071124L, // Midnight Blue
    0xFF2563EBL  // Cobalt Blue
)

/**
 * Interactive HSV + Alpha + Hex color picker dialog for customizing all 8 lock screen color tokens.
 */
@Composable
fun ColorPickerDialog(
    title: String,
    initialArgb: Long,
    allowAlpha: Boolean = false,
    onDismiss: () -> Unit,
    onColorSelected: (Long) -> Unit
) {
    val initialHsv = remember(initialArgb) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(initialArgb.toInt(), hsv)
        hsv
    }
    val initialAlpha = remember(initialArgb) {
        if (allowAlpha) ((initialArgb ushr 24) and 0xFFL).toFloat() / 255f else 1f
    }

    var hue by remember(initialArgb) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(initialArgb) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(initialArgb) { mutableFloatStateOf(initialHsv[2]) }
    var alpha by remember(initialArgb) { mutableFloatStateOf(initialAlpha.coerceIn(0.08f, 1f)) }

    val selectedColor = remember(hue, saturation, value, alpha) {
        val rgb = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value))
        val a = if (allowAlpha) (alpha * 255f).toInt().coerceIn(20, 255) else 255
        val combined = (a shl 24) or (rgb and 0x00FFFFFF)
        Color(combined)
    }

    val hexFormatted = remember(selectedColor, allowAlpha) {
        val argb = selectedColor.toArgb()
        if (allowAlpha) {
            String.format("#%08X", argb)
        } else {
            String.format("#%06X", argb and 0x00FFFFFF)
        }
    }

    var hexInput by remember(hexFormatted) { mutableStateOf(hexFormatted) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(selectedColor)
                        .border(BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant), CircleShape)
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = hexFormatted,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // 2D Saturation & Value Canvas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                        .pointerInput(hue) {
                            detectTapGestures { pos ->
                                saturation = (pos.x / size.width).coerceIn(0f, 1f)
                                value = 1f - (pos.y / size.height).coerceIn(0f, 1f)
                            }
                        }
                        .pointerInput(hue) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                saturation = (change.position.x / size.width).coerceIn(0f, 1f)
                                value = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                            }
                        }
                        .testTag("color_picker_sv_canvas")
                ) {
                    val pureHueColor = remember(hue) {
                        Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                    }
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.White, pureHueColor)
                            )
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black)
                            )
                        )
                        val cx = saturation * size.width
                        val cy = (1f - value) * size.height
                        drawCircle(
                            color = Color.White,
                            radius = 11.dp.toPx(),
                            center = Offset(cx, cy)
                        )
                        drawCircle(
                            color = selectedColor.copy(alpha = 1f),
                            radius = 8.dp.toPx(),
                            center = Offset(cx, cy)
                        )
                    }
                }

                // Hue Spectrum Bar
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Hue",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .pointerInput(Unit) {
                                detectTapGestures { pos ->
                                    hue = ((pos.x / size.width).coerceIn(0f, 1f)) * 360f
                                }
                            }
                            .pointerInput(Unit) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    hue = ((change.position.x / size.width).coerceIn(0f, 1f)) * 360f
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xFFFF0000),
                                        Color(0xFFFFFF00),
                                        Color(0xFF00FF00),
                                        Color(0xFF00FFFF),
                                        Color(0xFF0000FF),
                                        Color(0xFFFF00FF),
                                        Color(0xFFFF0000)
                                    )
                                )
                            )
                            val x = (hue / 360f).coerceIn(0f, 1f) * size.width
                            drawCircle(
                                color = Color.White,
                                radius = 10.dp.toPx(),
                                center = Offset(x, size.height / 2f)
                            )
                        }
                    }
                }

                if (allowAlpha) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Glass Opacity",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${(alpha * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Slider(
                            value = alpha,
                            onValueChange = { alpha = it },
                            valueRange = 0.08f..1f
                        )
                    }
                }

                // Quick Luxury Swatches
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(QuickColorSwatches) { swatchArgb ->
                        Surface(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable {
                                    val hsv = FloatArray(3)
                                    AndroidColor.colorToHSV(swatchArgb.toInt(), hsv)
                                    hue = hsv[0]
                                    saturation = hsv[1]
                                    value = hsv[2]
                                },
                            shape = CircleShape,
                            color = Color(swatchArgb),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {}
                    }
                }

                // Hex Code Entry
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        hexInput = raw
                        val clean = raw.trim().removePrefix("#")
                        if (clean.length == 6 || clean.length == 8) {
                            try {
                                val parsed = AndroidColor.parseColor("#$clean")
                                val hsv = FloatArray(3)
                                AndroidColor.colorToHSV(parsed, hsv)
                                hue = hsv[0]
                                saturation = hsv[1]
                                value = hsv[2]
                                if (allowAlpha && clean.length == 8) {
                                    alpha = (AndroidColor.alpha(parsed) / 255f).coerceIn(0.08f, 1f)
                                }
                            } catch (_: IllegalArgumentException) {
                            }
                        }
                    },
                    label = { Text("Hex Color", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("color_picker_hex_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val argbLong = selectedColor.toArgb().toLong() and 0xFFFFFFFFL
                    onColorSelected(argbLong)
                },
                modifier = Modifier.testTag("color_picker_apply_button")
            ) {
                Text("Select Color", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
