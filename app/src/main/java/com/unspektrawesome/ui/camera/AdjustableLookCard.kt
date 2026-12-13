package com.unspektrawesome.ui.camera

import com.unspektrawesome.language.languageSemantics
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import com.unspektrawesome.language.LanguageText as Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.abs

/** Room kept along a sideways card's bottom edge for its strength ruler. */
internal val LookCardSidewaysRulerSpace = 14.dp

private fun formatCardEv(value: Float): String {
    val text = String.format(Locale.ROOT, "%+.2f", value).trimEnd('0').trimEnd('.')
    return if (text == "+" || text == "-" || text == "+0" || text == "-0") "0" else text
}

@Composable
internal fun AdjustableLookCard(
    amount: Float?,
    amountLabel: String,
    active: Boolean,
    rotationDegrees: Float,
    reordering: Boolean = false,
    enabled: Boolean = true,
    toggleable: Boolean = false,
    accessibilityActions: List<CustomAccessibilityAction> = emptyList(),
    minimumAmount: Float = 0f,
    maximumAmount: Float = 2f,
    defaultAmount: Float = 1f,
    dragDistanceMultiplier: Float = 1f,
    amountInEv: Boolean = false,
    showGestureHint: Boolean = false,
    onGestureHintFinished: () -> Unit = {},
    onAmountChange: (Float) -> Unit,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    var showAmount by remember { mutableStateOf(false) }
    var resetCount by remember { mutableIntStateOf(0) }
    var resetShown by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    // Held sideways, the card's text turns with the phone and its ruler runs along the bottom as seen by
    // the user. Swiping up or down on the screen then moves along that ruler, toward its right end.
    val sideways = abs(rotationDegrees) == 90f
    val dragSign = if (sideways) -sin(Math.toRadians(rotationDegrees.toDouble())).toFloat() else 1f
    val currentAmount by rememberUpdatedState(amount ?: 1f)
    val changeAmount by rememberUpdatedState(onAmountChange)
    val finishHint by rememberUpdatedState(onGestureHintFinished)
    val hintProgress = remember { Animatable(0f) }
    LaunchedEffect(showGestureHint) {
        hintProgress.snapTo(0f)
        if (showGestureHint) {
            hintProgress.animateTo(1f, tween(2400, easing = LinearEasing))
            finishHint()
        }
    }
    val value = if (amountInEv) formatCardEv(amount ?: 0f) else if (maximumAmount == 1f) {
        String.format(Locale.ROOT, "%.1f", (amount ?: 0f) * 100f).removeSuffix(".0")
    } else (((amount ?: 0f) * 100).roundToInt()).toString()
    LaunchedEffect(dragging, active, resetCount) {
        showAmount = active
        if (!dragging) {
            delay(900)
            showAmount = false
        }
    }
    fun resetAmount() {
        changeAmount(defaultAmount.coerceIn(minimumAmount, maximumAmount))
        finishHint()
        resetShown = true
        resetCount++
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }
    val adjustmentEmphasis by animateFloatAsState(if (showAmount && active && !resetShown) 1f else 0f, label = "Card adjustment emphasis")
    // The selected card always shows its strength; the ruler brightens while it changes.
    val valueShown by animateFloatAsState(if (active && !resetShown) 1f else 0f, label = "Card value")
    // After a double-tap reset the card shows Default briefly and flashes its orange ring once.
    LaunchedEffect(resetCount) {
        if (resetShown) { delay(1100); resetShown = false }
    }
    val resetEmphasis by animateFloatAsState(if (resetShown) 1f else 0f, tween(if (resetShown) 120 else 400), label = "Card reset emphasis")
    val adjustment = if (amount == null || !enabled || toggleable && !active) Modifier else Modifier
        .pointerInput(showGestureHint) {
            if (showGestureHint) awaitPointerEventScope {
                while (true) {
                    if (awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }) {
                        finishHint()
                        break
                    }
                }
            }
        }
        .languageSemantics { language ->
            val instruction = if (active) "Selected. Swipe up or down to adjust." else "Tap to apply, then swipe up or down to adjust."
            stateDescription = if (amountInEv)
                language.format("{amountLabel} {value} EV. {value3} Double-tap to reset strength.", mapOf("amountLabel" to amountLabel, "value" to value, "value3" to instruction))
            else language.format("{amountLabel} {percentage} percent. {value3} Double-tap to reset strength.", mapOf("amountLabel" to amountLabel, "percentage" to value, "value3" to instruction))
            progressBarRangeInfo = ProgressBarRangeInfo(amount.coerceIn(minimumAmount, maximumAmount), minimumAmount..maximumAmount)
            setProgress { target ->
                if (!target.isFinite()) false else {
                    changeAmount(target.coerceIn(minimumAmount, maximumAmount))
                    true
                }
            }
        }
        .pointerInput(active, minimumAmount, maximumAmount, dragDistanceMultiplier, reordering, dragSign) {
            if (!active || reordering) return@pointerInput
            var draft = currentAmount
            detectVerticalDragGestures(
                onDragStart = { draft = currentAmount; dragging = true },
                onDragEnd = { dragging = false },
                onDragCancel = { dragging = false },
            ) { change, delta ->
                change.consume()
                draft = (draft - dragSign * delta * (maximumAmount - minimumAmount) / (size.height.coerceAtLeast(1) * dragDistanceMultiplier))
                    .coerceIn(minimumAmount, maximumAmount)
                changeAmount(draft)
            }
        }
    Box(modifier
        .combinedClickable(enabled = enabled && !reordering, role = if (toggleable) Role.Switch else Role.RadioButton, onClick = onSelect,
            onDoubleClick = if (amount != null && active) ({ resetAmount() }) else null)
        .languageSemantics { language ->
            if (toggleable) {
                toggleableState = ToggleableState(active)
                stateDescription = language.text(if (active) "ON" else "OFF")
            } else selected = active
            customActions = accessibilityActions + if (amount != null && enabled && (!toggleable || active)) listOf(CustomAccessibilityAction(language.text("Reset strength to default")) {
                resetAmount()
                true
            }) else emptyList()
        }
        .then(adjustment)
        .drawWithContent {
            drawContent()
            if (resetEmphasis > 0f) drawRect(CameraColors.Accent.copy(alpha = .14f * resetEmphasis))
        }) {
        // A card is its own surface, so its text keeps the card's colours even when the drawer lies over the picture.
        androidx.compose.runtime.CompositionLocalProvider(com.unspektrawesome.language.LocalTextOverPicture provides false) {
        if (amount != null && !reordering && (!toggleable || active)) {
            // A ruler shows the strength: on the right edge, filling from the bottom, or along the bottom edge,
            // filling from the left, when the card is turned sideways. It stays faint on cards that are not
            // selected, so cards with a strength can be told apart; on the selected card it fills in lime.
            // A strength that can go below zero fills from zero in either direction.
            val span = maximumAmount - minimumAmount
            val fraction = ((amount - minimumAmount) / span).coerceIn(0f, 1f)
            val defaultFraction = ((defaultAmount - minimumAmount) / span).coerceIn(0f, 1f)
            val zeroFraction = (-minimumAmount / span).coerceIn(0f, 1f)
            val accent = CameraColors.Accent
            val faint = CameraColors.Faint
            content()
            OrientedLookPanel(sideways, rotationDegrees, Modifier.matchParentSize()) {
                Box(Modifier.fillMaxSize()) {
                    Canvas(Modifier.matchParentSize()) {
                        val ticks = 13
                        val step = 1f / (ticks - 1)
                        for (index in 0 until ticks) {
                            val at = index * step
                            val atDefault = abs(at - defaultFraction) < step / 2
                            val lit = active && if (minimumAmount < 0f)
                                at >= minOf(fraction, zeroFraction) - step / 2 && at <= maxOf(fraction, zeroFraction) + step / 2
                            else fraction > 0f && at <= fraction + step / 2
                            val length = (if (atDefault) 10.dp else 7.dp).toPx()
                            val color = when {
                                lit -> accent.copy(alpha = .55f + .45f * maxOf(adjustmentEmphasis, .6f))
                                active -> faint
                                else -> faint.copy(alpha = .55f)
                            }
                            if (sideways) {
                                val left = 12.dp.toPx()
                                val x = left + (size.width - 2 * left) * at
                                val bottom = size.height - 8.dp.toPx()
                                drawLine(color, Offset(x, bottom - length), Offset(x, bottom), 2.dp.toPx(), StrokeCap.Round)
                            } else {
                                val right = size.width - 8.dp.toPx()
                                val top = 12.dp.toPx()
                                val bottom = size.height - 12.dp.toPx()
                                val y = bottom - (bottom - top) * at
                                drawLine(color, Offset(right - length, y), Offset(right, y), 2.dp.toPx(), StrokeCap.Round)
                            }
                        }
                    }
                    // The selected card shows its value large in the corner, and Default after a double-tap reset.
                    Box(Modifier.align(Alignment.BottomStart)
                        .padding(start = 9.dp, bottom = if (sideways) LookCardSidewaysRulerSpace + 3.dp else 5.dp).graphicsLayer {
                        alpha = maxOf(valueShown, resetEmphasis)
                    }.clearAndSetSemantics { }) {
                        if (resetShown) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            SettingsIcon(SettingsSymbol.Reset, Modifier.size(16.dp), CameraColors.Accent)
                            Text("Default", color = CameraColors.Accent, fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1)
                        } else Row(verticalAlignment = Alignment.Bottom) {
                            Text(value, translate = false, color = CameraColors.Text, fontSize = 24.sp, lineHeight = 26.sp,
                                fontWeight = FontWeight.Bold, maxLines = 1, letterSpacing = (-.4).sp,
                                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
                            Text(if (amountInEv) "EV" else "%", translate = false, color = CameraColors.Muted, fontSize = 11.sp, lineHeight = 18.sp,
                                fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(start = if (amountInEv) 3.dp else 1.dp, bottom = 2.dp))
                        }
                    }
                }
            }
            if (showGestureHint) {
                val progress = hintProgress.value
                val opacity = ((progress - .15f) / .08f).coerceIn(0f, 1f) *
                    ((1f - progress) / .1f).coerceIn(0f, 1f)
                Box(Modifier.matchParentSize().graphicsLayer { alpha = opacity }
                    .background(CameraColors.MenuCard.copy(alpha = .72f))
                    .clearAndSetSemantics { testTag = "Card swipe hint" }) {
                    Canvas(Modifier.matchParentSize()) {
                        val x = size.width * .5f
                        val top = size.height * .22f
                        val bottom = size.height * .60f
                        val travel = sin(((progress - .23f) / .6f).coerceIn(0f, 1f) * Math.PI).toFloat()
                        val y = bottom - (bottom - top) * travel * travel
                        val accent = CameraColors.Accent
                        val tip = 4.dp.toPx()
                        drawLine(accent.copy(alpha = .35f), Offset(x, top), Offset(x, bottom), 1.dp.toPx(), StrokeCap.Round)
                        for ((end, direction) in listOf(top to 1f, bottom to -1f)) {
                            drawLine(accent.copy(alpha = .65f), Offset(x - tip, end + direction * tip), Offset(x, end), 1.5.dp.toPx(), StrokeCap.Round)
                            drawLine(accent.copy(alpha = .65f), Offset(x + tip, end + direction * tip), Offset(x, end), 1.5.dp.toPx(), StrokeCap.Round)
                        }
                        drawCircle(accent.copy(alpha = .12f), 14.dp.toPx(), Offset(x, y))
                        drawCircle(CameraColors.MenuCard, 8.dp.toPx(), Offset(x, y))
                        drawCircle(accent, 8.dp.toPx(), Offset(x, y), style = Stroke(1.5.dp.toPx()))
                        drawCircle(accent, 3.dp.toPx(), Offset(x, y))
                    }
                    OrientedLookPanel(abs(rotationDegrees) == 90f, rotationDegrees, Modifier.matchParentSize()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                            Text("Swipe to adjust", color = CameraColors.Text, fontSize = 10.sp,
                                fontWeight = FontWeight.Medium, maxLines = 1,
                                modifier = Modifier.padding(bottom = 10.dp)
                                    .background(CameraColors.Glass, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 5.dp, vertical = 3.dp))
                        }
                    }
                }
            }
        }
        if (amount == null || reordering || toggleable && !active) content()
        if (reordering) CardReorderIndicator(Modifier.align(Alignment.Center))
        }
    }
}
