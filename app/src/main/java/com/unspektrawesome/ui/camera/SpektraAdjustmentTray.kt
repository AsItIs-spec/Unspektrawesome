package com.unspektrawesome.ui.camera

import com.unspektrawesome.spektra.SpektraLook

import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
import androidx.activity.compose.BackHandler
import com.unspektrawesome.language.languageSemantics
import com.unspektrawesome.language.AppLanguage
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.unspektrawesome.language.LanguageText as Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.unspektrawesome.R
import com.unspektrawesome.spektra.SpektraFilmParams
import com.unspektrawesome.spektra.SpektraState
import com.unspektrawesome.spektra.SpektraStateRepository
import java.util.Locale
import kotlin.math.roundToInt

private val TrayAccent: Color get() = CameraColors.Accent
private val TrayMuted: Color get() = CameraColors.Muted

/** Roboto ships with the app so the editor looks the same on phones whose system font is different. */
private fun robotoWeight(weight: Int) = Font(R.font.roboto_variable, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
internal val EditorSans = FontFamily(robotoWeight(400), robotoWeight(500), robotoWeight(600))

private enum class SpektraPage(val label: String, val spokenLabel: String, val icon: Int) {
    FILM("Film", "Film", R.drawable.ic_lucide_film),
    PRINT("Print", "Print", R.drawable.ic_lucide_printer),
    CHROMA_DENOISE("Chroma DN", "Chroma Denoise", R.drawable.ic_lucide_palette),
    GRAIN("Grain", "Grain", R.drawable.ic_lucide_sparkles),
    HALATION("Halation", "Halation", R.drawable.ic_lucide_sun),
    DIFFUSION("Diffusion", "Diffusion", R.drawable.ic_lucide_cloud_fog),
    SCANNER("Scanner", "Scanner", R.drawable.ic_lucide_scan_line),
    OPTICS("Optics", "Optics", R.drawable.ic_lucide_aperture),
    OUTPUT("Output", "Output", R.drawable.ic_lucide_image_down),
    ADVANCED("Couplers", "Couplers", R.drawable.ic_lucide_link_2),
}

/** Whether a stage of the pipeline currently changes the picture, shown by the dot on its box. */
private fun SpektraPage.switchedOn(p: SpektraFilmParams): Boolean = when (this) {
    SpektraPage.FILM, SpektraPage.PRINT, SpektraPage.OUTPUT -> true
    SpektraPage.CHROMA_DENOISE -> p.exportChromaDenoise
    SpektraPage.GRAIN -> p.grainEnabled
    SpektraPage.HALATION -> p.halationEnabled
    SpektraPage.DIFFUSION -> p.cameraDiffusionEnabled || !p.isMonochromeFilm && p.printDiffusionEnabled
    SpektraPage.SCANNER -> p.scannerEnabled
    SpektraPage.OPTICS -> p.cameraUvFilterEnabled || p.cameraIrFilterEnabled
    SpektraPage.ADVANCED -> p.dirCouplersAmount > 0f
}

private val processLabels = listOf("Print simulation", "Scan negative", "Process negative")
private val renderOutputLabels = listOf(
    "Final preview", "Film density CMY", "Film density CMY + grain",
    "Film log raw", "Print log raw", "Print density CMY",
)
private val rgbToRawLabels = listOf("Hanatos 2025", "Mallett 2019", "Hanatos 2026", "Arctic 2026")
private val autoExposureLabels = listOf("Center weighted", "Median")
private val pushPullLabels = listOf("Standard", "Experimental")
private val printTimingLabels = listOf("Filtered enlarger", "APD printer density")
private val grainModelLabels = listOf("Preview", "Production", "Grain Synthesis")
private val filmFormatLabels = listOf(
    "Standard 8", "Super 8", "Standard 16", "Super 16",
    "Standard 35", "Super 35", "Standard 65", "IMAX 70",
)
private val diffusionFamilyLabels = listOf(
    "Glimmerglass", "Black Pro-Mist", "Pro-Mist", "CineBloom",
)

private val SPEKTRA_COLOR_SPACE_LABELS = listOf(
    "ARRI LogC4",
    "ARRI LogC3 EI800",
    "BMDFilm WideGamut Gen5",
    "DaVinci Intermediate WideGamut",
    "RED Log3G10 REDWideGamutRGB",
    "Sony S-Log3 S-Gamut3",
    "Sony S-Log3 S-Gamut3.Cine",
    "Canon Log2 CinemaGamut D55",
    "Canon Log3 CinemaGamut D55",
    "Panasonic V-Log V-Gamut",
    "ACES2065-1",
    "ACEScg",
    "ACEScct",
    "ACEScc",
    "Linear Rec.2020",
    "Linear Rec.709",
    "Linear P3-D65",
    "sRGB",
    "Display P3",
    "ProPhoto RGB",
    "Adobe RGB (1998)",
    "DCI-P3",
    "P3-D65 Gamma 2.2",
    "P3-D65 Gamma 2.6",
    "Rec.709 Gamma 2.2",
    "Rec.709 Gamma 2.4"
)
private val SPEKTRA_OUTPUT_ROLE_LABELS = listOf("Display Out SDR", "Display Out HDR", "Scene Handoff")
private val SPEKTRA_HDR_PRESET_LABELS = listOf("PQ 1000", "PQ 4000", "HLG 1000", "Custom")
private val SPEKTRA_HDR_TRANSFER_LABELS = listOf("Rec.2100 ST2084 (PQ)", "Rec.2100 HLG")
private val SPEKTRA_HDR_TONE_MAPPING_LABELS = listOf("Soft Rolloff", "Hard Clip")

/** Height the editor asks for when it opens in a large-screen panel. */
internal fun spektraEditorPreferredHeight(fontScale: Float): Dp = 460.dp * fontScale.coerceIn(1f, 1.3f)

/**
 * The profile editor. On phones it is a bottom sheet ([sheet]) that draws its own paper, handle and the room for the
 * navigation bar ([bottomInset]); on large screens it fills the panel it is placed in.
 */
@Composable
internal fun SpektraAdjustmentTray(
    state: SpektraState,
    repository: SpektraStateRepository,
    onClose: () -> Unit,
    landscape: Boolean,
    menuRotationDegrees: Float,
    modifier: Modifier = Modifier,
    onSaved: () -> Unit = onClose,
    onSaveBounds: (Rect) -> Unit = {},
    onContentHeightChanged: (Dp) -> Unit = {},
    videoMode: Boolean = false,
    manualExposureOnly: Boolean = false,
    sheet: Boolean = false,
    bottomInset: Dp = 0.dp,
) {
    var savedPage by rememberSaveable { mutableStateOf(SpektraPage.FILM) }
    val pages = SpektraPage.entries.filterNot {
        state.params.isMonochromeFilm && it == SpektraPage.PRINT || videoMode &&
        (it in setOf(SpektraPage.CHROMA_DENOISE, SpektraPage.GRAIN) ||
            state.params.isMonochromeFilm && it == SpektraPage.SCANNER) }
    val selectedPage = savedPage.takeIf { it in pages } ?: SpektraPage.FILM
    var saving by rememberSaveable { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    val editorPreferences = LocalContext.current.getSharedPreferences("editor-controls", android.content.Context.MODE_PRIVATE)
    var sensitivity by rememberSaveable {
        mutableStateOf(runCatching {
            EditorSliderSensitivity.valueOf(editorPreferences.getString("slider_sensitivity", "MEDIUM")!!)
        }.getOrDefault(EditorSliderSensitivity.MEDIUM))
    }
    val profiles by repository.customProfiles.profiles.collectAsState()
    val selectedId by repository.selectedProfileId.collectAsState()
    val profile = profiles.firstOrNull { it.id == selectedId }
    val controls = AdjustmentBuilder().apply {
        val update: (SpektraFilmParams) -> Unit = { next -> repository.updateParams { next } }
        when (selectedPage) {
            SpektraPage.FILM -> FilmPage(state.params, update, videoMode, manualExposureOnly)
            SpektraPage.PRINT -> PrintPage(state.params, update)
            SpektraPage.CHROMA_DENOISE -> ChromaDenoisePage(state.params, update)
            SpektraPage.GRAIN -> GrainPage(state.params, update)
            SpektraPage.HALATION, SpektraPage.DIFFUSION, SpektraPage.SCANNER -> LookPage(state.params, update, videoMode)
            SpektraPage.OPTICS -> OpticsPage(state.params, update)
            SpektraPage.OUTPUT -> OutputPage(state.params, update)
            SpektraPage.ADVANCED -> AdvancedPage(state.params, update, videoMode)
        }
    }.controls.filter {
        when (selectedPage) {
            SpektraPage.HALATION -> it.section == "HALATION"
            SpektraPage.DIFFUSION -> it.section == "DIFFUSION"
            SpektraPage.SCANNER -> it.section == "SCANNER"
            else -> true
        }
    }
    val density = LocalDensity.current
    val preferredHeight = spektraEditorPreferredHeight(density.fontScale)
    LaunchedEffect(preferredHeight) { onContentHeightChanged(preferredHeight) }
    // The stage dots are ringed in the colour behind them, so they read as cut out of the paper.
    val ringColor = if (sheet) CameraColors.Sheet else CameraColors.Background
    CompositionLocalProvider(LocalEditorSliderSensitivity provides sensitivity,
        LocalCycleEditorSliderSensitivity provides {
            sensitivity = sensitivity.next()
            editorPreferences.edit().putString("slider_sensitivity", sensitivity.name).apply()
        }) {
        Column(modifier.testTag("Advanced editor")
            .then(if (sheet) Modifier.clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(CameraColors.Sheet)
                .drawBehind { drawRect(CameraColors.Text.copy(alpha = .06f), size = Size(size.width, 1.dp.toPx())) }
                .clickable(interactionSource = null, indication = null) {}
                else Modifier)) {
            if (sheet) Box(Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally).size(36.dp, 4.dp)
                .clip(RoundedCornerShape(2.dp)).background(CameraColors.EditorLine))
            EditorHeader(
                spektraOn = state.params.enabled,
                canUndo = repository.canUndo(),
                onSpektra = { repository.updateParams { it.copy(enabled = !it.enabled) } },
                onUndo = { repository.undo() },
                onResetAll = { confirmReset = true },
                onSave = { saving = true },
                onApply = onClose,
                saveModifier = Modifier.onGloballyPositioned { onSaveBounds(it.boundsInRoot()) })
            PipelineStrip(pages, selectedPage, state.params, ringColor) { savedPage = it }
            Box(Modifier.weight(1f).fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp + bottomInset)) {
                key(selectedPage, videoMode) { StageCard(controls) }
            }
        }
    }
    if (confirmReset) ResetLookDialog(menuRotationDegrees, onDismiss = { confirmReset = false }, onConfirm = {
        repository.reset()
        confirmReset = false
    })
    if (saving) SpektraProfileDialog(repository, profile, onDismiss = { saving = false }, onSaved = {
        saving = false
        onSaved()
    })
}

