package com.unspektrawesome.ui.camera

import androidx.compose.ui.text.style.TextAlign
import com.unspektrawesome.language.languageSemantics
import com.unspektrawesome.language.AppLanguage
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import com.unspektrawesome.language.LanguageText as Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unspektrawesome.spektra.SpektraFilmParams
import com.unspektrawesome.spektra.SpektraCardOrders
import com.unspektrawesome.spektra.SpektraLook
import com.unspektrawesome.spektra.SpektraState
import com.unspektrawesome.spektra.SpektraStateRepository
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class LookSection(val label: String) {
    Film("FILM"), Print("PRINT"), Format("FORMAT"), Effects("EFFECTS"), ColorDensity("COLOR CHROME"),
    ColorMixer("COLOR MIXER"), ToneCurve("TONE CURVE"), ColorControl("COLOR"),
    Processing("PROCESSING"), Exposure("EXPOSURE"), Custom("CUSTOM"),
}
private val exposureCards = listOf("Center weighted", "Median")

private val filmCards = SpektraFilmParams.FILM_LABELS.withIndex().filterNot {
    it.value in setOf("Fujifilm Provia 100F", "Fujifilm Velvia 100", "Kodak Kodachrome 64", "Kodak Ektachrome 100")
}
private val filmCardLabels = filmCards.map { it.value }

