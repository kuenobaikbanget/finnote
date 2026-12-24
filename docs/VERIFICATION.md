# Verifikasi FinNote

Catatan ini dipindahkan dari README agar riwayat setup, smoke test, dan pemeriksaan emulator tetap tersimpan. Perintah harian yang ringkas ada di [README](../README.md). Konteks produk ada di [PRODUCT.md](../PRODUCT.md).

## Development dari Orca / Terminal

Android Studio tidak perlu dibuka untuk test atau build. Project memakai Gradle Wrapper
(`./gradlew`), Android SDK, dan AVD yang sama dengan Android Studio.

### Prasyarat

- Java tersedia di terminal. Gradle daemon project memakai JDK 21 sesuai
  `gradle/gradle-daemon-jvm.properties`; Gradle dapat mengunduh toolchain bila belum tersedia.
- Android SDK dengan platform **36.1**, Build Tools **36.0.0**, Platform Tools (`adb`),
  Android Emulator, dan minimal satu AVD.
- `local.properties` berisi `sdk.dir` yang sesuai. File ini tetap lokal dan diabaikan Git.
- GNU Make untuk shortcut di bawah. Build dan test juga dapat dijalankan langsung dengan Gradle.

### Alur harian

Jalankan dari root project di terminal Orca:

```bash
make emulator    # Boot Pixel_10 dan hubungkan preview ke panel emulator Orca
make test        # Unit test lokal, tidak membutuhkan emulator
make run         # Compile, APK debug, install, lalu buka FinNote
```

Setelah mengubah Kotlin atau XML, jalankan `make run` lagi untuk memasang versi terbaru.
Ini bukan hot reload / Apply Changes. Install memakai `adb install -r` sehingga data aplikasi
dipertahankan; tidak menjalankan uninstall atau clear data.

Shortcut lainnya:

| Perintah | Fungsi |
|----------|--------|
| `make help` | Daftar shortcut |
| `make build` | Compile dan hasilkan APK tanpa install |
| `make install` | Build dan install tanpa membuka aplikasi |
| `make devices` | Tampilkan device dan serial adb |
| `make android-test` | Jalankan instrumentation test di device/emulator yang tersambung |
| `make lint` | Analisis statis Android Lint |
| `make logcat` | Pantau error `AndroidRuntime`; hentikan dengan Ctrl+C |

Instrumentation test mencakup pemeriksaan package context dan regresi penyimpanan
transaksi lokal menggunakan database SQLite terisolasi. Skenarionya meliputi
pengeluaran rutin, budget spin, kegagalan SQLite, dan pencegahan simpan ganda. Alur UI
tetap perlu smoke test di emulator; cek layar terkait dan interaksinya, bukan hanya hasil tes.

Gunakan AVD khusus testing untuk `make android-test`, bukan device berisi data penting:
Android Gradle Plugin mengelola install/uninstall paket saat instrumentation, sehingga data
lokal aplikasi dapat terhapus. Setelah instrumentation, jalankan `make run` untuk memasang
dan membuka app kembali. Jaminan mempertahankan data dari `adb install -r` di atas hanya
berlaku untuk `make install` / `make run`, bukan task instrumentation.

APK debug: `app/build/outputs/apk/debug/app-debug.apk`.
Laporan unit test: `app/build/reports/tests/testDebugUnitTest/index.html`.
Laporan instrumentation: `app/build/reports/androidTests/connected/debug/index.html`.
Laporan lint: `app/build/reports/lint-results-debug.html`.

### Memilih SDK, emulator, atau device

Shortcut memakai SDK di `ANDROID_HOME`, lalu `ANDROID_SDK_ROOT`, lalu `~/Android/Sdk`.
Jika SDK ada di lokasi lain, sesuaikan juga `sdk.dir` di `local.properties`.
`make emulator` memakai CLI Linux `orca-ide` dan AVD lokal `Pixel_10` secara default:

```bash
make emulator AVD=Nama_AVD
make emulator ORCA=orca              # Jika executable Orca di host bernama orca
make devices
make run ANDROID_SERIAL=emulator-5554 # Wajib pilih target jika adb melihat beberapa device
make build ANDROID_HOME=/lokasi/Android/Sdk
```

