package com.unspektrawesome.gallery

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.provider.MediaStore
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Renders a cover plus one high-resolution region table per comparison variant. */
internal object DrComparisonReport {
    private const val PAGE_WIDTH = 2600
    private const val PAGE_HEIGHT = 2000
    private const val GRID_SIZE = 8
    private const val PAGE_DIRECTORY = "DCIM/Unspektrawesome/DR Comparisons"
    private const val LABEL_ASSET = "dr_comparison_report_labels.json"

    fun makeThumbnail(bitmap: Bitmap): Bitmap {
        val scale = min(1000.0 / bitmap.width, 1200.0 / bitmap.height).coerceAtMost(1.0)
        val width = max(1, (bitmap.width * scale).toInt())
        val height = max(1, (bitmap.height * scale).toInt())
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { thumbnail ->
            Canvas(thumbnail).drawBitmap(bitmap, null, RectF(0f, 0f, width.toFloat(), height.toFloat()),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
    }

    fun write(
        context: Context,
        token: String,
        capturedAtMillis: Long,
        thumbnail: Bitmap,
        diagnostics: List<DrComparisonExporter.ReportVariant>,
        filmStock: String,
        filmEv: Float,
        measuredGain: Double,
        highlights: Float,
        highlightThreshold: Float,
        shadows: Float,
        sourceAeEnabled: Boolean,
        aeEnabled: Boolean,
        sourceGrainEnabled: Boolean,
        grainEnabled: Boolean,
        outputNames: MutableList<String>,
        savedUris: MutableList<Uri>,
    ) {
        val labels = JSONObject(context.assets.open(LABEL_ASSET).bufferedReader().use { it.readText() })
        val names = diagnostics.associate { it.mode to displayVariant(labels, it.mode) }
        val v1 = diagnostics.first { it.mode == DrComparisonExporter.ReportMode.V1 }
        val v2 = diagnostics.first { it.mode == DrComparisonExporter.ReportMode.V2 }

        val cover = overviewPage(labels, thumbnail, diagnostics, names, filmStock, filmEv, measuredGain,
            highlights, highlightThreshold, shadows, sourceAeEnabled, aeEnabled, sourceGrainEnabled, grainEnabled)
        try {
            val name = "Unspektrawesome-DR-Comparison-$token-Report-01-Overview.png"
            savedUris += savePng(context, cover, name, capturedAtMillis)
            outputNames += name
        } finally { cover.recycle() }

        diagnostics.forEachIndexed { index, current ->
            val page = regionPage(labels, current, v1, v2, names.getValue(current.mode), index + 2, diagnostics.size + 1)
            try {
                val name = "Unspektrawesome-DR-Comparison-$token-Report-${String.format(Locale.ROOT, "%02d", index + 2)}-Regions.png"
                savedUris += savePng(context, page, name, capturedAtMillis)
                outputNames += name
            } finally { page.recycle() }
        }
    }

    private fun overviewPage(
        labels: JSONObject,
        thumbnail: Bitmap,
        diagnostics: List<DrComparisonExporter.ReportVariant>,
        names: Map<DrComparisonExporter.ReportMode, String>,
        filmStock: String,
        filmEv: Float,
        measuredGain: Double,
        highlights: Float,
        highlightThreshold: Float,
        shadows: Float,
        sourceAeEnabled: Boolean,
        aeEnabled: Boolean,
        sourceGrainEnabled: Boolean,
        grainEnabled: Boolean,
    ): Bitmap {
        val bitmap = newPage()
        val canvas = Canvas(bitmap)
        drawHeader(canvas, labels.getString("overviewTitle"), labels.getString("overviewSubtitle"))

        val imageArea = RectF(90f, 230f, 1500f, 1630f)
        val scale = min(imageArea.width() / thumbnail.width, imageArea.height() / thumbnail.height)
        val width = thumbnail.width * scale
        val height = thumbnail.height * scale
        val photo = RectF(imageArea.left + (imageArea.width() - width) / 2f,
            imageArea.top + (imageArea.height() - height) / 2f,
            imageArea.left + (imageArea.width() + width) / 2f,
            imageArea.top + (imageArea.height() + height) / 2f)
        canvas.drawBitmap(thumbnail, null, photo, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        drawGrid(canvas, photo)
        drawText(canvas, labels.getString("measurementRegions"), imageArea.left, 1690f, 27f, bold = true)
        drawText(canvas, labels.getString("reportNote"), imageArea.left, 1730f, 21f)

        val x = 1570f
        var y = 255f
        drawSection(canvas, labels.getString("metadata"), x, y)
        y += 62f
        listOf(
            labels.getString("filmStock") to filmStock,
            labels.getString("filmEV") to fixed(filmEv.toDouble()),
            labels.getString("measuredGain") to "${fixed(measuredGain)}×",
            labels.getString("inputHighlights") to fixed(highlights.toDouble()),
            labels.getString("highlightThreshold") to fixed(highlightThreshold.toDouble()),
            labels.getString("inputShadows") to fixed(shadows.toDouble()),
            labels.getString("sourceAeGrain") to "${onOff(labels, sourceAeEnabled)} / ${onOff(labels, sourceGrainEnabled)}",
            labels.getString("comparisonAeGrain") to "${onOff(labels, aeEnabled)} / ${onOff(labels, grainEnabled)}",
        ).forEach { (label, value) ->
            drawLabelValue(canvas, label, value, x, y)
            y += 45f
        }

        y += 45f
        drawSection(canvas, labels.getString("controls"), x, y)
        y += 52f
        val tableX = floatArrayOf(x, x + 235f, x + 390f, x + 515f, x + 700f)
        listOf(labels.getString("variant"), labels.getString("appliedGain"), labels.getString("knee"),
            labels.getString("coefficient"), labels.getString("mode")).forEachIndexed { i, label ->
            drawText(canvas, label, tableX[i], y, 18f, bold = true)
        }
        y += 34f
        diagnostics.forEach { item ->
            drawText(canvas, names.getValue(item.mode), tableX[0], y, 18f)
            drawText(canvas, fixed(item.controls[0].toDouble()), tableX[1], y, 18f)
            drawText(canvas, fixed(item.controls[1].toDouble()), tableX[2], y, 18f)
            drawText(canvas, fixed(item.controls[2].toDouble()), tableX[3], y, 18f)
            drawText(canvas, item.mode.name, tableX[4], y, 18f)
            y += 37f
        }

        y += 28f
        drawSection(canvas, labels.getString("clipping"), x, y)
        y += 48f
        drawText(canvas, labels.getString("variant"), x, y, 20f, bold = true)
        drawText(canvas, labels.getString("red"), x + 310f, y, 20f, bold = true)
        drawText(canvas, labels.getString("green"), x + 455f, y, 20f, bold = true)
        drawText(canvas, labels.getString("blue"), x + 620f, y, 20f, bold = true)
        y += 36f
        diagnostics.forEach { item ->
            drawText(canvas, names.getValue(item.mode), x, y, 19f)
            drawText(canvas, percent(item.clippingFractions[0]), x + 310f, y, 19f)
            drawText(canvas, percent(item.clippingFractions[1]), x + 455f, y, 19f)
            drawText(canvas, percent(item.clippingFractions[2]), x + 620f, y, 19f)
            y += 35f
        }
        return bitmap
    }

    private fun regionPage(
        labels: JSONObject,
        current: DrComparisonExporter.ReportVariant,
        v1: DrComparisonExporter.ReportVariant,
        v2: DrComparisonExporter.ReportVariant,
        variantName: String,
        pageNumber: Int,
        pageCount: Int,
    ): Bitmap {
        val bitmap = newPage()
        val canvas = Canvas(bitmap)
        drawHeader(canvas, "$variantName · ${labels.getString("pageTitle")}", labels.getString("pageSubtitle"))
        drawText(canvas, "${labels.getString("page")} $pageNumber ${labels.getString("of")} $pageCount",
            PAGE_WIDTH - 390f, 125f, 24f, color = MUTED)
        drawText(canvas, "${labels.getString("sampleGrid")}: ${current.sampleWidth} × ${current.sampleHeight}",
            100f, 185f, 22f, color = MUTED)

        val columns = listOf("region", "protectedY", "recoveredY", "v1Y", "v2Y", "spektraY", "encodedY", "inputSD", "encodedSD", "samples")
        val widths = floatArrayOf(140f, 240f, 240f, 250f, 250f, 270f, 250f, 255f, 255f, 160f)
        val startX = 100f
        val headerTop = 235f
        val headerHeight = 68f
        val rowTop = headerTop + headerHeight
        val rowHeight = 24f
        val stats = regionStatistics(current, v1, v2)
        canvas.drawRect(startX, headerTop, startX + widths.sum(), rowTop,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK })
        var left = startX
        columns.forEachIndexed { index, key ->
            drawCenteredText(canvas, labels.getString(key), left, left + widths[index], headerTop + 43f, 19f, WHITE)
            left += widths[index]
        }
        for (region in 0 until GRID_SIZE * GRID_SIZE) {
            val top = rowTop + region * rowHeight
            val bottom = top + rowHeight
            if ((region / GRID_SIZE) % 2 == 1) {
                canvas.drawRect(startX, top, startX + widths.sum(), bottom, Paint().apply { color = ALT_ROW })
            }
            val item = stats[region]
            val values = if (item.count == 0) listOf(
                String.format(Locale.ROOT, "%02d", region + 1), labels.getString("noSamples"), labels.getString("noSamples"),
                labels.getString("noSamples"), labels.getString("noSamples"), labels.getString("noSamples"),
                labels.getString("noSamples"), labels.getString("noSamples"), labels.getString("noSamples"), "0",
            ) else {
                val count = item.count.toDouble()
                listOf(
                    String.format(Locale.ROOT, "%02d", region + 1),
                    fixed(item.protectedSum / count), fixed(item.recoveredSum / count),
                    fixed(item.v1Sum / count), fixed(item.v2Sum / count), fixed(item.inputSum / count),
                    fixed(item.encodedSum / count), fixed(populationDeviation(item.inputSum, item.inputSquareSum, item.count)),
                    fixed(populationDeviation(item.encodedSum, item.encodedSquareSum, item.count)), item.count.toString(),
                )
            }
            left = startX
            values.forEachIndexed { index, value ->
                if (index == 0) drawText(canvas, value, left + 12f, top + 18f, 18f, bold = true)
                else drawCenteredText(canvas, value, left, left + widths[index], top + 18f, 17f)
                left += widths[index]
            }
            val gridPaint = Paint().apply {
                color = if ((region + 1) % GRID_SIZE == 0) GRID_LINE else LIGHT_LINE
                strokeWidth = if ((region + 1) % GRID_SIZE == 0) 2.2f else 0.8f
            }
            canvas.drawLine(startX, bottom, startX + widths.sum(), bottom, gridPaint)
        }
        var vertical = startX
        for (width in widths) {
            canvas.drawLine(vertical, headerTop, vertical, rowTop + GRID_SIZE * GRID_SIZE * rowHeight,
                Paint().apply { color = android.graphics.Color.argb(90, 60, 67, 77); strokeWidth = 1f })
            vertical += width
        }
        canvas.drawLine(startX + widths.sum(), headerTop, startX + widths.sum(), rowTop + GRID_SIZE * GRID_SIZE * rowHeight,
            Paint().apply { color = android.graphics.Color.argb(90, 60, 67, 77); strokeWidth = 1f })
        drawText(canvas, labels.getString("unitsNote"), 100f, 1900f, 20f, color = MUTED)
        return bitmap
    }

    private fun regionStatistics(
        current: DrComparisonExporter.ReportVariant,
        v1: DrComparisonExporter.ReportVariant,
        v2: DrComparisonExporter.ReportVariant,
    ): Array<DrComparisonExporter.ReportRegion> {
        val output = Array(GRID_SIZE * GRID_SIZE) { DrComparisonExporter.ReportRegion() }
        val count = current.sampleWidth * current.sampleHeight
        for (index in 0 until count) {
            val sx = index % current.sampleWidth
            val sy = index / current.sampleWidth
            val x = (((sx + 0.5) * current.imageWidth) / current.sampleWidth).toInt().coerceAtMost(current.imageWidth - 1)
            val y = (((sy + 0.5) * current.imageHeight) / current.sampleHeight).toInt().coerceAtMost(current.imageHeight - 1)
            val column = (x * GRID_SIZE / current.imageWidth).coerceIn(0, GRID_SIZE - 1)
            val row = (y * GRID_SIZE / current.imageHeight).coerceIn(0, GRID_SIZE - 1)
            val sceneOffset = index * 16
            val encodedOffset = index * 3
            val item = output[row * GRID_SIZE + column]
            val protectedY = current.samples.sceneValues[sceneOffset + 3].toDouble()
            val recoveredY = current.samples.sceneValues[sceneOffset + 7].toDouble()
            val v1Y = v1.samples.sceneValues[sceneOffset + 11].toDouble()
            val v2Y = v2.samples.sceneValues[sceneOffset + 11].toDouble()
            val inputY = current.samples.sceneValues[sceneOffset + 15].toDouble()
            val encodedY = (current.samples.encodedValues[encodedOffset] * 0.2126 +
                current.samples.encodedValues[encodedOffset + 1] * 0.7152 +
                current.samples.encodedValues[encodedOffset + 2] * 0.0722)
            item.count++
            item.protectedSum += protectedY
            item.recoveredSum += recoveredY
            item.v1Sum += v1Y
            item.v2Sum += v2Y
            item.inputSum += inputY
            item.inputSquareSum += inputY * inputY
            item.encodedSum += encodedY
            item.encodedSquareSum += encodedY * encodedY
        }
        return output
    }

    private fun drawGrid(canvas: Canvas, rect: RectF) {
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WHITE; strokeWidth = 3f; style = Paint.Style.STROKE }
        for (i in 0..GRID_SIZE) {
            val x = rect.left + rect.width() * i / GRID_SIZE
            val y = rect.top + rect.height() * i / GRID_SIZE
            canvas.drawLine(x, rect.top, x, rect.bottom, line)
            canvas.drawLine(rect.left, y, rect.right, y, line)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = WHITE
            textSize = 23f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        for (row in 0 until GRID_SIZE) for (column in 0 until GRID_SIZE) {
            val number = String.format(Locale.ROOT, "%02d", row * GRID_SIZE + column + 1)
            val cx = rect.left + rect.width() * (column + 0.5f) / GRID_SIZE
            val cy = rect.top + rect.height() * (row + 0.5f) / GRID_SIZE
            canvas.drawRoundRect(RectF(cx - 25f, cy - 19f, cx + 25f, cy + 11f), 7f, 7f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(190, 15, 20, 27) })
            canvas.drawText(number, cx, cy + 4f, textPaint)
        }
    }

    private fun drawHeader(canvas: Canvas, title: String, subtitle: String) {
        canvas.drawColor(PAPER)
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 170f, Paint().apply { color = INK })
        drawText(canvas, title, 90f, 78f, 38f, color = WHITE, bold = true)
        drawText(canvas, subtitle, 90f, 130f, 24f, color = android.graphics.Color.rgb(216, 225, 236))
    }