@Composable
internal fun SpektraLookSelector(
    state: SpektraState,
    repository: SpektraStateRepository,
    onClose: () -> Unit,
    onAdvanced: () -> Unit,
    modifier: Modifier = Modifier,
    rotationDegrees: Float = 0f,
    customSelectionRequest: Int = 0,
    onCreateBounds: (Rect) -> Unit = {},
    onCustomSectionChanged: (Boolean) -> Unit = {},
    onReorderBounds: (Rect) -> Unit = {},
    onReorderFinished: () -> Unit = {},
    panoramaActive: Boolean = false,
    videoState: com.unspektrawesome.video.VideoRecordingState = com.unspektrawesome.video.VideoRecordingState(),
    onVideoChromaDenoiseChanged: (Boolean) -> Unit = {},
    onVideoChromaDenoiseStrengthChanged: (Float) -> Unit = {},
    onVideoHotPixelRemovalChanged: (Boolean) -> Unit = {},
    processingSelectionRequest: Int = 0,
) {
    var sectionOrder by remember(repository.cardOrders) {
        mutableStateOf(repository.cardOrders.orderedKeys("tabs", LookSection.entries.map { it.name }))
    }
    var savedSection by rememberSaveable { mutableStateOf(LookSection.valueOf(sectionOrder.first())) }
    val sections = LookSection.entries.filterNot { panoramaActive && it == LookSection.Exposure ||
        state.params.isMonochromeFilm && it == LookSection.Print ||
        videoState.enabled && it == LookSection.Format }
    val visibleOrder = sectionOrder.filter { LookSection.valueOf(it) in sections }
    val section = savedSection.takeIf { it in sections } ?: LookSection.valueOf(visibleOrder.first())
    val params = state.params
    val profiles by repository.customProfiles.profiles.collectAsState()
    val selectedProfileId by repository.selectedProfileId.collectAsState()
    val transfer = rememberProfileTransfer(repository.customProfiles, repository.cardOrders)
    var renameProfile by remember { mutableStateOf<com.unspektrawesome.spektra.SpektraProfile?>(null) }
    var deleteProfile by remember { mutableStateOf<com.unspektrawesome.spektra.SpektraProfile?>(null) }
    LaunchedEffect(customSelectionRequest) {
        if (customSelectionRequest > 0) savedSection = LookSection.Custom
    }
    LaunchedEffect(processingSelectionRequest) {
        if (processingSelectionRequest > 0) savedSection = LookSection.Processing
    }
    LaunchedEffect(section) { onCustomSectionChanged(section == LookSection.Custom) }
    BackHandler(onBack = onClose)
    CompositionLocalProvider(androidx.compose.foundation.LocalIndication provides CameraPressIndication) {
    Column(modifier) {
        key(sections) {
        LookSectionSelector(section, repository.cardOrders, visibleOrder,
            onOrderChanged = { sectionOrder = repository.cardOrders.saveVisible("tabs", it, LookSection.entries.map { page -> page.name }) },
            onSelect = { savedSection = it })
        CameraPageTransition(section, Modifier.fillMaxWidth().wrapContentHeight().clipToBounds(), order = { sectionOrder.indexOf(it.name) }) { displayedSection ->
        Column(Modifier.fillMaxWidth()) {
            when (displayedSection) {
                LookSection.Processing -> ProcessingLookCards(params, repository, rotationDegrees,
                    videoState, onVideoChromaDenoiseChanged, onVideoChromaDenoiseStrengthChanged,
                    onVideoHotPixelRemovalChanged,
                    onReorderBounds, onReorderFinished)
                LookSection.Film -> ChoiceCards(filmCardLabels, filmCards.indexOfFirst { it.index == params.film }, "film", rotationDegrees,
                    cardOrders = repository.cardOrders, cardIds = filmCards.map { it.index.toString() },
                    onReorderBounds = onReorderBounds, onReorderFinished = onReorderFinished) {
                    repository.updateParams { p -> SpektraLook.stock(p, filmCards[it].index) }
                }
                LookSection.Print -> ChoiceCards(SpektraFilmParams.PAPER_LABELS, params.paper, "paper", rotationDegrees,
                    cardOrders = repository.cardOrders,
                    onReorderBounds = onReorderBounds, onReorderFinished = onReorderFinished) {
                    repository.updateParams { p -> SpektraLook.paper(p, it) }
                }
                LookSection.Format -> ChoiceCards(SpektraLook.formats,
                    if (params.grainEnabled) params.filmFormat else -1, "format", rotationDegrees,
                    cardOrders = repository.cardOrders,
                    onReorderBounds = onReorderBounds, onReorderFinished = onReorderFinished,
                    onDisable = { repository.updateParams { it.copy(grainEnabled = false) } },
                    amounts = SpektraLook.formats.indices.map { SpektraLook.formatGrainAmount(params, it) },
                    amountLabel = "Grain",
                    defaultAmount = SpektraFilmParams().grainAmount,
                    onAmountChange = { index, amount ->
                        repository.updateParams { SpektraLook.formatGrain(it, index, amount).copy(grainEnabled = true) }
                    },
                ) {
                    repository.updateParams { p -> SpektraLook.format(p, it).copy(grainEnabled = true) }
                }
                LookSection.Custom -> {
                    val selectedProfile = profiles.firstOrNull { it.id == selectedProfileId }
                    val actions = listOf(
                        CustomLookAction("New", com.unspektrawesome.R.drawable.ic_action_new, enabled = true,
                            bounds = onCreateBounds) {
                            repository.clearProfileSelection(); onAdvanced()
                        },
                        CustomLookAction("Import", com.unspektrawesome.R.drawable.ic_action_import, enabled = !transfer.busy,
                            onClick = transfer.importProfile),
                        CustomLookAction("Export", com.unspektrawesome.R.drawable.ic_action_export,
                            enabled = !transfer.busy && profiles.isNotEmpty(), onClick = transfer.exportProfiles),
                        CustomLookAction("Rename", com.unspektrawesome.R.drawable.ic_action_rename, enabled = selectedProfile != null) {
                            renameProfile = selectedProfile
                        },
                        CustomLookAction("Delete", com.unspektrawesome.R.drawable.ic_action_delete, enabled = selectedProfile != null,
                            destructive = true) { deleteProfile = selectedProfile },
                    )
                    val selectedIndex = profiles.indexOfFirst { it.id == selectedProfileId }
                    ChoiceCards(profiles.map { it.name }, selectedIndex.takeIf {
                        it >= 0 && profiles[it].params == params
                    } ?: -1, "custom", rotationDegrees,
                        cardOrders = repository.cardOrders, cardIds = profiles.map { it.id },
                        emptyContent = {
                            OrientedLookPanel(abs(rotationDegrees) == 90f, rotationDegrees, Modifier.fillMaxSize()) {
                                Box(Modifier.fillMaxSize().testTag("Empty custom profiles"), contentAlignment = Alignment.Center) {
                                    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        ProfileTile("Create", com.unspektrawesome.R.drawable.ic_lucide_plus, accent = true,
                                            onClick = { repository.clearProfileSelection(); onAdvanced() },
                                            modifier = Modifier.onGloballyPositioned { onCreateBounds(it.boundsInRoot()) })
                                        ProfileTile("Import", com.unspektrawesome.R.drawable.ic_lucide_download, enabled = !transfer.busy,
                                            onClick = transfer.importProfile)
                                        ProfileTile("Export", com.unspektrawesome.R.drawable.ic_lucide_upload, enabled = false,
                                            onClick = transfer.exportProfiles)
                                    }
                                }
                            }
                        },
                        onReorderBounds = onReorderBounds, onReorderFinished = onReorderFinished) { repository.applyProfile(profiles[it]) }
                    if (profiles.isNotEmpty()) CustomLookActionBar(actions, editEnabled = selectedProfile != null, onEdit = onAdvanced)
                }
                LookSection.Exposure -> ChoiceCards(exposureCards,
                    if (params.autoExposure) params.autoExposureMethod else -1, "exposure", rotationDegrees,
                    cardOrders = repository.cardOrders,
                    onReorderBounds = onReorderBounds, onReorderFinished = onReorderFinished,
                    onDisable = { repository.updateParams { it.copy(autoExposure = false) } },
                    amounts = exposureCards.map { params.autoExposureEv },
                    amountLabel = "Auto exposure",
                    minimumAmount = -SpektraFilmParams.MAX_AUTO_EXPOSURE_EV,
                    maximumAmount = SpektraFilmParams.MAX_AUTO_EXPOSURE_EV,
                    defaultAmount = 0f,
                    dragDistanceMultiplier = 4f,
                    amountInEv = true,
                    onAmountChange = { method, ev ->
                        repository.updateParams {
                            it.copy(autoExposure = true, autoExposureMethod = method,
                                autoExposureEv = (ev * 10).roundToInt() / 10f)
                        }
                    },
                ) { method ->
                    repository.updateParams { it.copy(autoExposure = true, autoExposureMethod = method) }
                }
                LookSection.ColorMixer -> SpektraColorMixer(params) { transform -> repository.updateParams(transform) }
                LookSection.ToneCurve -> SpektraToneCurve(params) { transform -> repository.updateParams(transform) }
                LookSection.ColorControl -> SpektraColorControl(
                    value = params.color,
                    rotationDegrees = rotationDegrees,
                    cardOrders = repository.cardOrders,
                    onReorderBounds = onReorderBounds,
                    onReorderFinished = onReorderFinished,
                ) { value -> repository.updateParams { it.copy(color = value) } }
                LookSection.ColorDensity -> Column {
                    ChoiceCards(listOf("Off", "Weak", "Strong"),
                        params.colorDensity, "colorDensity", rotationDegrees,
                        cardOrders = repository.cardOrders,
                        onReorderBounds = onReorderBounds, onReorderFinished = onReorderFinished,
                    ) { mode -> repository.updateParams { it.copy(colorDensity = mode) } }
                    ChoiceCards(listOf("Off", "Weak", "Strong"),
                        params.blueDensity, "blueDensity", rotationDegrees,
                        cardOrders = repository.cardOrders,
                        onReorderBounds = onReorderBounds, onReorderFinished = onReorderFinished,
                    ) { mode -> repository.updateParams { it.copy(blueDensity = mode) } }
                }
                LookSection.Effects -> Column {
                    ChoiceCards(SpektraLook.diffusionFamilies,
                        if (params.cameraDiffusionEnabled) params.cameraDiffusionFamily else -1, "diffusion", rotationDegrees,
                        cardOrders = repository.cardOrders,
                        onReorderBounds = onReorderBounds, onReorderFinished = onReorderFinished,
                        onDisable = { repository.updateParams { it.copy(cameraDiffusionEnabled = false) } },
                        amounts = SpektraLook.diffusionFamilies.indices.map { SpektraLook.diffusionAmount(params, it) / 2f },
                        amountLabel = "Diffusion",
                        maximumAmount = 1f,
                        defaultAmount = SpektraFilmParams().cameraDiffusionStrength / 2f,
                        dragDistanceMultiplier = 4f,
                        onAmountChange = { family, amount ->
                            repository.updateParams { SpektraLook.diffusion(it, family, amount * 2f) }
                        },
                    ) { family ->
                        repository.updateParams { SpektraLook.diffusionFamily(it, family) }
                    }
                    if (params.printDiffusionEnabled) {
                        Text("Print diffusion · Advanced", color = CameraColors.Accent, fontSize = 10.sp,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                                .clickable(role = Role.Button, onClick = onAdvanced).padding(4.dp))
                    }
                }
            }
        }
        }
        }
    }
    renameProfile?.let { profile ->
        SpektraProfileDialog(repository, profile, { renameProfile = null }, { renameProfile = null }, renameOnly = true)
    }
    deleteProfile?.let { profile ->
        CameraAlertDialog(
            onDismissRequest = { deleteProfile = null }, containerColor = CameraColors.Background,
            titleContentColor = CameraColors.Text, textContentColor = CameraColors.Muted,
            title = { CameraWindowBackdrop(); Text("Delete {name}?", arguments = mapOf("name" to (profile.name))) },
            text = { Text("This removes the saved card. Your current camera settings stay as they are.") },
            confirmButton = { TextButton(onClick = { repository.deleteProfile(profile.id); deleteProfile = null }) {
                Text("Delete", color = CameraColors.Accent)
            } },
            dismissButton = { TextButton(onClick = { deleteProfile = null }) { Text("Cancel", color = CameraColors.Muted) } },
        )
    }
}
}

