package com.unspektrawesome.ui.camera

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import android.widget.Toast
import com.unspektrawesome.R
import com.unspektrawesome.gallery.RawSourceFile
import com.unspektrawesome.gallery.RawSourceHdFrame
import com.unspektrawesome.gallery.RawSourceLibrary
import com.unspektrawesome.gallery.RawSourcePreview
import com.unspektrawesome.gallery.date
import com.unspektrawesome.language.AppLanguage
import com.unspektrawesome.language.LanguageText as Text
import com.unspektrawesome.language.LocalAppLanguage
import com.unspektrawesome.language.languageSemantics
import com.unspektrawesome.spektra.SpektraFilmParams
import com.unspektrawesome.spektra.SpektraStateRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** What the toast over the picture says after a file is opened. */
internal sealed interface RawSourceNotice {
    data class Recipe(val count: Int) : RawSourceNotice
    data class NoRecipe(val previous: SpektraFilmParams) : RawSourceNotice
    data object Failed : RawSourceNotice
}

/**
 * The look editor's picture source. Live shows the viewfinder; RAW stops the camera and develops one of the app's own
 * DNGs with the editor's look instead.
 */
@Stable
internal class RawSourceState(context: Context, val repository: SpektraStateRepository) {
    var raw by mutableStateOf(false)
        private set
    var pickerOpen by mutableStateOf(false)
        private set
    var file by mutableStateOf<RawSourceFile?>(null)
        private set
    var notice by mutableStateOf<RawSourceNotice?>(null)
    var split by mutableStateOf<Float?>(null)
    /** Pinch zoom of the photo, 1 = whole photo, and how far the zoomed photo is moved, in pixels. */
    var zoom by mutableStateOf(1f)
        private set
    var pan by mutableStateOf(Offset.Zero)
        private set
    val recipes = mutableStateMapOf<Uri, Boolean>()
    val excluded = mutableStateMapOf<Uri, Boolean>()
    val thumbnails = HashMap<Uri, ImageBitmap>()
    val preview = RawSourcePreview(context)

    /** Zooms by [factor] around [center] and moves by [move], keeping the photo covering its frame. */
    fun transform(factor: Float, center: Offset, move: Offset, width: Int, height: Int) {
        val next = (zoom * factor).coerceIn(1f, MAX_ZOOM)
        val moved = center - (center - pan) * (next / zoom) + move
        zoom = next
        pan = Offset(moved.x.coerceIn(width * (1f - next), 0f), moved.y.coerceIn(height * (1f - next), 0f))
    }

    private fun resetZoom() { zoom = 1f; pan = Offset.Zero }

    fun chooseRaw() { raw = true; pickerOpen = true }

    fun openPicker() { pickerOpen = true }

    /** Back to the viewfinder. The camera restarts because [raw] turns false. */
    fun live() {
        raw = false
        pickerOpen = false
        file = null
        notice = notice.takeIf { it == RawSourceNotice.Failed }
        split = null
        resetZoom()
        preview.clear()
    }

    /**
     * Closing the picker without a choice keeps the open photo. With no photo open yet, it returns to the viewfinder.
     */
    fun closePicker() {
        if (file != null) pickerOpen = false else live()
    }

    /** Shows or hides the plain RAW beside the look, split down the middle. */
    fun toggleCompare() {
        split = if (split == null) 0.5f else null
    }

    fun pick(choice: RawSourceFile) {
        pickerOpen = false
        file = choice
        notice = null
        split = null
        resetZoom()
        val previous = repository.state.value.params
        preview.open(choice.uri) { result ->
            if (file != choice) return@open
            result.onSuccess { recipe ->
                if (recipe != null) {
                    // One edit, so a single Undo returns to the look from before the file was opened.
                    repository.updateParams { recipe.params }
                    notice = RawSourceNotice.Recipe(recipe.count)
                } else {
                    repository.reset()
                    notice = RawSourceNotice.NoRecipe(previous)
                }
                preview.render(repository.state.value.params)
            }.onFailure {
                live()
                notice = RawSourceNotice.Failed
            }
        }
    }

