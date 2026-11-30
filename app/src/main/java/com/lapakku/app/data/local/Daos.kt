package com.lapakku.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LapakDao {

    @Transaction
    @Query("SELECT * FROM clients ORDER BY updatedAt DESC")
    fun observeAllClientsWithDetails(): Flow<List<ClientWithDetails>>

    @Transaction
    @Query("SELECT * FROM clients WHERE id = :clientId")
    fun observeClientWithDetails(clientId: Long): Flow<ClientWithDetails?>

    @Transaction
    @Query("SELECT * FROM clients WHERE id = :clientId")
    suspend fun getClientWithDetailsOnce(clientId: Long): ClientWithDetails?

    @Query("SELECT * FROM clients")
    suspend fun getAllClientsOnce(): List<ClientEntity>

    @Query("SELECT * FROM lapak")
    suspend fun getAllLapakOnce(): List<LapakEntity>

    @Query("SELECT * FROM pencairan")
    suspend fun getAllPencairanOnce(): List<PencairanEntity>

    @Query("SELECT * FROM lapak WHERE nomorLapakNormalized = :normalized LIMIT 1")
    suspend fun findLapakByNormalizedNomor(normalized: String): LapakEntity?

    @Query("SELECT * FROM clients WHERE id = :clientId LIMIT 1")
    suspend fun findClientById(clientId: Long): ClientEntity?

    @Query("SELECT DISTINCT jenisUsaha FROM clients WHERE jenisUsaha != '' ORDER BY jenisUsaha ASC")
    fun observeDistinctJenisUsaha(): Flow<List<String>>

    @Query("SELECT DISTINCT nomorLapak FROM lapak ORDER BY nomorLapak ASC")
    fun observeDistinctNomorLapak(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertClient(client: ClientEntity): Long

    @Update
    suspend fun updateClient(client: ClientEntity)

    @Delete
    suspend fun deleteClient(client: ClientEntity)

    @Query("DELETE FROM clients WHERE id = :clientId")
    suspend fun deleteClientById(clientId: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLapak(lapak: LapakEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLapakList(lapakList: List<LapakEntity>)

    @Update
    suspend fun updateLapak(lapak: LapakEntity)

    @Query("DELETE FROM lapak WHERE id = :lapakId")
    suspend fun deleteLapakById(lapakId: Long)

    @Query("DELETE FROM lapak WHERE id IN (:ids)")
    suspend fun deleteLapakByIds(ids: List<Long>)

    @Query("UPDATE lapak SET statusLapak = :newStatus, updatedAt = :now WHERE id IN (:ids)")
    suspend fun updateStatusLapakByIds(ids: List<Long>, newStatus: String, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM lapak WHERE clientId = :clientId")
    suspend fun deleteLapakByClientId(clientId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPencairan(pencairan: PencairanEntity): Long

    @Update
    suspend fun updatePencairan(pencairan: PencairanEntity)

    @Query("DELETE FROM pencairan WHERE id = :id")
    suspend fun deletePencairanById(id: Long)

    // Custom Fields
    @Query("SELECT * FROM custom_field_defs ORDER BY urutan ASC, id ASC")
    fun observeCustomFields(): Flow<List<CustomFieldDefEntity>>

    @Query("SELECT * FROM custom_field_defs ORDER BY urutan ASC, id ASC")
    suspend fun getCustomFieldsOnce(): List<CustomFieldDefEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomField(field: CustomFieldDefEntity): Long

    @Update
    suspend fun updateCustomField(field: CustomFieldDefEntity)

    @Delete
    suspend fun deleteCustomField(field: CustomFieldDefEntity)

    @Query("DELETE FROM clients")
    suspend fun clearAllClients()

    @Query("DELETE FROM custom_field_defs")
    suspend fun clearAllCustomFields()

    @Transaction
    suspend fun restoreFullSnapshot(
        clients: List<ClientEntity>,
        lapak: List<LapakEntity>,
        pencairan: List<PencairanEntity>,
        customFields: List<CustomFieldDefEntity>
    ) {
        clearAllClients()
        clearAllCustomFields()
        customFields.forEach { insertCustomField(it) }
        clients.forEach { insertClient(it) }
        lapak.forEach { insertLapak(it) }
        pencairan.forEach { insertPencairan(it) }
    }
}