/** A start action with no profiles yet: an icon tile with its name below; Create is the lime one. */
@Composable
private fun ProfileTile(label: String, icon: Int, modifier: Modifier = Modifier, enabled: Boolean = true,
    accent: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(modifier.widthIn(min = 76.dp).clip(RoundedCornerShape(14.dp))
        .clickable(enabled, role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(44.dp, 40.dp).clip(shape).background(when {
            accent && enabled -> CameraColors.Accent
            enabled -> CameraColors.MenuSelectedCard
            else -> CameraColors.MenuCard
        }), contentAlignment = Alignment.Center) {
            CameraIcon(icon, Modifier.size(18.dp), when {
                accent && enabled -> CameraColors.OnAccent
                enabled -> CameraColors.Text
                else -> CameraColors.Faint
            })
        }
        Text(label, Modifier.padding(top = 8.dp).widthIn(max = 96.dp), color = if (enabled) CameraColors.Text else CameraColors.Faint,
            fontSize = 13.sp, lineHeight = 16.sp, textAlign = TextAlign.Center, maxLines = 2)
    }
}

private class CustomLookAction(val label: String, val icon: Int, val enabled: Boolean, val destructive: Boolean = false,
    val bounds: ((Rect) -> Unit)? = null, val onClick: () -> Unit)

private val ActionBarHeight = 36.dp
private val ActionTouchHeight = 48.dp
private val ActionBarShape = RoundedCornerShape(11.dp)
private const val ACTION_DISABLED_ALPHA = .38f

/**
 * The custom tab's actions: one slim bar with New, Import, Export, Rename and Delete, and a lime Edit button.
 * Each item takes its label's width plus an equal share of the spare room. When the labels do not fit at full size
 * they shrink once; if they still do not fit, the bar slides sideways. Each touch area is 48dp tall with the bar
 * centred in it, leaving 10dp above the bar to the page dots and 12dp below it to the shutter row.
 */
@Composable
private fun CustomLookActionBar(actions: List<CustomLookAction>, editEnabled: Boolean, onEdit: () -> Unit) {
    val density = LocalDensity.current
    val reach = (ActionTouchHeight - ActionBarHeight) / 2
    Box(Modifier.fillMaxWidth().padding(top = 10.dp - reach, bottom = 12.dp - reach)) {
        Row(Modifier.fillMaxWidth().height(ActionTouchHeight).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val measurer = rememberTextMeasurer()
                val language = com.unspektrawesome.language.LocalAppLanguage.current
                val labels = remember(actions.map { it.label }, language) { actions.map { AppLanguage.text(it.label) } }
                val baseStyle = LocalTextStyle.current
                // Icon, gap and side padding, plus the label rounded up to whole pixels.
                fun widths(size: androidx.compose.ui.unit.TextUnit) = labels.map { label ->
                    val style = baseStyle.copy(fontFamily = EditorSans, fontSize = size, lineHeight = size * 1.2f,
                        fontWeight = FontWeight.Medium)
                    with(density) { (measurer.measure(label, style, softWrap = false, maxLines = 1).size.width + 1).toDp() } +
                        14.dp + 4.dp + 4.dp
                }
                val (fontSize, natural) = remember(labels, maxWidth, density, baseStyle) {
                    val full = widths(11.5.sp)
                    val small = widths(10.5.sp)
                    when {
                        full.fold(0.dp) { sum, width -> sum + width } <= maxWidth -> 11.5.sp to full
                        small.fold(0.dp) { sum, width -> sum + width } <= maxWidth -> 10.5.sp to small
                        else -> 11.5.sp to full
                    }
                }
                val spare = ((maxWidth - natural.fold(0.dp) { sum, width -> sum + width }) / actions.size).coerceAtLeast(0.dp)
                Row(Modifier.fillMaxSize()
                    .drawBehind {
                        drawRoundRect(CameraColors.MenuCard, Offset(0f, reach.toPx()),
                            androidx.compose.ui.geometry.Size(size.width, ActionBarHeight.toPx()),
                            androidx.compose.ui.geometry.CornerRadius(11.dp.toPx()))
                    }
                    // Clips only the drawing to the bar's rounded shape; touches still reach the area above it.
                    .drawWithContent {
                        val outline = ActionBarShape.createOutline(
                            androidx.compose.ui.geometry.Size(size.width, ActionBarHeight.toPx()), layoutDirection, this)
                        translate(0f, reach.toPx()) {
                            clipPath(androidx.compose.ui.graphics.Path().apply { addOutline(outline) }) {
                                translate(0f, -reach.toPx()) { this@drawWithContent.drawContent() }
                            }
                        }
                    }
                    .horizontalScroll(rememberScrollState())) {
                    actions.forEachIndexed { index, action ->
                        CustomLookActionItem(action, fontSize, divider = index > 0, Modifier.width(natural[index] + spare))
                    }
                }
            }
            CustomLookEditButton(editEnabled, onEdit)
        }
    }
}