    fun release() = preview.close()
}

@Composable
internal fun rememberRawSourceState(repository: SpektraStateRepository): RawSourceState {
    val context = LocalContext.current.applicationContext
    val state = remember(repository) { RawSourceState(context, repository) }
    DisposableEffect(state) { onDispose { state.release() } }
    return state
}

private val GlassShape = RoundedCornerShape(12.dp)

/**
 * The developed photo and the toast, drawn over the picture area. [bottomInset] is how much of the area's bottom the
 * editor sheet covers. The source switch and file chip are drawn separately by [RawSourceBar], above the picker.
 */
@Composable
internal fun RawSourceOverlay(state: RawSourceState, params: SpektraFilmParams, topInset: Dp, bottomInset: Dp,
    modifier: Modifier = Modifier) {
    val look by state.preview.look.collectAsState()
    val plain by state.preview.plain.collectAsState()
    val hd by state.preview.hd.collectAsState()
    val rendering by state.preview.rendering.collectAsState()
    val hdRendering by state.preview.hdRendering.collectAsState()
    val file = state.file
    LaunchedEffect(params, file) { if (file != null) state.preview.render(params) }
    val notice = state.notice
    LaunchedEffect(notice) { if (notice != null) { delay(if (notice == RawSourceNotice.Failed) 4_000 else 6_000); state.notice = null } }
    Box(modifier) {
        if (state.raw && file != null) {
            Box(Modifier.fillMaxSize().background(CameraColors.Background))
            val hdOn by state.preview.hdOn.collectAsState()
            val fast = look ?: plain
            if (fast != null) RawPhoto(fast, hd.takeIf { hdOn }, plain, state, params, hdOn,
                top = topInset + 36.dp + 8.dp, bottom = bottomInset, rendering = rendering || hdOn && hdRendering)
        }
        AnimatedVisibility(notice != null, Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp,
            bottom = bottomInset + 10.dp), enter = fadeIn(tween(160)), exit = fadeOut(tween(220))) {
            val shownNotice = remember { mutableStateOf(notice) }
            if (notice != null) shownNotice.value = notice
            shownNotice.value?.let { RawToast(it, state) }
        }
    }
}

/** The Live/RAW switch and, with a file open, the HD button and file chip. Stays clear of the picker's shade. */
@Composable
internal fun RawSourceBar(state: RawSourceState, topInset: Dp, modifier: Modifier = Modifier) {
    val file = state.file
    Box(modifier) {
        RawSourceSwitch(state.raw, onLive = state::live, onRaw = { if (!state.raw) state.chooseRaw() else state.openPicker() },
            modifier = Modifier.padding(start = 12.dp, top = topInset))
        if (state.raw && file != null) {
            val hdOn by state.preview.hdOn.collectAsState()
            val exportingComparison by state.preview.comparisonExporting.collectAsState()
            val context = LocalContext.current
            val language = LocalAppLanguage.current.renderer
            RawFileChip(
                state = state,
                file = file,
                hdOn = hdOn,
                comparisonExporting = exportingComparison,
                onHd = { state.preview.setHd(!hdOn) },
                onExportComparison = {
                    state.preview.exportDrComparison(file.uri) { result ->
                        result.onSuccess { export ->
                            val ev = String.format(java.util.Locale.ROOT, "%.2f", export.fixedFilmExposureEv)
                            android.app.AlertDialog.Builder(context)
                                .setTitle(language.text("DR Comparison Export Complete"))
                                .setMessage(
                                    language.format(
                                        """JPEGs ({outputDirectory}):
{jpegNames}

Diagnostic CSVs ({diagnosticDirectory}):
{csvNames}

Film AE and grain were disabled; fixed film EV={ev}. Measured recovery gain={recoveryGain}×.""",
                                        mapOf(
                                            "outputDirectory" to export.outputDirectory,
                                            "jpegNames" to export.names.joinToString("\n"),
                                            "diagnosticDirectory" to export.diagnosticDirectory,
                                            "csvNames" to export.diagnosticNames.joinToString("\n"),
                                            "ev" to ev,
                                            "recoveryGain" to String.format(java.util.Locale.ROOT, "%.3f", export.recoveryGain),
                                        ),
                                    ) + "\n\n" + language.format(
                                        "Diagnostic PNG report pages: {reportNames}",
                                        mapOf("reportNames" to export.reportNames.joinToString("\n")),
                                    ),
                                )
                                .setPositiveButton(language.text("OK"), null)
                                .show()
                        }.onFailure { error ->
                            Toast.makeText(context, "DR comparison export failed: ${error.message ?: error.javaClass.simpleName}",
                                Toast.LENGTH_LONG).show()
                        }
                    }
                },
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = topInset),
            )
        }
    }
}

