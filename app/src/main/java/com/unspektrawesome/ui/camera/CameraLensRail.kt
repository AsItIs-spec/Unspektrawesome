package com.unspektrawesome.ui.camera

import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.semantics.heading
import com.unspektrawesome.language.languageSemantics
import com.unspektrawesome.language.AppLanguage
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.unspektrawesome.language.LanguageText as Text
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import com.unspektrawesome.camera.CameraDescriptor
import com.unspektrawesome.settings.CameraPreferences
import com.unspektrawesome.settings.LensProfile
import com.unspektrawesome.settings.LensButtonMapping
import com.unspektrawesome.settings.LensButtonShape
import com.unspektrawesome.settings.LensButtonStyle
import com.unspektrawesome.settings.LensRail
import com.unspektrawesome.settings.LensRailSlot
import androidx.compose.ui.graphics.Shape
import com.unspektrawesome.BuildConfig
import com.unspektrawesome.diagnostics.InternalLogRecorder
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun CameraLensRail(
    cameras: List<CameraDescriptor>,
    selected: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    preferences: CameraPreferences = CameraPreferences(),
    visible: Boolean = true,
    enabled: Boolean = true,
    onDefaultProfile: (String) -> Unit = {},
    // Opens the Lens Profiles settings from the title of a lens's profile list.
    onOpenLensProfiles: (() -> Unit)? = null,
    // Phones show the lenses as plain numbers on one glass bar, unless a lens profile has its own button look.
    glass: Boolean = false,
) {
    val opacity by animateFloatAsState(if (visible) 1f else 0f, tween(180), label = "Lens controls visibility")
    val interactive = visible && enabled
    val byRoute = cameras.associateBy { it.route.routeId }
    val orderedCameras = LensButtonMapping.opticalOrder(cameras)
    val profiles = com.unspektrawesome.settings.LensProfiles.visible(preferences, cameras)
    val slots = LensRail.slots(profiles, cameras)
    // Photo and video remember the profile last used on each lens separately.
    val mode = preferences.lensProfileMode
    fun memory(slot: LensRailSlot) = "${mode.name}:${slot.key}"
    var lastUsed by rememberSaveable { mutableStateOf(mapOf<String, String>()) }
    val activeProfile = profiles.firstOrNull { it.id == preferences.activeLensProfileId }
    val startupProfile = preferences.defaultLensProfileId(mode)
    fun recordUse(id: String) {
        slots.firstOrNull { it.pinned == null && it.contains(id) }?.let { lastUsed = lastUsed + (memory(it) to id) }
    }
    LaunchedEffect(activeProfile?.id) { activeProfile?.let { recordUse(it.id) } }
    val configuration = LocalViewConfiguration.current
    val holdConfiguration = remember(configuration) {
        object : ViewConfiguration by configuration {
            override val longPressTimeoutMillis: Long = 500L
        }
    }
    val rotation = LocalCameraRotation.current
    val buttons = if (slots.isEmpty()) orderedCameras.map { camera ->
        LensRailButton(camera.route.routeId, camera, AppLanguage.text(LensButtonMapping.zoomLabel(camera)),
            LensButtonMapping.zoomLabel(camera), LensButtonStyle(), camera.route.routeId == selected, null, emptyList())
    } else slots.map { slot ->
        // A lens returns to the profile held as its default, then the one last used on it.
        val profile = slot.pinned ?: slot.choices.let { choices ->
            choices.firstOrNull { it.id == activeProfile?.id }
                ?: com.unspektrawesome.settings.LensProfiles.lensDefault(preferences, choices)
                ?: choices.firstOrNull { it.id == lastUsed[memory(slot)] }
                ?: choices.firstOrNull { it.id == startupProfile } ?: choices.first()
        }
        val camera = byRoute.getValue(profile.routeId)
        val focal = profile.focalLength.label(camera)
        LensRailButton(slot.key, camera, profile.button.customLabel ?: AppLanguage.text(focal), focal, profile.button,
            slot.contains(activeProfile?.id), profile, slot.group)
    }
    val glassLook = glass && buttons.none { it.style.customLook }
    val metrics = rememberLensButtonMetrics(buttons.map { it.label to it.style }, sidewaysRotation(rotation))
        .let { if (glassLook) it.map { metric -> metric.copy(width = GLASS_LENS_WIDTH, height = GLASS_LENS_HEIGHT,
            fontSize = minOf(metric.fontSize.value, 12f).sp) } else it }
    val count = buttons.size
    val activeIndex = buttons.indexOfFirst { it.active }
    // On the glass bar the lime key slides from the lens left behind to the one chosen.
    // It starts on the lens in use, so the bar reappearing does not slide the key in from the first lens.
    val keyTarget = (0 until activeIndex.coerceAtLeast(0)).sumOf { (metrics[it].width + 2.dp).value.toDouble() }.toFloat()
    val keyLeft = remember { androidx.compose.animation.core.Animatable(keyTarget) }
    if (glassLook && activeIndex >= 0) LaunchedEffect(keyTarget) {
        keyLeft.animateTo(keyTarget, androidx.compose.animation.core.spring(dampingRatio = .78f, stiffness = 520f))
    }
    CompositionLocalProvider(LocalViewConfiguration provides holdConfiguration) {
        BoxWithConstraints(modifier) {
        // Buttons overlap like stacked coins: a little always, and more when needed for every lens to fit on one line.
        // A profile can set its own spacing instead. Scrolling is only a fallback when the buttons still do not fit.
        val layout = if (glassLook) glassLensLayout(metrics.size, maxWidth - GLASS_PADDING * 2)
            else lensRailLayout(metrics.map { it.width }, buttons.map { it.style.spacing }, maxWidth)
        val scrollState = rememberScrollState()
        // Drawn as one layer so each button face can replace the overlapped part of its neighbour.
        // The layer reaches past the rail so the enlarged selected button and the shadows are not cut off.
        LensRailRow(layout, (if (glassLook) Modifier.graphicsLayer { alpha = opacity }
                .background(CameraColors.PictureShade.copy(alpha = .82f), CircleShape)
                .border(1.dp, GlassBarBorder, CircleShape).padding(GLASS_PADDING)
                .then(if (layout.fits && activeIndex >= 0) Modifier.drawBehind {
                    val width = metrics[activeIndex].width.toPx()
                    val height = metrics[activeIndex].height.toPx()
                    drawRoundRect(CameraColors.Accent, Offset(keyLeft.value.dp.toPx(), (size.height - height) / 2),
                        Size(width, height), CornerRadius(height / 2))
                } else Modifier)
            else Modifier.extendDrawingArea(LENS_LAYER_MARGIN)
                .graphicsLayer { alpha = opacity; compositingStrategy = CompositingStrategy.Offscreen }
                .padding(LENS_LAYER_MARGIN)).height(metrics.maxOfOrNull { it.height } ?: LENS_BUTTON_SIZE)
            .traceLensInput("rail") { "enabled=$interactive scroll=${scrollState.isScrollInProgress} offset=${scrollState.value}/${scrollState.maxValue}" }
            .then(if (visible) Modifier else Modifier.clearAndSetSemantics {})
            // Scrolling clips its content, which would cut off the enlarged selected button, so it is used only when needed.
            .then(if (layout.fits) Modifier else Modifier.horizontalScroll(scrollState, enabled = interactive && scrollState.maxValue > 0,
                overscrollEffect = null))) {
            buttons.forEachIndexed { index, button ->
                val stack = if (index == activeIndex) count + 1f else count - abs(index - activeIndex.coerceAtLeast(0)).toFloat()
                key(button.key) {
                    LensButton(button, metrics[index],
                        com.unspektrawesome.settings.LensProfiles.lensDefault(preferences, button.group)?.id, enabled = interactive, onDefaultProfile = onDefaultProfile,
                        stack = stack, rotation = rotation, glass = glassLook, slidingKey = glassLook && layout.fits,
                        onOpenLensProfiles = onOpenLensProfiles,
                        dimmed = activeIndex >= 0 && index != activeIndex, onSelect = { id ->
                            val chosen = id ?: button.profile?.id
                            if (chosen == null) onSelect(button.camera.route.routeId)
                            else {
                                recordUse(chosen)
                                onSelect(chosen)
                            }
                        })
                }
            }
        }
        }
    }
}

