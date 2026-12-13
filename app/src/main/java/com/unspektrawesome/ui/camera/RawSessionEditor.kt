package com.unspektrawesome.ui.camera

import android.graphics.ImageFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.unspektrawesome.camera.RawFormat
import com.unspektrawesome.camera.Size2d
import com.unspektrawesome.camera.session.RawSessionConfiguration
import com.unspektrawesome.settings.RawSessionInput
import com.unspektrawesome.settings.RawStreamSelection
import com.unspektrawesome.settings.edited

/** The camera session of a profile. It is shown with the vendor overrides, because both describe the same session. */
@Composable
internal fun RawSessionEditor(session: RawSessionConfiguration?, stream: RawStreamSelection, physicalRoute: Boolean,
    photoProfile: Boolean, onEnabled: (Boolean) -> Unit,
    onStream: (RawStreamSelection, RawSessionConfiguration) -> Boolean) {
    Column(Modifier.fillMaxWidth().testTag("Camera session")) {
        SensorArtSwitchRow("CUSTOM CAMERA SESSION", session != null, caption = true, toggleLabel = "Custom camera session",
            onChange = onEnabled)
        if (session != null) SessionFields(session, stream, physicalRoute, photoProfile, onStream)
    }
}

@Composable
private fun SessionFields(session: RawSessionConfiguration, stream: RawStreamSelection, physicalRoute: Boolean,
    photoProfile: Boolean, onStream: (RawStreamSelection, RawSessionConfiguration) -> Boolean) {
    fun change(next: RawSessionConfiguration) { onStream(stream, next) }
    val viewfinderSize = Size2d(stream.width, stream.height)
    val previews = listOf(0, ImageFormat.PRIVATE, ImageFormat.YUV_420_888)
    SessionChoice("ISP PREVIEW", listOf("Off", "Private surface", "YUV surface"),
        previews.indexOf(session.companionFormat).coerceAtLeast(0)) { change(session.edited(companionFormat = previews[it])) }
    DiagramHint("A small stream from the phone's own processing. Some phones only run focus and white balance while it is on.")
    session.companionSize?.let { size ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SessionField("ISP preview width", size.width, RawSessionInput::ispEdge, "Enter an even number from 2 to 8192.",
                Modifier.weight(1f)) { change(session.edited(companionSize = Size2d(it, size.height))) }
            SessionField("ISP preview height", size.height, RawSessionInput::ispEdge, "Enter an even number from 2 to 8192.",
                Modifier.weight(1f)) { change(session.edited(companionSize = Size2d(size.width, it))) }
        }
        SensorArtSwitchRow("Send frames to ISP preview", session.targetCompanion,
            detail = "When off, the ISP preview is only attached to the session.") { change(session.edited(targetCompanion = it)) }
        if (physicalRoute) SensorArtSwitchRow("ISP preview from the physical camera", session.physicalCompanion) {
            change(session.edited(physicalCompanion = it))
        }
    }
    SessionField("RAW start delay in ms", session.startupDelayMs, RawSessionInput::startDelay, "Enter a whole number from 0 to 5000.") {
        change(session.edited(startupDelayMs = it))
    }
    DiagramHint("Lets the ISP preview run before the RAW stream starts.")
    SessionChoice("REQUEST TEMPLATE", listOf("Preview", "Photo"), session.previewRequestTemplate - 1) {
        change(session.edited(previewRequestTemplate = it + 1))
    }
    SessionField("Stream use case", session.rawStreamUseCase, { it.trim().toLongOrNull()?.takeIf { value -> value >= 0 } },
        "Enter a whole number.") { change(session.edited(rawStreamUseCase = it)) }
    DiagramHint("Some phones only deliver the full size with a certain number here. 0 leaves it unset.")
    SessionField("RAW buffer usage", session.rawReaderUsage, RawSessionInput::rawBufferUsage,
        "Enter a decimal or hex value whose last hex digit is 3.") { change(session.edited(rawReaderUsage = it)) }
    SensorArtSwitchRow("Full-size JPEG stream", session.auxiliaryJpegSize != null) {
        change(session.edited(auxiliaryJpegSize = if (it) session.photoSize ?: viewfinderSize else null))
    }
    if (session.auxiliaryJpegSize != null) SessionField("JPEG buffer usage", session.jpegReaderUsage, RawSessionInput::bufferUsage,
        "Enter a decimal or hex value.") { change(session.edited(jpegReaderUsage = it)) }
    DiagramHint("Buffer usage is a set of Android flags. Change it only when the camera rejects the session.")
    if (stream.format == RawFormat.RAW_SENSOR && (session.photoSize != null || session.packedRawBits != 0))
        SensorArtSwitchRow("Viewfinder is packed 14-bit RAW", session.packedRawBits == 14) {
            change(session.edited(packedRawBits = if (it) 14 else 0))
        }
    CustomRawSize(session, stream, photoProfile, onStream)
}