/** Compact action for the three-output, full-resolution DR comparison export. */
@Composable
private fun RawDrComparisonButton(exporting: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.height(26.dp).clip(shape)
            .then(if (exporting) Modifier.background(CameraColors.RawSourceSelected) else Modifier)
            .clickable(enabled = !exporting, role = Role.Button, onClick = onClick)
            .languageSemantics { language -> contentDescription = language.text("Export DR Comparison") }
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (exporting) "…" else "DR ×4",
            translate = false,
            color = if (exporting) CameraColors.Accent else CameraColors.RawSourceIdle,
            fontFamily = EditorSans,
            fontSize = 10.5.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun RawHdToggle(on: Boolean, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.height(26.dp).clip(shape).then(if (on) Modifier.background(CameraColors.RawSourceSelected) else Modifier)
        .toggleable(on, role = Role.Switch, onValueChange = { onToggle() })
        .languageSemantics { language -> contentDescription = language.text("Full quality preview") }
        .padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
        Text("HD", translate = false, color = if (on) CameraColors.Accent else CameraColors.RawSourceIdle,
            fontFamily = EditorSans, fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Live and RAW, on dark glass at the top left of the picture. */
@Composable
private fun RawSourceSwitch(raw: Boolean, onLive: () -> Unit, onRaw: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.clip(GlassShape).background(CameraColors.RawGlass).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        RawSourceSegment("Live", R.drawable.ic_lucide_camera, !raw, onLive)
        RawSourceSegment("RAW", R.drawable.ic_lucide_image, raw, onRaw)
    }
}

@Composable
private fun RawSourceSegment(label: String, icon: Int, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(9.dp)
    Row(Modifier.height(30.dp).clip(shape).then(if (selected) Modifier.background(CameraColors.RawSourceSelected) else Modifier)
        .clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CameraIcon(icon, Modifier.size(14.dp), if (selected) CameraColors.Accent else CameraColors.RawSourceIdle)
        Text(label, color = if (selected) CameraColors.Text else CameraColors.RawSourceIdle, fontFamily = EditorSans,
            fontSize = 12.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** The open file: its thumbnail, HD and compare buttons and a swap button. Tapping it opens the picker again. */
@Composable
private fun RawFileChip(
    state: RawSourceState,
    file: RawSourceFile,
    hdOn: Boolean,
    comparisonExporting: Boolean,
    onHd: () -> Unit,
    onExportComparison: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val thumbnail = rememberThumbnail(state, context, file.uri)
    Row(modifier.height(36.dp).clip(GlassShape).background(CameraColors.RawGlass)
        .clickable(role = Role.Button, onClick = state::openPicker).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(CameraColors.RawFilterIdle)
            .semantics { contentDescription = file.name }) {
            thumbnail?.let { androidx.compose.foundation.Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            RawDrComparisonButton(comparisonExporting, onExportComparison)
            RawHdToggle(hdOn, onHd)
            RawCompareToggle(state.split != null, state::toggleCompare)
            RawSwapButton(state)
        }
    }
}

/** Shows the plain RAW beside the look. Styled like the HD button: a raised tile with a lime icon when on. */
@Composable
private fun RawCompareToggle(on: Boolean, onToggle: () -> Unit) {
    Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp))
            .then(if (on) Modifier.background(CameraColors.RawSourceSelected) else Modifier)
            .toggleable(on, role = Role.Switch, onValueChange = { onToggle() })
            .languageSemantics { language -> contentDescription = language.text("Compare with RAW") },
            contentAlignment = Alignment.Center) {
        CameraIcon(R.drawable.ic_lucide_columns_2, Modifier.size(14.dp), if (on) CameraColors.Accent else CameraColors.RawSourceIdle)
    }
}

@Composable
private fun RawSwapButton(state: RawSourceState) {
    Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(CameraColors.RawSourceSelected)
            .clickable(role = Role.Button, onClick = state::openPicker)
            .languageSemantics { language -> contentDescription = language.text("Swap RAW") },
            contentAlignment = Alignment.Center) {
        CameraIcon(R.drawable.ic_lucide_repeat_2, Modifier.size(14.dp), CameraColors.Muted)
    }
}

private const val MAX_ZOOM = 8f

/**
 * The developed photo, fitted whole between the top chips and the sheet and resting on the sheet. Pinch zooms and,
 * once zoomed, one finger moves the photo; a double tap zooms in or back out. The compare button shows the plain RAW
 * left of a line that can be dragged.
 * With [hdOn], the part on screen is also rendered at full size and drawn over the quick render [look] while it
 * matches the current look.
 */
@Composable
private fun RawPhoto(look: android.graphics.Bitmap, hd: RawSourceHdFrame?, plain: android.graphics.Bitmap?,
    state: RawSourceState, params: SpektraFilmParams, hdOn: Boolean, top: Dp, bottom: Dp, rendering: Boolean) {
    val density = LocalDensity.current
    val lookImage = remember(look) { look.asImageBitmap() }
    val hdImage = remember(hd) { hd?.bitmap?.asImageBitmap() }
    val plainImage = remember(plain) { plain?.asImageBitmap() }
    BoxWithConstraints(Modifier.fillMaxSize().padding(top = top, bottom = bottom)) {
        val scale = minOf(constraints.maxWidth.toFloat() / look.width, constraints.maxHeight.toFloat() / look.height)
        val width = (look.width * scale).roundToInt()
        val height = (look.height * scale).roundToInt()
        val left = (constraints.maxWidth - width) / 2
        val topPx = constraints.maxHeight - height
        val photo = with(density) { Modifier.offset { IntOffset(left, topPx) }.size(width.toDp(), height.toDp()) }
        // The part of the photo on screen, as fractions of its size, rendered at the frame's pixel size.
        LaunchedEffect(hdOn, params, state.zoom, state.pan, width, height) {
            if (!hdOn) return@LaunchedEffect
            val zoom = state.zoom
            state.preview.requestHd(params, android.graphics.RectF(-state.pan.x / (width * zoom), -state.pan.y / (height * zoom),
                (-state.pan.x + width) / (width * zoom), (-state.pan.y + height) / (height * zoom)), width, height)
        }
        val currentSplit by rememberUpdatedState(state.split)
        val edge = with(density) { 24.dp.toPx() }
        fun nearLine(x: Float): Boolean {
            val line = currentSplit?.let { it * width } ?: return false
            return kotlin.math.abs(x - line) < edge * 1.5f
        }
        Box(photo.clipToBounds()
            .pointerInput(width) {
                var dragging = false
                detectDragGestures(onDragStart = { start ->
                    dragging = nearLine(start.x)
                    if (dragging) state.split = (start.x / width).coerceIn(0f, 1f)
                }, onDragEnd = { dragging = false }) { change, _ ->
                    if (dragging) state.split = (change.position.x / width).coerceIn(0f, 1f)
                }
            }
            .pointerInput(width) {
                detectTapGestures(onDoubleTap = { at ->
                    state.transform(if (state.zoom > 1.01f) 1f / state.zoom else 2.5f, at, Offset.Zero, width, height)
                })
            }
            // Last in the chain, so it sees each touch before the compare gestures and can take the pinch.
            .pointerInput(width, height) {
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false)
                    val compare = nearLine(first.position.x)
                    var moved = 0f
                    var panning = false
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers >= 2) {
                            state.transform(event.calculateZoom(), event.calculateCentroid(), event.calculatePan(), width, height)
                            event.changes.forEach { it.consume() }
                        } else if (fingers == 1 && state.zoom > 1.01f && !compare) {
                            val pan = event.calculatePan()
                            if (!panning) { moved += pan.getDistance(); panning = moved > viewConfiguration.touchSlop }
                            if (panning) {
                                state.transform(1f, Offset.Zero, pan, width, height)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }) {
            Canvas(Modifier.fillMaxSize()) {
                val zoom = state.zoom
                val pan = state.pan
                fun photo(image: ImageBitmap) = withTransform({ translate(pan.x, pan.y); scale(zoom, zoom, Offset.Zero) }) {
                    drawImage(image, dstSize = IntSize(width, height), filterQuality = FilterQuality.Medium)
                }
                photo(lookImage)
                if (hd != null && hdImage != null && hd.params == params) {
                    val view = hd.view
                    drawImage(hdImage, dstOffset = IntOffset((view.left * width * zoom + pan.x).roundToInt(),
                        (view.top * height * zoom + pan.y).roundToInt()),
                        dstSize = IntSize((view.width() * width * zoom).roundToInt(), (view.height() * height * zoom).roundToInt()),
                        filterQuality = FilterQuality.Medium)
                }
                val split = state.split
                if (split != null && plainImage != null) clipRect(right = size.width * split) { photo(plainImage) }
                if (split != null) drawRect(CameraColors.Text, Offset(size.width * split - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
            }
            state.split?.let { split ->
                Box(Modifier.offset { IntOffset((width * split - 17.dp.toPx()).roundToInt(), (height / 2f - 17.dp.toPx()).roundToInt()) }
                    .size(34.dp).clip(CircleShape).background(CameraColors.Text)
                    .languageSemantics { language -> contentDescription = language.text("Compare handle") },
                    contentAlignment = Alignment.Center) {
                    CameraIcon(R.drawable.ic_lucide_chevrons_left_right, Modifier.size(18.dp), CameraColors.Background)
                }
                RawPhotoLabel("RAW", Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 9.dp))
                RawPhotoLabel("Look", Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 9.dp))
            }
            // A quick render finishes before the tag would be noticed, so it waits a moment before appearing.
            var showRendering by remember { mutableStateOf(false) }
            LaunchedEffect(rendering) { if (rendering) { delay(150); showRendering = true } else showRendering = false }
            if (showRendering) RenderingTag(Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 10.dp))
        }
    }
}

