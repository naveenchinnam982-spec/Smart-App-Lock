package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

@Composable
fun PatternPad(
    onPatternComplete: (List<Int>) -> Unit,
    isError: Boolean = false,
    isEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error
    val dotColor = MaterialTheme.colorScheme.outlineVariant
    val activeDotColor = if (isError) errorColor else primaryColor
    val lineColor = if (isError) errorColor.copy(alpha = 0.85f) else primaryColor.copy(alpha = 0.85f)

    val selectedDots = remember { mutableStateListOf<Int>() }
    var currentTouchPos by remember { mutableStateOf<Offset?>(null) }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .padding(24.dp)
            .testTag("pattern_pad")
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isEnabled) {
                    if (!isEnabled) return@pointerInput

                    detectDragGestures(
                        onDragStart = { offset ->
                            selectedDots.clear()
                            val dot = getTouchedDot(offset, size.width.toFloat(), size.height.toFloat())
                            if (dot != null) {
                                selectedDots.add(dot)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            currentTouchPos = offset
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val offset = change.position
                            currentTouchPos = offset

                            val dot = getTouchedDot(offset, size.width.toFloat(), size.height.toFloat())
                            if (dot != null && !selectedDots.contains(dot)) {
                                selectedDots.add(dot)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            currentTouchPos = null
                            if (selectedDots.isNotEmpty()) {
                                onPatternComplete(selectedDots.toList())
                            }
                        },
                        onDragCancel = {
                            currentTouchPos = null
                            selectedDots.clear()
                        }
                    )
                }
        ) {
            val width = size.width
            val height = size.height
            val cellWidth = width / 3f
            val cellHeight = height / 3f

            fun getDotCenter(index: Int): Offset {
                val row = index / 3
                val col = index % 3
                return Offset(
                    x = col * cellWidth + cellWidth / 2f,
                    y = row * cellHeight + cellHeight / 2f
                )
            }

            // Draw connecting lines between selected dots
            if (selectedDots.size > 1) {
                for (i in 0 until selectedDots.size - 1) {
                    val start = getDotCenter(selectedDots[i])
                    val end = getDotCenter(selectedDots[i + 1])
                    drawLine(
                        color = lineColor,
                        start = start,
                        end = end,
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Draw line to current touch point
            if (selectedDots.isNotEmpty() && currentTouchPos != null) {
                val lastDotCenter = getDotCenter(selectedDots.last())
                drawLine(
                    color = lineColor,
                    start = lastDotCenter,
                    end = currentTouchPos!!,
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Draw the 9 dots
            val dotRadius = 9.dp.toPx()
            val outerGlowRadius = 24.dp.toPx()

            for (i in 0 until 9) {
                val center = getDotCenter(i)
                val isSelected = selectedDots.contains(i)

                if (isSelected) {
                    // Outer subtle circular aura
                    drawCircle(
                        color = activeDotColor.copy(alpha = 0.25f),
                        radius = outerGlowRadius,
                        center = center
                    )
                    // Inner glowing dot
                    drawCircle(
                        color = activeDotColor,
                        radius = dotRadius * 1.35f,
                        center = center
                    )
                } else {
                    drawCircle(
                        color = dotColor,
                        radius = dotRadius,
                        center = center
                    )
                }
            }
        }
    }
}

private fun getTouchedDot(offset: Offset, width: Float, height: Float): Int? {
    val cellWidth = width / 3f
    val cellHeight = height / 3f
    val hitRadius = (cellWidth.coerceAtMost(cellHeight) * 0.4f)

    for (row in 0..2) {
        for (col in 0..2) {
            val centerX = col * cellWidth + cellWidth / 2f
            val centerY = row * cellHeight + cellHeight / 2f
            val distance = hypot((offset.x - centerX).toDouble(), (offset.y - centerY).toDouble()).toFloat()
            if (distance <= hitRadius) {
                return row * 3 + col
            }
        }
    }
    return null
}
