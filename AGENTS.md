# AI Agent Guidelines: Emulator & ADB Visual Inspection

Panduan untuk AI agent yang bekerja di repositori FinNote untuk menjalankan, menguji, dan memverifikasi tampilan UI secara visual menggunakan Android Emulator dan ADB.

---

## 1. Lokasi ADB & Android SDK
Android SDK terpasang di:
```bash
/home/kueno/Android/Sdk
```
Binary ADB terletak di:
```bash
/home/kueno/Android/Sdk/platform-tools/adb
```
> *Catatan: Jika `adb` belum ada di global `$PATH`, gunakan full path di atas atau tambahkan ke environment PATH.*

---

## 2. Memeriksa Koneksi Emulator / Device
Periksa apakah emulator sedang berjalan:
```bash
/home/kueno/Android/Sdk/platform-tools/adb devices
```
Target default biasanya `emulator-5554` dalam status `device`.

---

## 3. Build, Install, & Launch App

### Install Debug APK
```bash
./gradlew installDebug
```

### Jalankan Aplikasi
Aktivitas utama / splash:
```bash
/home/kueno/Android/Sdk/platform-tools/adb shell am start -n com.app.finnote/.SplashActivity
```

### Force Stop Aplikasi (Reset State)
```bash
/home/kueno/Android/Sdk/platform-tools/adb shell am force-stop com.app.finnote
```

---

## 4. Mengambil Screenshot (Screencap) & Visual Inspection
Agent dapat mengambil screenshot tampilan emulator secara langsung dan membacanya via tool `read`.

### Langkah Pengambilan Screenshot:
```bash
/home/kueno/Android/Sdk/platform-tools/adb exec-out screencap -p > /tmp/screen.png
```

### Cara Membaca Screenshot:
Panggil tool `read`:
```json
{
  "path": "/tmp/screen.png"
}
```
Runtime agent akan merender dan menampilkan gambar PNG/WEBP secara inline sehingga agent dapat memverifikasi layout, warna, typography, dan status interaksi UI secara nyata.

---

## 5. Menemukan Koordinat & Berinteraksi dengan UI

### Dump UI Hierarchy (Mencari ID & Bounds View)
```bash
/home/kueno/Android/Sdk/platform-tools/adb shell uiautomator dump /sdcard/dump.xml
/home/kueno/Android/Sdk/platform-tools/adb pull /sdcard/dump.xml /tmp/dump.xml
```

Cari view berdasarkan `resource-id` atau `text`:
```bash
grep -o '<node[^>]*btnTogglePlayground[^>]*>' /tmp/dump.xml
```
Contoh output bounds: `bounds="[759,858][1038,984]"`.
Hitung titik tengah:
- $X = \frac{759 + 1038}{2} = 898$
- $Y = \frac{858 + 984}{2} = 921$

### Melakukan Input Sentuhan & Navigasi
- **Tap di koordinat:**
  ```bash
  /home/kueno/Android/Sdk/platform-tools/adb shell input tap 898 921
  ```
- **Ketik teks:**
  ```bash
  /home/kueno/Android/Sdk/platform-tools/adb shell input text "25000"
  ```
- **Tekan tombol Back:**
  ```bash
  /home/kueno/Android/Sdk/platform-tools/adb shell input keyevent KEYCODE_BACK
  ```
- **Swipe / Scroll:**
  ```bash
  /home/kueno/Android/Sdk/platform-tools/adb shell input swipe 540 1800 540 800 300
  ```

---

## 6. Pembersihan File Sampah & Artefak Sementara (Cleanup)
Setelah selesai mengerjakan task, menjalankan pengujian, atau inspeksi visual:
- **Hapus screenshot dan file dump sementara di host:**
  ```bash
  rm -f /tmp/screen*.png /tmp/jejak-jajan*.png /tmp/dump.xml
  ```
- **Hapus file dump hierarchy di emulator:**
  ```bash
  /home/kueno/Android/Sdk/platform-tools/adb shell rm -f /sdcard/dump.xml
  ```
- **Pastikan working tree Git bersih dari file temporary/sampah** yang tidak sengaja terbuat selama iterasi (cek dengan `git status --short`). Jangan meninggalkan file dummy, skrip uji sementara, atau artefak di luar file kode/resource fitur yang dikerjakan.