`make android-test` mengikuti pemilihan connected device milik Android Gradle Plugin;
tanpa filter, task ini dapat menjalankan tes pada beberapa device. Contoh memilih satu serial:

```bash
ANDROID_SERIAL=emulator-5554 make android-test
```

Tanpa Make, perintah Gradle utamanya tetap:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest
./gradlew :app:lintDebug
```

`make emulator` membutuhkan Orca yang sedang berjalan. Untuk build, unit test, install,
dan run, shortcut lainnya hanya membutuhkan toolchain Android; tidak bergantung pada CLI Orca.

### Catatan verifikasi setup (25 Oktober 2026)

Build debug, 41 unit test, dan satu instrumentation test berhasil. APK berhasil dipasang
dan layar Home dibuka di AVD `Pixel_10`.

Saat itu, `make lint` melaporkan error `UseAppTint` pada dialog putar lama.
Dialog tersebut sudah diganti oleh Budget Spin; lint belum dijalankan ulang untuk catatan ini.

### Verifikasi perbaikan Add Transactions

Build debug dan APK instrumentation berhasil; 41 unit test serta delapan regresi
`TransactionPersistenceTest` lulus. Smoke test dilakukan pada AVD khusus `FinNoteSmoke`,
terpisah dari perangkat/data pengguna, dengan jaringan produksi diblokir.

Alur yang diperiksa langsung: validasi kosong dan nominal overflow tanpa menghapus input,
perlindungan draft pada tab/navigation rail, pemilih tanggal dari teks tanggal,
simpan lokal, edit, kegagalan SQLite yang mempertahankan draft lalu berhasil dicoba ulang,
serta rotasi berulang setelah penyimpanan berhasil dan saat draft masih aktif.

Tampilan diperiksa dalam tema terang/gelap, ukuran teks 200% pada lebar 320dp,
portrait/landscape, dan jendela lebar sekitar 1067dp. Pada landscape pendek dengan teks
besar, aksi Simpan serta kedua keputusan pada sheet konfirmasi tetap dapat dijangkau
dengan scroll. Pengujian ini memakai emulator, bukan pengukuran performa perangkat fisik
atau verifikasi ucapan TalkBack.

### Verifikasi status pill transaksi (27 Oktober 2026)

Pill dipusatkan pada area konten transaksi, tidak termasuk navigation rail, tepat di bawah
toolbar. Jika header detail tergulung keluar viewport, retry tetap berada di bawah
area aman status bar dan display cutout. Animasi pegas muncul dari bentuk kecil lalu
berubah ukuran antarstatus; durasi dasarnya 460 ms untuk muncul, 360 ms untuk perubahan
status, dan 180 ms untuk menutup.
Centang sukses digambar bertahap. Penyimpanan dan navigasi kembali tidak ditunda untuk
menunggu animasi atau timer. Status sukses berarti perubahan sudah tersimpan di SQLite
lokal, bukan konfirmasi dari jaringan.

Kegagalan simpan mempertahankan input, menampilkan pesan inline, dan menyediakan
**Coba lagi** pada pill; kegagalan hapus mempertahankan transaksi dan juga dapat dicoba
ulang. Setelah transisi, pill sukses memakai timeout dasar 3 detik dan pill gagal 8 detik,
disesuaikan dengan rekomendasi timeout aksesibilitas Android pada API 29 ke atas.
Pill gagal tidak menutup otomatis saat touch exploration aktif; pesan inline tetap
tersedia setelah pill ditutup. Animasi mengikuti pengaturan durasi animator sistem dan
langsung menampilkan keadaan akhir jika animasi dimatikan. Spinner dan callback timer
dihentikan saat jendela tidak terlihat atau view dilepas; callback aksi juga dilepas
saat view dilepas.

Build debug, suite unit test, serta suite instrumentation `TransactionPersistenceTest`
dan `TransactionFormDiscardTest` lulus. Smoke test berhasil pada klon emulator read-only
khusus `emulator-5556` dengan jaringan produksi dimatikan. Skenario mencakup kegagalan
SQLite nyata, draft bertahan, recreation/rotasi, retry, tepat satu transaksi lokal,
dan kembali ke layar asal; edit kembali ke detail sebelumnya; serta kegagalan hapus
yang mempertahankan transaksi, lalu retry kembali ke daftar sebelumnya.

Capture native dan pemeriksaan geometri mencakup loading/gagal/sukses dalam tema
terang/gelap, lebar 320dp dengan teks 200%, jendela lebar sekitar 1067dp dengan navigation
rail, dan keadaan sukses saat animasi sistem dimatikan. Konfirmasi akhir juga memeriksa
frame dengan tinggi kapsul antara ukuran awal dan akhir, serta kegagalan hapus, scroll
detail, lalu retry tanpa memasuki area status bar. Ini verifikasi emulator, bukan pengukuran
kelancaran di perangkat fisik atau verifikasi ucapan TalkBack.

## Filosofi Desain

FinNote sengaja menghindari antarmuka aplikasi keuangan korporat yang kaku atau *dashboard* yang terlalu padat.
- **Warna**: Menggunakan palet *mint* yang menenangkan (`#ecf9f2`) dipadukan dengan kartu putih bersih. Warna merah (*coral*) digunakan murni sebagai penanda arah uang (pengeluaran), bukan peringatan panik atau *error*.
- **Tema gelap**: Kanvas charcoal (`#141719`) dan kartu netral (`#202427`), dengan aksen mint lembut (`#A4CDBB`) serta coral untuk pengeluaran. Seluruh halaman memakai kanvas datar; navbar bawah tanpa elevation atau sudut membulat menyatu dengan area gesture sistem, dan navigation rail memakai warna kanvas yang sama. Tema terang mempertahankan palet serta bentuk navbar sebelumnya.
- **Tipografi**: Inter sebagai standar taktis untuk memastikan keterbacaan angka sekilas (*glanceable*).

