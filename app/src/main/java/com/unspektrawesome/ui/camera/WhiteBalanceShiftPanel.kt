package com.unspektrawesome.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unspektrawesome.language.LanguageText as Text
import kotlin.math.floor

@Composable
internal fun WhiteBalanceShiftDialog(
    redShift: Int,
    blueShift: Int,
    onShiftChanged: (red: Int, blue: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val updateShift by rememberUpdatedState(onShiftChanged)
    CameraCenteredDialog(onDismiss, modifier = Modifier.testTag("White Balance Shift dialog")) {
        Text("White Balance Shift", color = CameraColors.Text, fontSize = 24.sp,
            lineHeight = 30.sp, fontWeight = FontWeight.Normal, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("R ${signed(redShift)}", translate = false, color = CameraColors.Text, fontSize = 16.sp,
                modifier = Modifier.weight(1f))
            Text("B ${signed(blueShift)}", translate = false, color = CameraColors.Text, fontSize = 16.sp,
                textAlign = TextAlign.End)
        }
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val side = maxWidth.coerceAtMost(300.dp).coerceAtLeast(180.dp)
            Canvas(Modifier.size(side).testTag("WB Shift 19 by 19 selector").pointerInput(Unit) {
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
                val selectedX = redShift.coerceIn(-9, 9) + 9
                val selectedY = 9 - blueShift.coerceIn(-9, 9)
                for (row in 0 until 19) for (column in 0 until 19) {
                    val red = (column - 9) / 9f
                    val blue = (9 - row) / 9f
                    val color = Color(
                        red = (0.48f + 0.28f * red - 0.13f * blue).coerceIn(0.16f, 0.86f),
                        green = (0.48f - 0.08f * red - 0.01f * blue).coerceIn(0.30f, 0.75f),
                        blue = (0.47f - 0.12f * red + 0.25f * blue).coerceIn(0.16f, 0.86f),
                    )
                    drawRect(color, Offset(column * cell, row * cell), Size(cell, cell))
                }
                val gridColor = CameraColors.Background.copy(alpha = 0.28f)
                for (index in 0..19) {
                    val coordinate = index * cell
                    drawLine(gridColor, Offset(coordinate, 0f), Offset(coordinate, cell * 19), 0.7f)
                    drawLine(gridColor, Offset(0f, coordinate), Offset(cell * 19, coordinate), 0.7f)
                }
                val marker = Offset((selectedX + 0.5f) * cell, (selectedY + 0.5f) * cell)
                val crosshair = CameraColors.Text.copy(alpha = 0.45f)
                drawLine(crosshair, Offset(9.5f * cell, 8.9f * cell), Offset(9.5f * cell, 10.1f * cell), 1f)
                drawLine(crosshair, Offset(8.9f * cell, 9.5f * cell), Offset(10.1f * cell, 9.5f * cell), 1f)
                drawCircle(CameraColors.Background.copy(alpha = 0.86f), radius = cell * 0.38f, center = marker)
                drawCircle(CameraColors.Accent, radius = cell * 0.25f, center = marker)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text("R−9 cyan", color = CameraColors.Muted, fontSize = 11.sp)
            Text("←   →", translate = false, color = CameraColors.Muted, fontSize = 12.sp)
            Text("R+9 red", color = CameraColors.Muted, fontSize = 11.sp)
        }
        Text("B+9 blue ↑   ·   B−9 yellow ↓", color = CameraColors.Muted, fontSize = 11.sp,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Text("RAW preview and saved RAW renders; the camera ISP preview is unchanged.",
            color = CameraColors.Muted, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("R", color = CameraColors.Text, fontSize = 13.sp)
            FineStepButton("−", enabled = redShift > -9) { onShiftChanged((redShift - 1).coerceAtLeast(-9), blueShift) }
            Text(signed(redShift), translate = false, color = CameraColors.Text, fontSize = 14.sp,
                modifier = Modifier.width(24.dp), textAlign = TextAlign.Center)
            FineStepButton("+", enabled = redShift < 9) { onShiftChanged((redShift + 1).coerceAtMost(9), blueShift) }
            Spacer(Modifier.weight(1f))
            Text("B", color = CameraColors.Text, fontSize = 13.sp)
            FineStepButton("−", enabled = blueShift > -9) { onShiftChanged(redShift, (blueShift - 1).coerceAtLeast(-9)) }
            Text(signed(blueShift), translate = false, color = CameraColors.Text, fontSize = 14.sp,
                modifier = Modifier.width(24.dp), textAlign = TextAlign.Center)
            FineStepButton("+", enabled = blueShift < 9) { onShiftChanged(redShift, (blueShift + 1).coerceAtMost(9)) }
            TextButton(onClick = { onShiftChanged(0, 0) }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                Text("Reset", color = CameraColors.Accent, fontSize = 14.sp)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text("Done", color = CameraColors.Accent, fontSize = 15.sp) }
        }
    }
}

@Composable
private fun FineStepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(28.dp).clip(CircleShape)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, translate = false, color = if (enabled) CameraColors.Accent else CameraColors.Muted, fontSize = 18.sp)
    }
}

private fun signed(value: Int) = if (value > 0) "+$value" else value.toString()
