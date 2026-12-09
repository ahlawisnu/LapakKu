package com.lapakku.app.domain.model

import com.lapakku.app.data.local.ClientEntity
import com.lapakku.app.data.local.LapakEntity
import com.lapakku.app.data.local.PencairanEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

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
    val totalUkuran: Double get() = lapakList.sumOf { it.ukuran ?: 0.0 }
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

/**
 * Satu lokasi lapak milik pelanggan, dengan kapasitasnya sendiri.
 * Disimpan sebagai JSON di ClientEntity.customFieldsJson (kunci "__lokasi").
 */
@Serializable
data class LokasiLapak(
    val nama: String = "",
    val kapasitas: Int = 0,
    val jumlahDipesan: Int = 0,
    val hargaPerLapak: Long = 0L
) {
    val sisaKapasitas: Int get() = (kapasitas - jumlahDipesan).coerceAtLeast(0)
}

private val lokasiJson = Json { ignoreUnknownKeys = true }

fun encodeLokasiList(list: List<LokasiLapak>): String = lokasiJson.encodeToString(list)

fun decodeLokasiList(raw: String?): List<LokasiLapak> = try {
    if (raw.isNullOrBlank()) emptyList() else lokasiJson.decodeFromString<List<LokasiLapak>>(raw)
} catch (e: Exception) {
    emptyList()
}

const val KEY_LOKASI = "__lokasi"

data class AppSettings(
    val hargaDefault: Long = 500_000L,
    val tema: String = "system"
)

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
    val filterUkuran: String = "ALL", // "ALL" | "ADA" | "TIDAK_ADA"
    val customFieldFilters: Map<String, String> = emptyMap(),
    val sortOption: LapakSortOption = LapakSortOption.NOMOR_ASC,
    val groupByClient: Boolean = false
) {
    val activeFilterCount: Int
        get() = selectedJenisUsaha.size +
            selectedStatusLapak.size +
            selectedStatusPencairan.size +
            (if (minHarga != null || maxHarga != null) 1 else 0) +
            (if (filterUkuran != "ALL") 1 else 0) +
            customFieldFilters.count { it.value.isNotBlank() }
}

@Serializable
data class DraftLapakInput(
    val id: Long = 0,
    val nomorLapak: String = "",
    val jumlah: Int = 1,
    val ukuran: String = "",
    val satuanUkuran: String = "m²",
    val hargaPerLapak: String = "",
    val statusLapak: String = "dipesan",
    val catatan: String = "",
    val lokasi: String = "" // nama lokasi; "" berarti lokasi default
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
    val lokasiInputs: List<LokasiLapak> = emptyList(),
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
