package com.lapakku.app.util

/**
 * Parser & writer CSV mandiri yang aman terhadap koma, kutip ganda (RFC 4180), dan baris baru di dalam kutip.
 */
object CsvUtils {

    fun escapeField(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }

    fun toCsvLine(fields: List<String>): String = fields.joinToString(",") { escapeField(it) }

    fun toCsv(headers: List<String>, rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.append(toCsvLine(headers)).append("\n")
        for (row in rows) {
            sb.append(toCsvLine(row)).append("\n")
        }
        return sb.toString()
    }

    fun parseCsv(content: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        // Hapus BOM UTF-8 bila ada
        val cleanContent = if (content.startsWith("\uFEFF")) content.substring(1) else content

        while (i < cleanContent.length) {
            val c = cleanContent[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < cleanContent.length && cleanContent[i + 1] == '"') {
                        currentField.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    currentField.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                    }
                    '\r' -> {
                        if (i + 1 < cleanContent.length && cleanContent[i + 1] == '\n') i++
                        currentRow.add(currentField.toString())
                        currentField.clear()
                        if (currentRow.any { it.isNotEmpty() }) rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                        if (currentRow.any { it.isNotEmpty() }) rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    else -> currentField.append(c)
                }
            }
            i++
        }
        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            if (currentRow.any { it.isNotEmpty() }) rows.add(currentRow.toList())
        }
        return rows
    }
}
