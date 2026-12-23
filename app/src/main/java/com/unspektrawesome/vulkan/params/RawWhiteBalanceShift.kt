package com.unspektrawesome.vulkan.params

import kotlin.math.pow

/** CPU-side normalized Rec.709 working-RGB multipliers for the creative RAW WB Shift. */
internal object RawWhiteBalanceShift {
    const val MIN_SHIFT = -9
    const val MAX_SHIFT = 9

    /** Returns R, G, B multipliers followed by an active flag; neutral is an exact bypass. */
    fun normalizedMultipliers(redShift: Int, blueShift: Int): FloatArray {
        val red = redShift.coerceIn(MIN_SHIFT, MAX_SHIFT)
        val blue = blueShift.coerceIn(MIN_SHIFT, MAX_SHIFT)
        if (red == 0 && blue == 0) return floatArrayOf(1f, 1f, 1f, 0f)

        val r = 2.0.pow(0.04 * red)
        val b = 2.0.pow(0.04 * blue)
        val neutralLuminance = 0.2126 * r + 0.7152 + 0.0722 * b
        return floatArrayOf(
            (r / neutralLuminance).toFloat(),
            (1.0 / neutralLuminance).toFloat(),
            (b / neutralLuminance).toFloat(),
            1f,
        )
    }

    /** Packs six color-band protection amounts and an active marker into two std140 vec4s. */
    fun protectionParameters(protection: List<Float>): FloatArray {
        require(protection.size == 6) { "WB protection needs six color bands" }
        val values = FloatArray(8)
        var enabled = false
        for (index in 0 until 6) {
            val value = protection[index].takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            values[index] = value
            enabled = enabled || value > 0f
        }
        values[6] = if (enabled) 1f else 0f
        return values
    }
}
