package com.unspektrawesome.vulkan

import android.graphics.Bitmap
import kotlin.math.floor

/** Applies the response-aware DR shoulder to final sRGB pixels after the Spektra film/print render. */
internal object PostFilmDynamicRange {
    private const val SAMPLE_COUNT = 2048
    private const val ROW_CHUNK = 64
    private val srgbToLinear = DoubleArray(256) { channel ->
        val value = channel / 255.0
        if (value <= 0.04045) value / 12.92 else Math.pow((value + 0.055) / 1.055, 2.4)
    }
    private val linearToSrgbByte = IntArray(4097) { index ->
        val value = index / 4096.0
        val encoded = if (value <= 0.0031308) value * 12.92 else 1.055 * Math.pow(value, 1.0 / 2.4) - 0.055
        (encoded * 255.0 + 0.5).toInt().coerceIn(0, 255)
    }

    fun apply(bitmap: Bitmap, linearLuminanceCurve: FloatArray) {
        require(bitmap.isMutable && bitmap.config == Bitmap.Config.ARGB_8888)
        require(linearLuminanceCurve.size == SAMPLE_COUNT && linearLuminanceCurve.all { it.isFinite() })
        val width = bitmap.width
        val pixels = IntArray(width * minOf(ROW_CHUNK, bitmap.height))
        var top = 0
        while (top < bitmap.height) {
            val height = minOf(ROW_CHUNK, bitmap.height - top)
            bitmap.getPixels(pixels, 0, width, 0, top, width, height)
            val count = width * height
            for (index in 0 until count) {
                val argb = pixels[index]
                val red = srgbToLinear[argb ushr 16 and 0xff]
                val green = srgbToLinear[argb ushr 8 and 0xff]
                val blue = srgbToLinear[argb and 0xff]
                val luminance = 0.2126 * red + 0.7152 * green + 0.0722 * blue
                if (luminance <= 1.0e-8) continue
                val mappedLuminance = sample(linearLuminanceCurve, luminance)
                val scale = mappedLuminance / luminance
                val outR = encodeToByte((red * scale).coerceIn(0.0, 1.0))
                val outG = encodeToByte((green * scale).coerceIn(0.0, 1.0))
                val outB = encodeToByte((blue * scale).coerceIn(0.0, 1.0))
                pixels[index] = (argb and -0x1000000) or
                    (outR shl 16) or (outG shl 8) or outB
            }
            bitmap.setPixels(pixels, 0, width, 0, top, width, height)
            top += height
        }
    }

    private fun sample(curve: FloatArray, luminance: Double): Double {
        val position = luminance.coerceIn(0.0, 1.0) * (curve.size - 1)
        val lower = floor(position).toInt().coerceAtMost(curve.lastIndex - 1)
        val fraction = position - lower
        return curve[lower] + (curve[lower + 1] - curve[lower]) * fraction
    }

    private fun encodeToByte(value: Double): Int =
        linearToSrgbByte[(value * 4096.0 + 0.5).toInt().coerceIn(0, 4096)]
}
