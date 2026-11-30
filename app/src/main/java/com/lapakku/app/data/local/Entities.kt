package com.lapakku.app.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import androidx.room.TypeConverter
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
@Entity(tableName = "clients")
data class ClientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nama: String,
    val kontak: String = "",
    val jenisUsaha: String,
    val catatan: String = "",
    val customFieldsJson: String = "{}",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "lapak",
    foreignKeys = [
        ForeignKey(
            entity = ClientEntity::class,
            parentColumns = ["id"],
            childColumns = ["clientId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["clientId"]),
        Index(value = ["nomorLapakNormalized"], unique = true)
    ]
)
data class LapakEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientId: Long,
    val nomorLapak: String,
    val nomorLapakNormalized: String,
    val ukuran: Double? = null,
    val satuanUkuran: String = "m²", // "m²" | "m" | "unit"
    val hargaPerLapak: Long,
    val statusLapak: String = "dipesan", // "dipesan" | "aktif" | "kosong" | "nonaktif"
    val catatan: String = "",
    val customFieldsJson: String = "{}",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "pencairan",
    foreignKeys = [
        ForeignKey(
            entity = ClientEntity::class,
            parentColumns = ["id"],
            childColumns = ["clientId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["clientId"])]
)
data class PencairanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientId: Long,
    val tanggal: Long,
    val nominal: Long,
    val metode: String = "Transfer",
    val catatan: String = ""
)

@Serializable
@Entity(tableName = "custom_field_defs")
data class CustomFieldDefEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val key: String,
    val tipe: String, // "TEXT" | "NUMBER" | "CURRENCY" | "DATE" | "SELECT" | "BOOLEAN"
    val options: String = "", // dipisahkan koma untuk SELECT, misal "Aktif,Pending,Selesai"
    val wajib: Boolean = false,
    val urutan: Int = 0,
    val tampilDiTabel: Boolean = true
)

data class ClientWithDetails(
    @Embedded val client: ClientEntity,
    @Relation(parentColumn = "id", entityColumn = "clientId")
    val lapakList: List<LapakEntity>,
    @Relation(parentColumn = "id", entityColumn = "clientId")
    val pencairanList: List<PencairanEntity>
)

class MapTypeConverter {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromMap(map: Map<String, String>): String = json.encodeToString(map)

    @TypeConverter
    fun toMap(value: String): Map<String, String> = try {
        if (value.isBlank()) emptyMap() else json.decodeFromString(value)
    } catch (e: Exception) {
        emptyMap()
    }
}
