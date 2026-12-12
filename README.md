# LapakKu 🛒

**Aplikasi Manajemen Toko & E-Commerce Modern berbasis Android**

![Kotlin](https://img.shields.io/badge/Kotlin-v1.9+-purple.svg)
![Min SDK](https://img.shields.io/badge/Min%20SDK-24%20(7.0)-green.svg)
![Platform](https://img.shields.io/badge/Platform-Android-blue.svg)
[![License: Apache 2.0](https://img.shields.io/badge/License-Apache%202.0-green.svg)](LICENSE)

---

## ✨ Tentang LapakKu

LapakKu adalah aplikasi manajemen bisnis ringan yang dirancang khusus untuk UMKM dan penjual pasar tradisional. Aplikasi ini membantu pengguna mengelola pelanggan, katalog produk ("Lapak"), dan mencetak kwitansi penjualan secara digital dengan mudah menggunakan antarmuka modern berbasis **Jetpack Compose**.

Proyek ini dibangun dengan mengikuti prinsip **Modern Android Development (MAD)**, menggabungkan arsitektur bersih, modularitas, dan library terbaru di ekosistem Android.

## 🏗️ Arsitektur

Menggunakan pola arsitektur yang scalable dan maintainable:
*   **MVVM (Model-View-ViewModel)** untuk memisahkan logika bisnis dan UI.
*   **Dependency Injection** menggunakan **Hilt**.
*   **Clean Code principles** dengan pemisahan jelas antara `data`, `domain`, dan `presentation`.

## 🧰 Tech Stack

Aplikasi ini didukung oleh teknologi terdepan dalam pengembangan Android:

| Kategori | Teknologi |
|----------|-----------|
| **Bahasa** | Kotlin 100% |
| **UI Toolkit** | Jetpack Compose + Material Design 3 |
| **DI Framework** | Google Hilt |
| **Database** | Room (SQLite wrapper) |
| **Async** | Kotlin Coroutines & Flow |
| **Codegen** | KSP (Kotlin Symbol Processing) |
| **Navigation** | Jetpack Compose Navigation |
| **Storage** | DataStore (Preferences) |

## 📱 Fitur Utama

*   **Dashboard Analitik**: Ringkasan penjualan, jumlah pelanggan aktif, dan stok produk secara real-time.
*   **Manajemen Pelanggan**: CRUD data pelanggan, riwayat belanja, dan pencarian cepat.
*   **Katalog Produk (Lapak)**: Tambah produk baru, set harga, kategori, dan foto produk.
*   **Sistem Pembayaran & Kwitansi**: Generate struk pembayaran otomatis yang dapat diunduh sebagai PDF/JPG.
*   **Pengaturan Kustom**: Pengaturan toko (nama, alamat, logo) dan field kustom untuk pesanan spesial.
*   **Mode Gelap/Terang**: Mendukung tema sistem dan manual switching.

## 📦 Instalasi & Build

### Prasyarat
*   Android Studio Hedgehog atau terbaru.
*   JDK 17+.
*   Gradle 8.9+.

### Cara Run di Device/Simulator
1. Clone repositori ini:
   ```bash
   git clone https://github.com/ahlawisnu/LapkKu.git
   cd LapkKu
   ```
2. Buka project di Android Studio.
3. Pastikan Android SDK Platform **35 (Android 15.0)** terinstall.
4. Klik tombol **Run** ▶️ pada toolbar Android Studio.

### Build Manual (CLI)
```bash
./gradlew assembleDebug    # Untuk Debug APK
./gradlew assembleRelease  # Untuk Release APK (Perlu signing config)
```

## 📸 Preview

*(Screenshots placeholder untuk dashboard, daftar lapak, dan input transaksi)*

## 🤝 Kontribusi

Kontribusi sangat diperbolehkan! Jika Anda menemukan bug atau memiliki saran fitur baru:
1. Fork the Repository
2. Create your Feature Branch (`git checkout -b feature/AwesomeFeature`)
3. Commit your Changes (`git commit -m 'Add some AwesomeFeature'`)
4. Push to the Branch (`git push origin feature/AwesomeFeature`)
5. Open a Pull Request

## 📄 Lisensi

Proyek ini dilisensikan di bawah **Apache License 2.0**. Lihat file [LICENSE](LICENSE) untuk detailnya.

---
Made with ❤️ by **Ahmad Lawi Susanto**