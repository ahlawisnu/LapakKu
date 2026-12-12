package com.lapakku.app.domain.model

import com.lapakku.app.data.local.ClientEntity
import com.lapakku.app.data.local.LapakEntity
import com.lapakku.app.data.local.PencairanEntity
import kotlinx.serialization.Serializable

enum class StatusPencairan(val label: String) {
    BELUM("Belum"),
    SEBAGIAN("Sebagian"),
    LUNAS("Lunas")
}

data class ClientSummary(
    val client: ClientEntity,
    val lapakList: List<LapakEntity>,
    val pencairanList: List<PencairanEntity>,
    val customFields: Map<String, String>
) {
    val jumlahLapak: Int get() = lapakList.size
    val totalHarga: Long get() = lapakList.sumOf { it.hargaPerLapak }
    val sudahDicairkan: Long get() = pencairanList.sumOf { it.nominal }
    val sisaTagihan: Long get() = (totalHarga - sudahDicairkan).coerceAtLeast(0L)
    val statusPencairan: StatusPencairan
        get() = when {
            totalHarga > 0L && sudahDicairkan >= totalHarga -> StatusPencairan.LUNAS
            sudahDicairkan > 0L -> StatusPencairan.SEBAGIAN
            else -> StatusPencairan.BELUM
        }
}

data class LapakRowItem(
    val lapak: LapakEntity,
    val clientSummary: ClientSummary,
    val customFields: Map<String, String>
) {
    val nomorLapak: String get() = lapak.nomorLapak
    val harga: Long get() = lapak.hargaPerLapak
    val jenisUsaha: String get() = clientSummary.client.jenisUsaha
    val namaPemilik: String get() = clientSummary.client.nama
    val kontakPemilik: String get() = clientSummary.client.kontak
    val statusLapak: String get() = lapak.statusLapak
    val statusPencairan: StatusPencairan get() = clientSummary.statusPencairan
}

data class AppSettings(
    val hargaDefault: Long = 500_000L,
    val tema: String = "system"
)

@Serializable
enum class PrinterPaperPreset(
    val label: String,
    val shortLabel: String,
    val paperWidthMm: Int,
    val printableWidthMm: Int,
    val widthDots: Int,
    val charColumns: Int
) {
    THERMAL_58("Struk 58 mm", "58 mm", 58, 48, 384, 32),
    THERMAL_80("Struk 80 mm", "80 mm", 80, 72, 576, 48),
    THERMAL_110("Struk 110 mm", "110 mm", 110, 104, 832, 64),
    A5("Kertas A5 (148 mm)", "A5", 148, 132, 1056, 72),
    A4("Kertas A4 (210 mm)", "A4", 210, 190, 1240, 80),
    CUSTOM("Ukuran Kustom", "Kustom", 58, 48, 384, 32)
}

@Serializable
enum class ReceiptLayoutStyle(val label: String) {
    STRUK("Struk Thermal"),
    KWITANSI("Kwitansi Standar")
}

@Serializable
enum class EscPosPrintMode(val label: String) {
    RASTER("Grafis / Gambar (dukung TTD)"),
    TEXT("Teks ESC/POS (Cepat)")
}

@Serializable
data class PrinterConfig(
    val preset: PrinterPaperPreset = PrinterPaperPreset.THERMAL_58,
    val customPaperWidthMm: Int = 58,
    val customPrintableWidthMm: Int = 48,
    val customWidthDots: Int = 384,
    val customCharColumns: Int = 32,
    val marginHorizontalMm: Int = 2,
    val fontScale: Float = 1.0f,
    val layoutStyle: ReceiptLayoutStyle = ReceiptLayoutStyle.STRUK,
    val escPosMode: EscPosPrintMode = EscPosPrintMode.RASTER,
    val feedLinesAfterPrint: Int = 3,
    val autoCutPaper: Boolean = false,
    val storeName: String = "LapakKu",
    val storeSubtitle: String = "",
    val footerNote: String = "Terima kasih atas pembayaran Anda.",
    val lastBluetoothAddress: String = "",
    val lastBluetoothName: String = ""
) {
    val effectivePaperWidthMm: Int
        get() = if (preset == PrinterPaperPreset.CUSTOM) {
            customPaperWidthMm.coerceIn(35, 220)
        } else {
            preset.paperWidthMm
        }

    val effectivePrintableWidthMm: Int
        get() = if (preset == PrinterPaperPreset.CUSTOM) {
            customPrintableWidthMm.coerceIn(30, effectivePaperWidthMm)
        } else {
            preset.printableWidthMm
        }

    /**
     * Lebar titik cetak (kelipatan 8 agar kompatibel dengan perintah raster ESC/POS GS v 0).
     */
    val effectiveWidthDots: Int
        get() {
            val raw = if (preset == PrinterPaperPreset.CUSTOM) {
                customWidthDots.coerceIn(200, 1680)
            } else {
                preset.widthDots
            }
            return ((raw + 7) / 8) * 8
        }

    val effectiveCharColumns: Int
        get() = if (preset == PrinterPaperPreset.CUSTOM) {
            customCharColumns.coerceIn(20, 96)
        } else {
            preset.charColumns
        }

    val isThermalRoll: Boolean
        get() = effectivePaperWidthMm <= 115

    fun summaryLabel(): String {
        val base = if (preset == PrinterPaperPreset.CUSTOM) {
            "Kustom ${effectivePaperWidthMm}mm"
        } else {
            preset.shortLabel
        }
        return "$base (${effectiveWidthDots}px • ${effectiveCharColumns} kolom)"
    }
}

