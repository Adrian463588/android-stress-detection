<div align="center">

# Stress Detector

**Clinical Psychological Companion**

Android · Galaxy Watch · Offline AI · Kubios-Inspired PRV · Continuous Skin Temperature

[![Pre-release v0.1.8-rc1](https://img.shields.io/badge/Pre--release-v0.1.8--rc1-15803D?style=for-the-badge)](https://github.com/Adrian463588/android-stress-detection/releases/tag/android-v0.1.8-rc1)
[![Platform Android & Wear OS](https://img.shields.io/badge/Platform-Android%208.0%2B%20%26%20Wear%20OS%203.0%2B-334155?style=for-the-badge)](#g-installation--getting-started)
[![License Non-Commercial Research](https://img.shields.io/badge/License-Non--Commercial%20Research-B45309?style=for-the-badge)](LICENSE)

<p>
  <a href="https://github.com/Adrian463588/android-stress-detection/releases/download/android-v0.1.8-rc1/stress-detector-android-v0.1.8-rc1.apk">
    <img src="https://img.shields.io/badge/Download-Android%20APK%20(v0.1.8--rc1)-166534?style=for-the-badge&logo=android&logoColor=white" alt="Download Android APK" />
  </a>
  &nbsp;
  <a href="https://github.com/Adrian463588/android-stress-detection/releases/download/android-v0.1.8-rc1/stress-detector-wear-v0.1.2-rc1.apk">
    <img src="https://img.shields.io/badge/Download-Galaxy%20Watch%20APK%20(v0.1.2--rc1)-166534?style=for-the-badge&logo=wearos&logoColor=white" alt="Download Galaxy Watch APK" />
  </a>
</p>

[Installation Guide](#g-installation--getting-started) · [SHA-256](docs/releases/SHA256SUMS-v0.1.8-rc1.txt) · [Third-Party Notices](THIRD_PARTY_NOTICES.md)

| Komponen | Versi (`versionCode`) | Kompatibilitas Minimum | Perangkat Fisik Terverifikasi | Status |
|---|---|---|---|---|
| Phone Android (`com.stressdetector`) | `0.1.8-rc1` (`9`) | Android 8.0 Oreo (API 26) | POCO X7 Pro (Android 16 / SDK 36), Galaxy S20 Ultra (Android 13) | Terverifikasi (`1.099` JVM · `133` `androidTest`) |
| Galaxy Watch (`com.stressdetector`) | `0.1.2-rc1` (`3`) | Wear OS / Android 9.0 (API 28) | Samsung Galaxy Watch5 Pro (`SM-R920`, Wear OS 6 / SDK 36) | Terverifikasi Live PPG, HR, PRV & Suhu Kulit |

</div>

---

## B. Project Overview

Stress Detector adalah aplikasi Android dan Wear OS pendamping penelitian psikologi yang memadukan pemantauan sinyal fisiologis tubuh, asesmen psikometri, pencatatan sesi konseling multimodal (**Verbatim+**), dan asisten kecerdasan buatan (**`AI+`**) yang berjalan seluruhnya di perangkat tanpa koneksi internet (*offline-first*).

Sensor optik *Photoplethysmography* (**PPG**) dan sensor suhu kulit kontinu (**`SKIN_TEMPERATURE_CONTINUOUS`**) dari Samsung Galaxy Watch mengirim data langsung ke ponsel melalui *Wear Data Layer* untuk klasifikasi stres ONNX independen (`ppg_green` & `ppg_ir`), analisis *Pulse Rate Variability* (**PRV**) terinspirasi Kubios (`PPI`, `RMSSD`, `SDNN`, `pNN50`, `SD1/SD2`, *Poincaré plot*, serta tren PRV terbanding), dan pemantauan respons termal kontinu selama sesi wawancara konseling. Di sisi ponsel, tersedia pula **40 instrumen psikometri**, kanvas tes proyektif, transkripsi suara luring (*Sherpa-ONNX* & *openSMILE*), serta asisten konseling **RAG** luring dengan Google Gemma 4 E2B lokal.

Aplikasi ini dirancang secara eksplisit sebagai **purwarupa pendukung penelitian dan edukasi (*decision-support*)**, bukan alat diagnosis medis maupun pengganti layanan asesmen atau terapi dari psikolog dan dokter berlisensi.

---

## C. User Flow Diagram

```mermaid
flowchart TD
    W["Galaxy Watch5 Pro (Wear OS)<br/>PPG Green/IR/Red, HR, ACC<br/>& Continuous Skin Temperature"] -->|Wear Data Layer| P["Pemrosesan PPG & Model ONNX<br/>Klasifikasi Stres 5 Menit (Home & History)"]

    U["Bank Psikotes (40 Instrumen)<br/>Kognitif, Kepribadian, Minat & Proyektif"] --> S["Scoring Deterministik & Telemetri<br/>Skor Subskala, Grafik & Analisis Gambar Lokal"]

    S --> V["Layar Hasil Universal<br/>Visualisasi, Tabel Skor & Interpretasi Dasar"]

    V -->|"Bahas Hasil (dengan Izin)"| AI["AI Counselor (AI+)<br/>Gemma 4 Offline + RAG Materi Konseling"]
    P -->|"Konteks Fisiologis"| AI

    W -->|Live PPG, PRV & Suhu Kulit| VP["Verbatim+ Clinical Workspace<br/>Audio, Pitch F0, Sherpa-ONNX, PRV Kubios & Termal"]
    VP -->|"Transkrip, Marker & Ringkasan"| AI

    P & V & VP & AI --> DB["Penyimpanan Terenkripsi Room (SQLCipher)<br/>Ekspor PDF/CSV/TXT & Arsip SAF ZIP"]
```

---

## D. Technology Stack & Framework

| Teknologi / Komponen | Fungsi pada Aplikasi | Alasan Penggunaan |
|---|---|---|
| Kotlin & Jetpack Compose (`1.9.0`, Material 3 `1.3.2`) | UI deklaratif Light/Dark pada Phone dan Wear OS | Responsif lintas ukuran layar, aksesibilitas TalkBack, lulus skala teks `200%` |
| Android SDK (`minSdk 26`, `targetSdk 34`) & Wear OS (`minSdk 28`, Samsung Health Sensor SDK `1.4.1`) | Akuisisi sensor PPG/HR/suhu kulit kontinu, *Foreground Service*, dan *Wear Data Layer* | Streaming biosinyal stabil saat layar mati lengkap dengan *flush* periodik suhu kulit 30 detik & izin Wear OS 6 |
| MVVM & Modular Architecture (`:app`, `:wear`, `:shared`, `:inference`) | Pemisahan `ViewModel`, logika domain, protokol transmisi, dan inferensi ML | Uji unit JVM modular (`1.099` test) dan batas tanggung jawab bersih |
| ONNX Runtime (`1.22.0`) | Inferensi lokal model klasifikasi stres PPG Green & IR independen | Eksekusi deterministik dengan paritas numerik `< 1e-5` terhadap pipeline pelatihan |
| LiteRT-LM (`0.13.1`) & Google Gemma 4 E2B (impor lokal) | LLM luring dan analisis visi multimodal pada gambar proyektif | Penalaran teks & gambar langsung di perangkat tanpa internet |
| Offline RAG (BM25 + Embedding Lokal + PDFBox-Android) | Indeks & pencarian korpus konseling (`.json` & `.pdf`) lokal | Jawaban `AI+` selalu menyertakan sitasi sumber terstruktur (`[S1]`, `[S2]`) |
| Sherpa-ONNX (`1.13.4`) & openSMILE (`3.0.2`) | STT luring (Indonesia/Inggris), VAD, diarisasi, dan ekstraksi prosodi (`F0`, `eGeMAPS`) | Analisis percakapan `Verbatim+` lokal tanpa mengirim rekaman audio keluar |
| Room Database (`2.7.2` + SQLCipher `4.17.0`) & SAF | Penyimpanan terenkripsi lokal (migrasi teruji `v15 → v26`) & arsip ZIP | Melindungi kerahasiaan data penelitian dengan ekspor/impor portabel terverifikasi SHA-256 |
| OWASP MASVS Hardening | Integritas APK, proteksi JNI, SHA-256 aset katalog, dan `AndroidKeyStore` | Melindungi keutuhan build dan berkas protokol asesmen luring |

---

## E. Application Features

1. **Real-Time PPG Stress Detection (`Home` & `History`):** Sesi 300 detik dari Galaxy Watch (inti analisis 240 detik, window 180 detik, maks. 7 window valid) dengan evaluasi ONNX independen untuk `ppg_green` dan `ppg_ir` (`ppg_red` di panel lipat `Detail pengukuran`), *timeout* data awal 20 detik, penggantian sesi Watch usang otomatis (`PpgSessionController`), dan histori kalender.
2. **Galaxy Watch5 Pro Integration (`:wear`):** Aplikasi Wear OS pendamping dengan dukungan izin kesehatan Wear OS 6 (`READ_SKIN_TEMPERATURE`, `READ_HEART_RATE`, `READ_HEALTH_DATA_IN_BACKGROUND`), *flush* periodik suhu kulit 30 detik untuk pengumpulan saat layar mati, dan sinkronisasi *Wear Data Layer*.
3. **Verbatim+ Clinical Workspace:** Perekaman audio lokal, grafik waveform & pitch F0 konsisten (metrik teknis `RMS`/`ZCR`/`Clipping`/`openSMILE` terlipat di `Detail akustik`), tombol **`Hubungkan Watch`** di tengah sesi tanpa memutus audio, kontrol sticky `Jeda` / `Tandai` / `Hentikan & simpan`, penghentian andal dari notifikasi latar belakang (`UnifiedSessionNotificationReceiver`), transkripsi & diarisasi lokal, pemutaran audio sinkron, serta ekspor TXT/CSV/PDF/ZIP.
4. **Kubios-Inspired PRV Analytics & Comparable Trends:** Analisis PRV per kanal independen (`Mean/Median PPI`, `SDNN (N-1)`, `RMSSD`, `pNN50`, `SD1`/`SD2`, *Poincaré plot*, tachogram interval nadi, guardrail spektral `LF/HF` ≥ 300 detik & kualitas ritme), serta `History → Tren PRV Terbanding` terpisah per protokol, kanal PPG, dan pemakai Watch.
5. **Continuous Skin Temperature Monitoring (`CANDIDATE_OBSERVE_ONLY`):** Pemantauan suhu kulit dan suhu sekitar kontinu langsung dari Galaxy Watch5 Pro (`Menunggu → Kalibrasi → Aktif`, `Δ°C` terhadap baseline, grafik termal live, dan ringkasan Review `Median`, `Rentang`, `Sekitar`, `Valid N/N`) dengan kebijakan observasional non-diagnostik (`autoMarkerEnabled = false`).
6. **Psychometric Assessment (`40` Instrumen) & Projective Canvas:** 40 alat tes kognitif, kepribadian, sikap kerja, skrining eksploratif, minat, dan proyektif (`Wartegg`, `Rorschach`, `HTP`, `DAP`, `Baum`) dengan kanvas digital, grafik khusus instrumen, dan visi multimodal Gemma 4 lokal.
7. **AI Counselor (`AI+`):** Asisten percakapan luring berbasis RAG (`AdaptiveCounselingRouter`) dengan sitasi sumber lokal, *Text-to-Speech* opsional, isolasi per partisipan, dan kontrol persetujuan data.
8. **Security, Offline-First & Data Portability:** 100% pemrosesan di perangkat, enkripsi SQLCipher + `AndroidKeyStore`, serta ekspor/impor arsip SAF ZIP terverifikasi SHA-256.

---

## F. Application Screenshots

Tangkapan layar pemantauan biosinyal, suhu kulit kontinu, dan analisis PRV diambil langsung dari perangkat fisik berpasangan **POCO X7 Pro (Android 16)** + **Samsung Galaxy Watch5 Pro (`SM-R920`, Wear OS 6)**; tangkapan layar Bank Psikotes dan `AI+` menggunakan data demonstrasi anonim.

| Home — Live PPG Green & IR (Watch5 Pro) | Home — Hasil ONNX Independen 5 Menit |
| :---: | :---: |
| <img src="docs/screenshots/home-monitoring-watch5pro.png" alt="Live PPG Green dan IR dari Galaxy Watch5 Pro" width="260" /> | <img src="docs/screenshots/home-result-watch5pro.png" alt="Hasil inferensi ONNX Green dan IR independen" width="260" /> |
| Aliran PPG Green (`25,2 Hz`) dan IR (`100,4 Hz`) live saat sesi 300 detik berlangsung. | Hasil klasifikasi independen Green & IR yang lolos SQA (`7/7` window inti) beserta sinyal terfilter. |

| Verbatim+ — Live PPG, Suhu Kulit & PRV | Verbatim+ — Review Multimodal & Suhu Kulit |
| :---: | :---: |
| <img src="docs/screenshots/verbatim-live-skintemp-watch5pro.png" alt="Live PPG, Suhu Kulit 35.0 C Aktif, dan PRV" width="260" /> | <img src="docs/screenshots/verbatim-review-skintemp-watch5pro.png" alt="Review sesi Verbatim+ dengan Median BPM dan Suhu Kulit" width="260" /> |
| Suhu kulit kontinu aktif (`35,0 °C`, `↑ 0,3 °C baseline`), gelombang PPG Green, dan `RMSSD`/`SDNN` live. | Ringkasan pascasesi `5:59`: `Median BPM 76`, `Median suhu kulit 34,7 °C` (`34,3–35,0 °C`, `Valid 5/5`), dan timeline sinkron. |

| Verbatim+ — Analisis PRV & Poincaré Plot | History — Ringkasan & Tren PRV Terbanding |
| :---: | :---: |
| <img src="docs/screenshots/verbatim-prv-poincare-watch5pro.png" alt="Tachogram PPI dan Poincare plot PRV" width="260" /> | <img src="docs/screenshots/history-prv-trends.png" alt="History sesi stres dan Tren PRV Terbanding" width="260" /> |
| Tachogram PPI, *Poincaré plot* (`n = 322`, `SD1`/`SD2`), dan guardrail kualitas analisis frekuensi. | Ringkasan harian, tren mingguan, dan tren PRV terbanding terpisah menurut protokol, kanal, dan pemakai Watch. |

| Bank Psikotes (`40` Instrumen) | AI Counselor (`AI+`) Offline RAG |
| :---: | :---: |
| <img src="docs/screenshots/phone-assessments-v0.1.8-rc1.png" alt="Bank Psikotes 40 Instrumen" width="260" /> | <img src="docs/screenshots/phone-ai-counselor-v0.1.8-rc1.png" alt="AI Counselor Gemma 4 Offline" width="260" /> |
| Katalog 40 instrumen psikometri, filter kategori, pencarian, dan riwayat hasil tersimpan. | Diskusi hasil asesmen berbasis sitasi materi konseling menggunakan Gemma 4 luring. |

---

## G. Installation & Getting Started

1. **Bangun dari Source atau Unduh APK Rilis:**
   - Bangun lokal:
     ```powershell
     .\gradlew.bat :app:assembleProductionDebug :wear:assembleProductionDebug
     ```
   - Atau unduh [`stress-detector-android-v0.1.8-rc1.apk`](https://github.com/Adrian463588/android-stress-detection/releases/download/android-v0.1.8-rc1/stress-detector-android-v0.1.8-rc1.apk) dan [`stress-detector-wear-v0.1.2-rc1.apk`](https://github.com/Adrian463588/android-stress-detection/releases/download/android-v0.1.8-rc1/stress-detector-wear-v0.1.2-rc1.apk), lalu verifikasi digest pada [`SHA256SUMS-v0.1.8-rc1.txt`](docs/releases/SHA256SUMS-v0.1.8-rc1.txt).
2. **Instal Aplikasi Android (Preservasi Data):**
   ```powershell
   adb install -r -d app-production-debug.apk
   ```
3. **Instal Aplikasi Pendamping Galaxy Watch (Preservasi Data):**
   ```powershell
   adb -s <serial-atau-ip-watch> install -r -d wear-production-debug.apk
   ```
   *(Pada Wear OS 6 / Android 16, pastikan izin `BODY_SENSORS`, `READ_HEART_RATE`, dan `READ_SKIN_TEMPERATURE` aktif agar aliran PPG, HR, dan suhu kulit kontinu berjalan penuh.)*
4. **Hubungkan Perangkat & Siapkan Model Offline:** Berikan izin onboarding di layar *Home*, pasangkan Galaxy Watch pada akun Wear OS yang sama, dan hubungkan folder model lokal (*Gemma 4* & *Sherpa-ONNX*) melalui **Profile → Penyimpanan offline**.
5. **Jalankan Fitur Utama & Kelola Data:** Akses 40 alat tes di **AI+ (⋮) → Asesmen psikometri**, rekam sesi konseling di **Verbatim+**, pantau sesi PPG 5 menit di **Home / History**, dan kelola cadangan terenkripsi di **Profile → Data lokal**.

---

## H. Verification, Privacy & Limitations

Seluruh data asesmen, audio, biosinyal, dan percakapan disimpan di penyimpanan internal terenkripsi (`Room SQLCipher` + `AndroidKeyStore`) tanpa telemetri *cloud*.

| Area Fitur | Status Verifikasi Saat Ini | Keterangan & Batasan Nyata |
|---|---|---|
| Deteksi Stres PPG 5 Menit (`Home` & `History`, ONNX Green & IR) | **Terverifikasi Dual-Device (POCO X7 Pro + Watch5 Pro)** | Sesi fisik 300 dtk lulus (`7/7` window inti Green & IR, `0` batch hilang, tahan layar mati) & paritas ONNX perangkat (`133/133` `androidTest`). |
| `Verbatim+` (Audio, Pitch F0, Sherpa STT, PRV Kubios, Mid-Session Watch Reconnect, Notifikasi Stop) | **Terverifikasi Dual-Device (POCO X7 Pro + Watch5 Pro)** | Transkripsi luring, konsistensi F0, koneksi ulang Watch tanpa memutus audio, penghentian dari notifikasi, dan paritas numerik PRV terhadap NumPy/SciPy terverifikasi. |
| Pemantauan Suhu Kulit Kontinu (`SKIN_TEMPERATURE_CONTINUOUS`) | **Terverifikasi Dual-Device (Watch5 Pro, `CANDIDATE_OBSERVE_ONLY`)** | Sesi fisik `5:59` pada Watch5 Pro (layar mati) menghasilkan `5/5` sampel valid (`34,3–35,0 °C`, `↑ 0,3 °C baseline`, `Sekitar: 35,2 °C`); penanda otomatis tetap nonaktif sesuai kebijakan observasi. |
| 40 Instrumen Psikometri, Kanvas Proyektif & `AI+` RAG | **Terverifikasi (Software & Perangkat Ponsel)** | Skor tanpa tabel norma resmi ditampilkan sebagai **skor mentah/eksploratif**; uji *active stylus* (`S Pen`), soak 60–120 menit, dan *expert judgment* psikolog klinis masih tertunda. |

---

## I. License & Usage Restrictions

Karya perangkat lunak asli dalam repositori ini didistribusikan di bawah ketentuan khusus [**Research, Educational and Non-Commercial Use Only License**](LICENSE):

- **Penggunaan yang Diizinkan:** Pembelajaran pribadi, kegiatan akademik dan pengajaran, penelitian ilmiah nonkomersial, serta evaluasi purwarupa akademik. Modifikasi dan distribusi ulang secara nonkomersial diperbolehkan selama mencantumkan atribusi kepada penulis asli (**Adrian Syah Abidin**), mempertahankan pemberitahuan hak cipta, dan menerapkan ketentuan lisensi yang sama.
- **Larangan Tegas:**
  1. Dilarang menjual, memonetisasi, menyewakan, atau menggunakan perangkat lunak ini untuk keperluan komersial dalam bentuk apa pun tanpa izin tertulis dari pemegang hak cipta.
  2. Dilarang menggunakan aplikasi ini beserta seluruh keluaran biosinyal, skor psikotes, atau jawaban `AI+` sebagai layanan konsultasi, konseling, asesmen psikologis resmi, diagnosis, maupun terapi profesional terhadap klien atau pasien nyata.
- **Klarifikasi Status Lisensi:** Lisensi khusus ini menjadikan repositori ini berstatus **perangkat lunak riset akademik *source-available*** — **bukan** GPL-3.0 dan **bukan** lisensi *Open Source* menurut definisi OSI.
- **Komponen Pihak Ketiga & Hak Cipta Instrumen Tes:** Pustaka *open-source* pihak ketiga, `openSMILE 3.0.2`, SDK Samsung/Google, bobot model AI eksternal, serta hak kekayaan intelektual alat tes psikometri penerbit tetap tunduk pada lisensi dan pemiliknya masing-masing sebagaimana dirinci dalam [**THIRD_PARTY_NOTICES.md**](THIRD_PARTY_NOTICES.md).

---

## J. Author

<div align="center">

**Developed by Adrian Syah Abidin**  
Copyright © 2026 Adrian Syah Abidin.

</div>