/** A button of the lens rail: the profile it shows, or only the camera when there are no lens profiles. */
internal data class LensRailButton(val key: String, val camera: CameraDescriptor, val label: String, val focalLabel: String,
    val style: LensButtonStyle, val active: Boolean, val profile: LensProfile?, val group: List<LensProfile>)

/** Size of a lens button and of its label, which shrinks when it would not fit the button. */
internal data class LensButtonMetrics(val width: Dp, val height: Dp, val fontSize: TextUnit)

internal fun sidewaysRotation(rotation: Float) = (abs(rotation) % 180f) in 45f..135f

@Composable
internal fun rememberLensButtonMetrics(buttons: List<Pair<String, LensButtonStyle>>, sideways: Boolean): List<LensButtonMetrics> {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val base = LocalTextStyle.current.copy(fontFamily = CameraTypography.Readout)
    return remember(buttons, sideways, density, base) {
        buttons.map { (label, style) ->
            val size = style.size.dp
            val fontSize = style.textSize.sp
            val textWidth = with(density) {
                measurer.measure(label, base.copy(fontSize = fontSize), softWrap = false, maxLines = 1).size.width.toDp()
            }
            // A pill grows sideways to fit its label, up to three times its height.
            val padding = size * .3f
            val width = if (style.shape == LensButtonShape.PILL) (textWidth + padding * 2).coerceIn(size, size * 3) else size
            // A round outline is narrower above and below its middle, so a label kept clear of the rounded edges
            // fits less of the width. Sideways the label turns with the phone and has to fit the height instead.
            val clear = when (style.shape) {
                LensButtonShape.CIRCLE -> .84f
                LensButtonShape.ROUNDED, LensButtonShape.PILL -> .9f
                LensButtonShape.SQUARE -> .94f
            }
            val room = when {
                sideways -> minOf(width, size) * clear
                style.shape == LensButtonShape.PILL -> width - padding * 2
                else -> width * clear
            }
            LensButtonMetrics(width, size, fontSize * minOf(1f, room / textWidth.coerceAtLeast(1.dp)))
        }
    }
}