@Composable
private fun CustomLookActionItem(action: CustomLookAction, fontSize: androidx.compose.ui.unit.TextUnit, divider: Boolean,
    modifier: Modifier) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val ink = if (action.destructive) CameraColors.Destructive else CameraColors.ActionBarInk
    Box(modifier.fillMaxHeight()
        .clickable(interaction, indication = null, enabled = action.enabled, role = Role.Button, onClick = action.onClick)) {
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(ActionBarHeight)
            .then(action.bounds?.let { report -> Modifier.onGloballyPositioned { report(it.boundsInRoot()) } } ?: Modifier)
            .drawBehind {
                if (pressed) drawRect(CameraColors.Highlight)
                if (divider) drawRect(CameraColors.Sheet, Offset(0f, 9.dp.toPx()),
                    androidx.compose.ui.geometry.Size(1.dp.toPx(), size.height - 18.dp.toPx()))
            }, contentAlignment = Alignment.Center) {
            Row(Modifier.padding(horizontal = 2.dp).graphicsLayer { alpha = if (action.enabled) 1f else ACTION_DISABLED_ALPHA },
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                CameraIcon(action.icon, Modifier.size(14.dp), ink)
                Text(action.label, color = ink, fontFamily = EditorSans, fontSize = fontSize, lineHeight = fontSize * 1.2f,
                    fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun CustomLookEditButton(enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(Modifier.fillMaxHeight()
        .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)) {
        Row(Modifier.align(Alignment.Center).height(ActionBarHeight)
            .graphicsLayer { alpha = if (enabled) 1f else ACTION_DISABLED_ALPHA }
            .clip(ActionBarShape).background(CameraColors.Accent)
            .drawBehind { if (pressed) drawRect(CameraColors.Highlight) }
            .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            CameraIcon(com.unspektrawesome.R.drawable.ic_action_edit, Modifier.size(14.dp), CameraColors.OnAccent)
            Text("Edit", color = CameraColors.OnAccent, fontFamily = EditorSans, fontSize = 13.sp, lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun LookSectionSelector(selected: LookSection, cardOrders: SpektraCardOrders, order: List<String>,
    onOrderChanged: (List<String>) -> Unit, onSelect: (LookSection) -> Unit) {
    val density = LocalDensity.current
    val tabScroll = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val changeOrder by rememberUpdatedState(onOrderChanged)
    val textMeasurer = rememberTextMeasurer()
    val language = com.unspektrawesome.language.LocalAppLanguage.current
    val textStyle = LocalTextStyle.current.copy(fontSize = 10.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = .6.sp)
    val tabHeight = maxOf(36.dp,
        with(density) { textMeasurer.measure(AppLanguage.text("EXPOSURE"), textStyle, softWrap = false).size.height.toDp() } + 12.dp)
    val minimumWidths = remember(textStyle, density, language) {
        LookSection.entries.associate { section ->
            section.name to maxOf(48.dp, with(density) {
                textMeasurer.measure(AppLanguage.text(section.label), textStyle, softWrap = false).size.width.toDp()
            } + 20.dp)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        val spareWidth = (maxWidth - order.fold(0.dp) { total, name -> total + minimumWidths.getValue(name) }).coerceAtLeast(0.dp) / order.size
        val tabWidths = order.associateWith { minimumWidths.getValue(it) + spareWidth }
        val widths by rememberUpdatedState(tabWidths.mapValues { with(density) { it.value.roundToPx() } })
        val reorder = remember(cardOrders, tabScroll) {
            LookCardReorderState(order, 0, tabScroll,
                saveOrder = { changeOrder(it) },
                onMove = { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) },
                onFinished = {}, itemWidth = { widths.getValue(it) })
        }
        AnimateReorderingCards(reorder)
        LaunchedEffect(selected, tabWidths) {
            if (reorder.draggedKey == null) {
                val index = reorder.order.indexOf(selected.name)
                val item = tabScroll.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                if (item == null || item.offset < 0 || item.offset + item.size > tabScroll.layoutInfo.viewportEndOffset)
                    tabScroll.animateScrollToItem(index)
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column {
        LazyRow(state = tabScroll, userScrollEnabled = reorder.draggedKey == null,
            modifier = Modifier.fillMaxWidth().height(tabHeight).testTag("Look tabs")
                .reorderLookCards(reorder, 0f, holdMillis = LOOK_TAB_HOLD_MILLIS) { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }) {
            itemsIndexed(reorder.order, key = { _, key -> key }) { _, key ->
                val section = LookSection.valueOf(key)
                val active = section == selected
                val moving = reorder.draggedKey == key
                val lifted = moving || reorder.settlingKey == key
                val textColor by animateColorAsState(if (active) CameraColors.Text else CameraColors.Faint,
                    tween(180), label = "Look tab color")
                Box(
                    Modifier.width(tabWidths.getValue(key)).height(tabHeight)
                        .animateItem(placementSpec = if (lifted) null else tween(180))
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer { translationX = reorder.translation(key) }
                        .background(if (moving) CameraColors.MenuSelectedCard else Color.Transparent, RoundedCornerShape(8.dp))
                        .border(1.dp, if (moving) CameraColors.Accent else Color.Transparent, RoundedCornerShape(8.dp))
                        .selectable(active, role = Role.Tab) { onSelect(section) }
                        .semantics { customActions = reorder.accessibilityActions(key) },
                    contentAlignment = Alignment.Center,
                ) {
                        Box(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                            Text(section.label, color = textColor,
                                style = textStyle, maxLines = 1, softWrap = false)
                        }
                    // The open tab is underlined across its name.
                    if (active) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp)
                        .width(minimumWidths.getValue(key) - 20.dp).height(2.dp)
                        .background(CameraColors.Accent, RoundedCornerShape(1.dp)))
                }
            }
        }
        if (reorder.draggedKey != null) Row(Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("Move {draggedKey}", arguments = mapOf("draggedKey" to (reorder.draggedKey)), color = CameraColors.Accent, fontSize = 11.sp,
                modifier = Modifier.padding(end = 8.dp))
            CardReorderIndicator()
        }
        }
        }
    }
}

private data class CardCopy(val brand: String, val title: String, val speed: String, val medium: String, val footer: String)
private data class CardLayout(val width: Dp, val height: Dp, val titleStyles: List<TextStyle>, val rotatedTitleStyles: List<TextStyle>)
private data class CardContent(val copy: CardCopy, val kind: String, val processing: Boolean = false)

private val sharedCardContents by lazy {
    listOf("film" to filmCardLabels, "paper" to SpektraFilmParams.PAPER_LABELS,
        "format" to SpektraLook.formats, "diffusion" to SpektraLook.diffusionFamilies,
        "exposure" to exposureCards).flatMap { (kind, labels) ->
        labels.mapIndexed { index, label -> CardContent(cardCopy(label, index, kind), kind) }
    } + listOf("Grain", "Diffusion", "Auto exposure").map {
        CardContent(CardCopy(it.uppercase(Locale.ROOT), "Disabled", "", "", ""), "disabled")
    } + processingCardCopy.values.map { (heading, title) ->
        CardContent(CardCopy(heading, title, "", "", ""), "processing", processing = true)
    }
}

private fun cardCopy(label: String, index: Int, kind: String): CardCopy {
    if (kind == "film" && label == "Kodak Tri-X 7266")
        return CardCopy("KODAK", "Tri-X 7266", "", "B&W reversal", "")
    if (kind == "exposure") return CardCopy("AUTO EXPOSURE", label, "", "", "")
    if (kind == "custom") return CardCopy("CUSTOM", label, "", "", "")
    if (kind == "blueDensity") return CardCopy("COLOR CHROME FX BLUE", label, "", "", "")
    if (kind == "colorDensity") return CardCopy("COLOR CHROME", label, "", "", "")
    if (kind == "color") return CardCopy("COLOR", label, "", "", "")
    if (kind == "diffusion") return CardCopy("DIFFUSION", label, "", "", "")
    if (kind == "format") {
        val name = label.substringBeforeLast(' ')
        val number = label.substringAfterLast(' ')
        return CardCopy("FILM FORMAT", name, number, "", "")
    }
    val brand = label.substringBefore(' ').uppercase(Locale.ROOT)
    val name = label.substringAfter(' ')
    if (kind == "paper") {
        if (index >= 6) return CardCopy(brand, name, "", "Motion picture", "Print stock")
        if (index == 5) return CardCopy(brand, "Crystal\nArchive", "Type II", "", "Paper")
        return CardCopy(brand, name.substringBeforeLast(' '), name.substringAfterLast(' '), "", "Paper")
    }
    val parts = Regex("^(.*) (\\d+[A-Z]?)(.*)$").matchEntire(name)
    val title = parts?.groupValues?.get(1) ?: name
    val speed = parts?.groupValues?.let { it[2] + it[3] }.orEmpty()
    val iso = Regex("\\d+").find(parts?.groupValues?.get(2) ?: name)?.value.orEmpty()
    return CardCopy(brand, listOf(title, speed).filter { it.isNotBlank() }.joinToString(" "), "", if (filmCards[index].index in 16..19 || filmCards[index].index == 21) "Color reversal" else "Color negative", "ISO $iso")
}

private fun stockStripe(index: Int, kind: String, label: String): List<Color> = when {
    kind == "film" && label == "Kodak Tri-X 7266" -> listOf(CameraColors.Muted, CameraColors.Text)
    kind == "custom" -> listOf(CameraColors.Accent, CameraColors.Accent)
    kind == "format" || kind == "diffusion" || kind == "exposure" || kind == "colorDensity" || kind == "blueDensity" || kind == "color" -> listOf(CameraColors.Muted.copy(alpha = .35f), CameraColors.Muted)
    kind == "paper" -> listOf(Color(0xFF646365), Color(0xFFE2D9C5))
    index in 1..5 -> listOf(Color(0xFF922EB0), Color(0xFFE29891), Color(0xFFFFD444))
    index == 0 -> listOf(Color(0xFFB92642), Color(0xFFF35C31), Color(0xFFFFC83D))
    index in 13..15 || index >= 18 -> listOf(Color(0xFF207B67), Color(0xFF7BAB55), Color(0xFFD4D27A))
    else -> listOf(Color(0xFFAE7A23), Color(0xFFDEAE40), Color(0xFFF5D563))
}

@Composable
internal fun ChoiceCards(
    labels: List<String>,
    selected: Int,
    kind: String,
    rotationDegrees: Float,
    cardOrders: SpektraCardOrders,
    cardIds: List<String>? = null,
    controls: List<ProcessingLookControl>? = null,
    allCardIds: List<String>? = null,
    onReorderBounds: (Rect) -> Unit = {},
    onReorderFinished: () -> Unit = {},
    onDisable: (() -> Unit)? = null,
    amounts: List<Float>? = null,
    amountLabel: String = "Strength",
    minimumAmount: Float = 0f,
    maximumAmount: Float = 2f,
    defaultAmount: Float = 1f,
    dragDistanceMultiplier: Float = 1f,
    amountInEv: Boolean = false,
    onAmountChange: (Int, Float) -> Unit = { _, _ -> },
    emptyContent: @Composable () -> Unit = {},
    onSelect: (Int) -> Unit = {},
) {
    val choiceOffset = if (onDisable != null) 1 else 0
    val cardLabels = remember(labels, choiceOffset) { if (choiceOffset == 1) listOf("Disabled") + labels else labels }
    val keys = remember(labels, cardIds, choiceOffset) {
        (if (choiceOffset == 1) listOf("disabled") else emptyList()) + (cardIds ?: labels.indices.map { it.toString() })
    }
    val initialOrder = remember(kind, keys, cardOrders) {
        keys.take(choiceOffset) + cardOrders.orderedKeys(kind, keys.drop(choiceOffset))
    }
    val selectedCardIndex = selected + choiceOffset
    val selectedKey = keys.getOrNull(selectedCardIndex)
    val scroll = rememberLazyListState(initialFirstVisibleItemIndex = (initialOrder.indexOf(selectedKey) - 1).coerceAtLeast(0))
    val haptics = LocalHapticFeedback.current
    val finishReordering by rememberUpdatedState(onReorderFinished)
    val reorder = remember(kind, keys, allCardIds, scroll, cardOrders) {
        LookCardReorderState(initialOrder, choiceOffset, scroll,
            saveOrder = { if (allCardIds == null) cardOrders.save(kind, it)
                else cardOrders.saveVisible(kind, it, allCardIds) },
            onMove = { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) },
            onFinished = { finishReordering() })
    }
    AnimateReorderingCards(reorder)
    val activeIndex = reorder.order.indexOf(selectedKey).coerceAtLeast(0)
    val centeredIndex by remember(scroll) {
        derivedStateOf {
            val layout = scroll.layoutInfo
            val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
            layout.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index ?: 0
        }
    }
    var scrollRequest by remember(kind) { mutableStateOf<Pair<String, Int>?>(null) }
    var scrollRequestId by remember(kind) { mutableIntStateOf(0) }
    val selectedVisible by remember(scroll, selectedKey) {
        derivedStateOf {
            val layout = scroll.layoutInfo
            layout.visibleItemsInfo.any { it.key == selectedKey && it.offset >= layout.viewportStartOffset &&
                it.offset + it.size <= layout.viewportEndOffset }
        }
    }
    val navigationIndex = scrollRequest?.first?.let { reorder.order.indexOf(it).takeIf { index -> index >= 0 } }
        ?: if (controls == null && selectedVisible) activeIndex else centeredIndex
    var gestureHintPending by remember(kind) { mutableStateOf(true) }
    fun centerCard(displayIndex: Int) {
        val key = reorder.order.getOrNull(displayIndex) ?: return
        scrollRequest = key to ++scrollRequestId
    }
    fun selectCard(displayIndex: Int) {
        val key = reorder.order.getOrNull(displayIndex) ?: return
        val index = keys.indexOf(key)
        gestureHintPending = false
        centerCard(displayIndex)
        if (controls == null) {
            if (choiceOffset == 1 && index == 0) onDisable?.invoke() else onSelect(index - choiceOffset)
        }
    }
    val density = LocalDensity.current
    val fontScale = density.fontScale.coerceAtLeast(1f)
    val textMeasurer = rememberTextMeasurer()
    val language = com.unspektrawesome.language.LocalAppLanguage.current
    val textStyle = LocalTextStyle.current
    val landscape = abs(rotationDegrees) == 90f
    val copies = remember(cardLabels, kind, choiceOffset) {
        cardLabels.mapIndexed { index, label ->
            if (controls != null) controls[index].let { CardCopy(it.heading, it.title, "", "", "OFF") }
            else if (choiceOffset == 1 && index == 0) CardCopy(amountLabel.uppercase(Locale.ROOT), "Disabled", "", "", "")
            else cardCopy(label, index - choiceOffset, kind)
        }
    }
    // A title already set on two lines keeps its suffix, such as Type II, whole on a line of its own.
    fun cardTitle(copy: CardCopy): String = listOf(
        if (kind == "film" || kind == "custom") copy.title else AppLanguage.text(copy.title),
        copy.speed,
    ).filter { it.isNotEmpty() }.joinToString(if ('\n' in copy.title) "\n" else " ")
    fun cardSubtitle(copy: CardCopy): String = listOf(copy.medium, if (controls == null) copy.footer else "")
        .filter { it.isNotEmpty() }.joinToString(" · ") { AppLanguage.text(it) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        val cardLayout = remember(copies, maxWidth, density, textStyle, landscape, language) {
            // Cards are wider than tall, so titles wrap less and the row stays low.
            var width = (120.dp * fontScale).coerceAtMost(maxWidth - 32.dp)
            val titleStyle = textStyle.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
            val brandStyle = textStyle.copy(fontSize = 10.sp, lineHeight = 13.sp, letterSpacing = .6.sp)
            val detailStyle = textStyle.copy(fontSize = 10.sp, lineHeight = 12.sp)
            fun requiredHeight(content: CardContent, textWidth: Dp): Dp {
                val copy = content.copy
                val processing = content.processing
                val constraints = Constraints(maxWidth = with(density) { textWidth.roundToPx().coerceAtLeast(1) })
                val titleText = listOf(if (content.kind in setOf("film", "custom")) copy.title else AppLanguage.text(copy.title), copy.speed)
                    .filter { it.isNotEmpty() }.joinToString(" ")
                val title = textMeasurer.measure(titleText, titleStyle, constraints = constraints,
                    maxLines = if (content.kind == "custom") 2 else Int.MAX_VALUE).size.height
                val brand = if (copy.brand.isEmpty()) 0 else textMeasurer.measure(AppLanguage.text(copy.brand), brandStyle, constraints = constraints).size.height
                val detailText = listOf(copy.medium, copy.footer).filter { it.isNotEmpty() }.joinToString(" · ") { AppLanguage.text(it) }
                val detail = if (!processing) {
                    if (detailText.isEmpty()) 0 else textMeasurer.measure(detailText, detailStyle, constraints = constraints).size.height
                } else listOf(AppLanguage.text("OFF"), AppLanguage.text("ON"), "100%").maxOf {
                        textMeasurer.measure(it, titleStyle, constraints = constraints).size.height
                    }
                return with(density) { (brand + title + detail).toDp() } + if (!processing) 25.dp else 18.dp
            }
            fun contentHeight(textWidth: Dp): Dp {
                val common = sharedCardContents.maxOf { requiredHeight(it, textWidth) }
                return if (kind == "custom") maxOf(common, copies.maxOfOrNull {
                    requiredHeight(CardContent(it, kind), textWidth)
                } ?: common) else common
            }
            var height = maxOf(72.dp, contentHeight(width - 16.dp))
            if (landscape) {
                // Turned sideways the card's height becomes its text width, so the longest word must fit
                // across it without breaking, and the strength ruler needs a strip along the bottom.
                val titles = (sharedCardContents.map { it.copy to it.kind } + copies.map { it to kind }).flatMap { (copy, cardKind) ->
                    (if (cardKind == "film" || cardKind == "custom") copy.title else AppLanguage.text(copy.title)).split(' ', '\n') + copy.speed
                }.filter { it.isNotBlank() }.distinct()
                val longestWord = titles.maxOfOrNull { word ->
                    with(density) { textMeasurer.measure(word, titleStyle, softWrap = false).size.width.toDp() }
                } ?: 0.dp
                height = maxOf(height, longestWord + 18.dp)
                width = maxOf(width, contentHeight(height - 16.dp) + LookCardSidewaysRulerSpace)
            }
            CardLayout(width, height, List(copies.size) { titleStyle }, List(copies.size) { titleStyle })
        }
        val cardWidth by animateDpAsState(cardLayout.width, tween(300, easing = FastOutSlowInEasing), label = "Card width")
        val cardHeight by animateDpAsState(cardLayout.height, tween(300, easing = FastOutSlowInEasing), label = "Card height")
        val inset = 16.dp
        val precedingCards = if (cardLayout.width * 2 + 8.dp + inset * 2 <= maxWidth) 1 else 0
        LaunchedEffect(kind, selectedKey, cardLayout.width, maxWidth, landscape) {
            if (controls == null && selectedKey != null && reorder.draggedKey == null) {
                centerCard(activeIndex)
            }
        }
        LaunchedEffect(scrollRequest) {
            val request = scrollRequest ?: return@LaunchedEffect
            try {
                val index = reorder.order.indexOf(request.first)
                if (index >= 0 && reorder.draggedKey == null) scroll.animateScrollToItem((index - precedingCards).coerceAtLeast(0))
            } finally {
                if (scrollRequest == request) scrollRequest = null
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column {
            Box(Modifier.fillMaxWidth().height(cardHeight + 2.dp), contentAlignment = Alignment.CenterStart) {
                if (cardLabels.isEmpty()) emptyContent() else {
                // Each side fades while the row can still scroll that way.
                val fadeStart = androidx.compose.animation.core.animateFloatAsState(if (scroll.canScrollBackward) 1f else 0f,
                    tween(LOOK_CARD_FADE_MILLIS), label = "Card row start fade")
                val fadeEnd = androidx.compose.animation.core.animateFloatAsState(if (scroll.canScrollForward) 1f else 0f,
                    tween(LOOK_CARD_FADE_MILLIS), label = "Card row end fade")
                LazyRow(
                    state = scroll,
                    contentPadding = PaddingValues(start = inset, end = inset),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    userScrollEnabled = reorder.draggedKey == null,
                    modifier = Modifier.fillMaxSize().testTag("Look cards $kind")
                        .lookCardEdgeFade({ fadeStart.value }, { fadeEnd.value })
                        .reorderLookCards(reorder, rotationDegrees) {
                            gestureHintPending = false
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                ) {
                    itemsIndexed(reorder.order, key = { _, key -> key }) { displayIndex, key ->
                        val index = keys.indexOf(key)
                        val label = cardLabels[index]
                        val control = controls?.get(index)
                        val active = control?.active ?: (index == selectedCardIndex)
                        val moving = reorder.draggedKey == key
                        val lifted = moving || reorder.settlingKey == key
                        val amount = control?.amount ?: amounts?.getOrNull(index - choiceOffset)
                        val copy = copies[index]
                        val shape = RoundedCornerShape(14.dp)
                        // A card that becomes picked dips and springs back; its fill, ring, stripe and check ease in.
                        val pop = remember(key) { androidx.compose.animation.core.Animatable(1f) }
                        var wasActive by remember(key) { mutableStateOf(active) }
                        LaunchedEffect(active) {
                            if (active && !wasActive) {
                                pop.snapTo(.94f)
                                pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .42f, stiffness = 520f))
                            }
                            wasActive = active
                        }
                        val cardFill by animateColorAsState(if (active) CameraColors.MenuSelectedCard else CameraColors.MenuCard, tween(200))
                        val ringColor by animateColorAsState(if (active || lifted) CameraColors.Accent else Color.Transparent, tween(200))
                        val glowLift by animateDpAsState(if (active || lifted) 6.dp else 0.dp, tween(220))
                        val stripe by androidx.compose.animation.core.animateFloatAsState(if (active) 1f else .45f, tween(260))
                        AdjustableLookCard(
                            amount = amount,
                            amountLabel = control?.amountLabel ?: amountLabel,
                            minimumAmount = if (control != null) 0f else minimumAmount,
                            maximumAmount = if (control != null) 1f else maximumAmount,
                            defaultAmount = control?.defaultAmount ?: defaultAmount,
                            dragDistanceMultiplier = if (control != null) 2f else dragDistanceMultiplier,
                            amountInEv = amountInEv,
                            showGestureHint = gestureHintPending && active && amount != null && !moving &&
                                (control == null || displayIndex == navigationIndex),
                            onGestureHintFinished = { gestureHintPending = false },
                            active = active,
                            enabled = control?.available != false,
                            toggleable = control?.toggleable == true,
                            reordering = moving,
                            accessibilityActions = reorder.accessibilityActions(key),
                            rotationDegrees = rotationDegrees,
                            onSelect = {
                                if (control == null) selectCard(displayIndex) else {
                                    gestureHintPending = false
                                    control.onToggle()
                                }
                            },
                            onAmountChange = {
                                gestureHintPending = false
                                if (control != null) control.onAmountChange((it * 100).roundToInt() / 100f)
                                else onAmountChange(index - choiceOffset, it)
                            },
                            modifier = Modifier.width(cardWidth).height(cardHeight)
                                .animateItem(placementSpec = if (lifted) null else tween(180))
                                .zIndex(if (lifted) 1f else 0f)
                                .graphicsLayer { translationX = reorder.translation(key); scaleX = pop.value; scaleY = pop.value }
                                .onGloballyPositioned {
                                    if (displayIndex == maxOf(choiceOffset, navigationIndex)) onReorderBounds(it.boundsInRoot())
                                }
                                // The selected card lifts on a soft orange shadow inside its orange ring.
                                .shadow(glowLift, shape, clip = false,
                                    ambientColor = CameraColors.Accent, spotColor = CameraColors.Accent)
                                .clip(shape)
                                .then(if (lifted) Modifier.background(CameraColors.Background) else Modifier)
                                .background(cardFill)
                                .border(if (active || lifted) 1.5.dp else 1.dp, ringColor, shape)
                                .languageSemantics(mergeDescendants = true) { language ->
                                    contentDescription = if (kind == "custom") label else language.text(label)
                                    if (amount == null && control == null) stateDescription = language.text(if (active) "Selected" else "Tap to apply")
                                },
                        ) {
                            OrientedLookPanel(landscape, rotationDegrees, Modifier.fillMaxSize()) {
                                Box(Modifier.fillMaxSize()) {
                                Column(Modifier.fillMaxSize().padding(8.dp)
                                    .padding(bottom = if (landscape && amount != null) LookCardSidewaysRulerSpace else 0.dp)) {
                                    if (copy.brand.isNotEmpty()) Text(copy.brand, modifier = Modifier.fillMaxWidth(),
                                        color = CameraColors.Faint, fontSize = 8.5.sp, lineHeight = 11.sp, letterSpacing = 1.sp,
                                        fontWeight = FontWeight.Bold)
                                    Text(cardTitle(copy), translate = false,
                                        color = if (control != null && !active) CameraColors.Muted else CameraColors.Text,
                                        style = cardLayout.titleStyles[index], modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                        maxLines = if (kind == "custom") 2 else Int.MAX_VALUE,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                    Spacer(Modifier.weight(1f))
                                    if (control == null) {
                                        if (cardSubtitle(copy).isNotEmpty()) Text(cardSubtitle(copy), translate = false, modifier = Modifier.fillMaxWidth(),
                                            color = CameraColors.Muted, fontSize = 10.sp, lineHeight = 12.sp)
                                        // Stocks carry their colour bar, faint until picked. Cards with a strength show
                                        // their value there instead.
                                        if (kind == "film" || kind == "paper" || kind == "custom")
                                            Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(3.dp).clip(CircleShape)
                                                .graphicsLayer { alpha = stripe }
                                                .background(Brush.horizontalGradient(stockStripe(index - choiceOffset, kind, label))))
                                    } else if (amount == null || !active) {
                                        // A switch shows its state as a small pill: cream when on, outlined when off.
                                        // Switched on with a strength, the card shows the strength instead.
                                        val pill = RoundedCornerShape(8.dp)
                                        Text(if (active) "ON" else "OFF",
                                            modifier = Modifier.clip(pill)
                                                .then(if (active) Modifier.background(CameraColors.Text)
                                                    else Modifier.border(1.5.dp, CameraColors.Text.copy(alpha = .16f), pill))
                                                .padding(horizontal = 7.dp, vertical = 2.dp),
                                            color = if (active) CameraColors.Background else CameraColors.Muted,
                                            fontSize = 9.sp, lineHeight = 12.sp, letterSpacing = .5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                // A picked choice without a strength gets a small orange check in its corner.
                                androidx.compose.animation.AnimatedVisibility(active && amount == null && control == null,
                                    Modifier.align(Alignment.TopEnd).padding(6.dp),
                                    enter = androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = .45f, stiffness = 600f)) +
                                        androidx.compose.animation.fadeIn(tween(120)),
                                    exit = androidx.compose.animation.scaleOut(tween(140)) + androidx.compose.animation.fadeOut(tween(140))) {
                                    Box(Modifier.size(16.dp).background(CameraColors.Accent, CircleShape), contentAlignment = Alignment.Center) {
                                        SettingsIcon(SettingsSymbol.Check, Modifier.size(10.dp), CameraColors.OnAccent)
                                    }
                                }
                                }
                            }
                        }
                    }
                }
                if (reorder.draggedKey == null) {
                    LookCardChevron(false, scroll.canScrollBackward, { fadeStart.value }, Modifier.align(Alignment.CenterStart)) {
                        selectCard(navigationIndex - 1)
                    }
                    LookCardChevron(true, scroll.canScrollForward, { fadeEnd.value }, Modifier.align(Alignment.CenterEnd)) {
                        selectCard(navigationIndex + 1)
                    }
                }
                }
            }
            val count = minOf(5, cardLabels.size)
            val start = (navigationIndex - count / 2).coerceIn(0, cardLabels.size - count)
            val customActionsBelow = kind == "custom" && cardLabels.isNotEmpty()
            Row(Modifier.fillMaxWidth().padding(top = if (customActionsBelow) 2.dp else 6.dp, bottom = if (customActionsBelow) 0.dp else 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                if (count == 0) Spacer(Modifier.size(6.dp))
                repeat(count) { dot ->
                    Box(Modifier.size(6.dp).background(if (start + dot == navigationIndex) CameraColors.Accent else CameraColors.Text.copy(alpha = .25f), CircleShape))
                }
            }
        }
        }
    }
}

private const val LOOK_CARD_FADE_MILLIS = 150

/**
 * Fades the card row into the sheet on each side that has more cards, by masking the row's own pixels so the sheet
 * shows through. [start] and [end] run from 0 (no fade) to 1. One side alone stays whole up to 70% of the width and
 * fades to 6% at the edge; with both sides fading, the start side runs from 15% at 6% of the width to whole at 26%.
 */
private fun Modifier.lookCardEdgeFade(start: () -> Float, end: () -> Float) =
    graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val startAmount = start()
            val endAmount = end()
            if (startAmount <= 0f && endAmount <= 0f) return@drawWithContent
            val startEdge = androidx.compose.ui.util.lerp(.04f, .06f, endAmount)
            val startWhole = androidx.compose.ui.util.lerp(.30f, .26f, endAmount)
            val startAlpha = 1f - startAmount * (1f - androidx.compose.ui.util.lerp(.06f, .15f, endAmount))
            val endAlpha = 1f - endAmount * (1f - .06f)
            // Only the alpha of these colours is used: the mask keeps that share of each pixel.
            fun keep(alpha: Float) = Color.Black.copy(alpha = alpha)
            drawRect(Brush.horizontalGradient(0f to keep(startAlpha), startEdge to keep(startAlpha), startWhole to keep(1f),
                .70f to keep(1f), .96f to keep(endAlpha), 1f to keep(endAlpha)),
                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        }

/**
 * A bare chevron over the faded edge of the card row: 18dp, 12dp in from the edge and level with the card's middle.
 * It shows only while the row can scroll that way and fades with that side. Its 48dp touch area moves one card,
 * like the round arrows it replaces.
 */
@Composable
private fun LookCardChevron(next: Boolean, available: Boolean, amount: () -> Float, modifier: Modifier, onClick: () -> Unit) {
    // The 48dp touch area is centred on the chevron, whose outer edge sits 12dp in from the row's edge.
    val inset = 12.dp + 9.dp - 24.dp
    Box(modifier.offset(x = if (next) -inset else inset, y = (-1).dp).size(48.dp)
        .graphicsLayer { alpha = amount() }
        .clickable(enabled = available, role = Role.Button, indication = null,
            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, onClick = onClick)
        .then(if (available) Modifier.languageSemantics { language ->
            contentDescription = language.text(if (next) "Next choice" else "Previous choice")
        } else Modifier.clearAndSetSemantics {}), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(18.dp)) {
            val unit = size.width / 24f
            val path = android.graphics.Path().apply {
                if (next) { moveTo(9f * unit, 18f * unit); lineTo(15f * unit, 12f * unit); lineTo(9f * unit, 6f * unit) }
                else { moveTo(15f * unit, 18f * unit); lineTo(9f * unit, 12f * unit); lineTo(15f * unit, 6f * unit) }
            }
            // A 2dp drop-shadow blur is a spread of 1dp; Android's shadow radius maps to a spread of r * 0.577 + 0.5px.
            val shadowRadius = ((1.dp.toPx() - .5f) / .57735f).coerceAtLeast(.1f)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 2.2f * unit
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
                color = CameraColors.EdgeChevron.toArgb()
                setShadowLayer(shadowRadius, 0f, 1.dp.toPx(), CameraColors.EdgeChevronShadow.toArgb())
            }
            drawIntoCanvas { it.nativeCanvas.drawPath(path, paint) }
        }
    }
}
