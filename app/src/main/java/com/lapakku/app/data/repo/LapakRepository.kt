package com.lapakku.app.data.repo

import com.lapakku.app.data.local.ClientEntity
import com.lapakku.app.data.local.ClientWithDetails
import com.lapakku.app.data.local.CustomFieldDefEntity
import com.lapakku.app.data.local.LapakDao
import com.lapakku.app.data.local.LapakDatabase
import com.lapakku.app.data.local.LapakEntity
import com.lapakku.app.data.local.MapTypeConverter
import com.lapakku.app.data.local.PencairanEntity
import com.lapakku.app.domain.model.ClientSummary
import com.lapakku.app.domain.model.DraftLapakInput
import com.lapakku.app.domain.model.KEY_LOKASI
import com.lapakku.app.domain.model.LokasiLapak
import com.lapakku.app.domain.model.LapakRowItem
import com.lapakku.app.domain.model.encodeLokasiList
import com.lapakku.app.domain.model.SaveResult
import com.lapakku.app.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LapakRepository @Inject constructor(
    private val dao: LapakDao
) {
    private val mapConverter = MapTypeConverter()

    fun observeAllClientSummaries(): Flow<List<ClientSummary>> {
        return dao.observeAllClientsWithDetails().map { list ->
            list.map { it.toSummary() }
        }
    }

    fun observeClientSummary(clientId: Long): Flow<ClientSummary?> {
        return dao.observeClientWithDetails(clientId).map { it?.toSummary() }
    }

    fun observeAllLapakRows(): Flow<List<LapakRowItem>> {
        return observeAllClientSummaries().map { summaries ->
            summaries.flatMap { summary ->
                summary.lapakList.map { lapak ->
                    val mergedFields = summary.customFields + mapConverter.toMap(lapak.customFieldsJson)
                    LapakRowItem(
                        lapak = lapak,
                        clientSummary = summary,
                        customFields = mergedFields
                    )
                }
            }
        }
    }

    fun observeDistinctJenisUsaha(): Flow<List<String>> = dao.observeDistinctJenisUsaha()
    fun observeDistinctNomorLapak(): Flow<List<String>> = dao.observeDistinctNomorLapak()
    fun observeCustomFields(): Flow<List<CustomFieldDefEntity>> = dao.observeCustomFields()

    suspend fun getClientSummaryOnce(clientId: Long): ClientSummary? = withContext(Dispatchers.IO) {
        dao.getClientWithDetailsOnce(clientId)?.toSummary()
    }

    suspend fun saveClientWithLapak(
        editingClientId: Long?,
        nama: String,
        kontak: String,
        jenisUsaha: String,
        catatan: String,
        customFields: Map<String, String>,
        lapakInputs: List<DraftLapakInput>,
        lokasiInputs: List<LokasiLapak> = emptyList(),
        hargaDefault: Long = 0L,
        pakaiKalkulatorOtomatis: Boolean = false
    ): SaveResult = withContext(Dispatchers.IO) {
        try {
            val cleanNama = nama.trim()
            val cleanJenis = jenisUsaha.trim()
            if (cleanNama.isEmpty()) return@withContext SaveResult.Error("Nama pelanggan wajib diisi.")
            if (cleanJenis.isEmpty()) return@withContext SaveResult.Error("Jenis usaha wajib diisi.")
            if (lapakInputs.isEmpty()) return@withContext SaveResult.Error("Minimal harus ada 1 lapak.")

            // Validasi duplikat internal & keunikan global nomor lapak
            val seenNormalized = mutableSetOf<String>()
            val preparedLapak = mutableListOf<LapakEntity>()
            val now = System.currentTimeMillis()

            for ((idx, input) in lapakInputs.withIndex()) {
                val rawNomor = input.nomorLapak.trim()
                if (rawNomor.isEmpty()) {
                    return@withContext SaveResult.Error("Nomor lapak ke-${idx + 1} wajib diisi.")
                }
                val norm = Formatters.normalizeNomor(rawNomor)
                if (norm.isEmpty()) {
                    return@withContext SaveResult.Error("Nomor lapak \"$rawNomor\" tidak valid.")
                }
                if (!seenNormalized.add(norm)) {
                    return@withContext SaveResult.Error("Nomor lapak \"$rawNomor\" duplikat dalam form pelanggan ini.")
                }

                val existing = dao.findLapakByNormalizedNomor(norm)
                if (existing != null && existing.id != input.id) {
                    val owner = dao.findClientById(existing.clientId)
                    val ownerName = owner?.nama ?: "Pelanggan lain"
                    return@withContext SaveResult.Error(
                        "Nomor lapak \"${existing.nomorLapak}\" sudah digunakan oleh pelanggan \"$ownerName\"."
                    )
                }

                // Harga per entri SUDAH dihitung di submit(): jumlah × harga satuan.
                // Pakai nilai itu apa adanya — jangan ditimpa hargaDefault (penyebab bug jumlah hilang).
                val qty = input.jumlah.coerceAtLeast(1)
                val harga = input.hargaPerLapak.filter { it.isDigit() }.toLongOrNull()
                    ?: (if (pakaiKalkulatorOtomatis) hargaDefault * qty else 0L)
                val ukuran = input.ukuran.replace(',', '.').toDoubleOrNull()

                preparedLapak.add(
                    LapakEntity(
                        id = input.id,
                        clientId = editingClientId ?: 0L,
                        nomorLapak = rawNomor,
                        nomorLapakNormalized = norm,
                        ukuran = ukuran,
                        satuanUkuran = input.satuanUkuran.ifBlank { "m²" },
                        hargaPerLapak = harga,
                        statusLapak = input.statusLapak.ifBlank { "dipesan" },
                        catatan = input.catatan.trim(),
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }

            // Simpan metadata lokasi ke customFields JSON (kunci khusus) — tanpa mengubah skema Room.
            val fieldsWithLokasi = if (lokasiInputs.isEmpty()) {
                customFields
            } else {
                customFields + (KEY_LOKASI to encodeLokasiList(
                    lokasiInputs.map { loc ->
                        val dipesanDiLokasi = lapakInputs.count { it.lokasi == loc.nama }
                        loc.copy(
                            jumlahDipesan = dipesanDiLokasi,
                            hargaPerLapak = if (pakaiKalkulatorOtomatis && hargaDefault > 0L) hargaDefault else loc.hargaPerLapak
                        )
                    }
                ))
            }
            val customJson = mapConverter.fromMap(fieldsWithLokasi)
            val savedClientId = if (editingClientId == null) {
                val newId = dao.insertClient(
                    ClientEntity(
                        nama = cleanNama,
                        kontak = kontak.trim(),
                        jenisUsaha = cleanJenis,
                        catatan = catatan.trim(),
                        customFieldsJson = customJson,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                preparedLapak.forEach { lapak ->
                    dao.insertLapak(lapak.copy(id = 0L, clientId = newId))
                }
                newId
            } else {
                val existingClient = dao.findClientById(editingClientId)
                    ?: return@withContext SaveResult.Error("Data pelanggan tidak ditemukan.")
                dao.updateClient(
                    existingClient.copy(
                        nama = cleanNama,
                        kontak = kontak.trim(),
                        jenisUsaha = cleanJenis,
                        catatan = catatan.trim(),
                        customFieldsJson = customJson,
                        updatedAt = now
                    )
                )
                // Sinkronisasi daftar lapak pelanggan
                val oldLapakList = dao.getClientWithDetailsOnce(editingClientId)?.lapakList.orEmpty()
                val keepIds = preparedLapak.map { it.id }.filter { it > 0L }.toSet()
                oldLapakList.filter { it.id !in keepIds }.forEach { dao.deleteLapakById(it.id) }

                preparedLapak.forEach { lapak ->
                    if (lapak.id > 0L) {
                        dao.updateLapak(lapak.copy(clientId = editingClientId, updatedAt = now))
                    } else {
                        dao.insertLapak(lapak.copy(id = 0L, clientId = editingClientId))
                    }
                }
                editingClientId
            }

            SaveResult.Success(savedClientId, "Data pelanggan & lapak berhasil disimpan.")
        } catch (e: Exception) {
            SaveResult.Error("Gagal menyimpan data: ${e.localizedMessage ?: "Kesalahan tidak diketahui"}")
        }
    }

    suspend fun deleteClientWithUndoSnapshot(clientId: Long): ClientWithDetails? = withContext(Dispatchers.IO) {
        val snapshot = dao.getClientWithDetailsOnce(clientId)
        if (snapshot != null) {
            dao.deleteClientById(clientId)
        }
        snapshot
    }

    suspend fun restoreDeletedClient(snapshot: ClientWithDetails) = withContext(Dispatchers.IO) {
        dao.insertClient(snapshot.client)
        snapshot.lapakList.forEach { dao.insertLapak(it) }
        snapshot.pencairanList.forEach { dao.insertPencairan(it) }
    }

    suspend fun updateSingleLapak(
        lapak: LapakEntity,
        newNomor: String,
        newUkuran: Double?,
        newSatuan: String,
        newHarga: Long,
        newStatus: String,
        newCatatan: String
    ): SaveResult = withContext(Dispatchers.IO) {
        val rawNomor = newNomor.trim()
        if (rawNomor.isEmpty()) return@withContext SaveResult.Error("Nomor lapak wajib diisi.")
        val norm = Formatters.normalizeNomor(rawNomor)
        val existing = dao.findLapakByNormalizedNomor(norm)
        if (existing != null && existing.id != lapak.id) {
            val owner = dao.findClientById(existing.clientId)?.nama ?: "Pelanggan lain"
            return@withContext SaveResult.Error("Nomor lapak \"${existing.nomorLapak}\" bentrok dengan milik \"$owner\".")
        }
        dao.updateLapak(
            lapak.copy(
                nomorLapak = rawNomor,
                nomorLapakNormalized = norm,
                ukuran = newUkuran,
                satuanUkuran = newSatuan,
                hargaPerLapak = newHarga,
                statusLapak = newStatus,
                catatan = newCatatan.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
        SaveResult.Success(lapak.id, "Lapak $rawNomor diperbarui.")
    }

    suspend fun deleteLapak(lapakId: Long) = withContext(Dispatchers.IO) {
        dao.deleteLapakById(lapakId)
    }

    suspend fun bulkDeleteLapak(ids: List<Long>) = withContext(Dispatchers.IO) {
        if (ids.isNotEmpty()) dao.deleteLapakByIds(ids)
    }

    suspend fun bulkUpdateStatusLapak(ids: List<Long>, newStatus: String) = withContext(Dispatchers.IO) {
        if (ids.isNotEmpty()) dao.updateStatusLapakByIds(ids, newStatus)
    }

    suspend fun savePencairan(
        id: Long = 0L,
        clientId: Long,
        tanggal: Long,
        nominal: Long,
        metode: String,
        catatan: String
    ): SaveResult = withContext(Dispatchers.IO) {
        if (nominal <= 0L) return@withContext SaveResult.Error("Nominal pencairan harus lebih dari Rp 0.")
        val entity = PencairanEntity(
            id = id,
            clientId = clientId,
            tanggal = tanggal,
            nominal = nominal,
            metode = metode.trim().ifBlank { "Transfer" },
            catatan = catatan.trim()
        )
        if (id == 0L) dao.insertPencairan(entity) else dao.updatePencairan(entity)
        SaveResult.Success(message = "Pencairan ${Formatters.formatRupiah(nominal)} dicatat.")
    }

    suspend fun deletePencairan(id: Long) = withContext(Dispatchers.IO) {
        dao.deletePencairanById(id)
    }

    // Custom Field CRUD
    suspend fun saveCustomField(field: CustomFieldDefEntity): SaveResult = withContext(Dispatchers.IO) {
        if (field.label.isBlank()) return@withContext SaveResult.Error("Label field wajib diisi.")
        val cleanKey = field.key.trim().ifBlank {
            field.label.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_")
        }
        dao.insertCustomField(field.copy(label = field.label.trim(), key = cleanKey))
        SaveResult.Success(message = "Custom field disimpan.")
    }

    suspend fun deleteCustomField(field: CustomFieldDefEntity) = withContext(Dispatchers.IO) {
        dao.deleteCustomField(field)
    }

    suspend fun swapCustomFieldOrder(first: CustomFieldDefEntity, second: CustomFieldDefEntity) =
        withContext(Dispatchers.IO) {
            dao.updateCustomField(first.copy(urutan = second.urutan))
            dao.updateCustomField(second.copy(urutan = first.urutan))
        }

    suspend fun resetAllData(reseedSample: Boolean) = withContext(Dispatchers.IO) {
        dao.clearAllClients()
        dao.clearAllCustomFields()
        if (reseedSample) {
            LapakDatabase.seedInitialData(dao)
        }
    }

    private fun ClientWithDetails.toSummary(): ClientSummary {
        return ClientSummary(
            client = client,
            lapakList = lapakList,
            pencairanList = pencairanList,
            customFields = mapConverter.toMap(client.customFieldsJson)
        )
    }
}