/** Gaps between neighbouring lens buttons and whether the whole rail fits the available width. */
internal data class LensRailLayout(val gaps: List<Dp>, val width: Dp, val fits: Boolean)

/**
 * Two neighbours use the larger of their own spacings. Gaps without one share the free width: buttons overlap
 * by at least [MIN_LENS_OVERLAP] and at most [MAX_LENS_OVERLAP] to fit on one line. When they cannot fit even
 * then, the rail scrolls and keeps the light overlap so every label stays readable.
 */
internal fun lensRailLayout(widths: List<Dp>, spacing: List<Float?>, maxWidth: Dp): LensRailLayout {
    val chosen = (0 until (widths.size - 1).coerceAtLeast(0)).map { index ->
        listOfNotNull(spacing.getOrNull(index), spacing.getOrNull(index + 1)).maxOrNull()?.dp
    }
    val buttons = widths.fold(0.dp) { sum, width -> sum + width }
    val fixed = chosen.filterNotNull().fold(buttons) { sum, gap -> sum + gap }
    val open = chosen.count { it == null }
    val squeezed = if (open == 0 || !maxWidth.isFinite) -MIN_LENS_OVERLAP
        else ((maxWidth - fixed) / open).coerceIn(-MAX_LENS_OVERLAP, -MIN_LENS_OVERLAP)
    val automatic = if (fixed + squeezed * open > maxWidth) -MIN_LENS_OVERLAP else squeezed
    val gaps = chosen.map { it ?: automatic }
    val width = gaps.fold(buttons) { sum, gap -> sum + gap }
    return LensRailLayout(gaps, width, width <= maxWidth)
}

