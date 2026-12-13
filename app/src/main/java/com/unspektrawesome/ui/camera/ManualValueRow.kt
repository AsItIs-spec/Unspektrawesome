package com.unspektrawesome.ui.camera

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.composed
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unspektrawesome.language.LanguageText as Text
import com.unspektrawesome.language.languageSemantics
import kotlinx.coroutines.launch

/** One value in the row above the shutter, such as EV or ISO. */
internal data class ManualValue(
    val parameter: CameraParameter,
    val label: String,
    val value: String,
    /** Read aloud in place of [value], for example "plus 0.3". */
    val spokenValue: String = value,
    val valueColor: Color = CameraColors.Text,
    val labelColor: Color? = null,
    val outline: Color? = null,
    val enabled: Boolean = true,
    /** Returns the value to zero or to automatic. Null when there is nothing to return to. */
    val reset: (() -> Unit)? = null,
    val resetDescription: String = "Reset",
    val onLongClick: (() -> Unit)? = null,
    val longClickLabel: String? = null,
    /** AUTO, MANUAL or PRIORITY under the value, for values that can be automatic. */
    val mode: String? = null,
    val modeColor: Color = CameraColors.Muted,
    /** Marks an ISO that includes digital gain. */
    val digitalGain: Boolean = false,
    /** Keeps [valueColor] while the value is selected, for colors that carry meaning such as the EV direction. */
    val keepValueColor: Boolean = false,
    /** Lets a press and slide on the value change it directly, without opening its slider. */
    val swipe: ManualSwipe? = null,
)

/** Where the picture sits in the window, for cards placed over it. */
internal class ViewfinderBounds {
    var rect: Rect? by mutableStateOf(null)
}

internal val LocalViewfinderBounds = staticCompositionLocalOf { ViewfinderBounds() }

/** A value changed by sliding a finger on it: its current step, the steps it can take, and how a step reads. */
internal class ManualSwipe(
    val index: Int,
    val range: IntRange,
    /** The slide each step takes. Null fits the whole range into about a thumb's reach. */
    val stepDp: Dp? = null,
    val onIndex: (Int) -> Unit,
    /** Told when a slide on the value starts and ends. */
    val onSliding: ((Boolean) -> Unit)? = null,
    val display: (Int) -> Pair<String, Color>,
)

/** Short for digital gain, next to an ISO that includes it. */
internal const val DigitalGainMark = "DG"

/** The mode word and its color for a value that is automatic, set by hand or held by a priority lock. */
internal fun manualValueMode(auto: Boolean, priority: Boolean = false): Pair<String, Color> = when {
    priority -> "PRIORITY" to CameraColors.ExposurePriority
    !auto -> "MANUAL" to CameraColors.Accent
    else -> "AUTO" to CameraColors.Muted
}

/** Orange when moved away from zero, as every value changed from its default; plain ink at zero. */
internal fun signedValueColor(value: Float): Color = if (value != 0f) CameraColors.Accent else CameraColors.Text

/** White balance tint as shown on the scale: negative toward green, positive toward magenta. */
internal fun formatTint(tint: Int): String = if (tint > 0) "+$tint" else "$tint"

/** Green for a tint toward green, magenta toward magenta, plain ink at zero. */
internal fun tintColor(tint: Int): Color = when {
    tint < 0 -> CameraColors.TintGreen
    tint > 0 -> CameraColors.TintMagenta
    else -> CameraColors.Text
}

/** Red below zero, green above zero, plain ink at zero. */
internal fun evValueColor(value: Float): Color = when {
    value < 0f -> CameraColors.EvMinus
    value > 0f -> CameraColors.EvPlus
    else -> CameraColors.Text
}

@Composable
internal fun manualValueRowHeight(): Dp = 54.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)

/** Rows the values need: one, or two when the text is large. More values make each cell narrower instead. */
internal fun manualValueRows(fontScale: Float): Int = if (fontScale > 1.15f) 2 else 1

/**
 * The phone's row of manual values. A tap opens a value's slider; a quick second tap returns the value to zero or
 * automatic and flashes the value lime.
 */
