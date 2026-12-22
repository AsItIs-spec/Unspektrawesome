package com.unspektrawesome.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unspektrawesome.language.LanguageText as Text
import kotlin.math.floor

@Composable
internal fun WhiteBalanceShiftPanel(
    redShift: Int,
    blueShift: Int,
    onShiftChanged: (red: Int, blue: Int) -> Unit,
    modifier: Modifier = Modifier,
    onHeightChanged: ((Dp) -> Unit)? = null,
) {
    val updateShift by rememberUpdatedState(onShiftChanged)
    val density = LocalDensity.current
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
        .onSizeChanged { size -> onHeightChanged?.invoke(with(density) { size.height.toDp() }) },
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("RAW WB Shift", color = CameraColors.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("R ${signed(redShift)}   B ${signed(blueShift)}", translate = false,
                color = CameraColors.Accent, fontSize = 13.sp)
        }
        Text("B +9 · Blue", color = CameraColors.Muted, fontSize = 10.sp)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth - 88.dp, 224.dp).coerceAtLeast(120.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("R−9\nCyan", color = CameraColors.Muted, fontSize = 9.sp,
                    modifier = Modifier.width(44.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Canvas(Modifier.size(side).pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        fun select(position: Offset) {
                            val cell = minOf(size.width, size.height) / 19f
                            val x = floor((position.x / cell).toDouble()).toInt().coerceIn(0, 18)
                            val y = floor((position.y / cell).toDouble()).toInt().coerceIn(0, 18)
                            updateShift(x - 9, 9 - y)
                        }
                        select(down.position)
                        down.consume()
                        var pressed = true
                        while (pressed) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.pressed) {
                                select(change.position)
                                change.consume()
                            }
                            pressed = change.pressed
                        }
                    }
                }) {
                    val cell = minOf(size.width, size.height) / 19f
                    val x = (redShift.coerceIn(-9, 9) + 9)
                    val y = 9 - blueShift.coerceIn(-9, 9)
                    for (row in 0 until 19) for (column in 0 until 19) {
                        val r = (column - 9) / 9f
                        val b = (9 - row) / 9f
                        val color = Color(
                            red = (0.48f + 0.28f * r - 0.13f * b).coerceIn(0.16f, 0.86f),
                            green = (0.48f - 0.08f * r - 0.01f * b).coerceIn(0.30f, 0.75f),
                            blue = (0.47f - 0.12f * r + 0.25f * b).coerceIn(0.16f, 0.86f),
                        )
                        drawRect(color, Offset(column * cell, row * cell), Size(cell, cell))
                    }
                    val gridColor = CameraColors.Background.copy(alpha = 0.28f)
                    for (index in 0..19) {
                        val coordinate = index * cell
                        drawLine(gridColor, Offset(coordinate, 0f), Offset(coordinate, cell * 19), 0.7f)
                        drawLine(gridColor, Offset(0f, coordinate), Offset(cell * 19, coordinate), 0.7f)
                    }
                    val center = Offset((x + 0.5f) * cell, (y + 0.5f) * cell)
                    val crosshair = CameraColors.Text.copy(alpha = 0.45f)
                    drawLine(crosshair, Offset(9.5f * cell, 8.9f * cell), Offset(9.5f * cell, 10.1f * cell), 1f)
                    drawLine(crosshair, Offset(8.9f * cell, 9.5f * cell), Offset(10.1f * cell, 9.5f * cell), 1f)
                    drawCircle(CameraColors.Background.copy(alpha = 0.86f), radius = cell * 0.38f, center = center)
                    drawCircle(CameraColors.Accent, radius = cell * 0.25f, center = center)
                }
                Text("R+9\nRed", color = CameraColors.Muted, fontSize = 9.sp,
                    modifier = Modifier.width(44.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        Text("B −9 · Yellow", color = CameraColors.Muted, fontSize = 10.sp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("R", color = CameraColors.Text, fontSize = 12.sp, modifier = Modifier.width(16.dp))
            FineStepButton("−", enabled = redShift > -9) { onShiftChanged((redShift - 1).coerceAtLeast(-9), blueShift) }
            Text(signed(redShift), translate = false, color = CameraColors.Accent, fontSize = 12.sp,
                modifier = Modifier.width(36.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            FineStepButton("+", enabled = redShift < 9) { onShiftChanged((redShift + 1).coerceAtMost(9), blueShift) }
            Spacer(Modifier.weight(1f))
            Text("B", color = CameraColors.Text, fontSize = 12.sp, modifier = Modifier.width(16.dp))
            FineStepButton("−", enabled = blueShift > -9) { onShiftChanged(redShift, (blueShift - 1).coerceAtLeast(-9)) }
            Text(signed(blueShift), translate = false, color = CameraColors.Accent, fontSize = 12.sp,
                modifier = Modifier.width(36.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            FineStepButton("+", enabled = blueShift < 9) { onShiftChanged(redShift, (blueShift + 1).coerceAtMost(9)) }
        }
        TextButton(onClick = { onShiftChanged(0, 0) }) { Text("Reset WB Shift", color = CameraColors.Muted) }
        Text("RAW preview and saved RAW renders; the camera ISP preview is unchanged.",
            color = CameraColors.Muted, fontSize = 10.sp, lineHeight = 13.sp)
    }
}

@Composable
private fun FineStepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
        Text(label, translate = false, color = if (enabled) CameraColors.Text else CameraColors.Muted, fontSize = 16.sp)
    }
}

private fun signed(value: Int) = if (value > 0) "+$value" else value.toString()