## Haptic feedback

Feedback sentuhan dipusatkan di `ui/haptic/AppHaptics.kt` dan `HapticEvent.kt`.
Gunakan `setOnHapticClickListener` untuk tombol biasa; aksi yang memiliki validasi
memanggil `AppHaptics.perform` setelah submit diterima, bukan sebelum validasi.

| Interaksi | Preset Android |
|-----------|----------------|
| Tombol biasa, navigasi, kategori, filter, cancel | `CLOCK_TICK` |
| Tap kolom nominal, tambah transaksi, submit valid | `CONTEXT_CLICK` |
| Konfirmasi hapus transaksi atau buang draft | `LONG_PRESS` |
| Penyimpanan/hapus lokal berhasil | `CONFIRM` |
| Validasi atau operasi lokal gagal | `REJECT` |

- AndroidX menangani fallback preset pada Android lama; tidak ada permission
  `VIBRATE` tambahan atau flag yang memaksa pengaturan getar sistem.
- Kolom nominal hanya memberi feedback saat diklik. Focus, ketikan, formatting
  rupiah, dan pemulihan draft tidak menambahkan getar dari aplikasi.
- Cooldown 100 ms membatasi pulsa berulang dalam satu window. Aksi yang lebih
  penting dapat melewati tap ringan; success instan digabung dengan pulsa submit
  agar tidak terasa dobel, sedangkan error tetap mendapat prioritas.
- Feedback hasil transaksi dikonsumsi sekali di ViewModel dan hanya dimainkan
  saat layar aktif. Rotasi atau sinkronisasi remote tidak mengulang getar hasil.
- Delete memiliki state pending/gagal, tombol konfirmasi dinonaktifkan selama
  proses, dan kegagalan tetap menampilkan opsi mencoba lagi tanpa sinyal sukses.

Verifikasi implementasi: build debug, Android Lint, **51 unit test**, dan
**27 instrumentation test** lulus pada AVD khusus Android 17/API 37, dengan jaringan
dinonaktifkan. Smoke test tambah, halaman sukses, detail, hapus, lalu Home juga
berhasil. Sensasi serta perbedaan kekuatan preset tetap perlu diuji di HP asli;
motor getar dan konfigurasi vendor dapat menghasilkan sensasi yang berbeda.