/** Places the buttons left to right with the rail's gaps, which are negative where the buttons overlap. */
@Composable
internal fun LensRailRow(layout: LensRailLayout, modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        val gaps = layout.gaps.map { it.roundToPx() }
        val positions = IntArray(placeables.size)
        var x = 0
        placeables.forEachIndexed { index, placeable ->
            positions[index] = x
            x += placeable.width + (gaps.getOrNull(index) ?: 0)
        }
        val width = placeables.lastIndex.takeIf { it >= 0 }?.let { positions[it] + placeables[it].width } ?: 0
        val height = constraints.constrainHeight(placeables.maxOfOrNull { it.height } ?: 0)
        layout(constraints.constrainWidth(width), height) {
            placeables.forEachIndexed { index, placeable -> placeable.place(positions[index], (height - placeable.height) / 2) }
        }
    }
}

// Grows the content by the margin on every side without changing the space it takes in the layout.
private fun Modifier.extendDrawingArea(margin: Dp): Modifier = layout { measurable, constraints ->
    val extra = margin.roundToPx()
    val placeable = measurable.measure(constraints.offset(extra * 2, extra * 2))
    layout((placeable.width - extra * 2).coerceAtLeast(0), (placeable.height - extra * 2).coerceAtLeast(0)) {
        placeable.place(-extra, -extra)
    }
}

private val LENS_BUTTON_SIZE = LensButtonStyle.DEFAULT_SIZE.dp
private val GLASS_LENS_WIDTH = 36.dp
private val GLASS_LENS_HEIGHT = 32.dp
private val GLASS_PADDING = 3.dp
private val GlassBarBorder = Color.White.copy(alpha = .06f)

/** The glass bar keeps a small gap between lenses, and scrolls when they do not fit. */
private fun glassLensLayout(count: Int, maxWidth: Dp): LensRailLayout {
    val gap = 2.dp
    val gaps = List((count - 1).coerceAtLeast(0)) { gap }
    val width = GLASS_LENS_WIDTH * count + gap * gaps.size
    return LensRailLayout(gaps, width, !maxWidth.isFinite || width <= maxWidth)
}

