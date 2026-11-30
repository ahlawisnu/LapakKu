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

data class AppSettings(
    val kapasitasLapak: Int = 50,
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
    val ukuran: String = "",
    val satuanUkuran: String = "m²",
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
    val lapakInputs: List<DraftLapakInput> = listOf(DraftLapakInput())
)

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
