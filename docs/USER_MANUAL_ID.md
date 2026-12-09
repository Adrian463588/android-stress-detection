# Panduan Pengguna Klinisi — Stress Detector (`USER_MANUAL_ID.md`)

Dokumen ringkas ini ditujukan bagi psikolog dan konselor yang mengoperasikan **Stress Detector** (`v0.1.1` Desktop + `v0.1.9-rc2` Ponsel Android + `v0.1.2-rc1` Wear OS).

> **Batas Klinis Wajib:** Aplikasi ini adalah **alat bantu keputusan klinis (*decision-support*)**, bukan alat diagnosis medis/psikiatri dan bukan pendeteksi kebohongan (*polygraph*).

---

## 1. Ringkasan Komponen & Instalasi

| Komponen | Berkas Rilis | Catatan Instalasi |
| --- | --- | --- |
| **Windows Desktop Workstation** | `stress-detector-setup-0.1.1-x64.exe` (NSIS) atau `stress-detector-desktop-0.1.1-win-x64.exe` | Jalankan installer atau binary standalone secara lokal/offline. Biner saat ini **belum ditandatangani Authenticode** (`#11`), sehingga Windows SmartScreen dapat menampilkan peringatan penerbit tidak dikenal; verifikasi SHA-256 terhadap `SHA256SUMS-v0.1.1.txt` terlebih dahulu. |
| **Android Mobile App** | `stress-detector-android-v0.1.9-rc2.apk` | Pasang di ponsel Android (`minSdk 26`). Berikan izin mikrofon dan kamera hanya bila memakai fitur Verbatim+ / observasi visual. |
| **Wear OS Watch App** | `stress-detector-wear-v0.1.2-rc1.apk` | Pasang di Samsung Galaxy Watch 5 / Watch5 Pro untuk akuisisi PPG (`Green` / `IR` / `Red`) dan suhu kulit. |

---

## 2. Membuka Brankas Terenkripsi (*Vault*)

1. Buka aplikasi **Stress Detector Desktop**. Data sesi tersimpan lokal dalam **SQLCipher 4** + objek terenkripsi **AES-256-GCM**.
2. Pada layar kunci brankas (`Stress Detector — Encrypted Vault`), klik **Unlock Encrypted Vault**.
3. Gunakan **Lock Vault (`Ctrl+L`)** setiap kali meninggalkan workstation.

---

## 3. Alur Ruang Kerja Desktop

Gunakan bilah navigasi kiri atau **Command Palette (`Ctrl+K`)** untuk berpindah ruang kerja:

1. **Sessions & Vault:**
   - Melihat daftar sesi fisiologis 5 menit (**Home**), sesi konseling **Verbatim+**, serta ekspor/inspeksi/impor cadangan portabel **`.spba` v2** (dilindungi frasa sandi PBKDF2-HMAC-SHA256 `600.000` iterasi; gunakan minimal `12` karakter).
   - Menghapus sesi memunculkan dialog konfirmasi permanen agar data tidak terhapus tanpa sengaja.
2. **Physiology & Psych:**
   - Memeriksa metrik PRV berbasis PPG (*Poincare* & *Welch PSD*; berlabel eksplisit `PPG-derived PRV — Not ECG HRV`, jendela pendek `<300s` dibatasi pada fitur spektral) dan tren suhu kulit perifer.
   - Menjalankan skoring instrumen penyaringan psikometri (mis. `DASS-21`, `BDI-II`, `SRQ-29`) yang selalu berstatus `is_diagnostic: false` serta memicu peringatan keselamatan bila item risiko muncul.
3. **Verbatim+ & Visual:**
   - Meninjau transkrip ASR dan penanda divergensi fisiologis pada linimasa sesi. Koreksi teks klinisi tersimpan sebagai versi bersih tanpa menimpa teks mentah ASR.
   - Memberi keputusan tinjauan (`CONFIRMED` / `DISMISSED` / `PENDING`) atau melakukan **Urungkan** (*append-only*) pada panel terpisah dari bukti pengukuran visual yang bersifat *immutable*.
   - **Ekspor:** `Export Visual CSV (ZIP)` mengecualikan catatan pribadi klinisi secara default; `Generate Clinical Report (HTML + PDF)` menjaga lampiran tinjauan klinisi nonaktif secara default.
4. **Assistive AI+ (Ollama Lokal):**
   - Hanya terhubung ke `http://127.0.0.1:11434` / `localhost`. Bila Ollama tidak berjalan, kontrol kirim tetap terkunci (tidak pernah memakai balasan palsu).
   - Ruang lingkup kunci psikometri terbatas (`RESTRICTED_PSYCHOMETRIC`) terkarantina dan tidak dapat dipilih sebagai konteks prompt.
   - Kalimat risiko krisis/menyakiti diri (Bahasa Indonesia maupun Inggris) memicu spanduk eskalasi darurat deterministik (`119 ext 8` / Into The Light / evaluasi klinisi langsung).
5. **System & Link:**
   - **Phone–Desktop TLS 1.3 Link:** Listener mati secara default. Aktifkan *pairing* PIN + fingerprint sertifikat SHA-256 hanya pada antarmuka `127.0.0.1` atau LAN privat (RFC1918) untuk mentransfer sesi `.sdsession` dari ponsel; akses peer dapat dicabut seketika (**Revoke Access**).
   - **Model Manifest:** Bobot bundled terverifikasi SHA-256 sebelum dimuat; model eksternal opsional (`openface3_multitask`, `pyfeat_student_au`, `megc2026_tcn`) berstatus `EXTERNAL_WEIGHT_REQUIRED` dan ditolak secara aman (`ModelGated`) bila bobot belum dipasang.

---

## 4. Pemecahan Masalah Singkat

- **Ollama tampil `Ollama Unreachable`:** Jalankan layanan Ollama lokal pada loopback (`127.0.0.1:11434`) dan pastikan minimal satu model lokal tersedia, lalu klik **Re-check Loopback Ollama**.
- **Gagal impor `.spba`:** Pastikan frasa sandi sama persis dengan saat ekspor; arsip yang rusak atau terpotong akan ditolak secara otomatis tanpa merusak brankas aktif.
- **Kegagalan sinkronisasi ponsel:** Periksa apakah ponsel dan desktop berada pada subnet LAN privat yang sama atau gunakan `adb reverse` ke `127.0.0.1`, lalu verifikasi PIN dan fingerprint sertifikat masih aktif (belum di-*revoke*).
