package com.unspektrawesome.ui.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unspektrawesome.language.LanguageText as Text
import com.unspektrawesome.language.languageSemantics
import com.unspektrawesome.spektra.SpektraFilmParams
import kotlin.math.roundToInt

@Composable
internal fun SpektraColorMixer(params: SpektraFilmParams, update: ((SpektraFilmParams) -> SpektraFilmParams) -> Unit) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var protectionMode by rememberSaveable { mutableStateOf(false) }
    val names = listOf("Red", "Yellow", "Green", "Cyan", "Blue", "Magenta")
    val colors = listOf(Color(0xFFEF5350), Color(0xFFFDD835), Color(0xFF66BB6A),
        Color(0xFF26C6DA), Color(0xFF427DFF), Color(0xFFCE58CF))
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(names[selected], color = CameraColors.Text, modifier = Modifier.weight(1f))
            if (!protectionMode) TextButton(onClick = { update { it.copy(colorMixerEnabled = !it.colorMixerEnabled) } }) {
                Text(if (params.colorMixerEnabled) "Mixer on" else "Mixer bypassed", color = CameraColors.Accent)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { protectionMode = false }) {
                Text(if (!protectionMode) "Color Mixer ✓" else "Color Mixer", color = CameraColors.Accent)
            }
            TextButton(onClick = { protectionMode = true }) {
                Text(if (protectionMode) "WB Protect ✓" else "WB Protect", color = CameraColors.Accent)
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            names.forEachIndexed { index, name ->
                Box(Modifier.size(44.dp)
                    .border(if (selected == index) 3.dp else 1.dp,
                        if (selected == index) CameraColors.Accent else CameraColors.Muted, CircleShape)
                    .selectable(selected == index, role = Role.RadioButton, onClick = { selected = index })
                    .languageSemantics { language -> contentDescription = language.text(name) },
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.size(28.dp).background(colors[index], CircleShape))
                }
            }
        }
        if (!protectionMode) {
            listOf("Hue", "Saturation", "Luminance").forEachIndexed { axis, label ->
                val index = selected * 3 + axis
                val value = params.colorMixer[index]
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = CameraColors.Text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text((value * 100f).roundToInt().toString(), translate = false,
                        color = CameraColors.Accent, fontSize = 12.sp)
                }
                CameraCompactSlider(value = value, valueRange = -1f..1f, enabled = params.colorMixerEnabled,
                    onValueChange = { amount -> update { current ->
                        current.copy(colorMixer = current.colorMixer.mapIndexed { i, old -> if (i == index) amount else old })
                    } }, modifier = Modifier.fillMaxWidth().height(30.dp)
                        .languageSemantics { language -> contentDescription = language.text(label) },
                    requireThumb = false, editorDefault = 0f, minimumHeight = 30.dp,
                    sensitivity = LocalEditorSliderSensitivity.current.scale,
                    onReset = { update { current -> current.copy(colorMixer = current.colorMixer.mapIndexed { i, old -> if (i == index) 0f else old }) } })
            }
        } else {
            val value = params.wbShiftProtection[selected]
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("WB Shift protection", color = CameraColors.Text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("${(value * 100f).roundToInt()}%", translate = false, color = CameraColors.Accent, fontSize = 12.sp)
            }
            Text("Protect this color from creative WB Shift. Bands blend smoothly. Requires a nonzero WB Shift.",
                color = CameraColors.Muted, fontSize = 11.sp, lineHeight = 15.sp)
            CameraCompactSlider(value = value, valueRange = 0f..1f, enabled = true,
                onValueChange = { amount -> update { current ->
                    current.copy(wbShiftProtection = current.wbShiftProtection.mapIndexed { i, old ->
                        if (i == selected) amount else old
                    })
                } }, modifier = Modifier.fillMaxWidth().height(30.dp)
                    .testTag("WB protection ${names[selected]}")
                    .languageSemantics { language -> contentDescription = language.text("${names[selected]} WB protection") },
                requireThumb = false, editorDefault = 0f, minimumHeight = 30.dp,
                sensitivity = LocalEditorSliderSensitivity.current.scale,
                onReset = { update { current -> current.copy(wbShiftProtection = current.wbShiftProtection.mapIndexed { i, old -> if (i == selected) 0f else old }) } })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { update { current ->
                if (protectionMode) current.copy(wbShiftProtection = current.wbShiftProtection.mapIndexed { i, old -> if (i == selected) 0f else old })
                else current.copy(colorMixer = current.colorMixer.mapIndexed { i, old -> if (i / 3 == selected) 0f else old })
            } }) { Text(if (protectionMode) "Reset protection" else "Reset color", color = CameraColors.Muted) }
            TextButton(onClick = { update { current ->
                if (protectionMode) current.copy(wbShiftProtection = List(6) { 0f })
                else current.copy(colorMixer = List(18) { 0f })
            } }) {
                Text(if (protectionMode) "Reset all protection" else "Reset mixer", color = CameraColors.Muted)
            }
        }
    }
}
