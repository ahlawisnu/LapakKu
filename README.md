# LapakKu — Aplikasi Manajemen Penyewa Lapak (Offline Android)


![mode gelap](https://raw.githubusercontent.com/ahlawisnu/LapakKu/refs/heads/main/assets/img/ResizedImage_7484.png)
![Mode terang](https://raw.githubusercontent.com/ahlawisnu/LapakKu/39b7f66dcc556de89b85e4d55f4ea984869899e2/assets/img/ResizedImage_2588.png)

Aplikasi Android native berbasis Kotlin, Jetpack Compose, Room (SQLite), Hilt, dan Storage Access Framework (SAF) untuk pencatatan penyewa lapak, nilai tagihan, pencairan dana, serta pencarian/filter cepat.

## Download APK

APK siap install (signed, v2+v3) tersedia di halaman Releases:

**https://github.com/ahlawisnu/LapakKu/releases/latest**

- `LapakKu-1.0.1-release.apk` - 11.6 MB, minSdk 24 (Android 7.0+)
- Signature: `CN=LapakKu, O=LapakKu, C=ID`

### Riwayat Versi
- **1.0.1** — Perbaikan: form tidak lagi tertutup keyboard saat mengisi kolom di bagian bawah.
- **1.0.0** — Rilis pertama.

## Cara Build & Menjalankan
1. Buka folder proyek `LapakKu` di **Android Studio Ladybug (2024.2)** atau versi lebih baru dengan JDK 17.
2. Pastikan koneksi internet aktif saat pertama kali Gradle mengunduh dependensi (`Room`, `Hilt`, `Compose BOM`, `Kotlinx Serialization`).
3. Jalankan pada emulator atau perangkat Android dengan **minSdk 24 (Android 7.0)** hingga **targetSdk 35 (Android 15)**.

## Fitur Utama & Alur Penggunaan
1. **Dashboard**: Menampilkan ringkasan KPI (total pelanggan, lapak terpakai vs kapasitas, total nilai sewa, dana dicairkan, sisa tagihan), grafik batang per jenis usaha, dan 5 pelanggan terbaru.
2. **Daftar Lapak (Pencarian Utama)**:
   - Pencarian tunggal mencocokkan nama, kontak, jenis usaha, dan nomor lapak secara real-time (debounce 250ms) dengan normalisasi tanda baca (`"a 01"` menemukan `"A-01"`) serta highlight teks cocok.
   - Filter berlapis (AND): Jenis Usaha, Status Lapak, Status Pencairan, Rentang Harga, Kelengkapan Ukuran, dan Custom Field (`SELECT`/`BOOLEAN`).
   - Status pencarian & filter otomatis tersimpan di DataStore dan dipulihkan saat layar dibuka kembali.
   - Mendukung mode **Per Lapak** vs **Per Pelanggan** (expand/collapse), seleksi massal (hapus/ubah status), dan **Export CSV** khusus baris hasil filter.
3. **Pelanggan & Form Dinamis**:
   - Satu pelanggan dapat memiliki banyak lapak dengan validasi keunikan nomor lapak secara global maupun intra-form.
   - Auto-save draft otomatis ke DataStore saat menambah pelanggan baru.
   - Hapus pelanggan dilengkapi fitur **UNDO** via Snackbar yang memulihkan pelanggan beserta seluruh lapak dan pencairannya.
4. **Custom Field Dinamis**: Tambah, edit, hapus, dan atur urutan field tambahan (`TEXT`, `NUMBER`, `CURRENCY`, `DATE`, `SELECT`, `BOOLEAN`).
5. **Import / Export & Backup ZIP (SAF)**:
   - Tidak menggunakan path hardcoded `/sdcard`, sepenuhnya kompatibel dengan Scoped Storage Android 11+.
   - Wizard import 3 langkah dengan auto-detect header dan opsi konflik (`Lewati duplikat`, `Perbarui data lama`, `Batalkan semua`).

## Format CSV yang Didukung
Gunakan tombol **Unduh Template CSV** di menu Import & Export untuk mendapatkan contoh siap pakai. Kolom standar:
- `nomor_lapak` (Wajib, unik global)
- `nama_pelanggan` (Wajib; baris dengan nama pelanggan sama otomatis digabung ke 1 pelanggan)
- `kontak` (Opsional)
- `jenis_usaha` (Opsional, default: `Umum`)
- `ukuran` (Opsional, angka desimal)
- `satuan_ukuran` (Opsional, default: `m²`)
- `harga_per_lapak` (Opsional, angka bulat Rupiah tanpa titik/koma)
- `status_lapak` (`dipesan` | `aktif` | `kosong` | `nonaktif`)
- `catatan_lapak` (Opsional)

## Asumsi & Batasan Versi 1.0.0
- **Pencairan Dana per Pelanggan**: Pencairan dicatat pada tingkat akun pelanggan terhadap total nilai seluruh lapak yang disewanya (`Σ hargaPerLapak`), menghasilkan status `Belum`, `Sebagian`, atau `Lunas`.
- **Import CSV Multi-Baris**: Saat mengimpor CSV dengan beberapa baris untuk nama pelanggan yang sama, sistem otomatis mengelompokkannya di bawah satu entitas pelanggan yang sama.
- **Restore ZIP**: Mengganti seluruh isi database lokal dengan isi `data.json` dari arsip backup setelah konfirmasi pengguna.
