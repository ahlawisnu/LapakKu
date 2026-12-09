package com.lapakku.app.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.lapakku.app.domain.model.ClientSummary
import com.lapakku.app.domain.model.KEY_LOKASI
import com.lapakku.app.domain.model.decodeLokasiList
import kotlin.math.ceil

/**
 * Merender kwitansi pembayaran menjadi Bitmap (untuk ekspor JPG/PNG).
 * Murni Android Canvas — tanpa library pihak ketiga.
 */
object ReceiptRenderer {

    private data class Line(
        val label: String,
        val value: String,
        val bold: Boolean = false,
        val big: Boolean = false
    )

    fun render(
        summary: ClientSummary,
        signature: Bitmap? = null,
        receiptNo: String,
        width: Int = 1080,
        paidAmount: Long = 0L
    ): Bitmap {
        val lokasiList = decodeLokasiList(summary.customFields[KEY_LOKASI])
        val lines = buildList {
            add(Line("KWITANSI PEMBAYARAN", "", big = true, bold = true))
            add(Line("LapakKu", "", bold = true))
            add(Line("No: $receiptNo", ""))
            add(Line("Tanggal: ${Formatters.formatDate(System.currentTimeMillis())}", ""))
            add(Line("", ""))
            add(Line("Nama", summary.client.nama, bold = true))
            add(Line("Kontak", summary.client.kontak))
            add(Line("Jenis Usaha", summary.client.jenisUsaha))
            add(Line("", ""))
            if (lokasiList.isNotEmpty()) {
                add(Line("LOKASI & KAPASITAS", "", bold = true))
                lokasiList.forEach { loc ->
                    add(
                        Line(
                            loc.nama.ifBlank { "Lokasi" },
                            "${loc.jumlahDipesan}/${loc.kapasitas} lapak • ${Formatters.formatRupiah(loc.hargaPerLapak)}/lapak"
                        )
                    )
                }
                add(Line("", ""))
            }
            add(Line("DAFTAR LAPAK (${summary.jumlahLapak})", "", bold = true))
            summary.lapakList.forEach { lapak ->
                add(Line(lapak.nomorLapak, Formatters.formatRupiah(lapak.hargaPerLapak)))
            }
            add(Line("", ""))
            add(Line("Total Tagihan", Formatters.formatRupiah(summary.totalHarga), bold = true))
            add(Line("Sudah Dicairkan", Formatters.formatRupiah(summary.sudahDicairkan)))
            add(Line("Sisa Tagihan", Formatters.formatRupiah(summary.sisaTagihan), bold = true))
            if (paidAmount > 0L) {
                add(Line("", ""))
                add(Line("PEMBAYARAN KALI INI", Formatters.formatRupiah(paidAmount), bold = true, big = true))
            }
            add(Line("", ""))
            add(Line("Status", summary.statusPencairan.label))
            if (summary.client.catatan.isNotBlank()) {
                add(Line("Catatan", summary.client.catatan))
            }
        }

        val padding = 64f
        val lineHeight = 44f
        val bigLineHeight = 66f
        val titleTop = 40f
        val signatureHeight = if (signature != null) 260f else 0f
        val footerHeight = 120f
        val contentHeight = lines.sumOf { (if (it.big) bigLineHeight else lineHeight).toDouble() }.toFloat()
        val totalHeight = ceil(titleTop + contentHeight + signatureHeight + footerHeight + padding).toInt()

        val bitmap = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(60, 60, 60)
            textSize = 30f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 30f
            textAlign = Paint.Align.RIGHT
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val bigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 46f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val dividerPaint = Paint().apply { color = Color.rgb(220, 220, 220); strokeWidth = 2f }

        var y = titleTop + padding
        lines.forEach { line ->
            when {
                line.big -> {
                    canvas.drawText(line.label, padding, y, bigPaint)
                    if (line.value.isNotBlank()) canvas.drawText(line.value, width - padding, y, bigPaint)
                    y += bigLineHeight
                }
                line.label.isEmpty() && line.value.isEmpty() -> {
                    y += lineHeight / 2
                }
                else -> {
                    canvas.drawText(line.label, padding, y, labelPaint)
                    if (line.value.isNotBlank()) {
                        canvas.drawText(line.value, width - padding, y, if (line.bold) boldPaint else valuePaint)
                    }
                    y += lineHeight
                }
            }
        }

        canvas.drawLine(padding, y, width - padding, y, dividerPaint)
        y += 40f

        if (signature != null) {
            canvas.drawText("Tanda Tangan Pelanggan:", padding, y, labelPaint)
            y += 20f
            val sigWidth = (signature.width.toFloat() / signature.height * 220f).coerceAtMost(width - 2 * padding)
            val sigHeight = 220f
            val dst = android.graphics.RectF(padding, y, padding + sigWidth, y + sigHeight)
            canvas.drawBitmap(signature, null, dst, null)
            canvas.drawLine(padding, y + sigHeight, padding + sigWidth, y + sigHeight, dividerPaint)
            y += sigHeight + 60f
        }

        canvas.drawText("Diterima oleh,", padding, totalHeight - 60f, labelPaint)
        canvas.drawText("LapakKu — kwitansi digital", width - padding, totalHeight - 60f, labelPaint.apply {
            textAlign = Paint.Align.RIGHT; textSize = 22f; color = Color.GRAY
        })

        return bitmap
    }
}