/** A lens on the glass bar: a plain number, or a solid orange key with a white label when it is in use. */
@Composable
private fun GlassLensFace(label: String, metrics: LensButtonMetrics, active: Boolean, dimmed: Boolean,
    labelModifier: Modifier, behaviour: Modifier, held: Boolean = false, slidingKey: Boolean = false, press: Float = 1f) {
    // With the sliding key the bar draws the lime fill; otherwise each lens fades its own in.
    val glow by animateFloatAsState(if (active && !slidingKey) 1f else 0f, tween(180), label = "Lens glow")
    val labelColor by androidx.compose.animation.animateColorAsState(
        if (active) CameraColors.OnAccent else CameraColors.PictureMuted, tween(200))
    // The lenses not in use step back while another one is selected.
    val fade by animateFloatAsState(if (dimmed) .6f else 1f, tween(180), label = "Lens dimming")
    // Lenses other than the one in use show only the number, as on a lens barrel.
    val shown = if (active) label else label.removeSuffix("×").removeSuffix("x")
    Box(Modifier.size(metrics.width, metrics.height)
        // Fades each drawing directly instead of through a layer the size of the button,
        // which would cut the halo around the circle into a square while the fade runs.
        .graphicsLayer {
            alpha = fade
            scaleX = press
            scaleY = press
            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
        }
        .drawBehind {
            if (glow > 0f) drawRoundRect(CameraColors.Accent.copy(alpha = glow), cornerRadius = CornerRadius(size.height / 2))
            // While its profiles are open, the held lens wears an orange ring.
            if (held) {
                val ring = 2.dp.toPx()
                val halo = 4.dp.toPx()
                drawRoundRect(CameraColors.Accent.copy(alpha = .22f), Offset(-ring - halo / 2, -ring - halo / 2),
                    Size(size.width + 2 * ring + halo, size.height + 2 * ring + halo),
                    CornerRadius(size.height / 2 + ring + halo / 2), style = Stroke(halo))
                drawRoundRect(CameraColors.Accent, Offset(-ring / 2, -ring / 2), Size(size.width + ring, size.height + ring),
                    CornerRadius(size.height / 2 + ring / 2), style = Stroke(ring))
            }
        }
        .clip(CircleShape).then(behaviour), contentAlignment = Alignment.Center) {
        Text(shown, labelModifier, color = labelColor,
            fontSize = metrics.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, translate = false,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
    }
}
private val LENS_LAYER_MARGIN = 10.dp
private val MIN_LENS_OVERLAP = 4.dp
private val MAX_LENS_OVERLAP = 16.dp
internal const val ACTIVE_LENS_SCALE = 1.12f

internal fun LensButtonShape.outline(): Shape = when (this) {
    LensButtonShape.CIRCLE, LensButtonShape.PILL -> CircleShape
    LensButtonShape.ROUNDED -> RoundedCornerShape(28)
    LensButtonShape.SQUARE -> RoundedCornerShape(10)
}

/**
 * The look of a lens button, shared by the camera screen and the settings drawing. The face follows the control
 * opacity setting and replaces rather than blends over the rail layer, so an overlapped button and the shadow
 * underneath do not show through a translucent face.
 */
@Composable
internal fun LensButtonFace(label: String, metrics: LensButtonMetrics, shape: LensButtonShape, active: Boolean,
    modifier: Modifier = Modifier, labelModifier: Modifier = Modifier, behaviour: Modifier = Modifier) {
    val outline = shape.outline()
    val face = LocalCameraControlBackground.current
    val shadowColor = Color.Black.copy(alpha = face.alpha)
    val ring by androidx.compose.animation.animateColorAsState(
        if (active) CameraColors.Accent else CameraColors.PreviewControlBorder, tween(200))
    val ink by androidx.compose.animation.animateColorAsState(if (active) CameraColors.Accent else Color.White, tween(200))
    Box(modifier.shadow(4.dp, outline, ambientColor = shadowColor, spotColor = shadowColor).size(metrics.width, metrics.height)
        .clip(outline).drawBehind { drawRect(face, blendMode = BlendMode.Src) }
        .border(1.dp, ring, outline)
        .then(behaviour), contentAlignment = Alignment.Center) {
        Text(label, labelModifier, color = ink,
            fontFamily = CameraTypography.Readout, fontSize = metrics.fontSize, maxLines = 1, softWrap = false, translate = false)
    }
}

@Composable
private fun LensButton(button: LensRailButton, metrics: LensButtonMetrics, defaultProfile: String?, enabled: Boolean,
    onDefaultProfile: (String) -> Unit, stack: Float, rotation: Float, glass: Boolean = false, dimmed: Boolean = false,
    slidingKey: Boolean = false, onOpenLensProfiles: (() -> Unit)? = null, onSelect: (String?) -> Unit) {
    // A pressed lens dips under the finger and springs back when released.
    val touch = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) .88f else 1f,
        androidx.compose.animation.core.spring(dampingRatio = .55f, stiffness = 700f), label = "Lens press")
    val haptics = LocalHapticFeedback.current
    val camera = button.camera
    val profiles = button.group
    val selectedProfile = button.profile?.id
    val active = button.active
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(enabled) { if (!enabled) expanded = false }
    var bounds by remember { mutableStateOf(IntRect.Zero) }
    var anchorCenterOnScreen by remember { mutableStateOf(0f) }
    // Reset the held gesture when the picker takes or releases touch focus.
    key(selectedProfile, expanded) {
        // The chosen lens grows with a small bounce.
        val scale by animateFloatAsState(if (active && !glass) ACTIVE_LENS_SCALE else 1f,
            androidx.compose.animation.core.spring(dampingRatio = .5f, stiffness = 600f), label = "Lens button scale")
        val face: @Composable (Modifier) -> Unit = { behaviour ->
            if (glass) GlassLensFace(button.label, metrics, active, dimmed, Modifier.animatedCameraRotation(rotation), behaviour,
                held = expanded && enabled, slidingKey = slidingKey, press = press)
            else LensButtonFace(button.label, metrics, button.style.shape, active,
                Modifier.zIndex(stack).graphicsLayer { scaleX = scale * press; scaleY = scale * press },
                labelModifier = Modifier.animatedCameraRotation(rotation), behaviour = behaviour)
        }
        face(Modifier.traceLensInput("button-${button.key}") { "enabled=$enabled expanded=$expanded" }.onGloballyPositioned {
                val rect = it.boundsInWindow()
                bounds = IntRect(rect.left.roundToInt(), rect.top.roundToInt(), rect.right.roundToInt(), rect.bottom.roundToInt())
                anchorCenterOnScreen = it.positionOnScreen().x + it.size.width / 2f
            }.then(if (expanded && enabled && !glass) Modifier.drawWithContent {
                drawContent()
                val radius = size.minDimension / 2
                drawCircle(CameraColors.Accent.copy(alpha = .22f), radius + 4.dp.toPx(), style = Stroke(4.dp.toPx()))
                drawCircle(CameraColors.Accent, radius + 1.dp.toPx(), style = Stroke(2.dp.toPx()))
            } else Modifier).combinedClickable(interactionSource = touch, indication = androidx.compose.foundation.LocalIndication.current,
                enabled = enabled, role = Role.RadioButton, onClick = {
                if (BuildConfig.DEBUG) InternalLogRecorder.event("LensInput", "click route=${camera.route.routeId} profile=$selectedProfile")
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onSelect(null)
            },
                onLongClickLabel = if (profiles.isNotEmpty()) AppLanguage.text("Choose lens profile") else null,
                onLongClick = if (profiles.isNotEmpty()) ({
                    if (BuildConfig.DEBUG) InternalLogRecorder.event("LensInput", "hold route=${camera.route.routeId}")
                    expanded = true
                }) else null)
            .languageSemantics { language ->
                contentDescription = language.format("Lens {zoom}", mapOf("zoom" to (button.style.customLabel ?: button.focalLabel)))
                selected = active
                if (!enabled) disabled()
                button.profile?.let { stateDescription = it.name }
            })
    }
    if (expanded && enabled) {
        LensProfilePicker(profiles, selectedProfile, defaultProfile, bounds, anchorCenterOnScreen, rotation, { expanded = false },
            onDefaultProfile, onOpenLensProfiles?.let { open -> { expanded = false; open() } }) {
            expanded = false
            if (enabled) onSelect(it)
        }
    }
}

