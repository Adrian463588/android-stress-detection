# Panduan Pengembangan Android Headless & Autonomous 24/7 Loop

Dokumen ini adalah pedoman operasional untuk developer dan AI Agent dalam menjalankan dan menguji aplikasi `StressDetectorWearPhone` secara virtual, ringan (tanpa GUI Android Studio), dan otonom 24/7.

---

## 1. Arsitektur Runtime Ringan (AOSP API 33)

- **Model AVD**: `codex_psikotes_api33` (Google Pixel 5 profile, AOSP pure `default/x86_64`, tanpa Google Play Services bloatware).
- **RAM Clamped**: 1536 MB (1.5 GB), heap 256 MB.
- **Rendering**: Software SwiftShader indirect (`-gpu swiftshader_indirect`), hemat daya GPU/CPU.
- **Display**: Murni headless background (`-no-window -no-audio -no-boot-anim`).

---

## 2. Perintah Operasional Emulator (Headless Lifecycle)

Semua skrip berada di folder `android/scripts/headless/`:

### A. Menjalankan Emulator di Background
```powershell
.\android\scripts\headless\start-emulator.ps1
```
*Skrip ini akan mengecek apakah emulator sudah berjalan. Jika belum, skrip akan menyalakannya di background dan menunggu hingga `sys.boot_completed=1`.*

### B. Memeriksa Status & Konsumsi RAM
```powershell
.\android\scripts\headless\status-emulator.ps1
```
*Menampilkan PID proses QEMU, konsumsi RAM aktual (WorkingSet), status koneksi ADB, dan properti perangkat.*

### C. Menghentikan Emulator
```powershell
.\android\scripts\headless\stop-emulator.ps1
```
*Mengirim sinyal `emu kill` via ADB untuk mematikan emulator secara bersih.*

---

## 3. Observasi Layar & Kontrol untuk AI Agent

Untuk berinteraksi dengan aplikasi tanpa boros token gambar screenshot:

### A. Menggunakan Mobile MCP (Utama)
Agen AI dapat langsung memanggil tool MCP bawaan:
- `mobile_list_available_devices`: Mendeteksi emulator yang aktif.
- `mobile_list_elements_on_screen`: Mengambil hirarki elemen UI dalam bentuk teks (teks, id tombol, bounds).
- `mobile_click_on_screen_at_coordinates`: Melakukan tap/klik pada koordinat elemen.
- `mobile_type_keys`: Mengisi formulir/input teks.
- `mobile_take_screenshot`: Mengambil gambar layar (gunakan hanya saat verifikasi visual akhir atau saat error).

### B. Menggunakan Script Helper ADB (Alternatif Cepat)
```powershell
# Mengambil accessibility tree dan merangkum elemen tombol/teks interaktif:
.\android\scripts\headless\capture-ui-tree.ps1

# Memeriksa log error aplikasi (logcat *:E) secara ringkas:
.\android\scripts\headless\get-error-logs.ps1

# Membersihkan buffer logcat:
.\android\scripts\headless\get-error-logs.ps1 -Clear
```

---

## 4. Eksekusi Autonomous Fast-Fail Loop (Piramida Cepat)

Untuk menguji perubahan kode tanpa membuang waktu:
```powershell
.\android\scripts\headless\run-fast-loop.ps1 -LaunchApp
```

Alur eksekusi skrip:
1. **Tier 1 (Detik)**: Menjalankan `compileProductionDebugKotlin` untuk mengecek sintaks dan tipe data.
2. **Tier 2 (Detik)**: Menjalankan `testProductionDebugUnitTest` untuk menguji logika di JVM.
3. **Tier 3 (Deploy)**: Melakukan packaging `assembleProductionDebug` dan menginstal APK ke emulator headless.
4. **Tier 4 (Verifikasi)**: Membuka activity utama dan mencatat status ke `android/PROGRESS.md`.
