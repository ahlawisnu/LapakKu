package com.lapakku.app.data.repo

import android.content.Context
import android.net.Uri
import com.lapakku.app.data.local.ClientEntity
import com.lapakku.app.data.local.CustomFieldDefEntity
import com.lapakku.app.data.local.LapakDao
import com.lapakku.app.data.local.LapakEntity
import com.lapakku.app.data.local.MapTypeConverter
import com.lapakku.app.data.local.PencairanEntity
import com.lapakku.app.domain.model.ImportConflictMode
import com.lapakku.app.domain.model.ImportRowReport
import com.lapakku.app.domain.model.ImportSummaryReport
import com.lapakku.app.domain.model.LapakRowItem
import com.lapakku.app.util.CsvUtils
import com.lapakku.app.util.Formatters
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class FullBackupSnapshot(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val clients: List<ClientEntity>,
    val lapak: List<LapakEntity>,
    val pencairan: List<PencairanEntity>,
    val customFields: List<CustomFieldDefEntity>
)

@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: LapakDao
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }
    private val mapConverter = MapTypeConverter()

    /**
     * Export CSV satu baris per lapak (hanya baris dari hasil filter yang aktif).
     */
    suspend fun exportFilteredLapakCsv(uri: Uri, rows: List<LapakRowItem>): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val customDefs = dao.getCustomFieldsOnce()
                val baseHeaders = listOf(
                    "nomor_lapak",
                    "nama_pelanggan",
                    "kontak",
                    "jenis_usaha",
                    "ukuran",
                    "satuan_ukuran",
                    "harga_per_lapak",
                    "status_lapak",
                    "status_pencairan",
                    "sudah_dicairkan",
                    "sisa_tagihan",
                    "catatan_lapak"
                )
                val headers = baseHeaders + customDefs.map { "cf_${it.key}" }
                val csvRows = rows.map { item ->
                    val baseCols = listOf(
                        item.nomorLapak,
                        item.namaPemilik,
                        item.kontakPemilik,
                        item.jenisUsaha,
                        item.lapak.ukuran?.toString() ?: "",
                        item.lapak.satuanUkuran,
                        item.harga.toString(),
                        item.statusLapak,
                        item.statusPencairan.label,
                        item.clientSummary.sudahDicairkan.toString(),
                        item.clientSummary.sisaTagihan.toString(),
                        item.lapak.catatan
                    )
                    val cfCols = customDefs.map { def -> item.customFields[def.key].orEmpty() }
                    baseCols + cfCols
                }
                val csvContent = CsvUtils.toCsv(headers, csvRows)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csvContent.toByteArray(Charsets.UTF_8))
                } ?: error("Tidak dapat membuka stream tujuan.")
                rows.size
            }
        }

    suspend fun exportCsvTemplate(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val headers = listOf(
                "nomor_lapak",
                "nama_pelanggan",
                "kontak",
                "jenis_usaha",
                "ukuran",
                "satuan_ukuran",
                "harga_per_lapak",
                "status_lapak",
                "catatan_lapak"
            )
            val sampleRows = listOf(
                listOf("D-01", "Toko Kelontong Maju", "081200001111", "Sembako", "12", "m²", "500000", "dipesan", "Dekat parkir"),
                listOf("D-02", "Toko Kelontong Maju", "081200001111", "Sembako", "12", "m²", "500000", "aktif", "")
            )
            val csv = CsvUtils.toCsv(headers, sampleRows)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(csv.toByteArray(Charsets.UTF_8))
            } ?: error("Gagal menulis template CSV.")
        }
    }

    suspend fun exportFullJson(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val snapshot = FullBackupSnapshot(
                clients = dao.getAllClientsOnce(),
                lapak = dao.getAllLapakOnce(),
                pencairan = dao.getAllPencairanOnce(),
                customFields = dao.getCustomFieldsOnce()
            )
            val payload = json.encodeToString(snapshot)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
            } ?: error("Tidak dapat membuka file JSON tujuan.")
        }
    }

    suspend fun exportFullZip(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val clients = dao.getAllClientsOnce()
            val lapak = dao.getAllLapakOnce()
            val pencairan = dao.getAllPencairanOnce()
            val customFields = dao.getCustomFieldsOnce()
            val snapshot = FullBackupSnapshot(
                clients = clients,
                lapak = lapak,
                pencairan = pencairan,
                customFields = customFields
            )

            val clientMap = clients.associateBy { it.id }

            val clientsCsv = CsvUtils.toCsv(
                listOf("id", "nama", "kontak", "jenis_usaha", "catatan", "custom_fields_json"),
                clients.map { listOf(it.id.toString(), it.nama, it.kontak, it.jenisUsaha, it.catatan, it.customFieldsJson) }
            )
            val lapakCsv = CsvUtils.toCsv(
                listOf("id", "client_id", "nama_pelanggan", "nomor_lapak", "ukuran", "satuan_ukuran", "harga_per_lapak", "status_lapak", "catatan"),
                lapak.map {
                    listOf(
                        it.id.toString(),
                        it.clientId.toString(),
                        clientMap[it.clientId]?.nama.orEmpty(),
                        it.nomorLapak,
                        it.ukuran?.toString().orEmpty(),
                        it.satuanUkuran,
                        it.hargaPerLapak.toString(),
                        it.statusLapak,
                        it.catatan
                    )
                }
            )
            val payoutsCsv = CsvUtils.toCsv(
                listOf("id", "client_id", "nama_pelanggan", "tanggal", "nominal", "metode", "catatan"),
                pencairan.map {
                    listOf(
                        it.id.toString(),
                        it.clientId.toString(),
                        clientMap[it.clientId]?.nama.orEmpty(),
                        Formatters.formatDate(it.tanggal),
                        it.nominal.toString(),
                        it.metode,
                        it.catatan
                    )
                }
            )
            val readmeTxt = """
                ARSIP BACKUP LAPAKKU
                Tanggal Export: ${Formatters.formatDate(System.currentTimeMillis())}
                Total Pelanggan: ${clients.size}
                Total Lapak: ${lapak.size}
                Total Transaksi Pencairan: ${pencairan.size}
                
                Isi Arsip:
                - data.json   : Snapshot penuh database (digunakan untuk Restore ZIP)
                - schema.json : Definisi custom field
                - clients.csv : Daftar pelanggan
                - lapak.csv   : Daftar seluruh lapak
                - payouts.csv : Riwayat pencairan dana
            """.trimIndent()

            context.contentResolver.openOutputStream(uri)?.use { out ->
                ZipOutputStream(out).use { zip ->
                    fun addEntry(name: String, content: String) {
                        zip.putNextEntry(ZipEntry(name))
                        zip.write(content.toByteArray(Charsets.UTF_8))
                        zip.closeEntry()
                    }
                    addEntry("data.json", json.encodeToString(snapshot))
                    addEntry("schema.json", json.encodeToString(customFields))
                    addEntry("clients.csv", clientsCsv)
                    addEntry("lapak.csv", lapakCsv)
                    addEntry("payouts.csv", payoutsCsv)
                    addEntry("README.txt", readmeTxt)
                }
            } ?: error("Tidak dapat menulis file ZIP.")
        }
    }

    suspend fun restoreFromZip(uri: Uri): Result<FullBackupSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Gagal membaca file ZIP.")
            var dataJsonStr: String? = null
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.endsWith("data.json", ignoreCase = true)) {
                        dataJsonStr = zis.readBytes().toString(Charsets.UTF_8)
                        break
                    }
                    entry = zis.nextEntry
                }
            }
            val rawJson = dataJsonStr ?: error("File data.json tidak ditemukan di dalam arsip ZIP.")
            val snapshot = json.decodeFromString<FullBackupSnapshot>(rawJson)
            dao.restoreFullSnapshot(
                clients = snapshot.clients,
                lapak = snapshot.lapak,
                pencairan = snapshot.pencairan,
                customFields = snapshot.customFields
            )
            snapshot
        }
    }

    suspend fun readUriText(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Gagal membaca isi file.")
        }
    }

    /**
     * Eksekusi import baris terpetakan (dari CSV atau JSON array).
     * columnMapping: Map<StandardFieldKey, ColumnIndex>
     */
    suspend fun executeMappedImport(
        dataRows: List<List<String>>,
        columnMapping: Map<String, Int>,
        conflictMode: ImportConflictMode
    ): ImportSummaryReport = withContext(Dispatchers.IO) {
        val reports = mutableListOf<ImportRowReport>()
        var successCount = 0
        var updatedCount = 0
        var skippedCount = 0
        var failedCount = 0

        data class PreparedImportRow(
            val rowNum: Int,
            val nomorLapak: String,
            val normalizedNomor: String,
            val namaPelanggan: String,
            val kontak: String,
            val jenisUsaha: String,
            val ukuran: Double?,
            val satuan: String,
            val harga: Long,
            val statusLapak: String,
            val catatan: String,
            val isDuplicate: Boolean,
            val existingLapak: LapakEntity?
        )

        val prepared = mutableListOf<PreparedImportRow>()
        val seenInBatch = mutableSetOf<String>()

        for ((index, row) in dataRows.withIndex()) {
            val rowNum = index + 2 // baris 1 adalah header
            fun cell(key: String): String {
                val colIdx = columnMapping[key] ?: return ""
                return row.getOrNull(colIdx)?.trim().orEmpty()
            }

            val nomor = cell("nomor_lapak")
            val nama = cell("nama_pelanggan")
            val jenis = cell("jenis_usaha").ifBlank { "Umum" }
            val kontak = cell("kontak")
            val ukuran = cell("ukuran").replace(',', '.').toDoubleOrNull()
            val satuan = cell("satuan_ukuran").ifBlank { "m²" }
            val harga = cell("harga_per_lapak").filter { it.isDigit() }.toLongOrNull() ?: 0L
            val rawStatus = cell("status_lapak").lowercase()
            val status = if (rawStatus in listOf("dipesan", "aktif", "kosong", "nonaktif")) rawStatus else "dipesan"
            val catatan = cell("catatan_lapak")

            if (nomor.isBlank() || nama.isBlank()) {
                failedCount++
                reports.add(
                    ImportRowReport(
                        rowNumber = rowNum,
                        nomorLapak = nomor.ifBlank { "-" },
                        status = "Gagal",
                        reason = "Nomor lapak atau nama pelanggan kosong."
                    )
                )
                continue
            }

            val norm = Formatters.normalizeNomor(nomor)
            if (!seenInBatch.add(norm)) {
                if (conflictMode == ImportConflictMode.ABORT) {
                    return@withContext ImportSummaryReport(
                        totalRows = dataRows.size,
                        successCount = 0,
                        updatedCount = 0,
                        skippedCount = 0,
                        failedCount = 1,
                        details = listOf(
                            ImportRowReport(rowNum, nomor, "Dibatalkan", "Duplikat nomor lapak \"$nomor\" di dalam file import.")
                        )
                    )
                }
                skippedCount++
                reports.add(ImportRowReport(rowNum, nomor, "Dilewati", "Duplikat nomor lapak di dalam file yang sama."))
                continue
            }

            val existing = dao.findLapakByNormalizedNomor(norm)
            if (existing != null && conflictMode == ImportConflictMode.ABORT) {
                return@withContext ImportSummaryReport(
                    totalRows = dataRows.size,
                    successCount = 0,
                    updatedCount = 0,
                    skippedCount = 0,
                    failedCount = 1,
                    details = listOf(
                        ImportRowReport(rowNum, nomor, "Dibatalkan", "Konflik nomor lapak \"${existing.nomorLapak}\" sudah ada di database.")
                    )
                )
            }

            prepared.add(
                PreparedImportRow(
                    rowNum = rowNum,
                    nomorLapak = nomor,
                    normalizedNomor = norm,
                    namaPelanggan = nama,
                    kontak = kontak,
                    jenisUsaha = jenis,
                    ukuran = ukuran,
                    satuan = satuan,
                    harga = harga,
                    statusLapak = status,
                    catatan = catatan,
                    isDuplicate = existing != null,
                    existingLapak = existing
                )
            )
        }

        // Cache pelanggan berdasarkan nama lowercase agar 1 pelanggan dengan banyak baris digabung otomatis
        val existingClients = dao.getAllClientsOnce().associateBy { it.nama.trim().lowercase() }.toMutableMap()
        val now = System.currentTimeMillis()

        for (item in prepared) {
            if (item.isDuplicate) {
                when (conflictMode) {
                    ImportConflictMode.SKIP -> {
                        skippedCount++
                        reports.add(
                            ImportRowReport(
                                rowNumber = item.rowNum,
                                nomorLapak = item.nomorLapak,
                                status = "Dilewati",
                                reason = "Nomor lapak \"${item.existingLapak?.nomorLapak}\" sudah terdaftar."
                            )
                        )
                    }
                    ImportConflictMode.UPDATE -> {
                        val old = item.existingLapak!!
                        dao.updateLapak(
                            old.copy(
                                ukuran = item.ukuran,
                                satuanUkuran = item.satuan,
                                hargaPerLapak = item.harga,
                                statusLapak = item.statusLapak,
                                catatan = item.catatan,
                                updatedAt = now
                            )
                        )
                        updatedCount++
                        reports.add(
                            ImportRowReport(
                                rowNumber = item.rowNum,
                                nomorLapak = item.nomorLapak,
                                status = "Diperbarui",
                                reason = "Data lapak lama berhasil diperbarui."
                            )
                        )
                    }
                    ImportConflictMode.ABORT -> Unit
                }
            } else {
                val clientKey = item.namaPelanggan.lowercase()
                val client = existingClients[clientKey] ?: run {
                    val newId = dao.insertClient(
                        ClientEntity(
                            nama = item.namaPelanggan,
                            kontak = item.kontak,
                            jenisUsaha = item.jenisUsaha,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                    val created = ClientEntity(
                        id = newId,
                        nama = item.namaPelanggan,
                        kontak = item.kontak,
                        jenisUsaha = item.jenisUsaha,
                        createdAt = now,
                        updatedAt = now
                    )
                    existingClients[clientKey] = created
                    created
                }

                dao.insertLapak(
                    LapakEntity(
                        clientId = client.id,
                        nomorLapak = item.nomorLapak,
                        nomorLapakNormalized = item.normalizedNomor,
                        ukuran = item.ukuran,
                        satuanUkuran = item.satuan,
                        hargaPerLapak = item.harga,
                        statusLapak = item.statusLapak,
                        catatan = item.catatan,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                successCount++
                reports.add(
                    ImportRowReport(
                        rowNumber = item.rowNum,
                        nomorLapak = item.nomorLapak,
                        status = "Berhasil",
                        reason = "Ditambahkan ke ${client.nama}."
                    )
                )
            }
        }

        ImportSummaryReport(
            totalRows = dataRows.size,
            successCount = successCount,
            updatedCount = updatedCount,
            skippedCount = skippedCount,
            failedCount = failedCount,
            details = reports
        )
    }
}