@Composable
internal fun ManualValueRow(
    values: List<ManualValue>,
    active: CameraParameter?,
    onSelect: (CameraParameter) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val fontScale = density.fontScale
    val cellHeight = manualValueRowHeight()
    val panel = RoundedCornerShape(14.dp)
    val measurer = rememberTextMeasurer()
    val rotation = LocalCameraRotation.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val rows = manualValueRows(fontScale)
        val perRow = (values.size + rows - 1) / rows
        // Every value uses one size, chosen so the longest possible value, such as a 1/67381 shutter, fits its cell. It depends only on the cell width, so it never changes while shooting.
        val valueStyle = remember(maxWidth, perRow, density) {
            val cell = maxWidth / perRow.coerceAtLeast(1) - 4.dp
            val room = with(density) { cell.toPx() }.coerceAtLeast(1f)
            val longest = measurer.measure(ManualValueLongest, ManualValueStyle, maxLines = 1, softWrap = false).size.width
            if (longest <= room) ManualValueStyle
            else ManualValueStyle.copy(fontSize = ManualValueStyle.fontSize * (room / longest),
                lineHeight = ManualValueStyle.lineHeight * (room / longest))
        }
        // One raised panel holds every value, with hairlines between them.
        Column(Modifier.fillMaxWidth().paperRaised(panel, overPicture = OverPicture.CLEAR)) {
            values.chunked(perRow).forEachIndexed { rowIndex, group ->
                if (rowIndex > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(ManualValueHairline))
                Row(Modifier.fillMaxWidth()) {
                    group.forEachIndexed { index, item ->
                        val flash = key(item.parameter) { remember { Animatable(0f) } }
                        val selected = active == item.parameter
                        val glow = flash.value
                        val usable = enabled && item.enabled
                        fun resetValue() {
                            val reset = item.reset ?: return
                            reset()
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            if (active == item.parameter) onClose()
                            scope.launch {
                                flash.snapTo(1f)
                                flash.animateTo(0f, tween(700, easing = FastOutSlowInEasing))
                            }
                        }
                        var swiping by key(item.parameter) { remember { mutableStateOf<Int?>(null) } }
                        val alpha = if (usable) 1f else .45f
                        val highlighted = glow > .05f || selected || swiping != null
                        Box(Modifier.weight(1f).height(cellHeight)
                            .drawBehind {
                                if (glow > 0f) drawRect(CameraColors.Accent.copy(alpha = .18f * glow))
                                if (index > 0) drawLine(ManualValueHairline, Offset(0f, 14.dp.toPx()),
                                    Offset(0f, size.height - 14.dp.toPx()), 1.dp.toPx())
                                if (selected) drawRoundRect(CameraColors.Accent,
                                    Offset(size.width / 2 - 7.dp.toPx(), size.height - 4.dp.toPx()),
                                    Size(14.dp.toPx(), 2.dp.toPx()), CornerRadius(1.dp.toPx()))
                            }
                            .combinedClickable(enabled = usable, role = Role.Tab,
                                // A value that can be reset waits briefly after a tap: a second tap resets it without
                                // opening the slider. A value already on auto opens its slider straight away.
                                onClick = { onSelect(item.parameter) },
                                onDoubleClick = if (item.reset != null) ({ resetValue() }) else null,
                                onLongClick = item.onLongClick,
                                onLongClickLabel = item.longClickLabel)
                            .manualSwipe(item.swipe.takeIf { usable }, rotation, { swiping = it }) {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            .testTag("Camera ${item.label} control")
                            .languageSemantics { language ->
                                contentDescription = item.label + " " + language.text(item.spokenValue) +
                                    (item.mode?.let { ", " + language.text(it) } ?: "") +
                                    (if (item.digitalGain) ", " + language.text("Digital gain") else "")
                                this.selected = selected
                                if (item.reset != null && usable) customActions = listOf(
                                    CustomAccessibilityAction(language.text(item.resetDescription)) { resetValue(); true })
                            }
                            .padding(horizontal = 1.dp),
                            contentAlignment = Alignment.Center) {
                            item.swipe?.let { ManualSwipeBubble(item.label, swiping, it, rotation) }
                            Column(Modifier.turnWithPhone(rotation), horizontalAlignment = Alignment.CenterHorizontally) {
                                OutlinedCameraText(item.label, when {
                                        highlighted -> CameraColors.Accent
                                        item.labelColor != null -> item.labelColor
                                        else -> CameraColors.Faint
                                    }.copy(alpha = alpha),
                                    TextStyle(fontSize = 8.5.sp, lineHeight = 10.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold),
                                    Modifier.fillMaxWidth(), TextAlign.Center, translate = false, fillWidth = true)
                                val valueColor = (if (highlighted && !(item.keepValueColor && item.valueColor != CameraColors.Text))
                                    CameraColors.Accent else item.valueColor).copy(alpha = alpha)
                                val (sign, number) = splitSign(item.value)
                                SignHanging(sign?.let { { OutlinedCameraText(it, valueColor, valueStyle, translate = false) } },
                                    Modifier.padding(top = 3.dp).fillMaxWidth()) {
                                    OutlinedCameraText(number, valueColor, valueStyle, translate = false)
                                }
                                // Under the value, DG marks an ISO with digital gain. Otherwise a small A marks an automatic value, an orange dot one changed from
                                // its default and a P one held by a priority lock. The space is kept when there is no
                                // mark, so every value sits at the same height.
                                val mark = when (item.mode) {
                                    "AUTO" -> "A"
                                    "PRIORITY" -> "P"
                                    else -> null
                                }
                                Box(Modifier.padding(top = 1.dp).height(8.dp), contentAlignment = Alignment.Center) {
                                    if (item.digitalGain) OutlinedCameraText(DigitalGainMark, CameraColors.DigitalGain.copy(alpha = alpha),
                                        TextStyle(fontSize = 7.5.sp, lineHeight = 8.sp, fontWeight = FontWeight.Bold), translate = false)
                                    else if (mark != null) OutlinedCameraText(mark, (if (mark == "P") item.modeColor else CameraColors.Faint)
                                        .copy(alpha = alpha), TextStyle(fontSize = 7.5.sp, lineHeight = 8.sp, fontWeight = FontWeight.Bold),
                                        translate = mark == "P")
                                    else if (item.reset != null) Box(Modifier.size(4.dp)
                                        .background(CameraColors.Accent.copy(alpha = alpha), CircleShape))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Hairline between the values of the exposure panel. */
private val ManualValueHairline: Color get() = CameraColors.Text.copy(alpha = .06f)

private val ManualValueStyle = TextStyle(fontSize = 15.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
    letterSpacing = (-.1).sp, fontFeatureSettings = "tnum")

/** The widest value the row can show: the fastest shutter speeds take five digits. */
private const val ManualValueLongest = "1/88888"


/**
 * Sliding a finger up on a value raises it and sliding down lowers it, one step at a time, as the phone is held.
 * Unless a value sets its own slide per step, the whole range takes about a thumb's reach, between 2 dp and 14 dp
 * per step.
 * Fine steps tick the vibration about every 4 dp instead of on every step.
 */
private fun Modifier.manualSwipe(swipe: ManualSwipe?, rotation: Float, onSwiping: (Int?) -> Unit, onStep: () -> Unit): Modifier =
    if (swipe == null) this else composed {
        val latest = rememberUpdatedState(swipe)
        val report = rememberUpdatedState(onSwiping)
        val step = rememberUpdatedState(onStep)
        pointerInput(rotation) {
            val radians = Math.toRadians(rotation.toDouble())
            val upX = sin(radians).toFloat()
            val upY = -cos(radians).toFloat()
            var start = 0
            var current = 0
            var travel = 0f
            var ticked = 0
            fun begin() {
                val s = latest.value
                start = s.index.coerceIn(s.range)
                current = start
                ticked = start
                travel = 0f
                report.value(start)
                s.onSliding?.invoke(true)
            }
            fun move(amount: Float) {
                val s = latest.value
                travel += amount
                val stepPx = s.stepDp?.toPx() ?: (240.dp.toPx() / (s.range.last - s.range.first + 1).coerceAtLeast(1))
                    .coerceIn(2.dp.toPx(), 14.dp.toPx())
                val next = (start + (travel / stepPx).toInt()).coerceIn(s.range)
                if (next != current) {
                    current = next
                    s.onIndex(next)
                    report.value(next)
                    if (abs(next - ticked) * stepPx >= 4.dp.toPx() || next == s.range.first || next == s.range.last) {
                        ticked = next
                        step.value()
                    }
                }
            }
            fun end() {
                report.value(null)
                latest.value.onSliding?.invoke(false)
            }
            if (abs(upX) > abs(upY)) detectHorizontalDragGestures(onDragStart = { begin() },
                onDragEnd = { end() }, onDragCancel = { end() }) { change, amount ->
                change.consume()
                move(amount * upX)
            } else detectVerticalDragGestures(onDragStart = { begin() },
                onDragEnd = { end() }, onDragCancel = { end() }) { change, amount ->
                change.consume()
                move(amount * upY)
            }
        }
    }

/** The value being slid, shown large over the picture so it stays readable while the finger covers the row. */
@Composable
private fun ManualSwipeBubble(label: String, index: Int?, swipe: ManualSwipe, rotation: Float) {
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = index != null
    var shown by remember { mutableStateOf(swipe.index) }
    if (index != null) shown = index
    if (!visible.currentState && !visible.targetState) return
    val density = LocalDensity.current
    val clearance = with(density) { 300.dp.roundToPx() }
    val margin = with(density) { 16.dp.roundToPx() }
    val picture = LocalViewfinderBounds.current.rect
    // Each control keeps one width, fitted to its own longest value, so the card does not resize while sliding.
    val measurer = rememberTextMeasurer()
    val valueWidth = remember(label, swipe.range, density) {
        with(density) {
            fun width(text: String) = measurer.measure(text, ManualSwipeValueStyle, maxLines = 1, softWrap = false).size.width
            // The number sits in the middle with its sign hanging to the left, so leave room for the sign on both sides.
            swipe.range.maxOf {
                val (sign, number) = splitSign(swipe.display(it).first)
                width(number) + 2 * (sign?.let(::width) ?: 0)
            }.toDp()
        }
    }
    Popup(popupPositionProvider = remember(clearance, picture, rotation, margin) {
            if (picture != null && !picture.isEmpty) PictureTop(picture, rotation, margin) else AboveFingerReach(clearance)
        }, properties = PopupProperties(clippingEnabled = false)) {
        val sideways = abs(rotation) == 90f
        val lastValueChange = remember { longArrayOf(0L) }
        AnimatedVisibility(visible,
            enter = fadeIn(tween(120)) + scaleIn(tween(180, easing = FastOutSlowInEasing), initialScale = .7f,
                transformOrigin = TransformOrigin.Center),
            exit = fadeOut(tween(220)) + scaleOut(tween(220), targetScale = .85f, transformOrigin = TransformOrigin.Center)) {
            Box(Modifier.padding(8.dp)
                .layout { measurable, _ ->
                    val placeable = measurable.measure(Constraints())
                    val width = if (sideways) placeable.height else placeable.width
                    val height = if (sideways) placeable.width else placeable.height
                    layout(width, height) { placeable.place((width - placeable.width) / 2, (height - placeable.height) / 2) }
                }
                .rotate(rotation)
                // 40% opaque so the picture shows through the card; its text carries a shadow to stay readable.
                // No card shadow, which would darken it from behind.
                .paperRaised(RoundedCornerShape(14.dp), CameraColors.Surface.copy(alpha = .4f), elevation = 0.dp,
                    overPicture = OverPicture.SOLID)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .width(valueWidth + 4.dp),
                contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, color = CameraColors.Muted, translate = false, maxLines = 1,
                        style = TextStyle(fontSize = 9.sp, lineHeight = 11.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold,
                            shadow = TopBarShadow))
                    AnimatedContent(shown, transitionSpec = {
                        val up = targetState > initialState
                        val now = SystemClock.uptimeMillis()
                        val quick = now - lastValueChange[0] < QUICK_VALUE_CHANGE_MS
                        lastValueChange[0] = now
                        // Fast slides change the value before a roll could finish, which would leave the number
                        // half faded and off center; those changes show at once.
                        if (quick) EnterTransition.None togetherWith ExitTransition.None using SizeTransform(clip = false)
                        else (slideInVertically(tween(140)) { if (up) it / 2 else -it / 2 } + fadeIn(tween(140))) togetherWith
                            (slideOutVertically(tween(140)) { if (up) -it / 2 else it / 2 } + fadeOut(tween(100))) using
                            SizeTransform(clip = false)
                    }, modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { value ->
                        val (text, color) = swipe.display(value)
                        SignedValueText(text, color, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

/** Value changes closer together than this show without the rolling animation. */
private const val QUICK_VALUE_CHANGE_MS = 180L

/**
 * Turns a value's label, number and mark upright as the phone is held. Held sideways, the content is laid out across
 * the cell's height and turned a quarter, so the row keeps its size.
 */
@Composable
private fun Modifier.turnWithPhone(rotation: Float): Modifier {
    val sideways = abs(rotation) == 90f
    val turned = rememberAnimatedCameraRotation(rotation)
    return layout { measurable, constraints ->
        val placeable = measurable.measure(if (sideways) Constraints(maxWidth = constraints.maxHeight,
            maxHeight = constraints.maxWidth) else constraints)
        val width = if (sideways) placeable.height else placeable.width
        val height = if (sideways) placeable.width else placeable.height
        layout(width, height) { placeable.place((width - placeable.width) / 2, (height - placeable.height) / 2) }
    }.rotate(turned)
}

/** Splits a leading + or - from a value such as "-1.3". */
private fun splitSign(text: String): Pair<String?, String> =
    if (text.length > 1 && (text[0] == '+' || text[0] == '-')) text.substring(0, 1) to text.substring(1) else null to text

@Composable
private fun SignedValueText(text: String, color: Color, modifier: Modifier) {
    val (sign, number) = splitSign(text)
    SignHanging(sign?.let { { Text(it, color = color, translate = false, maxLines = 1, style = ManualSwipeValueStyle) } }, modifier) {
        Text(number, color = color, translate = false, maxLines = 1, style = ManualSwipeValueStyle)
    }
}

/** Draws the number centered and its sign just to its left, so the number stays in the middle whatever its sign. */
@Composable
private fun SignHanging(sign: (@Composable () -> Unit)?, modifier: Modifier, number: @Composable () -> Unit) {
    Layout(content = {
        sign?.invoke()
        number()
    }, modifier = modifier) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        val value = placeables.last()
        val signPlaceable = placeables.getOrNull(placeables.size - 2)
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth
            else value.width + 2 * (signPlaceable?.width ?: 0)
        layout(width, value.height) {
            val x = (width - value.width) / 2
            value.place(x, 0)
            signPlaceable?.place(x - signPlaceable.width, 0)
        }
    }
}

/**
 * Places the popup at the top edge of the picture as the phone is held: the screen's top edge upright, a side edge
 * when the phone is turned sideways, centered along that edge and [margin] inside it.
 */
private class PictureTop(private val picture: Rect, rotation: Float, private val margin: Int) : PopupPositionProvider {
    private val upX = sin(Math.toRadians(rotation.toDouble())).roundToInt()
    private val upY = -cos(Math.toRadians(rotation.toDouble())).roundToInt()

    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection,
        popupContentSize: IntSize): IntOffset {
        val centerX = picture.center.x + upX * (picture.width / 2 - margin - popupContentSize.width / 2f)
        val centerY = picture.center.y + upY * (picture.height / 2 - margin - popupContentSize.height / 2f)
        val x = (centerX - popupContentSize.width / 2f).roundToInt()
            .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val y = (centerY - popupContentSize.height / 2f).roundToInt()
            .coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0))
        return IntOffset(x, y)
    }
}

/**
 * Centers the popup across the screen, high enough that a finger sliding up from the row does not cover it: at
 * most 30% down the screen, and always [clearance] above the value it belongs to.
 */
private class AboveFingerReach(private val clearance: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection,
        popupContentSize: IntSize): IntOffset {
        val x = ((windowSize.width - popupContentSize.width) / 2).coerceAtLeast(0)
        val y = minOf((windowSize.height * .3f).toInt() - popupContentSize.height / 2,
            anchorBounds.top - clearance - popupContentSize.height)
        return IntOffset(x, y.coerceAtLeast(0))
    }
}

private val ManualSwipeValueStyle = TextStyle(fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold,
    letterSpacing = (-.2).sp, fontFeatureSettings = "tnum", shadow = TopBarShadow)
