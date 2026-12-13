package com.unspektrawesome.ui.camera

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.unspektrawesome.language.LocalAppLanguage
import com.unspektrawesome.settings.LensDigitalExposure
import com.unspektrawesome.settings.extendedIso
import java.util.Locale

private val StartLabels = listOf("At the ISO limit", "From an ISO")

private fun gainText(ev: Float): String = listOf(String.format(Locale.ROOT, if (ev % 1f == 0f) "%+.0f" else "%+.1f", ev), "EV").joinToString(" ")

/** Where the gain starts, such as "ISO 3200 and up". */
private fun startText(value: LensDigitalExposure, text: (String) -> String): String =
    if (value.startIso > 0) text("ISO {value} and up").replace("{value}", value.startIso.toString()) else text(StartLabels[0])

/** The setting in a few words, such as "ISO 3200 and up \u00b7 +3 EV". */
internal fun digitalGainText(value: LensDigitalExposure, text: (String) -> String): String =
    if (!value.enabled) text("Off") else listOf(startText(value, text), gainText(value.maxEv)).joinToString(" \u00b7 ")

@Composable
internal fun LensDigitalGainEditor(value: LensDigitalExposure, isoRange: IntRange = 50..12800, unspektraAe: Boolean = true,
    onChange: (LensDigitalExposure) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val stops = remember(isoRange) { isoStops(isoRange.first, isoRange.last) }
    Column(Modifier.fillMaxWidth().testTag("Lens digital gain")) {
        val active = value.enabled && unspektraAe
        DigitalGainStage(value.copy(enabled = active), isoRange.last)
        DiagramSwitchRow("Digital gain", active, number = 1, enabled = unspektraAe) { onChange(value.copy(enabled = it)) }
        if (!unspektraAe) DiagramHint("Digital gain needs Unspektra AE. Choose it under Auto exposure in this lens profile.", warning = true)
        DiagramHint("Continues the ISO where the sensor stops. The app measures the light and adds only as much gain as the scene needs, in small steps, before the film look. It works in the viewfinder, photos and videos. More gain also shows more noise.")
        if (!active) return@Column
        DiagramHint("When you set or lock the ISO yourself, the gain stays where you put it. The ISO slider continues past the sensor's range, and the part with digital gain is amber and marked DG.")
        DiagramRow("Gain starts", number = 2, divider = false)
        DiagramSegmented(StartLabels, if (value.startIso > 0) 1 else 0, Modifier.testTag("Gain start")) { index ->
            onChange(value.copy(startIso = if (index == 0) LensDigitalExposure.ISO_LIMIT
                else value.startIso.takeIf { it > 0 } ?: stops.minBy { kotlin.math.abs(it - 3200) }))
        }
        if (value.startIso > 0) DiagramDropdownField("START ISO", value.startIso.toString(), null, expanded, translateValue = false,
            onExpand = { expanded = true }, onDismiss = { expanded = false }) {
            stops.forEach { iso ->
                DiagramMenuItem(iso.toString(), selected = iso == value.startIso) { onChange(value.copy(startIso = iso)); expanded = false }
            }
        }
        DiagramHint(if (value.startIso <= 0) "The sensor's ISO rises first. The gain starts only once it cannot go higher and the picture is still too dark."
            else "Automatic ISO stops here on the sensor, and digital gain continues from this point.")
        DiagramSliderRow("Highest gain", value.maxEv, gainText(value.maxEv),
            { onChange(value.copy(maxEv = LensDigitalExposure.normalizedMaxEv(it))) },
            range = LensDigitalExposure.MIN_EV..LensDigitalExposure.MAX_EV, step = .5f,
            startLabel = gainText(LensDigitalExposure.MIN_EV), endLabel = gainText(LensDigitalExposure.MAX_EV),
            number = 3, translateEnds = false, onReset = { onChange(value.copy(maxEv = LensDigitalExposure.DEFAULT_MAX_EV)) })
        DiagramHint("The most gain the app may add. Brighter scenes use less or none. The ISO on the camera screen includes the gain.")
    }
}

/** ISO over falling light: the sensor's share first, then the digital gain up to its limit. */
@Composable
private fun DigitalGainStage(value: LensDigitalExposure, isoLimit: Int) {
    val renderer = LocalAppLanguage.current.renderer
    val start = minOf(value.startIso.takeIf { it > 0 } ?: isoLimit, isoLimit)
    val lime = CameraColors.Accent
    val left = 22f; val right = 318f; val bottom = 132f
    val turn = 158f; val startY = 92f
    // Each stop of gain takes the same share of the drawing.
    val topY = startY - value.maxEv * 7f
    val end = turn + value.maxEv * 18f
    SensorArtStage(172.dp, "ISO rising as the light falls, first on the sensor and then with digital gain.") {
        DiagramDrawing {
            line(left.dp, 24.dp, left.dp, bottom.dp, Diagram.Line, 1.dp)
            line(left.dp, bottom.dp, right.dp, bottom.dp, Diagram.Line, 1.dp)
            line(left.dp, (bottom - 6f).dp, 62.dp, (bottom - 6f).dp)
            line(62.dp, (bottom - 6f).dp, turn.dp, startY.dp)
            if (value.enabled) {
                line(turn.dp, startY.dp, turn.dp, bottom.dp, lime.copy(alpha = .45f), 1.dp, dashed = true)
                line(turn.dp, startY.dp, right.dp, startY.dp, Diagram.Line, 1.dp, dashed = true)
                for (step in 1..(value.maxEv * 2).toInt()) line((turn + step * 9f).dp, (startY - step * 3.5f).dp,
                    (turn + step * 9f).dp, startY.dp, lime.copy(alpha = .22f), 1.dp)
                line(turn.dp, startY.dp, end.dp, topY.dp, lime, 2.5.dp)
                line(end.dp, topY.dp, right.dp, topY.dp, lime, 2.5.dp)
                dot(turn.dp, startY.dp, 4.dp, lime)
                dot(end.dp, topY.dp, 3.dp, lime)
            } else {
                line(turn.dp, startY.dp, right.dp, startY.dp)
                dot(turn.dp, startY.dp, 4.dp, Diagram.Hint)
            }
        }
        StageCaption("ISO", Modifier.at(26.dp, 8.dp), maxWidth = 60.dp)
        DiagramText("Bright", Modifier.at(left.dp, 138.dp), size = 9f, maxWidth = 70.dp)
        Box(Modifier.at(228.dp, 138.dp).width(90.dp), contentAlignment = androidx.compose.ui.Alignment.TopEnd) {
            DiagramText("Dark", size = 9f, maxWidth = 90.dp)
        }
        DiagramLabel("Sensor ISO", start.toString(), Modifier.at(58.dp, 62.dp), active = false, maxWidth = 92.dp, valueTranslate = false)
        DiagramLabel("Digital gain", if (value.enabled) gainText(value.maxEv) else renderer.text("Off"),
            Modifier.at(58.dp, 20.dp), active = value.enabled, maxWidth = 118.dp, valueTranslate = false)
        if (value.enabled) Box(Modifier.at(218.dp, 8.dp).width(100.dp), contentAlignment = androidx.compose.ui.Alignment.TopEnd) {
            StageMono(listOf("ISO", extendedIso(start, value.maxEv).toString()).joinToString(" "), active = true)
        }
        SensorArtMarker(1, 40.dp, 22.dp)
        if (value.enabled) SensorArtMarker(2, 150.dp, 102.dp)
        if (value.enabled) SensorArtMarker(3, 300.dp, 22.dp)
    }
}
