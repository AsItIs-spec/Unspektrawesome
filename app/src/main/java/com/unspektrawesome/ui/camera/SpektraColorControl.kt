package com.unspektrawesome.ui.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import com.unspektrawesome.spektra.SpektraCardOrders

/** Color-level choices use the same centered look cards as film and print stocks. */
@Composable
internal fun SpektraColorControl(
    value: Int,
    rotationDegrees: Float,
    cardOrders: SpektraCardOrders,
    onReorderBounds: (Rect) -> Unit,
    onReorderFinished: () -> Unit,
    onChange: (Int) -> Unit,
) {
    val labels = remember {
        (-4..4).map { level ->
            when {
                level > 0 -> "+$level"
                level < 0 -> "−${-level}"
                else -> "0"
            }
        }
    }
    ChoiceCards(
        labels = labels,
        selected = value.coerceIn(-4, 4) + 4,
        kind = "color",
        rotationDegrees = rotationDegrees,
        cardOrders = cardOrders,
        onReorderBounds = onReorderBounds,
        onReorderFinished = onReorderFinished,
    ) { index -> onChange(index - 4) }
}