/** The spektrafilm switch, Undo and Reset all on the left; Save and Apply now on the right. */
@Composable
private fun EditorHeader(spektraOn: Boolean, canUndo: Boolean, onSpektra: () -> Unit, onUndo: () -> Unit,
    onResetAll: () -> Unit, onSave: () -> Unit, onApply: () -> Unit, saveModifier: Modifier) {
    val tools: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EditorIconButton(R.drawable.ic_lucide_power, if (spektraOn) TrayAccent else CameraColors.Muted,
                Modifier.toggleable(spektraOn, role = Role.Switch, onValueChange = { onSpektra() })
                    .languageSemantics { language -> contentDescription = "spektrafilm" })
            EditorIconButton(R.drawable.ic_lucide_undo_2, CameraColors.Text.copy(alpha = if (canUndo) 1f else .38f),
                Modifier.clickable(enabled = canUndo, role = Role.Button, onClick = onUndo)
                    .languageSemantics { language -> contentDescription = language.text("Undo") })
            EditorIconButton(R.drawable.ic_lucide_rotate_ccw, CameraColors.Text,
                Modifier.clickable(role = Role.Button, onClick = onResetAll)
                    .languageSemantics { language -> contentDescription = language.text("Reset all") })
        }
    }
    val buttons: @Composable () -> Unit = {
        EditorButton("Save", R.drawable.ic_lucide_bookmark_plus, filled = false, modifier = saveModifier, onClick = onSave)
        EditorButton("Apply now", null, filled = true, onClick = onApply)
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp)) {
        if (maxWidth < 340.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tools()
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
        } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            tools()
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
        }
    }
}

/** A square raised button with one icon, the same height as Save. */
@Composable
private fun EditorIconButton(icon: Int, tint: Color, modifier: Modifier) {
    Box(Modifier.size(EditorButtonHeight).clip(RoundedCornerShape(10.dp)).background(CameraColors.MenuSelectedCard)
        .then(modifier), contentAlignment = Alignment.Center) {
        CameraIcon(icon, Modifier.size(17.dp), tint)
    }
}

private val EditorButtonHeight = 34.dp

/** Save, Apply now and Reset all: an outlined or a lime button with an optional icon. */
@Composable
private fun EditorButton(label: String, icon: Int?, filled: Boolean, modifier: Modifier = Modifier, height: Dp = 34.dp,
    radius: Dp = 10.dp, onClick: () -> Unit) {
    val shape = RoundedCornerShape(radius)
    Row(modifier.height(height).clip(shape)
        .then(if (filled) Modifier.background(TrayAccent) else Modifier.border(1.dp, CameraColors.EditorButtonBorder, shape))
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val ink = if (filled) CameraColors.OnAccent else CameraColors.Text
        icon?.let { CameraIcon(it, Modifier.size(15.dp), ink) }
        Text(label, color = ink, fontFamily = EditorSans, fontSize = 13.5.sp, lineHeight = 16.sp,
            fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

private val StageWidth = 58.dp
private val StageConnector = 10.dp

/** The stages of the look in processing order. The selected stage's settings open in the card below. */
@Composable
private fun PipelineStrip(pages: List<SpektraPage>, selected: SpektraPage, params: SpektraFilmParams, ringColor: Color,
    onSelect: (SpektraPage) -> Unit) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("Advanced categories")) {
        val viewport = with(density) { maxWidth.toPx() }
        // Brings the selected stage to the middle of the row, as far as the row can scroll.
        LaunchedEffect(selected, pages, viewport) {
            val index = pages.indexOf(selected).coerceAtLeast(0)
            val center = with(density) { (16.dp + (StageWidth + StageConnector) * index + StageWidth / 2).toPx() }
            scroll.animateScrollTo((center - viewport / 2).roundToInt().coerceIn(0, scroll.maxValue))
        }
        // The right edge fade eases out over the last stretch of scrolling, so the last stage ends fully lit.
        Row(Modifier.fillMaxWidth().fadeEdge(.16f, horizontal = true) {
                ((scroll.maxValue - scroll.value) / StageFadeDistance.toPx()).coerceIn(0f, 1f)
            }
            .horizontalScroll(scroll)
            .padding(start = 16.dp, end = 10.dp, top = 14.dp)) {
            pages.forEachIndexed { index, page ->
                if (index > 0) Box(Modifier.padding(top = 21.dp).size(StageConnector, 2.dp).background(CameraColors.EditorLine))
                PipelineStage(page, page == selected, page.switchedOn(params), ringColor) { onSelect(page) }
            }
        }
    }
}

@Composable
private fun PipelineStage(page: SpektraPage, selected: Boolean, on: Boolean, ringColor: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(13.dp)
    Column(Modifier.width(StageWidth).selectable(selected, role = Role.Tab, onClick = onClick)
        .languageSemantics { language ->
            contentDescription = language.text(page.spokenLabel)
            stateDescription = language.text(if (on) "On" else "Off")
        },
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(44.dp).drawWithContent {
            drawContent()
            // The on/off dot sits on the top right corner, 2 dp outside the box.
            val dot = Offset(size.width + 2.dp.toPx() - 4.5.dp.toPx(), -2.dp.toPx() + 4.5.dp.toPx())
            drawCircle(ringColor, 6.5.dp.toPx(), dot)
            drawCircle(if (on) TrayAccent else CameraColors.StageDotOff, 4.5.dp.toPx(), dot)
        }) {
            Box(Modifier.matchParentSize().clip(shape)
                .background(if (selected) CameraColors.MenuSelectedCard else CameraColors.MenuCard)
                .then(if (selected) Modifier.border(1.5.dp, TrayAccent, shape) else Modifier),
                contentAlignment = Alignment.Center) {
                val ink = when {
                    selected -> TrayAccent
                    !on -> CameraColors.Faint
                    else -> CameraColors.Text
                }
                CameraIcon(page.icon, Modifier.size(19.dp), ink)
            }
        }
        Text(page.label, Modifier.padding(top = 6.dp), color = if (selected) CameraColors.Text else TrayMuted,
            fontFamily = EditorSans, fontSize = 10.sp, lineHeight = 11.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/**
 * Every setting of the open stage, stacked. The card scrolls inside itself and fades out while more is below.
 * A setting with a long list of choices turns the whole card into that list, so the viewfinder stays in view.
 */
@Composable
private fun StageCard(controls: List<Adjustment>) {
    val scroll = rememberScrollState()
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    val open = controls.firstOrNull { it.key == openKey && it.picker != null }
    BackHandler(open != null) { openKey = null }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CameraColors.MenuCard)) {
        AnimatedContent(open, Modifier.fillMaxWidth(), contentKey = { it?.key },
            transitionSpec = {
                val forward = targetState != null
                (slideInHorizontally(tween(220)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(220)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(160)))
            }) { shown ->
            if (shown != null) PickerList(shown.label, shown.picker!!) { openKey = null }
            else CompositionLocalProvider(LocalOpenPicker provides { openKey = it }) {
                Column(Modifier.fillMaxWidth()
                    .then(if (scroll.canScrollForward) Modifier.fadeEdge(.14f, horizontal = false) else Modifier)
                    .verticalScroll(scroll).padding(14.dp).testTag("Advanced settings")) {
                    controls.forEachIndexed { index, control ->
                        if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(CameraColors.EditorDivider))
                        control.content(index == 0)
                    }
                }
            }
        }
    }
}

