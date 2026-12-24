package com.unspektrawesome.ui.camera

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unspektrawesome.language.LanguageText as Text
import com.unspektrawesome.language.languageSemantics
import com.unspektrawesome.spektra.SpektraFilmParams
import java.util.Locale
import kotlin.math.roundToInt

/** Output tone and detail controls grouped together on the camera's Tone Curve tab. */
@Composable
internal fun SpektraToneCurve(
    params: SpektraFilmParams,
    update: ((SpektraFilmParams) -> SpektraFilmParams) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ToneCurveRow("Highlight Tone", params.highlightTone, -2f..4f, 0f, .5f,
            String.format(Locale.ROOT, "%+.1f", params.highlightTone)) { value ->
            update { it.copy(highlightTone = (value * 2f).roundToInt() / 2f) }
        }
        ToneCurveRow("Shadow Tone", params.shadowTone, -2f..4f, 0f, .5f,
            String.format(Locale.ROOT, "%+.1f", params.shadowTone)) { value ->
            update { it.copy(shadowTone = (value * 2f).roundToInt() / 2f) }
        }
        ToneCurveRow("Sharpness", params.sharpness.toFloat(), -4f..4f, 0f, 1f,
            String.format(Locale.ROOT, "%+d", params.sharpness)) { value ->
            update { it.copy(sharpness = value.roundToInt().coerceIn(-4, 4)) }
        }
        ToneCurveRow("Clarity", params.clarity.toFloat(), -5f..5f, 0f, 1f,
            String.format(Locale.ROOT, "%+d", params.clarity)) { value ->
            update { it.copy(clarity = value.roundToInt().coerceIn(-5, 5)) }
        }
        Text("Saved JPEGs and redevelopment only; the live preview is unchanged.",
            color = CameraColors.Muted, fontSize = 11.sp, lineHeight = 15.sp,
            modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun ToneCurveRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    default: Float,
    step: Float,
    displayValue: String,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().testTag("Tone Curve $label")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = CameraColors.Text, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(displayValue, translate = false, color = CameraColors.Accent, fontSize = 12.sp)
            TextButton(onClick = { onChange(default) }, modifier = Modifier.padding(start = 4.dp)) {
                Text("Reset", color = CameraColors.Muted, fontSize = 12.sp)
            }
        }
        CameraCompactSlider(
            value = value,
            valueRange = range,
            valueStep = step,
            enabled = true,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().height(30.dp).languageSemantics { language ->
                contentDescription = language.text(label)
            },
            requireThumb = false,
            minimumHeight = 30.dp,
            sensitivity = LocalEditorSliderSensitivity.current.scale,
            editorDefault = default,
            onReset = { onChange(default) },
        )
    }
}
