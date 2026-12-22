package com.unspektrawesome.ui.camera

import androidx.compose.foundation.layout.*
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import com.unspektrawesome.language.LanguageText as Text
import com.unspektrawesome.language.languageSemantics
import kotlin.math.roundToInt

@Composable
internal fun SpektraColorControl(value: Int, onChange: (Int) -> Unit) {
    val displayValue = when {
        value > 0 -> "+$value"
        value < 0 -> "−${-value}"
        else -> "0"
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Color", color = CameraColors.Text, modifier = Modifier.weight(1f))
            Text(displayValue, translate = false, color = CameraColors.Accent, fontSize = 14.sp)
            TextButton(onClick = { onChange(0) }) {
                Text("Reset", color = CameraColors.Muted)
            }
        }
        CameraCompactSlider(
            value = value.toFloat(),
            valueRange = -4f..4f,
            valueStep = 1f,
            stepMarks = true,
            enabled = true,
            onValueChange = { onChange(it.roundToInt().coerceIn(-4, 4)) },
            modifier = Modifier.fillMaxWidth().height(34.dp)
                .languageSemantics { language -> contentDescription = language.text("Color") },
            thumbSize = 18.dp,
            minimumHeight = 34.dp,
            sensitivity = LocalEditorSliderSensitivity.current.scale,
            onReset = { onChange(0) },
            editorDefault = 0f,
        )
    }
}