/** The choices of one setting filling the card. Each tap applies at once; the back row returns to the settings. */
@Composable
private fun PickerList(label: String, picker: Picker, onBack: () -> Unit) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(Unit) {
        // Opens with the current choice in view, a couple of rows from the top.
        scroll.scrollTo(with(density) { (PickerRowHeight * (picker.value - 2).coerceAtLeast(0)).roundToPx() })
    }
    Column(Modifier.fillMaxWidth().testTag("Editor option list")) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onBack)
            .languageSemantics { language -> contentDescription = language.text("Back") + ", " + language.text(label) }
            .padding(start = 10.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            CameraIcon(R.drawable.ic_lucide_chevron_right, Modifier.size(18.dp).graphicsLayer { rotationZ = 180f }, TrayAccent)
            Text(label, Modifier.weight(1f).padding(start = 6.dp), color = CameraColors.Text, fontFamily = EditorSans,
                fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(CameraColors.EditorDivider))
        Column(Modifier.fillMaxWidth()
            .then(if (scroll.canScrollForward) Modifier.fadeEdge(.14f, horizontal = false) else Modifier)
            .verticalScroll(scroll).padding(horizontal = 14.dp, vertical = 4.dp).selectableGroup()) {
            picker.options.forEachIndexed { index, option ->
                val on = index == picker.value
                Row(Modifier.fillMaxWidth().heightIn(min = PickerRowHeight)
                    .selectable(on, role = Role.RadioButton) { picker.onChange(index) }
                    .padding(start = 2.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(option, Modifier.weight(1f).padding(end = 12.dp), color = if (on) TrayAccent else CameraColors.Text,
                        fontFamily = EditorSans, fontSize = 14.sp, lineHeight = 17.sp,
                        fontWeight = if (on) FontWeight.Medium else FontWeight.Normal)
                    RadioMark(on)
                }
            }
        }
    }
}

private val PickerRowHeight = 40.dp

/** Lets a picker row ask its card to show the picker's list. */
private val LocalOpenPicker = staticCompositionLocalOf<(String) -> Unit> { {} }

/** Fades the content out over the last [fraction] of its width or height; [strength] scales how far it fades. */
internal fun Modifier.fadeEdge(fraction: Float, horizontal: Boolean, strength: Density.() -> Float = { 1f }) = graphicsLayer {
    compositingStrategy = CompositingStrategy.Offscreen
}.drawWithContent {
    drawContent()
    val stops = arrayOf(1f - fraction to Color.Black, 1f to Color.Black.copy(alpha = 1f - strength()))
    drawRect(if (horizontal) Brush.horizontalGradient(*stops) else Brush.verticalGradient(*stops), blendMode = BlendMode.DstIn)
}

@Composable
private fun EditorSwitch(checked: Boolean) {
    Box(Modifier.size(36.dp, 20.dp).clip(RoundedCornerShape(10.dp))
        .background(if (checked) TrayAccent else CameraColors.SwitchTrackOff)) {
        Box(Modifier.padding(start = if (checked) 19.dp else 3.dp, top = 3.dp).size(14.dp).clip(CircleShape)
            .background(if (checked) CameraColors.OnAccent else CameraColors.SwitchKnobOff))
    }
}

/** A setting chosen from a long list, kept as data so its card can show the list with the current value. */
private class Picker(val value: Int, val options: List<String>, val onChange: (Int) -> Unit)

private data class Adjustment(val section: String, val label: String, val picker: Picker? = null,
    val content: @Composable (first: Boolean) -> Unit) {
    val key get() = "$section/$label"
}

private class AdjustmentBuilder {
    val controls = mutableListOf<Adjustment>()
    private var section = ""
    fun Section(title: String) { section = title }
    fun Hint(text: String) {
        val previous = controls.removeAt(controls.lastIndex)
        controls += previous.copy(content = { first ->
            previous.content(first)
            Text(text, Modifier.padding(start = 2.dp, end = 2.dp, bottom = 10.dp), color = TrayMuted,
                fontFamily = EditorSans, fontSize = 11.sp, lineHeight = 14.sp)
        })
    }
    fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        controls += Adjustment(section, label) { first ->
            Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange)
                .padding(start = 2.dp, end = 2.dp, top = if (first) 2.dp else 11.dp, bottom = 11.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f).padding(end = 12.dp), color = TrayMuted, fontFamily = EditorSans,
                    fontSize = 13.sp, lineHeight = 16.sp)
                EditorSwitch(checked)
            }
        }
    }
    fun OptionRow(label: String, value: Int, labels: List<String>, selectableLabels: List<String> = labels, onChange: (Int) -> Unit) {
        if (selectableLabels.size <= 4) controls += Adjustment(section, label) { first ->
            RadioOptions(label, value, selectableLabels, first, onChange)
        } else {
            val key = "$section/$label"
            controls += Adjustment(section, label, Picker(value, selectableLabels, onChange)) { first ->
                val openPicker = LocalOpenPicker.current
                PickerOption(label, labels.getOrNull(value).orEmpty(), first) { openPicker(key) }
            }
        }
    }
    fun FloatRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, default: Float = 0f,
        formatter: (Float) -> String = ::formatThree, enabled: Boolean = true, integer: Boolean = false, onChange: (Float) -> Unit) {
        controls += Adjustment(section, label) { first -> FloatControl(label, value, range, default, formatter, enabled, integer, first, onChange) }
    }
    fun IntRow(label: String, value: Int, range: IntRange, default: Int, formatter: (Float) -> String = ::formatZero,
        enabled: Boolean = true, onChange: (Int) -> Unit) {
        FloatRow(label, value.toFloat(), range.first.toFloat()..range.last.toFloat(), default.toFloat(), formatter,
            enabled = enabled, integer = true) {
            onChange(it.roundToInt().coerceIn(range))
        }
    }
}

