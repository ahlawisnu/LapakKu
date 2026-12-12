package com.lapakku.app.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lapakku.app.domain.model.EscPosPrintMode
import com.lapakku.app.domain.model.PrinterConfig
import com.lapakku.app.domain.model.PrinterPaperPreset
import com.lapakku.app.domain.model.ReceiptLayoutStyle
import kotlin.math.roundToInt

/**
 * Dialog pengaturan ukuran mesin print, layout struk/kwitansi, header/footer, dan opsi ESC/POS.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrinterSettingsDialog(
    initialConfig: PrinterConfig,
    onDismiss: () -> Unit,
    onSave: (PrinterConfig) -> Unit
) {
    var preset by remember { mutableStateOf(initialConfig.preset) }
    var paperWidthText by remember { mutableStateOf(initialConfig.customPaperWidthMm.toString()) }
    var printableWidthText by remember { mutableStateOf(initialConfig.customPrintableWidthMm.toString()) }
    var widthDotsText by remember { mutableStateOf(initialConfig.customWidthDots.toString()) }
    var charColumnsText by remember { mutableStateOf(initialConfig.customCharColumns.toString()) }
    var marginMmText by remember { mutableStateOf(initialConfig.marginHorizontalMm.toString()) }
    var fontScale by remember { mutableStateOf(initialConfig.fontScale) }
    var layoutStyle by remember { mutableStateOf(initialConfig.layoutStyle) }
    var escPosMode by remember { mutableStateOf(initialConfig.escPosMode) }
    var feedLinesText by remember { mutableStateOf(initialConfig.feedLinesAfterPrint.toString()) }
    var autoCut by remember { mutableStateOf(initialConfig.autoCutPaper) }
    var storeName by remember { mutableStateOf(initialConfig.storeName) }
    var storeSubtitle by remember { mutableStateOf(initialConfig.storeSubtitle) }
    var footerNote by remember { mutableStateOf(initialConfig.footerNote) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pengaturan Mesin Print", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Ukuran Kertas / Mesin", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PrinterPaperPreset.entries.forEach { option ->
                        FilterChip(
                            selected = preset == option,
                            onClick = { preset = option },
                            label = { Text(option.shortLabel) }
                        )
                    }
                }

                if (preset == PrinterPaperPreset.CUSTOM) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = paperWidthText,
                            onValueChange = { paperWidthText = it.filter { c -> c.isDigit() }.take(3) },
                            label = { Text("Lebar Kertas (mm)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = printableWidthText,
                            onValueChange = { printableWidthText = it.filter { c -> c.isDigit() }.take(3) },
                            label = { Text("Area Cetak (mm)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = widthDotsText,
                            onValueChange = { widthDotsText = it.filter { c -> c.isDigit() }.take(4) },
                            label = { Text("Resolusi (dot/px)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = charColumnsText,
                            onValueChange = { charColumnsText = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("Kolom Teks") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val paperMm = (paperWidthText.toIntOrNull() ?: 58).coerceIn(35, 220)
                            val printMm = (printableWidthText.toIntOrNull() ?: (paperMm - 6).coerceAtLeast(30))
                                .coerceIn(30, paperMm)
                            val dots = (((printMm * 8) + 7) / 8) * 8
                            val cols = (printMm * 0.66f).roundToInt().coerceIn(20, 96)
                            paperWidthText = paperMm.toString()
                            printableWidthText = printMm.toString()
                            widthDotsText = dots.toString()
                            charColumnsText = cols.toString()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Hitung Dot & Kolom Otomatis (203 DPI)")
                    }
                } else {
                    Text(
                        "Spesifikasi: ${preset.label} • ${preset.widthDots}px • ${preset.charColumns} karakter/baris",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider()
                Text("Format & Teks Struk", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReceiptLayoutStyle.entries.forEach { style ->
                        FilterChip(
                            selected = layoutStyle == style,
                            onClick = { layoutStyle = style },
                            label = { Text(style.label) }
                        )
                    }
                }

                Text("Ukuran Huruf", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.85f to "Kecil", 1.0f to "Normal", 1.15f to "Sedang", 1.3f to "Besar").forEach { (scale, label) ->
                        FilterChip(
                            selected = kotlin.math.abs(fontScale - scale) < 0.05f,
                            onClick = { fontScale = scale },
                            label = { Text(label) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = marginMmText,
                        onValueChange = { marginMmText = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("Margin Samping (mm)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = feedLinesText,
                        onValueChange = { feedLinesText = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("Jarak Sobek (baris)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider()
                Text("Header & Footer Struk", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = storeName,
                    onValueChange = { storeName = it },
                    label = { Text("Nama Lapak / Usaha") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = storeSubtitle,
                    onValueChange = { storeSubtitle = it },
                    label = { Text("Alamat / Kontak Header (opsional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = footerNote,
                    onValueChange = { footerNote = it },
                    label = { Text("Catatan Kaki Struk") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider()
                Text("Mode Print Bluetooth (ESC/POS)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EscPosPrintMode.entries.forEach { mode ->
                        FilterChip(
                            selected = escPosMode == mode,
                            onClick = { escPosMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Auto-Cut Kertas", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "Aktifkan bila printer memiliki pemotong otomatis",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = autoCut, onCheckedChange = { autoCut = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val paperMm = (paperWidthText.toIntOrNull() ?: initialConfig.customPaperWidthMm).coerceIn(35, 220)
                    val printMm = (printableWidthText.toIntOrNull() ?: initialConfig.customPrintableWidthMm).coerceIn(30, paperMm)
                    val dots = (widthDotsText.toIntOrNull() ?: (printMm * 8)).coerceIn(200, 1680)
                    val cols = (charColumnsText.toIntOrNull() ?: 32).coerceIn(20, 96)
                    val marginMm = (marginMmText.toIntOrNull() ?: 2).coerceIn(0, 20)
                    val feedLines = (feedLinesText.toIntOrNull() ?: 3).coerceIn(0, 10)
                    onSave(
                        initialConfig.copy(
                            preset = preset,
                            customPaperWidthMm = paperMm,
                            customPrintableWidthMm = printMm,
                            customWidthDots = dots,
                            customCharColumns = cols,
                            marginHorizontalMm = marginMm,
                            fontScale = fontScale,
                            layoutStyle = layoutStyle,
                            escPosMode = escPosMode,
                            feedLinesAfterPrint = feedLines,
                            autoCutPaper = autoCut,
                            storeName = storeName.trim().ifBlank { "LapakKu" },
                            storeSubtitle = storeSubtitle.trim(),
                            footerNote = footerNote.trim()
                        )
                    )
                }
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