enum class LapakSortOption(val label: String) {
    NOMOR_ASC("Nomor Lapak (A-1 → Z-99)"),
    HARGA_DESC("Harga Tertinggi"),
    HARGA_ASC("Harga Terendah"),
    NAMA_ASC("Nama Pelanggan (A-Z)"),
    TERBARU("Terbaru Diubah")
}

@Serializable
data class LapakFilterState(
    val query: String = "",
    val selectedJenisUsaha: Set<String> = emptySet(),
    val selectedStatusLapak: Set<String> = emptySet(),
    val selectedStatusPencairan: Set<String> = emptySet(),
    val minHarga: Long? = null,
    val maxHarga: Long? = null,
    val customFieldFilters: Map<String, String> = emptyMap(),
    val sortOption: LapakSortOption = LapakSortOption.NOMOR_ASC,
    val groupByClient: Boolean = false
) {
    val activeFilterCount: Int
        get() = selectedJenisUsaha.size +
            selectedStatusLapak.size +
            selectedStatusPencairan.size +
            (if (minHarga != null || maxHarga != null) 1 else 0) +
            customFieldFilters.count { it.value.isNotBlank() }
}

@Serializable
data class DraftLapakInput(
    val id: Long = 0,
    val nomorLapak: String = "",
    val jumlah: Int = 1,
    val hargaPerLapak: String = "",
    val statusLapak: String = "dipesan",
    val catatan: String = ""
)
@Serializable
data class DraftClientForm(
    val editingClientId: Long? = null,
    val nama: String = "",
    val kontak: String = "",
    val jenisUsaha: String = "",
    val catatan: String = "",
    val customFields: Map<String, String> = emptyMap(),
    val lapakInputs: List<DraftLapakInput> = listOf(DraftLapakInput()),
    val hargaDefault: Long = 500_000L,
    val pakaiKalkulatorOtomatis: Boolean = true,
    /** Field lama (kompatibilitas draft). Nomor lapak kini diisi manual via [lapakInputs]. */
    val jumlahLapak: Int = 1,
    val nomorPrefix: String = "A"
) {
    /** Nomor lapak yang diisi manual oleh pengguna (non-empty, uppercase, dedup). */
    val daftarNomorManual: List<String>
        get() = lapakInputs.map { it.nomorLapak.trim().uppercase() }
            .filter { it.isNotBlank() }
            .distinct()

    /** Jumlah lapak = total jumlah dari semua baris yang nomornya diisi. */
    val totalLapak: Int
        get() = lapakInputs.filter { it.nomorLapak.isNotBlank() }
            .sumOf { it.jumlah.coerceAtLeast(0) }
    /** Subtotal per baris (kalkulator otomatis) = jumlah × harga default. */
    val subtotalPerBaris: List<Long>
        get() = lapakInputs.map { it.jumlah.coerceAtLeast(0).toLong() * hargaDefault }
    /** Total otomatis = Σ (jumlah × harga default) untuk semua baris. */
    val totalOtomatis: Long get() = subtotalPerBaris.sum()
    /** Total manual = Σ (jumlah × hargaPerLapak yang ditulis per baris). */
    val totalManual: Long
        get() = lapakInputs.sumOf { row ->
            row.jumlah.coerceAtLeast(0).toLong() * (row.hargaPerLapak.toLongOrNull() ?: 0L)
        }

    /** Kompatibilitas: daftar nomor dari input manual. */
    val daftarNomorLapak: List<String> get() = daftarNomorManual
}

sealed interface SaveResult {
    data class Success(val id: Long = 0, val message: String = "Berhasil disimpan") : SaveResult
    data class Error(val message: String) : SaveResult
}

enum class ImportConflictMode(val label: String) {
    SKIP("Lewati duplikat"),
    UPDATE("Perbarui data lama"),
    ABORT("Batalkan semua bila ada konflik")
}

data class ImportRowReport(
    val rowNumber: Int,
    val nomorLapak: String,
    val status: String, // "Berhasil" | "Diperbarui" | "Dilewati" | "Gagal"
    val reason: String
)

data class ImportSummaryReport(
    val totalRows: Int,
    val successCount: Int,
    val updatedCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val details: List<ImportRowReport>
)