@Composable
private fun RawPhotoLabel(label: String, modifier: Modifier) {
    Box(modifier.height(22.dp).clip(RoundedCornerShape(7.dp)).background(CameraColors.RawGlass).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = CameraColors.Text, fontFamily = EditorSans, fontSize = 11.sp, lineHeight = 13.sp,
            fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun RenderingTag(modifier: Modifier) {
    val turn by rememberInfiniteTransition(label = "Rendering spinner").animateFloat(0f, 360f,
        infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "Rendering turn")
    Row(modifier.height(28.dp).clip(RoundedCornerShape(9.dp)).background(CameraColors.RawGlass).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CameraIcon(R.drawable.ic_lucide_loader_circle, Modifier.size(13.dp).graphicsLayer { rotationZ = turn }, CameraColors.Accent)
        Text("Rendering", color = CameraColors.Text, fontFamily = EditorSans, fontSize = 11.5.sp, lineHeight = 14.sp, maxLines = 1)
    }
}

@Composable
private fun RawToast(notice: RawSourceNotice, state: RawSourceState) {
    val shape = RoundedCornerShape(12.dp)
    Row(Modifier.fillMaxWidth().height(44.dp).clip(shape).background(CameraColors.RawToast).border(1.dp, CameraColors.RawRaised, shape)
        .padding(start = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val recipe = notice is RawSourceNotice.Recipe
        CameraIcon(if (recipe) R.drawable.ic_lucide_check else R.drawable.ic_lucide_file_image, Modifier.size(17.dp),
            if (recipe) CameraColors.Accent else CameraColors.Muted)
        val (title, detail) = when (notice) {
            is RawSourceNotice.Recipe -> AppLanguage.text("Recipe loaded") to
                AppLanguage.format(if (notice.count == 1) "{count} setting" else "{count} settings", mapOf("count" to notice.count))
            is RawSourceNotice.NoRecipe -> AppLanguage.text("No recipe in this file") to AppLanguage.text("defaults")
            RawSourceNotice.Failed -> AppLanguage.text("This RAW could not be opened.") to null
        }
        androidx.compose.foundation.text.BasicText(buildAnnotatedString {
            append(title)
            if (detail != null) withStyle(SpanStyle(color = CameraColors.Muted)) { append(" · $detail") }
        }, Modifier.weight(1f), style = androidx.compose.ui.text.TextStyle(color = CameraColors.Text, fontFamily = EditorSans,
            fontSize = 13.sp, lineHeight = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        val action = when (notice) {
            is RawSourceNotice.Recipe -> "Start fresh"
            is RawSourceNotice.NoRecipe -> "Use current"
            RawSourceNotice.Failed -> null
        }
        if (action != null) Box(Modifier.height(32.dp).clip(RoundedCornerShape(9.dp)).background(CameraColors.RawRaised)
            .clickable(role = Role.Button) {
                when (notice) {
                    is RawSourceNotice.Recipe -> state.repository.reset()
                    is RawSourceNotice.NoRecipe -> state.repository.updateParams { notice.previous }
                    RawSourceNotice.Failed -> Unit
                }
                state.notice = null
            }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(action, color = CameraColors.Text, fontFamily = EditorSans, fontSize = 12.5.sp, lineHeight = 15.sp,
                fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
private fun rememberThumbnail(state: RawSourceState, context: Context, uri: Uri): ImageBitmap? =
    produceState(state.thumbnails[uri], uri) {
        if (value == null) value = withContext(Dispatchers.IO) {
            RawSourceLibrary.thumbnail(context, uri, 256)?.asImageBitmap()
        }?.also { state.thumbnails[uri] = it }
    }.value

/**
 * The list of the app's DNGs, newest first and grouped by day, over a shade on the stopped viewfinder.
 * [topFraction] places the sheet's top edge as a share of the screen height.
 */
@Composable
internal fun RawSourcePicker(state: RawSourceState, bottomInset: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    BackHandler(state.pickerOpen) { state.closePicker() }
    val files by produceState<List<RawSourceFile>?>(null, state.pickerOpen) {
        if (state.pickerOpen) value = withContext(Dispatchers.IO) { runCatching { RawSourceLibrary.list(context) }.getOrDefault(emptyList()) }
    }
    // Reads each file's saved settings in the background, newest first, to mark recipes and drop foreign files.
    LaunchedEffect(files) {
        files.orEmpty().forEach { file ->
            if (file.uri in state.recipes || file.uri in state.excluded) return@forEach
            when (val recipe = withContext(Dispatchers.IO) { RawSourceLibrary.inspect(context, file.uri) }) {
                null -> state.excluded[file.uri] = true
                else -> state.recipes[file.uri] = recipe
            }
        }
    }
    var recipeOnly by remember { mutableStateOf(false) }
    Box(modifier) {
        AnimatedVisibility(state.pickerOpen, Modifier.fillMaxSize(), enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            Box(Modifier.fillMaxSize().background(CameraColors.RawShade)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = state::closePicker))
        }
        AnimatedVisibility(state.pickerOpen, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(260)) { it }, exit = slideOutVertically(tween(220)) { it }) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                Column(Modifier.fillMaxWidth().height(this@BoxWithConstraints.maxHeight * PICKER_HEIGHT_FRACTION)
                    .shadow(24.dp, sheetShape, ambientColor = CameraColors.Background, spotColor = CameraColors.Background)
                    .clip(sheetShape).background(CameraColors.Sheet)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}) {
                    Box(Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally).size(36.dp, 4.dp)
                        .clip(RoundedCornerShape(2.dp)).background(CameraColors.EditorLine))
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("Pick a RAW", Modifier.weight(1f).semantics { heading() }, color = CameraColors.Text,
                            fontFamily = EditorSans, fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
                        Box(Modifier.size(20.dp).clickable(role = Role.Button, onClick = state::closePicker)
                            .languageSemantics { language -> contentDescription = language.text("Close") }) {
                            CameraIcon(R.drawable.ic_lucide_x, Modifier.fillMaxSize(), CameraColors.Text)
                        }
                    }
                    Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(CameraColors.Accent))
                        Text("Has a recipe. Only Unspektrawesome DNGs are shown.", color = CameraColors.Muted, fontFamily = EditorSans,
                            fontSize = 12.sp, lineHeight = 15.sp)
                    }
                    Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RawFilterChip("All RAW", !recipeOnly) { recipeOnly = false }
                        RawFilterChip("Recipe only", recipeOnly) { recipeOnly = true }
                    }
                    val shown = files.orEmpty().filter { it.uri !in state.excluded && (!recipeOnly || state.recipes[it.uri] == true) }
                    val groups = shown.groupBy { java.time.Instant.ofEpochMilli(it.takenAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
                    LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxWidth().weight(1f).fadeEdge(.15f, horizontal = false),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, bottom = bottomInset + 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        groups.forEach { (day, items) ->
                            item(key = "day-$day", span = { GridItemSpan(maxLineSpan) }) {
                                val today = java.time.LocalDate.now()
                                val relative = when (day) { today -> "Today"; today.minusDays(1) -> "Yesterday"; else -> null }
                                Text(relative ?: date(items.first().takenAt, "d MMM"), Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp)
                                    .semantics { heading() }, translate = relative != null, color = CameraColors.Muted,
                                    fontFamily = EditorSans, fontSize = 12.sp, lineHeight = 15.sp)
                            }
                            items(items, key = { it.uri.toString() }) { file ->
                                RawPickerCell(state, file, selected = state.file?.uri == file.uri) { state.pick(file) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val PICKER_HEIGHT_FRACTION = 665f / 915f

@Composable
private fun RawFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(9.dp)
    Box(Modifier.height(30.dp).clip(shape).background(if (selected) CameraColors.RawRaised else CameraColors.RawFilterIdle)
        .then(if (selected) Modifier.border(1.dp, CameraColors.Accent.copy(alpha = .5f), shape) else Modifier)
        .clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (selected) CameraColors.Text else CameraColors.Muted, fontFamily = EditorSans,
            fontSize = 12.5.sp, lineHeight = 15.sp, maxLines = 1)
    }
}

@Composable
private fun RawPickerCell(state: RawSourceState, file: RawSourceFile, selected: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val thumbnail = rememberThumbnail(state, context, file.uri)
    val shape = RoundedCornerShape(8.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(Modifier.aspectRatio(1f).drawWithContent {
        drawContent()
        if (selected || pressed) {
            // A ring 2 dp inside and 2 dp outside the cell's edge.
            val ring = 2.dp.toPx()
            drawRoundRect(CameraColors.Accent, Offset.Zero, size, androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
                style = Stroke(ring * 2))
        }
    }.clip(shape).background(CameraColors.RawFilterIdle)
        .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
        .languageSemantics { _ -> contentDescription = file.name }) {
        thumbnail?.let { androidx.compose.foundation.Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (state.recipes[file.uri] == true) Box(Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 3.dp).size(13.dp)
            .clip(CircleShape).background(CameraColors.RawShade), contentAlignment = Alignment.Center) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(CameraColors.Accent))
        }
        Box(Modifier.align(Alignment.BottomStart).padding(start = 5.dp, bottom = 5.dp).clip(RoundedCornerShape(5.dp))
            .background(CameraColors.RawGlass).padding(horizontal = 5.dp, vertical = 2.dp)) {
            Text("DNG", translate = false, color = CameraColors.Text, fontFamily = CameraTypography.Readout, fontSize = 9.sp,
                lineHeight = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = .04.em)
        }
    }
}
