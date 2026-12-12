package com.lapakku.app.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.lapakku.app.domain.model.ClientSummary
import com.lapakku.app.domain.model.PrinterConfig
import com.lapakku.app.domain.model.ReceiptLayoutStyle
import kotlin.math.ceil

/**
 * Merender kwitansi / struk pembayaran menjadi Bitmap (untuk pratinjau, ekspor PNG/JPG,
 * print sistem Android, dan cetak thermal raster ESC/POS).
 * Murni Android Canvas — tanpa library pihak ketiga.
 */
object ReceiptRenderer {

    data class ReceiptPayload(
        val summary: ClientSummary,
        val signature: Bitmap? = null,
        val receiptNo: String,
        val paidAmount: Long = 0L,
        val timestampMillis: Long = System.currentTimeMillis()
    )

    private sealed interface DrawItem {
        val height: Float

        data class CenteredText(
            val lines: List<String>,
            val paint: Paint,
            val lineHeight: Float,
            override val height: Float
        ) : DrawItem

        data class LeftText(
            val lines: List<String>,
            val paint: Paint,
            val lineHeight: Float,
            override val height: Float
        ) : DrawItem

        data class KeyValue(
            val labelLines: List<String>,
            val valueLines: List<String>,
            val sameLine: Boolean,
            val labelPaint: Paint,
            val valuePaint: Paint,
            val lineHeight: Float,
            override val height: Float
        ) : DrawItem

        data class Divider(
            val dashed: Boolean,
            override val height: Float
        ) : DrawItem

        data class VerticalSpace(override val height: Float) : DrawItem

        data class SignatureBlock(
            val label: String,
            val bitmap: Bitmap,
            val labelPaint: Paint,
            val labelHeight: Float,
            val sigWidth: Float,
            val sigHeight: Float,
            override val height: Float
        ) : DrawItem
    }

    fun render(
        summary: ClientSummary,
        signature: Bitmap? = null,
        receiptNo: String,
        printerConfig: PrinterConfig = PrinterConfig(),
        paidAmount: Long = 0L,
        timestampMillis: Long = System.currentTimeMillis(),
        renderScale: Float = 1f
    ): Bitmap {
        val payload = ReceiptPayload(
            summary = summary,
            signature = signature,
            receiptNo = receiptNo,
            paidAmount = paidAmount,
            timestampMillis = timestampMillis
        )
        return render(payload, printerConfig, renderScale)
    }

