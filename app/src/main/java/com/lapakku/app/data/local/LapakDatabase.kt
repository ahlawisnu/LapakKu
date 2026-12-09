package com.lapakku.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.lapakku.app.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        ClientEntity::class,
        LapakEntity::class,
        PencairanEntity::class,
        CustomFieldDefEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(MapTypeConverter::class)
abstract class LapakDatabase : RoomDatabase() {
    abstract fun lapakDao(): LapakDao

    companion object {
        fun build(context: Context): LapakDatabase {
            val instance = Room.databaseBuilder(
                context.applicationContext,
                LapakDatabase::class.java,
                "lapakku_database.db"
            )
                // v1 -> v2: hapus kolom ukuran & satuan_ukuran (data lapak tetap dipertahankan).
                .addMigrations(object : androidx.room.migration.Migration(1, 2) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        // DROP COLUMN hanya didukung SQLite >= 3.35.
                        // Gunakan rebuild tabel agar kompatibel dengan semua versi SQLite.
                        db.execSQL("CREATE TABLE IF NOT EXISTS `lapak_new` (\n" +
                            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, \n" +
                            "`clientId` INTEGER NOT NULL, \n" +
                            "`nomorLapak` TEXT NOT NULL, \n" +
                            "`nomorLapakNormalized` TEXT NOT NULL, \n" +
                            "`hargaPerLapak` INTEGER NOT NULL, \n" +
                            "`statusLapak` TEXT NOT NULL DEFAULT 'dipesan', \n" +
                            "`catatan` TEXT NOT NULL DEFAULT '', \n" +
                            "`customFieldsJson` TEXT NOT NULL DEFAULT '{}', \n" +
                            "`createdAt` INTEGER NOT NULL, \n" +
                            "`updatedAt` INTEGER NOT NULL, \n" +
                            "FOREIGN KEY(`clientId`) REFERENCES `clients`(`id`) ON DELETE CASCADE)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_lapak_nomorLapakNormalized` ON `lapak_new` (`nomorLapakNormalized`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lapak_clientId` ON `lapak_new` (`clientId`)")
                        db.execSQL("INSERT INTO `lapak_new` (`id`,`clientId`,`nomorLapak`,`nomorLapakNormalized`,`hargaPerLapak`,`statusLapak`,`catatan`,`customFieldsJson`,`createdAt`,`updatedAt`) " +
                            "SELECT `id`,`clientId`,`nomorLapak`,`nomorLapakNormalized`,`hargaPerLapak`,`statusLapak`,`catatan`,`customFieldsJson`,`createdAt`,`updatedAt` FROM `lapak`")
                        db.execSQL("DROP TABLE `lapak`")
                        db.execSQL("ALTER TABLE `lapak_new` RENAME TO `lapak`")
                    }
                })
                .fallbackToDestructiveMigration()
                .build()
            // Seed setelah database benar-benar terbangun (instance valid),
            // bukan di callback onCreate yang berisiko race condition.
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    seedInitialData(instance.lapakDao())
                } catch (e: Exception) {
                    android.util.Log.e("LapakKu", "Seed gagal: ${'$'}{e.message}", e)
                }
            }
            return instance
        }

        suspend fun seedInitialData(dao: LapakDao) {
            if (dao.getAllClientsOnce().isNotEmpty()) return

            val now = System.currentTimeMillis()
            val dayMs = 86_400_000L

            // 2 Custom Field Contoh
            dao.insertCustomField(
                CustomFieldDefEntity(
                    label = "Status Kontrak",
                    key = "status_kontrak",
                    tipe = "SELECT",
                    options = "Ditandatangani,Menunggu TTD,Perpanjangan",
                    wajib = false,
                    urutan = 0,
                    tampilDiTabel = true
                )
            )
            dao.insertCustomField(
                CustomFieldDefEntity(
                    label = "Nomor KTP",
                    key = "nomor_ktp",
                    tipe = "TEXT",
                    options = "",
                    wajib = false,
                    urutan = 1,
                    tampilDiTabel = false
                )
            )

            // Pelanggan 1: Kuliner (3 Lapak, Sebagian Dicairkan)
            val c1 = dao.insertClient(
                ClientEntity(
                    nama = "Warung Makan Bu Sari",
                    kontak = "0812-3456-7890",
                    jenisUsaha = "Kuliner",
                    catatan = "Lapak pojok dekat pintu masuk utama",
                    customFieldsJson = """{"status_kontrak":"Ditandatangani","nomor_ktp":"3201014506800001"}""",
                    createdAt = now - 5 * dayMs,
                    updatedAt = now - 1 * dayMs
                )
            )
            dao.insertLapakList(
                listOf(
                    LapakEntity(
                        clientId = c1,
                        nomorLapak = "A-01",
                        nomorLapakNormalized = Formatters.normalizeNomor("A-01"),
                        hargaPerLapak = 500_000L,
                        statusLapak = "aktif",
                        catatan = "Area dapur",
                        createdAt = now - 5 * dayMs,
                        updatedAt = now - 5 * dayMs
                    ),
                    LapakEntity(
                        clientId = c1,
                        nomorLapak = "A-02",
                        nomorLapakNormalized = Formatters.normalizeNomor("A-02"),
                        hargaPerLapak = 500_000L,
                        statusLapak = "aktif",
                        catatan = "Area makan",
                        createdAt = now - 5 * dayMs,
                        updatedAt = now - 5 * dayMs
                    ),
                    LapakEntity(
                        clientId = c1,
                        nomorLapak = "A-10",
                        nomorLapakNormalized = Formatters.normalizeNomor("A-10"),
                        hargaPerLapak = 500_000L,
                        statusLapak = "dipesan",
                        catatan = "Tambahan gudang",
                        createdAt = now - 4 * dayMs,
                        updatedAt = now - 4 * dayMs
                    )
                )
            )
            // Total 1.500.000, dicairkan 500.000 -> Status Sebagian, Sisa 1.000.000
            dao.insertPencairan(
                PencairanEntity(
                    clientId = c1,
                    tanggal = now - 2 * dayMs,
                    nominal = 500_000L,
                    metode = "Transfer BCA",
                    catatan = "Termin 1"
                )
            )

            // Pelanggan 2: Fashion (2 Lapak, Lunas)
            val c2 = dao.insertClient(
                ClientEntity(
                    nama = "Butik Anggun Jaya",
                    kontak = "0857-9988-1122",
                    jenisUsaha = "Fashion",
                    catatan = "Menjual gamis & hijab",
                    customFieldsJson = """{"status_kontrak":"Ditandatangani","nomor_ktp":"3273051209900004"}""",
                    createdAt = now - 3 * dayMs,
                    updatedAt = now - 3 * dayMs
                )
            )
            dao.insertLapakList(
                listOf(
                    LapakEntity(
                        clientId = c2,
                        nomorLapak = "B-2",
                        nomorLapakNormalized = Formatters.normalizeNomor("B-2"),
                        hargaPerLapak = 750_000L,
                        statusLapak = "aktif",
                        createdAt = now - 3 * dayMs,
                        updatedAt = now - 3 * dayMs
                    ),
                    LapakEntity(
                        clientId = c2,
                        nomorLapak = "B-10",
                        nomorLapakNormalized = Formatters.normalizeNomor("B-10"),
                        hargaPerLapak = 750_000L,
                        statusLapak = "aktif",
                        createdAt = now - 3 * dayMs,
                        updatedAt = now - 3 * dayMs
                    )
                )
            )
            dao.insertPencairan(
                PencairanEntity(
                    clientId = c2,
                    tanggal = now - 3 * dayMs,
                    nominal = 1_500_000L,
                    metode = "Tunai",
                    catatan = "Lunas di muka"
                )
            )

            // Pelanggan 3: Jasa (1 Lapak, Belum dicairkan)
            val c3 = dao.insertClient(
                ClientEntity(
                    nama = "Servis HP Kilat Pak Budi",
                    kontak = "0813-4455-6677",
                    jenisUsaha = "Jasa",
                    catatan = "Butuh colokan listrik tambahan",
                    customFieldsJson = """{"status_kontrak":"Menunggu TTD","nomor_ktp":"3174022003850009"}""",
                    createdAt = now - 1 * dayMs,
                    updatedAt = now - 1 * dayMs
                )
            )
            dao.insertLapakList(
                listOf(
                    LapakEntity(
                        clientId = c3,
                        nomorLapak = "C-3",
                        nomorLapakNormalized = Formatters.normalizeNomor("C-3"),
                        hargaPerLapak = 400_000L,
                        statusLapak = "dipesan",
                        createdAt = now - 1 * dayMs,
                        updatedAt = now - 1 * dayMs
                    )
                )
            )
        }
    }
}