@Composable
private fun LensProfilePicker(profiles: List<LensProfile>, selectedId: String?, defaultId: String?, anchor: IntRect,
    anchorCenterOnScreen: Float, rotation: Float, onDismiss: () -> Unit, onDefaultProfile: (String) -> Unit,
    onOpenSettings: (() -> Unit)?, onSelect: (String) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val scroll = rememberLazyListState()
    val scrollable = scroll.canScrollBackward || scroll.canScrollForward
    val margin = with(LocalDensity.current) { 12.dp.roundToPx() }
    val gap = with(LocalDensity.current) { 4.dp.roundToPx() }
    // Upright, the popover opens right above the held lens and points down at it.
    val pointing = rotation == 0f
    val position = remember(anchor, margin, pointing) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize,
                layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val x = if (pointing) anchor.center.x - popupContentSize.width / 2
                    else (windowSize.width - popupContentSize.width) / 2
                val y = anchor.top - popupContentSize.height - if (pointing) gap else margin
                return IntOffset(x.coerceIn(margin, (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)),
                    y.coerceIn(margin, (windowSize.height - popupContentSize.height - margin).coerceAtLeast(margin)))
            }
        }
    }
    var pointerX by remember { mutableStateOf(Float.NaN) }
    // No dimming: the popover is small and the picture stays in view around it.
    Popup(popupPositionProvider = position, onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.PopupProperties(
            flags = android.view.WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)) { AppSizedWindow {
        Layout(content = {
            val shape = RoundedCornerShape(16.dp)
            val sheet = CameraColors.Sheet
            Column(Modifier
                .onGloballyPositioned { pointerX = anchorCenterOnScreen - it.positionOnScreen().x }
                .padding(bottom = if (pointing) 7.dp else 0.dp)
                .drawBehind {
                    // The pointer under the card, aimed at the held lens.
                    if (!pointing || pointerX.isNaN()) return@drawBehind
                    val half = 7.dp.toPx()
                    val x = pointerX.coerceIn(18.dp.toPx(), size.width - 18.dp.toPx())
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(x - half, size.height - 1f)
                        lineTo(x, size.height + half)
                        lineTo(x + half, size.height - 1f)
                        close()
                    }
                    drawPath(path, sheet)
                }
                .paperRaised(shape, sheet, 12.dp, OverPicture.SOLID)
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(start = 7.dp, end = 7.dp, top = 9.dp, bottom = 7.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 5.dp, end = 3.dp, bottom = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    // The title opens the Lens Profiles settings; a small arrow after it shows that it leads there.
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                        .then(if (onOpenSettings != null) Modifier.clickable(role = Role.Button, onClick = onOpenSettings) else Modifier)
                        .padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        CameraIcon(com.unspektrawesome.R.drawable.ic_sleek_aperture, Modifier.size(12.dp), color = CameraColors.Faint)
                        Text(AppLanguage.text("Lens Profiles").uppercase(), Modifier.semantics { heading() },
                            translate = false, color = CameraColors.Faint, fontSize = 7.5.sp, lineHeight = 10.sp,
                            letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        if (onOpenSettings != null)
                            CameraIcon(com.unspektrawesome.R.drawable.ic_lucide_chevron_right, Modifier.size(11.dp), color = CameraColors.Faint)
                    }
                    Box(Modifier.size(28.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onDismiss)
                        .languageSemantics { language -> contentDescription = language.text("Close") },
                        contentAlignment = Alignment.Center) {
                        Box(Modifier.size(20.dp).clip(CircleShape).background(CameraColors.MenuCard),
                            contentAlignment = Alignment.Center) {
                            CameraIcon(com.unspektrawesome.R.drawable.ic_sleek_x, Modifier.size(11.dp), color = CameraColors.Muted)
                        }
                    }
                }
                Box(Modifier.weight(1f, fill = false)) {
                    LazyColumn(state = scroll, modifier = Modifier.padding(end = if (scrollable) 16.dp else 0.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp), overscrollEffect = null) {
                        items(profiles, key = { it.id }) { profile ->
                            val current = profile.id == selectedId
                            val rowShape = RoundedCornerShape(10.dp)
                            // A tap switches to the profile. Holding it makes it the profile this lens returns to.
                            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(2.dp).clip(rowShape)
                                .background(if (current) CameraColors.MenuSelectedCard else Color.Transparent)
                                .border(1.5.dp, if (current) CameraColors.Accent else Color.Transparent, rowShape)
                                .combinedClickable(role = Role.RadioButton,
                                    onLongClickLabel = AppLanguage.text("Set as default"),
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onDefaultProfile(profile.id)
                                    }, onClick = { onSelect(profile.id) })
                                .semantics { selected = current }
                                .padding(start = 9.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(profile.displayName, Modifier.weight(1f, fill = false), translate = false,
                                            color = CameraColors.Text, fontSize = 12.sp, lineHeight = 16.sp,
                                            fontWeight = FontWeight.Bold)
                                        if (profile.id == defaultId) Text("Default", Modifier.testTag("Default lens profile")
                                            .border(1.dp, CameraColors.MenuBorder, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
                                            color = CameraColors.Text, fontSize = 9.sp, lineHeight = 13.sp, maxLines = 1, softWrap = false)
                                    }
                                    Text(profile.photoStream.let { "${it.format} · ${it.width} × ${it.height}" }, translate = false,
                                        color = CameraColors.Muted, fontSize = 9.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold,
                                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
                                }
                                if (current) Box(Modifier.padding(start = 6.dp).size(16.dp).clip(CircleShape).background(CameraColors.Accent),
                                    contentAlignment = Alignment.Center) {
                                    CameraIcon(com.unspektrawesome.R.drawable.ic_sleek_check, Modifier.size(10.dp), CameraColors.OnAccent)
                                }
                            }
                        }
                    }
                    if (scrollable) LensProfileScrollIndicator(scroll, Modifier.matchParentSize().padding(4.dp))
                }
            }
        }) { measurables, constraints ->
            val sideways = abs(rotation) == 90f
            val availableWidth = if (sideways) constraints.maxHeight else constraints.maxWidth
            val availableHeight = if (sideways) constraints.maxWidth else constraints.maxHeight
            val width = minOf(240.dp.roundToPx(), (availableWidth - margin * 2).coerceAtLeast(1))
            val height = minOf(320.dp.roundToPx(), (availableHeight - margin * 2).coerceAtLeast(1))
            val child = measurables.single().measure(Constraints(minWidth = width, maxWidth = width, maxHeight = height))
            val outerWidth = if (sideways) child.height else child.width
            val outerHeight = if (sideways) child.width else child.height
            layout(outerWidth, outerHeight) {
                child.placeWithLayer((outerWidth - child.width) / 2, (outerHeight - child.height) / 2) {
                    rotationZ = rotation
                }
            }
        }
    }}
}