/** Up to four options: a caption and a grid of radio buttons in two columns. */
@Composable
private fun RadioOptions(label: String, value: Int, options: List<String>, first: Boolean, onChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = if (first) 0.dp else 11.dp)) {
        Text(label, color = TrayMuted, fontFamily = EditorSans, fontSize = 12.sp, lineHeight = 14.sp)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 6.dp, bottom = 10.dp)
            .testTag("Advanced options")) {
            val columns = if (maxWidth < 260.dp * LocalDensity.current.fontScale) 1 else 2
            Column {
                options.chunked(columns).forEachIndexed { rowIndex, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.forEachIndexed { column, option ->
                            val index = rowIndex * columns + column
                            val on = index == value
                            Row(Modifier.weight(1f).selectable(on, role = Role.RadioButton) { onChange(index) }
                                .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                RadioMark(on)
                                Text(option, color = if (on) CameraColors.Text else TrayMuted, fontFamily = EditorSans,
                                    fontSize = 14.sp, lineHeight = 17.sp)
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RadioMark(on: Boolean) {
    Canvas(Modifier.size(16.dp)) {
        val ring = (if (on) 5.dp else 1.5.dp).toPx()
        drawCircle(if (on) TrayAccent else CameraColors.RadioRing, size.minDimension / 2 - ring / 2, style = Stroke(ring))
    }
}

/** Five or more options: the current value on one row; tapping it turns the card into the full list. */
@Composable
private fun PickerOption(label: String, current: String, first: Boolean, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen)
        .padding(start = 2.dp, end = 2.dp, top = if (first) 2.dp else 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp), color = TrayMuted, fontFamily = EditorSans,
            fontSize = 13.sp, lineHeight = 16.sp)
        Text(current, Modifier.widthIn(max = 220.dp), color = CameraColors.Text,
            fontFamily = EditorSans, fontSize = 14.sp, lineHeight = 17.sp, textAlign = TextAlign.End,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        CameraIcon(R.drawable.ic_lucide_chevron_right, Modifier.padding(start = 6.dp).size(15.dp))
    }
}

/** A number setting: label, slider sensitivity, the value (tap to type one) and Reset, with the slider below. */
@Composable
private fun FloatControl(label: String, value: Float, range: ClosedFloatingPointRange<Float>, default: Float,
    formatter: (Float) -> String, enabled: Boolean, integer: Boolean, first: Boolean, onChange: (Float) -> Unit) {
    var enteringValue by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().alpha(if (enabled) 1f else .38f)
        .padding(start = 2.dp, end = 2.dp, top = if (first) 2.dp else 10.dp, bottom = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f).padding(end = 10.dp), color = TrayMuted, fontFamily = EditorSans,
                fontSize = 13.sp, lineHeight = 16.sp)
            EditorSensitivityButton(enabled)
            val boxShape = RoundedCornerShape(9.dp)
            Box(Modifier.padding(start = 10.dp).defaultMinSize(64.dp, 32.dp).clip(boxShape)
                .border(1.dp, CameraColors.EditorLine, boxShape)
                .clickable(enabled = enabled, role = Role.Button) { enteringValue = true }
                .languageSemantics { language -> contentDescription = language.format("Enter {label}", mapOf("label" to label)) }
                .padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                Text(formatter(value), translate = false, color = TrayAccent, fontFamily = CameraTypography.Readout,
                    fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
            Text("Reset", Modifier.padding(start = 10.dp).clickable(enabled = enabled, role = Role.Button) {
                onChange(default.coerceIn(range))
            }.languageSemantics { language -> contentDescription = language.format("Reset {label}", mapOf("label" to label)) },
                color = TrayMuted, fontFamily = EditorSans, fontSize = 12.5.sp, lineHeight = 15.sp)
        }
        // The track sits 10 dp under the values; the taller touch area is centred on it.
        CameraCompactSlider(value = value.coerceIn(range), onValueChange = onChange, valueRange = range, enabled = enabled,
            minimumHeight = 24.dp, thumbSize = 18.dp, valueStep = if (integer) 1f else null,
            modifier = Modifier.fillMaxWidth().height(24.dp).languageSemantics { language -> contentDescription = language.text(label) },
            sensitivity = LocalEditorSliderSensitivity.current.scale, requireThumb = false,
            onReset = { onChange(default.coerceIn(range)) }, editorDefault = default.coerceIn(range))
    }
    if (enteringValue && enabled) EditorValueDialog(label, value, range, integer,
        onDismiss = { enteringValue = false }, onApply = onChange, displayedValue = formatter(value))
}

/** A gauge whose needle shows the slider sensitivity; a tap switches to the next one. */
@Composable
private fun EditorSensitivityButton(enabled: Boolean) {
    val sensitivity = LocalEditorSliderSensitivity.current
    val cycle = LocalCycleEditorSliderSensitivity.current
    Canvas(Modifier.size(20.dp).testTag("Slider sensitivity")
        .languageSemantics { language ->
            contentDescription = language.format("Slider sensitivity: {value}", mapOf("value" to sensitivity.label))
            stateDescription = language.text(sensitivity.label)
        }.clickable(enabled = enabled, role = Role.Button,
            onClickLabel = AppLanguage.format("Switch to {label}", mapOf("label" to sensitivity.next().label)), onClick = cycle)) {
        // Drawn on the gauge icon's 24 unit grid: a 10 unit dial open at the bottom and a needle from its centre.
        val unit = size.width / 24f
        val stroke = 1.6f * unit
        val radius = 10f * unit
        drawArc(TrayAccent, 140.97f, 258.06f, false, Offset(2f * unit, 2f * unit), Size(radius * 2, radius * 2),
            style = Stroke(stroke, cap = StrokeCap.Round))
        // Low leans left, Mid points straight up and High leans right, evenly spaced over the dial.
        val angle = Math.toRadians(when (sensitivity) {
            EditorSliderSensitivity.LOW -> 220.0
            EditorSliderSensitivity.MEDIUM -> 270.0
            EditorSliderSensitivity.HIGH -> 320.0
        })
        val pivot = Offset(12f * unit, 14f * unit)
        val length = 5.657f * unit
        drawLine(TrayAccent, pivot, pivot + Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat()) * length,
            stroke, StrokeCap.Round)
    }
}

private fun AdjustmentBuilder.ChromaDenoisePage(p: SpektraFilmParams, update: (SpektraFilmParams) -> Unit) {
    Section("CHROMA DENOISE")
    SwitchRow("Enabled", p.exportChromaDenoise) { update(p.copy(exportChromaDenoise = it)) }
    Hint("Reduce color noise in saved photos before spektrafilm. Saved with each custom profile.")
    FloatRow("Strength", p.chromaDenoiseStrength, 0f..1f, SpektraFilmParams().chromaDenoiseStrength,
        formatter = { "${(it * 100).roundToInt()}%" }, enabled = p.exportChromaDenoise) {
        update(p.copy(chromaDenoiseStrength = it))
    }
    Hint(if (p.exportChromaDenoise) "Smooth colored speckles while keeping brightness detail."
        else "Enable Chroma Denoise to adjust strength. Your saved strength is kept while off.")
}

private val dynamicRangePresetLabels = com.unspektrawesome.spektra.DynamicRangeMath.presets.map { "DR$it%" } + "Custom"
private val dynamicRangeModeLabels = listOf("Film Native", "Classic DR V1", "Classic DR V2 (Experimental)", "Classic DR V3 - Film Aware")

private fun AdjustmentBuilder.FilmPage(p: SpektraFilmParams, update: (SpektraFilmParams) -> Unit,
    videoMode: Boolean, manualExposureOnly: Boolean) {
    Section("FILM")
    OptionRow("RGB to Raw", p.rgbToRawMethod, rgbToRawLabels) { update(p.copy(rgbToRawMethod = it)) }
    OptionRow("Stock", p.film, SpektraFilmParams.FILM_LABELS) { update(SpektraLook.stock(p, it)) }
    OptionRow("Film Format", p.filmFormat, filmFormatLabels) { update(p.copy(filmFormat = it)) }
    SwitchRow("Enabled", p.dynamicRangeEnabled) {
        update(p.copy(dynamicRangeEnabled = it))
    }
    val drPresetIndex = com.unspektrawesome.spektra.DynamicRangeMath.presets.indexOf(p.dynamicRangePercent)
        .let { if (it >= 0) it else dynamicRangePresetLabels.lastIndex }
    OptionRow("Dynamic Range", drPresetIndex, dynamicRangePresetLabels) {
        if (it in com.unspektrawesome.spektra.DynamicRangeMath.presets.indices)
            update(p.copy(dynamicRangePercent = com.unspektrawesome.spektra.DynamicRangeMath.presets[it]))
    }
    IntRow("Custom DR (%)", p.dynamicRangePercent, 100..1600, 100, enabled = p.dynamicRangeEnabled) {
        update(p.copy(dynamicRangePercent = it))
    }
    OptionRow("DR Processing", p.dynamicRangeProcessingMode - 1, dynamicRangeModeLabels) {
        update(p.copy(dynamicRangeProcessingMode = it + 1))
    }
    if (p.dynamicRangePercent > 100 &&
        p.dynamicRangeProcessingMode == com.unspektrawesome.spektra.DynamicRangeMath.ProcessingMode.CLASSIC_DR_V3.shaderValue) {
        IntRow("DR Highlights", p.dynamicRangeHighlights, -3..3, 0,
            formatter = { String.format(Locale.ROOT, "%+d", it.roundToInt()) }) {
            update(p.copy(dynamicRangeHighlights = it))
        }
    }
    SwitchRow("Apply DR to manual exposure", p.applyDynamicRangeToManualExposure) {
        update(p.copy(applyDynamicRangeToManualExposure = it))
    }
    Hint("DR protection uses a capture-only shutter reduction at fixed ISO for Android Auto and Unspektra AE. Manual exposure is unchanged unless Apply DR to manual exposure is enabled. Sensor limits can reduce achieved protection.")
    FloatRow("Exposure EV", p.filmExposureEv, -8f..8f, 0f, ::formatEv) { update(p.copy(filmExposureEv = it)) }
    if (!manualExposureOnly) {
        SwitchRow("Auto Exposure", p.autoExposure) { update(p.copy(autoExposure = it)) }
        OptionRow("Auto Exposure Meter", p.autoExposureMethod, autoExposureLabels) { update(p.copy(autoExposureMethod = it)) }
    }
    OptionRow("Push / Pull Mode", p.filmPushPullMode, pushPullLabels) { update(p.copy(filmPushPullMode = it)) }
    FloatRow("Film Push / Pull Stops", p.filmPushPullStops, -2f..2f, 0f, ::formatEv) { update(p.copy(filmPushPullStops = it)) }
    if (!p.isMonochromeFilm) {
        FloatRow("Negative Bleach Bypass", p.negativeBleachBypassAmount, 0f..1f) { update(p.copy(negativeBleachBypassAmount = it)) }
        FloatRow("Leuco-Cyan Coupling", p.negativeLeucoCyanCoupling, 0f..2f, 1f) { update(p.copy(negativeLeucoCyanCoupling = it)) }
    }
    FloatRow("Gamma", p.filmGamma, 0.1f..2f, 1f) { update(p.copy(filmGamma = it)) }
}

private fun AdjustmentBuilder.PrintPage(p: SpektraFilmParams, update: (SpektraFilmParams) -> Unit) {
    Section("PRINT")
    OptionRow("Paper", p.paper, SpektraFilmParams.PAPER_LABELS) { update(p.copy(paper = it)) }
    OptionRow("Print Timing", p.printTiming, printTimingLabels) { update(p.copy(printTiming = it)) }
    FloatRow("Exposure EV", p.printExposureEv, -5f..5f, 0f, ::formatEv) { update(p.copy(printExposureEv = it)) }
    FloatRow("Print Push / Pull Stops", p.printPushPullStops, -2f..2f, 0f, ::formatEv) { update(p.copy(printPushPullStops = it)) }
    FloatRow("Print Bleach Bypass", p.printBleachBypassAmount, 0f..1f) { update(p.copy(printBleachBypassAmount = it)) }
    FloatRow("Gamma", p.printGamma, 0.1f..2f, 1f) { update(p.copy(printGamma = it)) }
    FloatRow("Shadow Shape", p.printShadowShape, -1f..1f) { update(p.copy(printShadowShape = it)) }
    FloatRow("Highlight Shape", p.printHighlightShape, -1f..1f) { update(p.copy(printHighlightShape = it)) }
    Section("FUJI-INSPIRED IMAGE CONTROLS")
    FloatRow("Highlight Tone", p.highlightTone, -2f..4f, 0f, ::formatSignedHalf) {
        update(p.copy(highlightTone = (it * 2f).roundToInt() / 2f))
    }
    FloatRow("Shadow Tone", p.shadowTone, -2f..4f, 0f, ::formatSignedHalf) {
        update(p.copy(shadowTone = (it * 2f).roundToInt() / 2f))
    }
    IntRow("Sharpness", p.sharpness, -4..4, 0, ::formatSignedInt) {
        update(p.copy(sharpness = it))
    }
    IntRow("Clarity", p.clarity, -5..5, 0, ::formatSignedInt) {
        update(p.copy(clarity = it))
    }
    Hint("Saved JPEGs and redevelopment only; the live preview is unchanged.")
    FloatRow("C Filter", p.filterC, 0f..120f, formatter = ::formatOne) { update(p.copy(filterC = it)) }
    FloatRow("M Filter Shift", p.filterMShift, -60f..60f, formatter = ::formatOne) { update(p.copy(filterMShift = it)) }
    FloatRow("Y Filter Shift", p.filterYShift, -60f..60f, formatter = ::formatOne) { update(p.copy(filterYShift = it)) }
    FloatRow("Preflash Exposure", p.preflashExposure, 0f..1f) { update(p.copy(preflashExposure = it)) }
    FloatRow("Preflash M Filter Shift", p.preflashMFilterShift, -60f..60f, formatter = ::formatOne) { update(p.copy(preflashMFilterShift = it)) }
    FloatRow("Preflash Y Filter Shift", p.preflashYFilterShift, -60f..60f, formatter = ::formatOne) { update(p.copy(preflashYFilterShift = it)) }
    SwitchRow("Gang Printer Points", p.printerLightsGang) { update(p.copy(printerLightsGang = it)) }
    FloatRow("Printer Point R", p.printerLightsR, -24f..24f, formatter = ::formatOne) { update(p.copy(printerLightsR = it)) }
    FloatRow("Printer Point G", p.printerLightsG, -24f..24f, formatter = ::formatOne) { update(p.copy(printerLightsG = it)) }
    FloatRow("Printer Point B", p.printerLightsB, -24f..24f, formatter = ::formatOne) { update(p.copy(printerLightsB = it)) }
    SwitchRow("Printer Point Calibration", p.printerLightCalibration) { update(p.copy(printerLightCalibration = it)) }
}

private fun AdjustmentBuilder.GrainPage(p: SpektraFilmParams, update: (SpektraFilmParams) -> Unit) {
    Section("GRAIN")
    SwitchRow("Enabled", p.grainEnabled) { update(p.copy(grainEnabled = it)) }
    OptionRow("Model", p.grainModel, grainModelLabels, selectableLabels = grainModelLabels.take(2)) { update(p.copy(grainModel = it)) }
    if (p.isMonochromeFilm) {
        if (p.grainModel == 2) {
            FloatRow("Amount", p.grainSynthesisAmount, 0f..2f, 1f) { update(p.copy(grainSynthesisAmount = it)) }
            FloatRow("Size", p.grainSynthesisSize, 0.1f..5f, 1f) { update(p.copy(grainSynthesisSize = it)) }
        } else {
            FloatRow("Amount", p.grainAmount, 0f..2f, 1f) { update(p.copy(grainAmount = it)) }
            FloatRow("Size", p.grainParticleAreaUm2 / 0.1f, 0.1f..5f, 1f) { update(p.copy(grainParticleAreaUm2 = it * 0.1f)) }
        }
        return
    }
    FloatRow("Amount", p.grainAmount, 0f..2f, 1f) { update(p.copy(grainAmount = it)) }
    FloatRow("Saturation", p.grainSaturation, 0f..1f, 1f) { update(p.copy(grainSaturation = it)) }
    FloatRow("Particle Area um2", p.grainParticleAreaUm2, 0.01f..5f, 0.1f) { update(p.copy(grainParticleAreaUm2 = it)) }
    SwitchRow("Sublayers", p.grainSublayersEnabled) { update(p.copy(grainSublayersEnabled = it)) }
    IntRow("Sub Layer Count", p.grainSubLayerCount, 1..8, 1) { update(p.copy(grainSubLayerCount = it)) }
    FloatRow("Particle Scale R", p.grainParticleScaleR, 0f..8f, 1.2f) { update(p.copy(grainParticleScaleR = it)) }
    FloatRow("Particle Scale G", p.grainParticleScaleG, 0f..8f, 1f) { update(p.copy(grainParticleScaleG = it)) }
    FloatRow("Particle Scale B", p.grainParticleScaleB, 0f..8f, 2.5f) { update(p.copy(grainParticleScaleB = it)) }
    FloatRow("Layer Scale 0", p.grainParticleScaleLayer0, 0f..8f, 6f) { update(p.copy(grainParticleScaleLayer0 = it)) }
    FloatRow("Layer Scale 1", p.grainParticleScaleLayer1, 0f..8f, 1f) { update(p.copy(grainParticleScaleLayer1 = it)) }
    FloatRow("Layer Scale 2", p.grainParticleScaleLayer2, 0f..8f, 0.4f) { update(p.copy(grainParticleScaleLayer2 = it)) }
    FloatRow("Density Min R", p.grainDensityMinR, 0f..1f, 0.04f) { update(p.copy(grainDensityMinR = it)) }
    FloatRow("Density Min G", p.grainDensityMinG, 0f..1f, 0.05f) { update(p.copy(grainDensityMinG = it)) }
    FloatRow("Density Min B", p.grainDensityMinB, 0f..1f, 0.06f) { update(p.copy(grainDensityMinB = it)) }
    FloatRow("Uniformity R", p.grainUniformityR, 0f..1f, 0.99f) { update(p.copy(grainUniformityR = it)) }
    FloatRow("Uniformity G", p.grainUniformityG, 0f..1f, 0.97f) { update(p.copy(grainUniformityG = it)) }
    FloatRow("Uniformity B", p.grainUniformityB, 0f..1f, 0.98f) { update(p.copy(grainUniformityB = it)) }
    FloatRow("Final Grain Blur", p.grainFinalBlurUm, 0f..25f, 11.8f, ::formatTwo) { update(p.copy(grainFinalBlurUm = it)) }
    FloatRow("Dye Cloud Blur um", p.grainBlurDyeCloudsUm, 0f..10f, 1f) { update(p.copy(grainBlurDyeCloudsUm = it)) }
    FloatRow("Micro Structure Scale", p.grainMicroStructureScale, 0f..100f, 0.2f) { update(p.copy(grainMicroStructureScale = it)) }
    FloatRow("Micro Structure Sigma nm", p.grainMicroStructureSigmaNm, 0f..100f, 30f, ::formatOne) { update(p.copy(grainMicroStructureSigmaNm = it)) }
    IntRow("Seed", p.grainSeed, 0..1_000_000, 1) { update(p.copy(grainSeed = it)) }
    SwitchRow("Animate", p.grainAnimate) { update(p.copy(grainAnimate = it)) }
    FloatRow("Synthesis Size", p.grainSynthesisSize, 0.25f..4f, 1f) { update(p.copy(grainSynthesisSize = it)) }
    FloatRow("Synthesis Amount", p.grainSynthesisAmount, 0f..3f, 1f) { update(p.copy(grainSynthesisAmount = it)) }
    FloatRow("Synthesis Sharpness", p.grainSynthesisSharpness, 0.25f..4f, 1f) { update(p.copy(grainSynthesisSharpness = it)) }
    FloatRow("Synthesis Quality", p.grainSynthesisQuality, 0.25f..4f, 1f) { update(p.copy(grainSynthesisQuality = it)) }
    Section("GRAIN SYNTHESIS")
    IntRow("Samples", p.grainSynthesisSamples, 1..1024, 128) { update(p.copy(grainSynthesisSamples = it)) }
    Hint("Effective samples = Samples × Quality, limited to 1024.")
    FloatRow("Mean Radius um", p.grainSynthesisMeanRadiusUm, 0.05f..10f, 0.25f) { update(p.copy(grainSynthesisMeanRadiusUm = it)) }
    FloatRow("Radius StdDev Ratio", p.grainSynthesisRadiusStdDevRatio, 0f..1f) { update(p.copy(grainSynthesisRadiusStdDevRatio = it)) }
    FloatRow("Observation Aperture Sigma um", p.grainSynthesisObservationSigmaUm, 0f..20f, 1f) { update(p.copy(grainSynthesisObservationSigmaUm = it)) }
    FloatRow("Cell Size Ratio", p.grainSynthesisCellSizeRatio, 0.25f..2f, 1f) { update(p.copy(grainSynthesisCellSizeRatio = it)) }
    FloatRow("Max Radius Quantile", p.grainSynthesisMaxRadiusQuantile, 0.95f..0.9999f, 0.999f, ::formatFour) { update(p.copy(grainSynthesisMaxRadiusQuantile = it)) }
    FloatRow("Coverage Epsilon", p.grainSynthesisCoverageEpsilon, 0.000001f..0.01f, 0.0001f, ::formatSix) { update(p.copy(grainSynthesisCoverageEpsilon = it)) }
    IntRow("Max Grains Per Cell", p.grainSynthesisMaxGrainsPerCell, 1..128, 32) { update(p.copy(grainSynthesisMaxGrainsPerCell = it)) }
    FloatRow("Radius Scale R", p.grainSynthesisRadiusScaleR, 0f..8f, 1.2f) { update(p.copy(grainSynthesisRadiusScaleR = it)) }
    FloatRow("Radius Scale G", p.grainSynthesisRadiusScaleG, 0f..8f, 1f) { update(p.copy(grainSynthesisRadiusScaleG = it)) }
    FloatRow("Radius Scale B", p.grainSynthesisRadiusScaleB, 0f..8f, 2.5f) { update(p.copy(grainSynthesisRadiusScaleB = it)) }
    FloatRow("Layer Scale 0", p.grainSynthesisLayerScale0, 0f..8f, 6f) { update(p.copy(grainSynthesisLayerScale0 = it)) }
    FloatRow("Layer Scale 1", p.grainSynthesisLayerScale1, 0f..8f, 1f) { update(p.copy(grainSynthesisLayerScale1 = it)) }
    FloatRow("Layer Scale 2", p.grainSynthesisLayerScale2, 0f..8f, 0.4f) { update(p.copy(grainSynthesisLayerScale2 = it)) }
    SwitchRow("Layered", p.grainSynthesisLayered) { update(p.copy(grainSynthesisLayered = it)) }
}

private fun AdjustmentBuilder.LookPage(p: SpektraFilmParams, update: (SpektraFilmParams) -> Unit, videoMode: Boolean) {
    Section("HALATION")
    SwitchRow("Enabled", p.halationEnabled) { update(p.copy(halationEnabled = it)) }
    FloatRow("Scatter Amount", p.scatterAmount, 0f..2f, 1f) { update(p.copy(scatterAmount = it)) }
    FloatRow("Scatter Scale", p.scatterScale, 0f..4f, 1f) { update(p.copy(scatterScale = it)) }
    FloatRow("Amount", p.halationAmount, 0f..4f, 1f) { update(p.copy(halationAmount = it)) }
    FloatRow("Scale", p.halationScale, 0f..4f, 1f) { update(p.copy(halationScale = it)) }
    FloatRow("Boost EV", p.halationBoostEv, 0f..20f, formatter = ::formatEv) { update(p.copy(halationBoostEv = it)) }
    FloatRow("Boost Range", p.halationBoostRange, 0f..1f, 0.3f) { update(p.copy(halationBoostRange = it)) }
    FloatRow("Protect EV", p.halationProtectEv, 0f..10f, 4f, ::formatEv) { update(p.copy(halationProtectEv = it)) }
    FloatRow("Strength R", p.halationStrengthR, 0f..1f, 0.05f) { update(p.copy(halationStrengthR = it)) }
    FloatRow("Strength G", p.halationStrengthG, 0f..1f, 0.015f) { update(p.copy(halationStrengthG = it)) }
    FloatRow("Strength B", p.halationStrengthB, 0f..1f) { update(p.copy(halationStrengthB = it)) }
    FloatRow("First Sigma R um", p.halationFirstSigmaUmR, 0f..200f, 65f, ::formatOne) { update(p.copy(halationFirstSigmaUmR = it)) }
    FloatRow("First Sigma G um", p.halationFirstSigmaUmG, 0f..200f, 65f, ::formatOne) { update(p.copy(halationFirstSigmaUmG = it)) }
    FloatRow("First Sigma B um", p.halationFirstSigmaUmB, 0f..200f, 65f, ::formatOne) { update(p.copy(halationFirstSigmaUmB = it)) }
    Hint("At 65 um, each channel uses the film stock's halation radius. Adjust the channels or Scale to change it.")
    Section("DIFFUSION")
    SwitchRow("Camera Enabled", p.cameraDiffusionEnabled) { update(p.copy(cameraDiffusionEnabled = it)) }
    OptionRow("Camera Family", p.cameraDiffusionFamily, diffusionFamilyLabels) { update(p.copy(cameraDiffusionFamily = it)) }
    FloatRow("Camera Strength", p.cameraDiffusionStrength, 0f..2f, 0.5f) { update(p.copy(cameraDiffusionStrength = it)) }
    FloatRow("Camera Spatial Scale", p.cameraDiffusionSpatialScale, 0f..4f, 1f) { update(p.copy(cameraDiffusionSpatialScale = it)) }
    FloatRow("Camera Halo Warmth", p.cameraDiffusionHaloWarmth, -1.5f..1.5f) { update(p.copy(cameraDiffusionHaloWarmth = it)) }
    FloatRow("Camera Core Intensity", p.cameraDiffusionCoreIntensity, 0f..4f, 1f) { update(p.copy(cameraDiffusionCoreIntensity = it)) }
    FloatRow("Camera Core Size", p.cameraDiffusionCoreSize, 0.1f..4f, 1f) { update(p.copy(cameraDiffusionCoreSize = it)) }
    FloatRow("Camera Halo Intensity", p.cameraDiffusionHaloIntensity, 0f..4f, 1f) { update(p.copy(cameraDiffusionHaloIntensity = it)) }
    FloatRow("Camera Halo Size", p.cameraDiffusionHaloSize, 0.1f..4f, 1f) { update(p.copy(cameraDiffusionHaloSize = it)) }
    FloatRow("Camera Bloom Intensity", p.cameraDiffusionBloomIntensity, 0f..4f, 1f) { update(p.copy(cameraDiffusionBloomIntensity = it)) }
    FloatRow("Camera Bloom Size", p.cameraDiffusionBloomSize, 0.1f..4f, 1f) { update(p.copy(cameraDiffusionBloomSize = it)) }
    if (!p.isMonochromeFilm) {
        SwitchRow("Print Enabled", p.printDiffusionEnabled) { update(p.copy(printDiffusionEnabled = it)) }
        OptionRow("Print Family", p.printDiffusionFamily, diffusionFamilyLabels) { update(p.copy(printDiffusionFamily = it)) }
        FloatRow("Print Strength", p.printDiffusionStrength, 0f..2f, 0.5f) { update(p.copy(printDiffusionStrength = it)) }
        FloatRow("Print Spatial Scale", p.printDiffusionSpatialScale, 0f..4f, 1f) { update(p.copy(printDiffusionSpatialScale = it)) }
        FloatRow("Print Halo Warmth", p.printDiffusionHaloWarmth, -1.5f..1.5f) { update(p.copy(printDiffusionHaloWarmth = it)) }
        FloatRow("Print Core Intensity", p.printDiffusionCoreIntensity, 0f..4f, 1f) { update(p.copy(printDiffusionCoreIntensity = it)) }
        FloatRow("Print Core Size", p.printDiffusionCoreSize, 0.1f..4f, 1f) { update(p.copy(printDiffusionCoreSize = it)) }
        FloatRow("Print Halo Intensity", p.printDiffusionHaloIntensity, 0f..4f, 1f) { update(p.copy(printDiffusionHaloIntensity = it)) }
        FloatRow("Print Halo Size", p.printDiffusionHaloSize, 0.1f..4f, 1f) { update(p.copy(printDiffusionHaloSize = it)) }
        FloatRow("Print Bloom Intensity", p.printDiffusionBloomIntensity, 0f..4f, 1f) { update(p.copy(printDiffusionBloomIntensity = it)) }
        FloatRow("Print Bloom Size", p.printDiffusionBloomSize, 0.1f..4f, 1f) { update(p.copy(printDiffusionBloomSize = it)) }
    }
    Section("SCANNER")
    SwitchRow("Enabled", p.scannerEnabled) { update(p.copy(scannerEnabled = it)) }
    if (!p.isMonochromeFilm) {
        SwitchRow("White Correction", p.scannerWhiteCorrection) { update(p.copy(scannerWhiteCorrection = it)) }
        SwitchRow("Black Correction", p.scannerBlackCorrection) { update(p.copy(scannerBlackCorrection = it)) }
        FloatRow("White Level", p.scannerWhiteLevel, 0f..1f, 0.98f) { update(p.copy(scannerWhiteLevel = it)) }
        FloatRow("Black Level", p.scannerBlackLevel, 0f..1f, 0.01f) { update(p.copy(scannerBlackLevel = it)) }
    }
    if (!p.isMonochromeFilm) {
        FloatRow("Glare Percent", p.glarePercent, 0f..0.2f, 0.03f) { update(p.copy(glarePercent = it)) }
        if (!videoMode) {
            FloatRow("Glare Roughness", p.glareRoughness, 0f..4f, 0.7f) { update(p.copy(glareRoughness = it)) }
            FloatRow("Glare Blur", p.glareBlur, 0f..32f, 0.5f) { update(p.copy(glareBlur = it)) }
        }
    }
    if (videoMode) return
    FloatRow("MTF50 lp/mm", p.scannerMtf50LpMm, 0f..300f, 60f, ::formatOne) { update(p.copy(scannerMtf50LpMm = it)) }
    FloatRow("Unsharp Radius um", p.scannerUnsharpRadiusUm, 0f..100f, 5f, ::formatOne) { update(p.copy(scannerUnsharpRadiusUm = it)) }
    FloatRow("Unsharp Amount", p.scannerUnsharpAmount, 0f..4f, 0.7f) { update(p.copy(scannerUnsharpAmount = it)) }
}

private fun AdjustmentBuilder.OpticsPage(p: SpektraFilmParams, update: (SpektraFilmParams) -> Unit) {
    Section("FILTERING")
    SwitchRow("Filter UV", p.cameraUvFilterEnabled) { update(p.copy(cameraUvFilterEnabled = it)) }
    FloatRow("UV Cut nm", p.cameraUvCutNm, 380f..450f, 410f, ::formatZero, enabled = p.cameraUvFilterEnabled) { update(p.copy(cameraUvCutNm = it)) }
    SwitchRow("Filter IR", p.cameraIrFilterEnabled) { update(p.copy(cameraIrFilterEnabled = it)) }
    FloatRow("IR Cut nm", p.cameraIrCutNm, 600f..780f, 675f, ::formatZero, enabled = p.cameraIrFilterEnabled) { update(p.copy(cameraIrCutNm = it)) }
    Section("FILM PLANE")
    FloatRow("Scale", p.enlargerScale, 1f..32f, 1f) { update(p.copy(enlargerScale = it)) }
    FloatRow("Offset X %", p.enlargerOffsetXPercent, -100f..100f, formatter = ::formatOne) { update(p.copy(enlargerOffsetXPercent = it)) }
    FloatRow("Offset Y %", p.enlargerOffsetYPercent, -100f..100f, formatter = ::formatOne) { update(p.copy(enlargerOffsetYPercent = it)) }
}

private fun AdjustmentBuilder.OutputPage(p: SpektraFilmParams, update: (SpektraFilmParams) -> Unit) {
    Section("COLOR")
    OptionRow("Mode", p.process, processLabels) { update(p.copy(process = it)) }
    if (p.process == 1) SwitchRow("Invert Negative", p.scanNegativeInvert) { update(p.copy(scanNegativeInvert = it)) }
    OptionRow("Render Output", p.renderOutput, renderOutputLabels) { update(p.copy(renderOutput = it)) }
    Section("RECIPE COLOR SETTINGS")
    OptionRow("Input Color Space", p.inputColorSpace, SPEKTRA_COLOR_SPACE_LABELS) { update(p.copy(inputColorSpace = it)) }
    Hint("These color and HDR settings travel with exported recipes. Camera input stays linear Rec.709; the viewfinder and JPEG stay sRGB SDR.")
    OptionRow("Output Color Space", p.outputColorSpace, SPEKTRA_COLOR_SPACE_LABELS) { update(p.copy(outputColorSpace = it)) }
    OptionRow("Output Role", p.outputRole, SPEKTRA_OUTPUT_ROLE_LABELS) { update(p.copy(outputRole = it)) }
    OptionRow("HDR Preset", p.hdrPreset, SPEKTRA_HDR_PRESET_LABELS) { update(p.copy(hdrPreset = it)) }
    OptionRow("HDR Transfer", p.hdrTransfer, SPEKTRA_HDR_TRANSFER_LABELS) { update(p.copy(hdrTransfer = it)) }
    OptionRow("HDR Tone Mapping", p.hdrToneMapping, SPEKTRA_HDR_TONE_MAPPING_LABELS) { update(p.copy(hdrToneMapping = it)) }
    FloatRow("Reference White Nits", p.hdrReferenceWhiteNits, 48f..1000f, 203f, ::formatZero) { update(p.copy(hdrReferenceWhiteNits = it)) }
    FloatRow("Peak Nits", p.hdrPeakNits, 100f..10000f, 1000f, ::formatZero) { update(p.copy(hdrPeakNits = it)) }
    FloatRow("HDR Exposure EV", p.hdrExposureEv, -8f..8f, formatter = ::formatEv) { update(p.copy(hdrExposureEv = it)) }
    Section("COLOR")
    SwitchRow("Color Adaptation", p.colorAdaptation) { update(p.copy(colorAdaptation = it)) }
    if (p.colorAdaptation) {
        SwitchRow("Input Compression", p.colorAdaptationInputCompression) { update(p.copy(colorAdaptationInputCompression = it)) }
        SwitchRow("Curve Smoothing", p.colorAdaptationCurveSmoothing) { update(p.copy(colorAdaptationCurveSmoothing = it)) }
        SwitchRow("Output Lightness Compression", p.colorAdaptationOutputLightnessCompression) { update(p.copy(colorAdaptationOutputLightnessCompression = it)) }
        SwitchRow("Output Chroma Compression", p.colorAdaptationOutputChromaCompression) { update(p.copy(colorAdaptationOutputChromaCompression = it)) }
    }
}

private fun AdjustmentBuilder.AdvancedPage(p: SpektraFilmParams, update: (SpektraFilmParams) -> Unit, videoMode: Boolean) {
    Section("DIR COUPLERS")
    FloatRow("Amount", p.dirCouplersAmount, 0f..2f, SpektraFilmParams.DEFAULT_DIR_COUPLERS_AMOUNT) { update(p.copy(dirCouplersAmount = it)) }
    if (!videoMode) {
        FloatRow("Diffusion um", p.dirCouplersDiffusionUm, 0f..100f, 20f, ::formatOne) { update(p.copy(dirCouplersDiffusionUm = it)) }
        FloatRow("Tail um", p.dirCouplersDiffusionTailUm, 0f..1000f, 200f, ::formatOne) { update(p.copy(dirCouplersDiffusionTailUm = it)) }
        FloatRow("Tail Weight", p.dirCouplersDiffusionTailWeight, 0f..1f, 0.06f) { update(p.copy(dirCouplersDiffusionTailWeight = it)) }
    }
    FloatRow("Same-Layer Inhibition", p.dirCouplersInhibitionSameLayer, 0f..2f, 1f) { update(p.copy(dirCouplersInhibitionSameLayer = it)) }
    if (p.isMonochromeFilm) return
    FloatRow("Interlayer Inhibition", p.dirCouplersInhibitionInterlayer, 0f..2f, 1f) { update(p.copy(dirCouplersInhibitionInterlayer = it)) }
    FloatRow("Same-Layer Gamma R", p.dirCouplersGammaSameLayerR, 0f..1f, 0.336f) { update(p.copy(dirCouplersGammaSameLayerR = it)) }
    FloatRow("Same-Layer Gamma G", p.dirCouplersGammaSameLayerG, 0f..1f, 0.319f) { update(p.copy(dirCouplersGammaSameLayerG = it)) }
    FloatRow("Same-Layer Gamma B", p.dirCouplersGammaSameLayerB, 0f..1f, 0.273f) { update(p.copy(dirCouplersGammaSameLayerB = it)) }
    FloatRow("R -> G Gamma", p.dirCouplersGammaRToG, 0f..1f, 0.353f) { update(p.copy(dirCouplersGammaRToG = it)) }
    FloatRow("R -> B Gamma", p.dirCouplersGammaRToB, 0f..1f, 0.302f) { update(p.copy(dirCouplersGammaRToB = it)) }
    FloatRow("G -> R Gamma", p.dirCouplersGammaGToR, 0f..1f, 0.154f) { update(p.copy(dirCouplersGammaGToR = it)) }
    FloatRow("G -> B Gamma", p.dirCouplersGammaGToB, 0f..1f, 0.353f) { update(p.copy(dirCouplersGammaGToB = it)) }
    FloatRow("B -> R Gamma", p.dirCouplersGammaBToR, 0f..1f, 0.168f) { update(p.copy(dirCouplersGammaBToR = it)) }
    FloatRow("B -> G Gamma", p.dirCouplersGammaBToG, 0f..1f, 0.226f) { update(p.copy(dirCouplersGammaBToG = it)) }
}

private fun formatEv(value: Float) = String.format(Locale.ROOT, if (value >= 0f) "+%.2f" else "%.2f", value)
private fun formatSignedHalf(value: Float) = String.format(Locale.ROOT, "%+.1f", value)
private fun formatSignedInt(value: Float) = String.format(Locale.ROOT, "%+d", value.roundToInt())
private fun formatZero(value: Float) = String.format(Locale.ROOT, "%.0f", value)
private fun formatOne(value: Float) = String.format(Locale.ROOT, "%.1f", value)
private fun formatTwo(value: Float) = String.format(Locale.ROOT, "%.2f", value)
private fun formatThree(value: Float) = String.format(Locale.ROOT, "%.3f", value)
private fun formatFour(value: Float) = String.format(Locale.ROOT, "%.4f", value)
private fun formatSix(value: Float) = String.format(Locale.ROOT, "%.6f", value)

private val StageFadeDistance = 56.dp