    fun render(
        payload: ReceiptPayload,
        printerConfig: PrinterConfig = PrinterConfig(),
        renderScale: Float = 1f
    ): Bitmap {
        val baseWidth = printerConfig.effectiveWidthDots.toFloat().coerceAtLeast(200f)
        val scale = renderScale.coerceIn(1f, 4f)
        val isStruk = printerConfig.layoutStyle == ReceiptLayoutStyle.STRUK

        val densityFactor = (1f + (baseWidth - 384f) / 1400f).coerceIn(0.85f, 1.65f)
        val fontFactor = densityFactor * printerConfig.fontScale.coerceIn(0.75f, 1.5f)

        val dotsPerMm = baseWidth / printerConfig.effectivePrintableWidthMm.coerceAtLeast(30).toFloat()
        val paddingX = (printerConfig.marginHorizontalMm.coerceIn(0, 20) * dotsPerMm)
            .coerceIn(8f, baseWidth * 0.18f)
        val contentWidth = (baseWidth - 2f * paddingX).coerceAtLeast(baseWidth * 0.6f)

        val bodySize = 19f * fontFactor
        val boldSize = 20f * fontFactor
        val titleSize = 23f * fontFactor
        val storeSize = 26f * fontFactor
        val highlightSize = 22f * fontFactor
        val smallSize = 16f * fontFactor

        val lineHeight = bodySize * 1.42f
        val boldLineHeight = boldSize * 1.45f
        val titleLineHeight = titleSize * 1.38f
        val storeLineHeight = storeSize * 1.35f
        val highlightLineHeight = highlightSize * 1.45f
        val smallLineHeight = smallSize * 1.38f

        val textFamily = if (isStruk) Typeface.MONOSPACE else Typeface.DEFAULT

        val storePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = storeSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = if (isStruk) Paint.Align.CENTER else Paint.Align.LEFT
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = titleSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = if (isStruk) Paint.Align.CENTER else Paint.Align.LEFT
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(65, 65, 65)
            textSize = smallSize
            typeface = Typeface.create(textFamily, Typeface.NORMAL)
            textAlign = if (isStruk) Paint.Align.CENTER else Paint.Align.LEFT
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(45, 45, 45)
            textSize = bodySize
            typeface = Typeface.create(textFamily, Typeface.NORMAL)
            textAlign = Paint.Align.LEFT
        }
        val labelBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = boldSize
            typeface = Typeface.create(textFamily, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = bodySize
            typeface = Typeface.create(textFamily, Typeface.NORMAL)
        }
        val valueBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = boldSize
            typeface = Typeface.create(textFamily, Typeface.BOLD)
        }
        val highlightLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = highlightSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val highlightValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = highlightSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(75, 75, 75)
            textSize = smallSize
            typeface = Typeface.create(textFamily, Typeface.NORMAL)
            textAlign = if (isStruk) Paint.Align.CENTER else Paint.Align.LEFT
        }
        val signatureLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(65, 65, 65)
            textSize = smallSize
            typeface = Typeface.create(textFamily, Typeface.NORMAL)
            textAlign = Paint.Align.LEFT
        }

        val items = mutableListOf<DrawItem>()
        val summary = payload.summary

        fun addHeaderOrCentered(text: String, paint: Paint, lh: Float) {
            if (text.isBlank()) return
            val wrapped = wrapText(text, paint, contentWidth)
            val h = wrapped.size * lh
            if (isStruk) {
                items += DrawItem.CenteredText(wrapped, paint, lh, h)
            } else {
                items += DrawItem.LeftText(wrapped, paint, lh, h)
            }
        }

        fun addLeft(text: String, paint: Paint, lh: Float) {
            if (text.isBlank()) return
            val wrapped = wrapText(text, paint, contentWidth)
            items += DrawItem.LeftText(wrapped, paint, lh, wrapped.size * lh)
        }

        fun addKeyValue(
            label: String,
            value: String,
            lPaint: Paint = labelPaint,
            vPaint: Paint = valuePaint,
            lh: Float = lineHeight
        ) {
            val gap = (12f * densityFactor).coerceAtLeast(8f)
            val labelW = lPaint.measureText(label)
            val valueW = vPaint.measureText(value)
            if (labelW + gap + valueW <= contentWidth) {
                items += DrawItem.KeyValue(
                    labelLines = listOf(label),
                    valueLines = listOf(value),
                    sameLine = true,
                    labelPaint = lPaint,
                    valuePaint = vPaint,
                    lineHeight = lh,
                    height = lh
                )
            } else {
                val lLines = wrapText(label, lPaint, contentWidth)
                val vLines = wrapText(value, vPaint, contentWidth)
                items += DrawItem.KeyValue(
                    labelLines = lLines,
                    valueLines = vLines,
                    sameLine = false,
                    labelPaint = lPaint,
                    valuePaint = vPaint,
                    lineHeight = lh,
                    height = (lLines.size + vLines.size) * lh
                )
            }
        }

        fun addDivider(dashed: Boolean = isStruk) {
            items += DrawItem.Divider(dashed = dashed, height = 18f * densityFactor)
        }

        fun addSpace(mult: Float = 0.5f) {
            items += DrawItem.VerticalSpace(lineHeight * mult)
        }

        // --- Header ---
        val storeName = printerConfig.storeName.trim().ifBlank { "LapakKu" }
        addHeaderOrCentered(storeName, storePaint, storeLineHeight)
        if (printerConfig.storeSubtitle.isNotBlank()) {
            addHeaderOrCentered(printerConfig.storeSubtitle.trim(), subtitlePaint, smallLineHeight)
        }
        addSpace(0.25f)
        val docTitle = if (isStruk) "STRUK PEMBAYARAN" else "KWITANSI PEMBAYARAN"
        addHeaderOrCentered(docTitle, titlePaint, titleLineHeight)
        addDivider()

        // --- Metadata ---
        addKeyValue("No", payload.receiptNo)
        addKeyValue("Tanggal", Formatters.formatDate(payload.timestampMillis))
        addKeyValue("Nama", summary.client.nama, lPaint = labelPaint, vPaint = valueBoldPaint, lh = boldLineHeight)
        if (summary.client.kontak.isNotBlank()) {
            addKeyValue("Kontak", summary.client.kontak)
        }
        if (summary.client.jenisUsaha.isNotBlank()) {
            addKeyValue("Usaha", summary.client.jenisUsaha)
        }
        addDivider()

        // --- Daftar Lapak ---
        addLeft("DAFTAR LAPAK (${summary.jumlahLapak})", labelBoldPaint, boldLineHeight)
        summary.lapakList.forEach { lapak ->
            addKeyValue(lapak.nomorLapak, Formatters.formatRupiah(lapak.hargaPerLapak))
        }
        addDivider()

        // --- Ringkasan Tagihan ---
        addKeyValue("Total Tagihan", Formatters.formatRupiah(summary.totalHarga), labelBoldPaint, valueBoldPaint, boldLineHeight)
        addKeyValue("Sudah Cair", Formatters.formatRupiah(summary.sudahDicairkan))
        addKeyValue("Sisa Tagihan", Formatters.formatRupiah(summary.sisaTagihan), labelBoldPaint, valueBoldPaint, boldLineHeight)

        if (payload.paidAmount > 0L) {
            addDivider()
            addKeyValue(
                "BAYAR KALI INI",
                Formatters.formatRupiah(payload.paidAmount),
                highlightLabelPaint,
                highlightValuePaint,
                highlightLineHeight
            )
        }

        addDivider()
        addKeyValue("Status", summary.statusPencairan.label, labelPaint, valueBoldPaint, boldLineHeight)
        if (summary.client.catatan.isNotBlank()) {
            addKeyValue("Catatan", summary.client.catatan)
        }

        // --- Tanda Tangan ---
        payload.signature?.let { sig ->
            addSpace(0.4f)
            val maxSigW = contentWidth * 0.72f
            val targetSigH = (120f * densityFactor).coerceIn(84f, 200f)
            val aspect = sig.width.toFloat() / sig.height.coerceAtLeast(1).toFloat()
            val sigW = (targetSigH * aspect).coerceAtMost(maxSigW)
            val sigH = (sigW / aspect.coerceAtLeast(0.1f)).coerceAtMost(targetSigH)
            items += DrawItem.SignatureBlock(
                label = "Tanda Tangan:",
                bitmap = sig,
                labelPaint = signatureLabelPaint,
                labelHeight = smallLineHeight,
                sigWidth = sigW,
                sigHeight = sigH,
                height = smallLineHeight + 8f + sigH + 16f
            )
        }

        // --- Footer ---
        addDivider()
        if (printerConfig.footerNote.isNotBlank()) {
            addHeaderOrCentered(printerConfig.footerNote.trim(), footerPaint, smallLineHeight)
        }
        if (!isStruk) {
            addSpace(0.3f)
            addLeft("Diterima oleh, $storeName", footerPaint, smallLineHeight)
        }

        val topPadding = (24f * densityFactor).coerceAtLeast(16f)
        val bottomPadding = (28f * densityFactor).coerceAtLeast(20f)
        val contentHeight = items.sumOf { it.height.toDouble() }.toFloat()
        val totalBaseHeight = topPadding + contentHeight + bottomPadding

        val outWidth = ceil(baseWidth * scale).toInt().coerceAtLeast(1)
        val outHeight = ceil(totalBaseHeight * scale).toInt().coerceAtLeast(1)

        val bitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        canvas.scale(scale, scale)

        val solidDividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(180, 180, 180)
            strokeWidth = (1.5f * densityFactor).coerceAtLeast(1.2f)
        }
        val dashedDividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(90, 90, 90)
            strokeWidth = (1.5f * densityFactor).coerceAtLeast(1.2f)
            pathEffect = DashPathEffect(floatArrayOf(6f * densityFactor, 5f * densityFactor), 0f)
        }

        var y = topPadding
        items.forEach { item ->
            when (item) {
                is DrawItem.CenteredText -> {
                    val cx = baseWidth / 2f
                    var lineY = y + item.lineHeight * 0.78f
                    item.lines.forEach { line ->
                        canvas.drawText(line, cx, lineY, item.paint)
                        lineY += item.lineHeight
                    }
                    y += item.height
                }

                is DrawItem.LeftText -> {
                    var lineY = y + item.lineHeight * 0.78f
                    item.lines.forEach { line ->
                        canvas.drawText(line, paddingX, lineY, item.paint)
                        lineY += item.lineHeight
                    }
                    y += item.height
                }

                is DrawItem.KeyValue -> {
                    if (item.sameLine) {
                        val baseline = y + item.lineHeight * 0.78f
                        item.labelPaint.textAlign = Paint.Align.LEFT
                        canvas.drawText(item.labelLines.first(), paddingX, baseline, item.labelPaint)
                        item.valuePaint.textAlign = Paint.Align.RIGHT
                        canvas.drawText(item.valueLines.first(), baseWidth - paddingX, baseline, item.valuePaint)
                    } else {
                        var lineY = y + item.lineHeight * 0.78f
                        item.labelPaint.textAlign = Paint.Align.LEFT
                        item.labelLines.forEach { l ->
                            canvas.drawText(l, paddingX, lineY, item.labelPaint)
                            lineY += item.lineHeight
                        }
                        item.valuePaint.textAlign = Paint.Align.RIGHT
                        item.valueLines.forEach { v ->
                            canvas.drawText(v, baseWidth - paddingX, lineY, item.valuePaint)
                            lineY += item.lineHeight
                        }
                    }
                    y += item.height
                }

                is DrawItem.Divider -> {
                    val midY = y + item.height / 2f
                    canvas.drawLine(
                        paddingX,
                        midY,
                        baseWidth - paddingX,
                        midY,
                        if (item.dashed) dashedDividerPaint else solidDividerPaint
                    )
                    y += item.height
                }

                is DrawItem.VerticalSpace -> {
                    y += item.height
                }

                is DrawItem.SignatureBlock -> {
                    val labelBaseline = y + item.labelHeight * 0.78f
                    canvas.drawText(item.label, paddingX, labelBaseline, item.labelPaint)
                    val imgTop = y + item.labelHeight + 8f
                    val dst = RectF(paddingX, imgTop, paddingX + item.sigWidth, imgTop + item.sigHeight)
                    canvas.drawBitmap(item.bitmap, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                    canvas.drawLine(
                        paddingX,
                        imgTop + item.sigHeight + 2f,
                        paddingX + item.sigWidth,
                        imgTop + item.sigHeight + 2f,
                        solidDividerPaint
                    )
                    y += item.height
                }
            }
        }

        return bitmap
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        text.split('\n').forEach { paragraph ->
            val trimmed = paragraph.trim()
            if (trimmed.isEmpty()) {
                result += ""
                return@forEach
            }
            val words = trimmed.split(Regex("\\s+"))
            var current = ""
            words.forEach { word ->
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = candidate
                } else {
                    if (current.isNotEmpty()) {
                        result += current
                        current = ""
                    }
                    if (paint.measureText(word) <= maxWidth) {
                        current = word
                    } else {
                        // Pecah kata yang lebih lebar dari area cetak
                        var chunk = ""
                        word.forEach { ch ->
                            val next = chunk + ch
                            if (paint.measureText(next) <= maxWidth) {
                                chunk = next
                            } else {
                                if (chunk.isNotEmpty()) result += chunk
                                chunk = ch.toString()
                            }
                        }
                        current = chunk
                    }
                }
            }
            if (current.isNotEmpty()) result += current
        }
        return result
    }
}
