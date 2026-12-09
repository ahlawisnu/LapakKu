package com.lapakku.app.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    private val idLocale = Locale("id", "ID")
    private val rupiahSymbols = DecimalFormatSymbols(idLocale).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }
    private val rupiahFormat = DecimalFormat("#,##0", rupiahSymbols)
    private val dateFormat = SimpleDateFormat("dd/MM/yyyy", idLocale)

    fun formatRupiah(amount: Long): String {
        val prefix = if (amount < 0) "-Rp " else "Rp "
        return prefix + rupiahFormat.format(kotlin.math.abs(amount))
    }
    /** Angka dengan pemisah ribuan ("."), tanpa prefix Rp — untuk ditampilkan di dalam TextField. */
    fun formatAngka(raw: String): String {
        if (raw.isEmpty()) return ""
        val digits = raw.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return rupiahFormat.format(digits.toLongOrNull() ?: 0L)
    }
    fun formatDate(millis: Long): String = dateFormat.format(Date(millis))

    fun parseDate(dateStr: String): Long? {
        return try {
            dateFormat.isLenient = false
            dateFormat.parse(dateStr.trim())?.time
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Normalisasi nomor lapak & keyword pencarian:
     * trim, lowercase, buang spasi, tanda hubung (-), titik (.), underscore (_).
     * Contoh: "A-01" -> "a01", "a 01" -> "a01", "A.01" -> "a01"
     */
    fun normalizeNomor(input: String): String {
        return input.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[\\s\\-._]"), "")
    }
}