@Composable
private fun LensProfileScrollIndicator(scroll: LazyListState, modifier: Modifier = Modifier) {
    Box(modifier) {
        Canvas(Modifier.align(Alignment.CenterEnd).width(12.dp).fillMaxHeight().padding(vertical = 14.dp)) {
            val indicator = scroll.scrollIndicatorState ?: return@Canvas
            if (indicator.contentSize <= indicator.viewportSize || size.height <= 0f) return@Canvas
            val width = 2.dp.toPx()
            val x = (size.width - width) / 2
            val thumbHeight = (size.height * indicator.viewportSize / indicator.contentSize)
                .coerceIn(minOf(16.dp.toPx(), size.height), size.height)
            val progress = when {
                !scroll.canScrollBackward -> 0f
                !scroll.canScrollForward -> 1f
                else -> (indicator.scrollOffset.toFloat() / (indicator.contentSize - indicator.viewportSize)).coerceIn(0f, 1f)
            }
            drawRoundRect(CameraColors.MenuBorder, Offset(x, 0f), Size(width, size.height), CornerRadius(width))
            drawRoundRect(CameraColors.Accent, Offset(x, progress * (size.height - thumbHeight)),
                Size(width, thumbHeight), CornerRadius(width))
        }
        if (scroll.canScrollBackward) CameraGlyphIcon(CameraGlyph.Chevron,
            Modifier.align(Alignment.TopEnd).size(12.dp).rotate(-90f)
                .languageSemantics { language -> contentDescription = language.text("More profiles above") }, CameraColors.Accent)
        if (scroll.canScrollForward) CameraGlyphIcon(CameraGlyph.Chevron,
            Modifier.align(Alignment.BottomEnd).size(12.dp).rotate(90f)
                .languageSemantics { language -> contentDescription = language.text("More profiles below") }, CameraColors.Accent)
    }
}
