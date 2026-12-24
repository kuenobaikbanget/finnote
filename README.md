<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="logo_kit/png/1024/finnote-lockup-horizontal-white-1024.png" />
    <source media="(prefers-color-scheme: light)" srcset="logo_kit/png/1024/finnote-lockup-horizontal-brand-color-1024.png" />
    <img src="logo_kit/png/1024/finnote-lockup-horizontal-brand-color-1024.png" alt="FinNote" width="220" />
  </picture>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Kotlin-2.2.0-3F6F53?style=flat" alt="Kotlin 2.2.0" />
  <img src="https://img.shields.io/badge/Android-Min%20SDK%2024-3F6F53?style=flat" alt="Android Min SDK 24" />
  <a href="https://github.com/kuenobaikbanget/finnote/releases/latest"><img src="https://img.shields.io/github/v/release/kuenobaikbanget/finnote?style=flat&amp;color=3F6F53&amp;label=release" alt="GitHub release" /></a>
</p>

<h2 align="center">The Quiet Pocket Ledger</h2>

<p align="center">
  FinNote adalah pencatat keuangan Android untuk mahasiswa. Catat pemasukan dan pengeluaran dengan cepat, lalu cek sisa budget bulan ini dalam hitungan detik.
</p>

<h3 align="center"><a href="https://github.com/kuenobaikbanget/finnote/releases/latest"><ins>Download APK</ins></a> &nbsp;·&nbsp; <a href="#fitur"><ins>Fitur</ins></a> &nbsp;·&nbsp; <a href="#pengembangan"><ins>Pengembangan</ins></a></h3>

<p align="center"><img src="docs/assets/finnote-hero-energetic.gif" width="300" alt="FinNote Motion Preview" /></p>

<p align="center"><sub><a href="docs/assets/finnote-promo-9x16.mp4">Tonton versi HD dengan audio (MP4)</a></sub></p>

## Fitur

<table>
<tr>
<td width="52%" valign="middle">

### Pocket Gauge

Sisa budget tampil di Home sebagai kantong berisi cairan, lengkap dengan angka dan status seperti **Masih lega**. Grafik **Pengeluaran 7 Hari** membantu melihat pola jajan minggu ini.

</td>
<td width="48%" align="center">
  <img src="docs/assets/01-pocket-gauge.gif" alt="Home FinNote dengan Pocket Gauge Rp 1.605.000, status Masih lega, dan grafik Pengeluaran 7 Hari" width="270" />
</td>
</tr>
<tr>
<td width="52%" valign="middle">

### Catat Cepat

Tambah transaksi dalam beberapa ketukan: isi nominal, nama, dan kategori, lalu tekan **Simpan**. Sisa budget di Home langsung ikut berubah.

</td>
<td width="48%" align="center">
  <img src="docs/assets/02-quick-add.gif" alt="Mencatat Kopi Susu Gula Aren Rp 25.000, lalu kembali ke Home dengan sisa budget Rp 1.580.000" width="270" />
</td>
</tr>
<tr>
<td width="52%" valign="middle">

### Budget Spin

Jika budget bulan ini belum diatur, putar **Budget Spin** untuk mendapat nominal awal. Tinjau hasilnya, lalu terapkan saat sudah sesuai.

</td>
<td width="48%" align="center">
  <img src="docs/assets/03-budget-spin.gif" alt="Reel Budget Spin berputar dan berhenti di Rp 2.000.000" width="270" />
</td>
</tr>
<tr>
<td width="52%" valign="middle">

### Mode Gelap dan Statistik

Ganti ke mode gelap kapan saja. **Statistik Transaksi** menampilkan ringkasan bulan berjalan dan grafik lima bulan terakhir.

</td>
<td width="48%" align="center">
  <img src="docs/assets/04-dark-analytics.gif" alt="Transisi dari mode terang ke gelap, lalu Statistik Transaksi Desember 2026 dengan grafik lima bulan" width="270" />
</td>
</tr>
</table>

**Juga tersedia:**

- **Pengeluaran Rutin**: simpan tagihan bulanan, pilih yang sudah dibayar, lalu catat sekaligus tanpa duplikasi di bulan yang sama.
- **Ekspor CSV**: unduh riwayat transaksi untuk rekap di luar aplikasi.
- **Offline-first SQLite**: transaksi, budget, dan pengeluaran rutin tersimpan lokal di perangkat, tanpa ketergantungan jaringan.
- **Mode Gelap**: tema terang, gelap, atau mengikuti sistem.
- **Profil**: nama dan foto profil tersimpan di perangkat.

## Instalasi

Unduh APK rilis terbaru **1.1.0** dari [GitHub Releases](https://github.com/kuenobaikbanget/finnote/releases/latest), atau langsung [FinNote.apk](https://github.com/kuenobaikbanget/finnote/releases/download/1.1.0/FinNote.apk).

1. Buka file `FinNote.apk` di HP Android.
2. Jika diminta, izinkan instalasi dari sumber tersebut, lalu pasang aplikasi.

Jika sebelumnya memasang versi **1.0.3** yang ditandatangani dengan kunci debug berbeda, hapus versi lama dulu sebelum memasang APK baru.

Aplikasi membutuhkan Android 7.0 (API 24) atau lebih baru. Package: `com.app.finnote`.

## Pengembangan

Android Studio tidak wajib. Build dan test bisa dijalankan dari terminal dengan Gradle Wrapper.

**Prasyarat**

- JDK 21 (Gradle daemon memakai toolchain ini; lihat `gradle/gradle-daemon-jvm.properties`)
- Android SDK dengan platform 36.1, Build Tools 36.0.0, dan `adb`
- `local.properties` berisi `sdk.dir` (file ini lokal dan diabaikan Git)

**Perintah**

```bash
make test        # unit test lokal
make build       # APK debug
make install     # build dan pasang, data aplikasi tetap ada
make run         # pasang lalu buka FinNote
```

Tanpa Make:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

APK debug ada di `app/build/outputs/apk/debug/app-debug.apk`. Shortcut lain, pemilihan emulator, dan catatan verifikasi ada di [docs/VERIFICATION.md](docs/VERIFICATION.md). Ringkasan produk ada di [PRODUCT.md](PRODUCT.md).

## Tech Stack

- **Bahasa**: Kotlin 2.2.0
- **Minimum SDK**: 24 (Android 7.0 Nougat)
- **Target / compile SDK**: 36
- **Database**: SQLite lokal via `SQLiteOpenHelper`
- **Antarmuka**: XML Layouts, Material Design Components
- **Arsitektur**: single-activity, MVVM dengan ViewModel dan repository lokal
- **Grafik**: MPAndroidChart

## Struktur Proyek

```text
app/src/main/java/com/app/finnote/
  data/          SQLite, DataStore, repository
  model/         transaksi, budget, pengeluaran rutin
  ui/            fragment, ViewModel, komponen Home
  util/          tema
app/src/main/res/layout/   layar XML
docs/assets/               GIF showcase dan motion preview
logo_kit/                  simbol, lockup, dan ikon
```
