package com.lapakku.app.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import androidx.core.content.ContextCompat
import com.lapakku.app.domain.model.EscPosPrintMode
import com.lapakku.app.domain.model.PrinterConfig
import com.lapakku.app.domain.model.PrinterPaperPreset
import com.lapakku.app.domain.model.ReceiptLayoutStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Utilitas cetak kwitansi / struk melalui:
 * 1. Sistem Print Android (PrintManager / PDF / layanan print pihak ketiga) dengan ukuran kertas terkonfigurasi.
 * 2. Printer Thermal Bluetooth ESC/POS (mode Grafis Raster GS v 0 maupun Teks ESC/POS).
 */
object ReceiptPrinter {

    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    data class PairedPrinterDevice(
        val name: String,
        val address: String
    )

    fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    fun hasBluetoothPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun getPairedPrinters(context: Context): Result<List<PairedPrinterDevice>> {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            ?: return Result.failure(IllegalStateException("Layanan Bluetooth tidak tersedia di perangkat ini."))
        val adapter: BluetoothAdapter = btManager.adapter
            ?: return Result.failure(IllegalStateException("Perangkat ini tidak memiliki modul Bluetooth."))
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("Bluetooth belum aktif. Silakan aktifkan Bluetooth terlebih dahulu."))
        }
        if (!hasBluetoothPermission(context)) {
            return Result.failure(SecurityException("Izin Bluetooth belum diberikan."))
        }
        val devices = adapter.bondedDevices.orEmpty()
            .map { device ->
                PairedPrinterDevice(
                    name = device.name?.takeIf { it.isNotBlank() } ?: "Printer Bluetooth",
                    address = device.address
                )
            }
            .sortedBy { it.name.lowercase() }
        return Result.success(devices)
    }

    /**
     * Membuka dialog Print bawaan Android dengan ukuran kertas sesuai [printerConfig].
     */
    fun printViaSystem(
        context: Context,
        payload: ReceiptRenderer.ReceiptPayload,
        printerConfig: PrinterConfig
    ): Result<Unit> {
        val activity = findActivity(context) ?: return Result.failure(
            IllegalStateException("Konteks Activity tidak ditemukan untuk membuka dialog cetak.")
        )
        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: return Result.failure(IllegalStateException("Layanan Print Android tidak tersedia."))

        // Render resolusi tinggi (minimal ~1152px lebar untuk hasil PDF/inkjet yang tajam)
        val scale = if (printerConfig.effectiveWidthDots < 700) 2.5f else 1.5f
        val bitmap = ReceiptRenderer.render(payload, printerConfig, renderScale = scale)

        val jobName = "LapakKu_${payload.receiptNo}"
        val adapter = ReceiptPrintDocumentAdapter(
            context = activity,
            bitmap = bitmap,
            printerConfig = printerConfig,
            jobName = jobName
        )

        val mediaSize = buildMediaSize(printerConfig, bitmap)
        val defaultAttributes = PrintAttributes.Builder()
            .setMediaSize(mediaSize)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            .build()

        printManager.print(jobName, adapter, defaultAttributes)
        return Result.success(Unit)
    }

    private fun buildMediaSize(config: PrinterConfig, bitmap: Bitmap): PrintAttributes.MediaSize {
        return when (config.preset) {
            PrinterPaperPreset.A4 -> PrintAttributes.MediaSize.ISO_A4
            PrinterPaperPreset.A5 -> PrintAttributes.MediaSize.ISO_A5
            else -> {
                val widthMm = config.effectivePaperWidthMm
                val widthMils = (widthMm * 1000f / 25.4f).roundToInt().coerceAtLeast(1000)
                val printableMm = config.effectivePrintableWidthMm
                val contentHeightMm = printableMm * (bitmap.height.toFloat() / bitmap.width.coerceAtLeast(1).toFloat())
                val heightMm = (contentHeightMm + 10f).coerceAtLeast(45f)
                val heightMils = (heightMm * 1000f / 25.4f).roundToInt().coerceAtLeast(1500)
                PrintAttributes.MediaSize(
                    "LAPAKKU_ROLL_${widthMm}MM",
                    "Struk ${widthMm}mm",
                    widthMils,
                    heightMils
                )
            }
        }
    }

    private class ReceiptPrintDocumentAdapter(
        private val context: Context,
        private val bitmap: Bitmap,
        private val printerConfig: PrinterConfig,
        private val jobName: String
    ) : PrintDocumentAdapter() {

        private var activeAttributes: PrintAttributes? = null
        private var totalPages: Int = 1

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            activeAttributes = newAttributes

            val pageWidthPt = ((newAttributes.mediaSize?.widthMils ?: 2283) * 72f / 1000f).coerceAtLeast(72f)
            val pageHeightPt = ((newAttributes.mediaSize?.heightMils ?: 4000) * 72f / 1000f).coerceAtLeast(72f)
            val sideMarginPt = ((printerConfig.effectivePaperWidthMm - printerConfig.effectivePrintableWidthMm)
                .coerceAtLeast(0) / 2f) * 72f / 25.4f
            val topMarginPt = 8f
            val targetW = (pageWidthPt - 2f * sideMarginPt).coerceAtLeast(40f)
            val targetH = targetW * (bitmap.height.toFloat() / bitmap.width.coerceAtLeast(1).toFloat())
            val usableH = (pageHeightPt - 2f * topMarginPt).coerceAtLeast(40f)

            totalPages = if (printerConfig.isThermalRoll) {
                1
            } else {
                ceil(targetH / usableH).toInt().coerceAtLeast(1)
            }

            val info = PrintDocumentInfo.Builder("$jobName.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(totalPages)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            val attrs = activeAttributes ?: PrintAttributes.Builder().build()
            val pdf = PrintedPdfDocument(context, attrs)
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            try {
                for (pageIndex in 0 until totalPages) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        return
                    }
                    if (!isPageInRange(pageIndex, pages)) continue

                    val page = pdf.startPage(pageIndex)
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)

                    val pageWidthPt = canvas.width.toFloat()
                    val pageHeightPt = canvas.height.toFloat()
                    val sideMarginPt = ((printerConfig.effectivePaperWidthMm - printerConfig.effectivePrintableWidthMm)
                        .coerceAtLeast(0) / 2f) * 72f / 25.4f
                    val topMarginPt = 8f
                    val targetW = (pageWidthPt - 2f * sideMarginPt).coerceAtLeast(40f)
                    val usableH = (pageHeightPt - 2f * topMarginPt).coerceAtLeast(40f)
                    val scaleToPt = targetW / bitmap.width.coerceAtLeast(1).toFloat()

                    if (totalPages == 1) {
                        val targetH = (bitmap.height * scaleToPt).coerceAtMost(usableH)
                        val drawW = if (bitmap.height * scaleToPt > usableH) {
                            usableH * (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat())
                        } else {
                            targetW
                        }
                        val left = (pageWidthPt - drawW) / 2f
                        val dst = RectF(left, topMarginPt, left + drawW, topMarginPt + targetH)
                        canvas.drawBitmap(bitmap, null, dst, bitmapPaint)
                    } else {
                        val sliceHeightPx = (usableH / scaleToPt).roundToInt().coerceAtLeast(1)
                        val srcTop = pageIndex * sliceHeightPx
                        val srcBottom = ((pageIndex + 1) * sliceHeightPx).coerceAtMost(bitmap.height)
                        if (srcTop < bitmap.height) {
                            val src = Rect(0, srcTop, bitmap.width, srcBottom)
                            val dstH = (srcBottom - srcTop) * scaleToPt
                            val dst = RectF(sideMarginPt, topMarginPt, sideMarginPt + targetW, topMarginPt + dstH)
                            canvas.drawBitmap(bitmap, src, dst, bitmapPaint)
                        }
                    }

                    pdf.finishPage(page)
                }

                FileOutputStream(destination.fileDescriptor).use { out ->
                    pdf.writeTo(out)
                }
                callback.onWriteFinished(pages)
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            } finally {
                pdf.close()
            }
        }

        private fun isPageInRange(pageIndex: Int, ranges: Array<out PageRange>): Boolean {
            return ranges.any { r -> pageIndex >= r.start && pageIndex <= r.end }
        }
    }

    /**
     * Mengirim data ESC/POS langsung ke printer thermal Bluetooth yang sudah dipasangkan.
     */
    @SuppressLint("MissingPermission")
    suspend fun printViaBluetooth(
        context: Context,
        deviceAddress: String,
        payload: ReceiptRenderer.ReceiptPayload,
        printerConfig: PrinterConfig
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                ?: error("Layanan Bluetooth tidak tersedia.")
            val adapter = btManager.adapter
                ?: error("Perangkat ini tidak memiliki Bluetooth.")
            if (!adapter.isEnabled) {
                error("Bluetooth belum aktif.")
            }
            if (!hasBluetoothPermission(context)) {
                error("Izin Bluetooth belum diberikan.")
            }

            val bytes = buildEscPosBytes(payload, printerConfig)
            val device = adapter.getRemoteDevice(deviceAddress)
            var socket: BluetoothSocket? = null
            try {
                socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                socket.connect()
                val out = socket.outputStream
                // Kirim bertahap agar buffer printer thermal murah tidak overflow
                val chunkSize = 2048
                var offset = 0
                while (offset < bytes.size) {
                    val count = (bytes.size - offset).coerceAtMost(chunkSize)
                    out.write(bytes, offset, count)
                    out.flush()
                    offset += count
                    if (offset < bytes.size) {
                        delay(15L)
                    }
                }
                out.flush()
                delay(300L)
            } finally {
                runCatching { socket?.close() }
            }
        }
    }

    fun buildEscPosBytes(
        payload: ReceiptRenderer.ReceiptPayload,
        config: PrinterConfig
    ): ByteArray {
        val out = ByteArrayOutputStream()
        // ESC @ : Reset / inisialisasi printer
        out.write(byteArrayOf(0x1B, 0x40))

        when (config.escPosMode) {
            EscPosPrintMode.RASTER -> {
                val bitmap = ReceiptRenderer.render(payload, config, renderScale = 1f)
                out.write(encodeBitmapToEscPosRaster(bitmap))
            }

            EscPosPrintMode.TEXT -> {
                writeEscPosTextReceipt(out, payload, config)
            }
        }

        val feedCount = config.feedLinesAfterPrint.coerceIn(0, 10)
        repeat(feedCount) { out.write(0x0A) }

        if (config.autoCutPaper) {
            // GS V 66 0 : Potong kertas parsial dengan feed
            out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
        }
        return out.toByteArray()
    }

    private fun writeEscPosTextReceipt(
        out: ByteArrayOutputStream,
        payload: ReceiptRenderer.ReceiptPayload,
        config: PrinterConfig
    ) {
        val cols = config.effectiveCharColumns.coerceIn(20, 96)
        val charset: Charset = Charset.forName("ISO-8859-1")
        val divider = "-".repeat(cols)
        val summary = payload.summary
        val storeName = config.storeName.trim().ifBlank { "LapakKu" }
        val isStruk = config.layoutStyle == ReceiptLayoutStyle.STRUK

        fun writeLine(text: String) {
            val clean = sanitizeAscii(text)
            out.write(clean.toByteArray(charset))
            out.write(0x0A)
        }

        fun setAlign(align: Int) {
            out.write(byteArrayOf(0x1B, 0x61, align.toByte()))
        }

        fun setBold(bold: Boolean) {
            out.write(byteArrayOf(0x1B, 0x45, if (bold) 1 else 0))
        }

        fun setTextSize(doubleWidth: Boolean, doubleHeight: Boolean) {
            val mode = (if (doubleWidth) 0x10 else 0x00) or (if (doubleHeight) 0x01 else 0x00)
            out.write(byteArrayOf(0x1D, 0x21, mode.toByte()))
        }

        fun writeWrapped(text: String) {
            wrapPlainText(text, cols).forEach { writeLine(it) }
        }

        fun writeKeyValue(left: String, right: String) {
            val cleanLeft = sanitizeAscii(left)
            val cleanRight = sanitizeAscii(right)
            if (cleanLeft.length + 1 + cleanRight.length <= cols) {
                val spaces = (cols - cleanLeft.length - cleanRight.length).coerceAtLeast(1)
                writeLine(cleanLeft + " ".repeat(spaces) + cleanRight)
            } else {
                wrapPlainText(cleanLeft, cols).forEach { writeLine(it) }
                val rightLines = wrapPlainText(cleanRight, cols)
                rightLines.forEach { rl ->
                    val pad = (cols - rl.length).coerceAtLeast(0)
                    writeLine(" ".repeat(pad) + rl)
                }
            }
        }

        // Header
        setAlign(if (isStruk) 1 else 0)
        setBold(true)
        setTextSize(doubleWidth = false, doubleHeight = true)
        writeWrapped(storeName)
        setTextSize(doubleWidth = false, doubleHeight = false)
        setBold(false)
        if (config.storeSubtitle.isNotBlank()) {
            writeWrapped(config.storeSubtitle.trim())
        }
        setBold(true)
        writeWrapped(if (isStruk) "STRUK PEMBAYARAN" else "KWITANSI PEMBAYARAN")
        setBold(false)
        setAlign(0)
        writeLine(divider)

        // Metadata
        writeKeyValue("No", payload.receiptNo)
        writeKeyValue("Tanggal", Formatters.formatDate(payload.timestampMillis))
        setBold(true)
        writeKeyValue("Nama", summary.client.nama)
        setBold(false)
        if (summary.client.kontak.isNotBlank()) writeKeyValue("Kontak", summary.client.kontak)
        if (summary.client.jenisUsaha.isNotBlank()) writeKeyValue("Usaha", summary.client.jenisUsaha)
        writeLine(divider)

        // Daftar Lapak
        setBold(true)
        writeLine("DAFTAR LAPAK (${summary.jumlahLapak})")
        setBold(false)
        summary.lapakList.forEach { lapak ->
            writeKeyValue(lapak.nomorLapak, Formatters.formatRupiah(lapak.hargaPerLapak))
        }
        writeLine(divider)

        // Tagihan
        setBold(true)
        writeKeyValue("Total Tagihan", Formatters.formatRupiah(summary.totalHarga))
        setBold(false)
        writeKeyValue("Sudah Cair", Formatters.formatRupiah(summary.sudahDicairkan))
        setBold(true)
        writeKeyValue("Sisa Tagihan", Formatters.formatRupiah(summary.sisaTagihan))
        setBold(false)

        if (payload.paidAmount > 0L) {
            writeLine(divider)
            setBold(true)
            writeKeyValue("BAYAR KALI INI", Formatters.formatRupiah(payload.paidAmount))
            setBold(false)
        }

        writeLine(divider)
        writeKeyValue("Status", summary.statusPencairan.label)
        if (summary.client.catatan.isNotBlank()) {
            writeKeyValue("Catatan", summary.client.catatan)
        }

        // Tanda tangan (jika ada, cetak sebagai raster mini di bawah teks)
        payload.signature?.let { sig ->
            writeLine("")
            writeLine("Tanda Tangan:")
            val maxW = config.effectiveWidthDots.coerceAtMost(320)
            val widthAligned = ((maxW / 8).coerceAtLeast(8)) * 8
            val aspect = sig.width.toFloat() / sig.height.coerceAtLeast(1).toFloat()
            val targetH = (widthAligned / aspect).roundToInt().coerceIn(48, 160)
            val scaledSig = Bitmap.createScaledBitmap(sig, widthAligned, targetH, true)
            out.write(encodeBitmapToEscPosRaster(scaledSig))
        }

        writeLine(divider)
        if (config.footerNote.isNotBlank()) {
            setAlign(if (isStruk) 1 else 0)
            writeWrapped(config.footerNote.trim())
            setAlign(0)
        }
    }

    /**
     * Mengonversi Bitmap menjadi perintah raster ESC/POS (GS v 0) dalam blok per 180 baris.
     */
    fun encodeBitmapToEscPosRaster(bitmap: Bitmap): ByteArray {
        val alignedWidth = ((bitmap.width + 7) / 8) * 8
        val widthBytes = alignedWidth / 8
        val totalHeight = bitmap.height
        val pixels = IntArray(bitmap.width * totalHeight)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, totalHeight)

        val out = ByteArrayOutputStream()
        val bandHeight = 180
        var startY = 0
        while (startY < totalHeight) {
            val sliceHeight = (totalHeight - startY).coerceAtMost(bandHeight)
            // GS v 0 m xL xH yL yH
            out.write(
                byteArrayOf(
                    0x1D,
                    0x76,
                    0x30,
                    0x00,
                    (widthBytes and 0xFF).toByte(),
                    ((widthBytes shr 8) and 0xFF).toByte(),
                    (sliceHeight and 0xFF).toByte(),
                    ((sliceHeight shr 8) and 0xFF).toByte()
                )
            )
            for (y in startY until (startY + sliceHeight)) {
                val rowOffset = y * bitmap.width
                for (byteX in 0 until widthBytes) {
                    var b = 0
                    for (bit in 0 until 8) {
                        val x = byteX * 8 + bit
                        if (x < bitmap.width) {
                            val px = pixels[rowOffset + x]
                            val alpha = Color.alpha(px)
                            if (alpha > 128) {
                                val lum = (Color.red(px) * 299 + Color.green(px) * 587 + Color.blue(px) * 114) / 1000
                                if (lum < 165) {
                                    b = b or (0x80 shr bit)
                                }
                            }
                        }
                    }
                    out.write(b)
                }
            }
            startY += sliceHeight
        }
        return out.toByteArray()
    }

    private fun sanitizeAscii(input: String): String {
        return input
            .replace('—', '-')
            .replace('–', '-')
            .replace('•', '*')
            .replace('’', '\'')
            .replace('‘', '\'')
            .replace('“', '"')
            .replace('”', '"')
            .map { ch -> if (ch.code in 32..126) ch else ' ' }
            .joinToString("")
    }

    private fun wrapPlainText(text: String, maxCols: Int): List<String> {
        val clean = sanitizeAscii(text)
        if (clean.isBlank()) return emptyList()
        val result = mutableListOf<String>()
        clean.split('\n').forEach { para ->
            val words = para.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) return@forEach
            var line = ""
            words.forEach { w ->
                val candidate = if (line.isEmpty()) w else "$line $w"
                if (candidate.length <= maxCols) {
                    line = candidate
                } else {
                    if (line.isNotEmpty()) {
                        result += line
                        line = ""
                    }
                    if (w.length <= maxCols) {
                        line = w
                    } else {
                        w.chunked(maxCols).forEachIndexed { idx, part ->
                            if (idx < (w.length + maxCols - 1) / maxCols - 1) {
                                result += part
                            } else {
                                line = part
                            }
                        }
                    }
                }
            }
            if (line.isNotEmpty()) result += line
        }
        return result
    }
}