    private fun drawSection(canvas: Canvas, text: String, x: Float, y: Float) {
        drawText(canvas, text, x, y, 27f, color = INK, bold = true)
        canvas.drawLine(x, y + 11f, PAGE_WIDTH - 80f, y + 11f, Paint().apply { color = GRID_LINE; strokeWidth = 2f })
    }

    private fun drawLabelValue(canvas: Canvas, label: String, value: String, x: Float, y: Float) {
        drawText(canvas, label, x, y, 21f, color = MUTED)
        drawText(canvas, value, x + 330f, y, 22f, color = INK, bold = true)
    }

    private fun drawText(canvas: Canvas, value: String, x: Float, y: Float, size: Float,
                         color: Int = INK, bold: Boolean = false) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        canvas.drawText(value, x, y, paint)
    }

    private fun drawCenteredText(canvas: Canvas, value: String, left: Float, right: Float, y: Float,
                                 size: Float, color: Int = INK) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT
        }
        canvas.drawText(value, (left + right) / 2f, y, paint)
    }

    private fun newPage(): Bitmap = Bitmap.createBitmap(PAGE_WIDTH, PAGE_HEIGHT, Bitmap.Config.ARGB_8888)

    private fun displayVariant(labels: JSONObject, mode: DrComparisonExporter.ReportMode): String = when (mode) {
        DrComparisonExporter.ReportMode.PROTECTED -> labels.getString("protectedNative")
        DrComparisonExporter.ReportMode.FILM -> labels.getString("filmNative")
        DrComparisonExporter.ReportMode.V1 -> labels.getString("classicV1")
        DrComparisonExporter.ReportMode.V2 -> labels.getString("classicV2")
        DrComparisonExporter.ReportMode.V3 -> "Classic DR V3 - Film Aware"
        DrComparisonExporter.ReportMode.V4 -> "Classic DR V4 - Fuji Tone"
    }

    private fun onOff(labels: JSONObject, enabled: Boolean) = labels.getString(if (enabled) "ON" else "OFF")
    private fun fixed(value: Double) = String.format(Locale.ROOT, "%.6f", value)
    private fun percent(value: Double) = String.format(Locale.ROOT, "%.2f", value * 100.0) + "%"
    private fun populationDeviation(sum: Double, squareSum: Double, count: Int): Double {
        val mean = sum / count
        return sqrt(max(squareSum / count - mean * mean, 0.0))
    }

    private fun savePng(context: Context, bitmap: Bitmap, name: String, capturedAtMillis: Long): Uri {
        val resolver = context.contentResolver
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, PAGE_DIRECTORY)
            put(MediaStore.Images.Media.DATE_TAKEN, capturedAtMillis)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }) ?: throw IOException("MediaStore rejected the image")
        try {
            resolver.openOutputStream(uri, "w")?.use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                    throw IOException("Android PNG encoder failed")
            } ?: throw IOException("Unable to open MediaStore comparison image for writing")
            check(resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null) == 1) {
                "Unable to publish the exported photo"
            }
            return uri
        } catch (failure: Throwable) {
            resolver.delete(uri, null, null)
            throw failure
        }
    }

    private val PAPER = android.graphics.Color.rgb(249, 250, 252)
    private val INK = android.graphics.Color.rgb(28, 36, 47)
    private val MUTED = android.graphics.Color.rgb(86, 98, 112)
    private val ALT_ROW = android.graphics.Color.rgb(239, 243, 248)
    private val GRID_LINE = android.graphics.Color.rgb(70, 91, 116)
    private val LIGHT_LINE = android.graphics.Color.rgb(198, 208, 219)
    private val WHITE = android.graphics.Color.rgb(255, 255, 255)
}