/** A RAW size typed by hand, for sizes the phone supports but does not list. It only applies when confirmed. */
@Composable
private fun CustomRawSize(session: RawSessionConfiguration, stream: RawStreamSelection, photoProfile: Boolean,
    onStream: (RawStreamSelection, RawSessionConfiguration) -> Boolean) {
    var photos by remember(photoProfile) { mutableStateOf(photoProfile && session.photoSize != null) }
    val current = session.photoSize?.takeIf { photos } ?: Size2d(stream.width, stream.height)
    var width by remember(current) { mutableStateOf(current.width.toString()) }
    var height by remember(current) { mutableStateOf(current.height.toString()) }
    var format by remember(stream.format) { mutableStateOf(stream.format) }
    var rejected by remember(width, height, format, photos) { mutableStateOf(false) }
    // Photo streams always arrive as RAW_SENSOR.
    val used = if (photos) RawFormat.RAW_SENSOR else format
    val error = RawSessionInput.rawSizeError(width, height, used)
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).sensorArtGroup(error == null).padding(horizontal = 8.dp, vertical = 4.dp)) {
        DiagramHint("For RAW sizes the phone supports but does not list. Vendor tags and opmode stay as you set them.")
        if (photoProfile) SessionChoice("USE SIZE FOR", listOf("Viewfinder", "Photos only"), if (photos) 1 else 0) { photos = it == 1 }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SensorArtField(width, { width = it }, "RAW width", Modifier.weight(1f).testTag("RAW width"))
            SensorArtField(height, { height = it }, "RAW height", Modifier.weight(1f).testTag("RAW height"))
        }
        if (!photos) SessionChoice("RAW FORMAT", RawFormat.entries.map { it.name }, RawFormat.entries.indexOf(format), translate = false) {
            format = RawFormat.entries[it]
        }
        if (error != null) DiagramHint(error, warning = true)
        if (rejected) DiagramHint("This RAW configuration cannot be saved. Choose a compatible camera and RAW stream.", warning = true)
        DiagramButton("Use this size", Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("Use this size"), enabled = error == null, onClick = {
            val size = Size2d(width.trim().toInt(), height.trim().toInt())
            rejected = if (photos) !onStream(stream, session.edited(photoSize = size))
                else !onStream(RawStreamSelection(used, size.width, size.height), session.edited(allowUnadvertisedRaw = true))
        })
    }
}

/** A text field that saves each valid value and keeps unfinished text on screen. */
@Composable
private fun <T : Any> SessionField(label: String, value: T, parse: (String) -> T?, error: String, modifier: Modifier = Modifier.fillMaxWidth(),
    onChange: (T) -> Unit) {
    var text by remember { mutableStateOf(value.toString()) }
    var editing by remember { mutableStateOf(false) }
    // Saved values arrive a moment after typing, so they only replace the text once the field is left.
    LaunchedEffect(value, editing) { if (!editing && parse(text).let { it != null && it != value }) text = value.toString() }
    SensorArtField(text, { next ->
        text = next
        parse(next)?.let(onChange)
    }, label, modifier.testTag(label).onFocusChanged { editing = it.isFocused }, error = error.takeIf { parse(text) == null })
}

@Composable
private fun SessionChoice(label: String, choices: List<String>, selected: Int, translate: Boolean = true, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    DiagramDropdownField(label, choices[selected], null, expanded, Modifier.testTag(label), translateValue = translate, labelWidth = 96.dp,
        onExpand = { expanded = true }, onDismiss = { expanded = false }) {
        choices.forEachIndexed { index, choice ->
            DiagramMenuItem(choice, selected = index == selected, translate = translate) { expanded = false; onSelect(index) }
        }
    }
}
