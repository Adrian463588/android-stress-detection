<div align="center">

![Stress Detector — Integrated Physiological, Behavioral & AI-Assisted Analysis Workstation](docs/assets/stress-detector-banner.png)

# Stress Detector — Android & Wear OS Companion

Offline Android & Galaxy Watch companion for **Stress Detector**, combining 5-minute PPG stress classification, the **Verbatim+** counseling audio/diarization & opt-in visual workspace, Kubios-inspired PRV, 40 psychometric instruments, and local Gemma 4 RAG. Also pairs with the Windows **Stress Detector** desktop workstation ([`HRVSkripsi/stress-detector`](https://github.com/HRVSkripsi/stress-detector)).

[![Pre-release v0.1.12-rc1](https://img.shields.io/badge/Pre--release-v0.1.12--rc1%20(build%2014)-0F766E?style=for-the-badge)](https://github.com/Adrian463588/android-stress-detection/releases/tag/android-v0.1.12-rc1)
[![Desktop v0.1.2](https://img.shields.io/badge/Desktop-v0.1.2%20(Windows%20x64)-15803D?style=for-the-badge)](https://github.com/HRVSkripsi/stress-detector/releases/tag/v0.1.2)
[![Baseline v0.1.11-rc1](https://img.shields.io/badge/Baseline-v0.1.11--rc1%20(build%2013)-475569?style=for-the-badge)](https://github.com/Adrian463588/android-stress-detection/releases/tag/android-v0.1.11-rc1)
[![Android CI](https://img.shields.io/github/actions/workflow/status/Adrian463588/android-stress-detection/android-ci.yml?branch=main&style=for-the-badge&label=Android%20CI)](https://github.com/Adrian463588/android-stress-detection/actions/workflows/android-ci.yml)
[![Platform Android & Wear OS](https://img.shields.io/badge/Platform-Android%208.0%2B%20%26%20Wear%20OS%203.0%2B-334155?style=for-the-badge)](#system-requirements--build)
[![License Non-Commercial Research](https://img.shields.io/badge/License-Non--Commercial%20Research-B45309?style=for-the-badge)](LICENSE)

</div>

---

## Quick Download & Install

> **Release status:** [`android-v0.1.12-rc1`](https://github.com/Adrian463588/android-stress-detection/releases/tag/android-v0.1.12-rc1) (`versionCode 14`, [release notes](docs/releases/android-v0.1.12-rc1.md)) refines Material 3 typography hierarchy, `Ringkasan hari` 2-tier KPI cards, empty states, and single-row `SingleChoiceSegmentedButtonRow` filters in **Tren PRV Terbanding** alongside the **Home Screen Widget Suite** and Windows **Stress Detector Desktop** [`v0.1.2`](https://github.com/HRVSkripsi/stress-detector/releases/tag/v0.1.2). `:app:ktlintCheck`, `:shared:ktlintCheck`, `:shared:test` (`45/45`), `:app:testProductionDebugUnitTest` (`1,028/1,028`), `:app:lintProductionDebug`, R8 release APK, physical **POCO X7 Pro** (`2412DPC0AG`, Android 16) `connectedProductionDebugAndroidTest` (`14/14`), and live `1.0x`/`1.3x` font-scale screenshot checks all pass; **Samsung Galaxy Watch5 Pro** (`SM-R920`) runs Wear OS `0.1.2-rc1`, and paired multi-hour Watch5 Pro soak runs remain `BLOCKED`.

<div align="center">

<p>
  <a href="https://github.com/Adrian463588/android-stress-detection/releases/download/android-v0.1.12-rc1/stress-detector-android-v0.1.12-rc1.apk">
    <img src="https://img.shields.io/badge/Download-Android%20APK%20(v0.1.12--rc1)-166534?style=for-the-badge&logo=android&logoColor=white" alt="Download Android APK (v0.1.12-rc1)" />
  </a>
  &nbsp;
  <a href="https://github.com/Adrian463588/android-stress-detection/releases/download/android-v0.1.12-rc1/stress-detector-wear-v0.1.2-rc1.apk">
    <img src="https://img.shields.io/badge/Download-Galaxy%20Watch%20APK%20(v0.1.2--rc1)-166534?style=for-the-badge&logo=wearos&logoColor=white" alt="Download Galaxy Watch APK (v0.1.2-rc1)" />
  </a>
</p>

[All Releases](https://github.com/Adrian463588/android-stress-detection/releases) · [v0.1.12-rc1 Release Notes](docs/releases/android-v0.1.12-rc1.md) · [SHA-256 Checksums](docs/releases/SHA256SUMS-v0.1.12-rc1.txt) · [Desktop Workstation v0.1.2](https://github.com/HRVSkripsi/stress-detector/releases/tag/v0.1.2) · [Third-Party Notices](THIRD_PARTY_NOTICES.md)

</div>

### Install in 3 Steps

1. **Install the Phone APK (`Android 8.0+`):** Download [`stress-detector-android-v0.1.12-rc1.apk`](https://github.com/Adrian463588/android-stress-detection/releases/download/android-v0.1.12-rc1/stress-detector-android-v0.1.12-rc1.apk) directly on your device (allow *Install unknown apps*), or install via ADB preserving existing local sessions:
   ```powershell
   adb install -r -d stress-detector-android-v0.1.12-rc1.apk
   ```
2. **Optional — Install the Galaxy Watch APK (`Wear OS 3.0+`):** For live PPG, PRV, and continuous skin temperature, install [`stress-detector-wear-v0.1.2-rc1.apk`](https://github.com/Adrian463588/android-stress-detection/releases/download/android-v0.1.12-rc1/stress-detector-wear-v0.1.2-rc1.apk) on your Galaxy Watch and grant body-sensor permissions (`BODY_SENSORS`, `READ_HEART_RATE`, `READ_SKIN_TEMPERATURE`):
   ```powershell
   adb -s <watch-serial-or-ip> install -r -d stress-detector-wear-v0.1.2-rc1.apk
   ```
3. **Configure Offline Models & Home Screen Widgets:** Open **Stress Detector**, review the onboarding consents, attach your local model directory (*Gemma 4 E2B* / *Sherpa-ONNX*) under **Profile → Penyimpanan offline**, and pin **Stress & Biometrik** + **AI+ & Pengingat REBT/CBT** to your Android home screen.

### Release & Compatibility Matrix

| Component | Version (`versionCode`) | Minimum SDK | Verified Hardware | Status |
|---|---|---|---|---|
| Phone Android (`com.stressdetector`) | `0.1.12-rc1` (`14`) | Android 8.0 Oreo (API 26) | POCO X7 Pro (`2412DPC0AG`, Android 16 / API 36), Samsung Galaxy S20 Ultra (`SM-G988B`, Android 13) | Pre-release (`1,028` app + `45` shared JVM · `ktlintCheck` · `lint` · R8 APK · `14/14` POCO `androidTest` · `1.0x`/`1.3x` live visual pass; paired Watch5 Pro soak `BLOCKED`) |
| Phone Android Baseline (`com.stressdetector`) | `0.1.11-rc1` (`13`) | Android 8.0 Oreo (API 26) | POCO X7 Pro (`2412DPC0AG`, Android 16) | Prior pre-release (`13/13` `androidTest` + Home Screen Widget Suite) |
| Galaxy Watch (`com.stressdetector`) | `0.1.2-rc1` (`3`) | Wear OS / Android 9.0 (API 28) | Samsung Galaxy Watch5 Pro (`SM-R920`, Wear OS 6) | Verified live PPG, HR, PRV & continuous skin temp |
| Windows Desktop (`Stress Detector`) | `0.1.2` | Windows 10/11 x64 | Workstation x64 | Signed-off via [`HRVSkripsi/stress-detector`](https://github.com/HRVSkripsi/stress-detector/releases/tag/v0.1.2) (`44/44` Rust · `4/4` Playwright · live EXE & NSIS verified) |

---

## Project Overview

**Stress Detector** keeps all biosignal, speech, visual, and psychometric computation offline on the device (**Verbatim+** serves as a dedicated counseling, transcript, and evidence-review workspace inside the app):

- **Home & History:** Fixed 300 s PPG stress classification (`[30, 270)s` core window, 180 s window, 10 s stride, max `7` valid windows) running independent ONNX models for `ppg_green` and `ppg_ir` (`ppg_red` diagnostic panel).
- **Verbatim+ Clinical Workspace:** Synchronizes local microphone PCM, *Sherpa-ONNX* transcription/diarization, *openSMILE* `F0`/prosody, live Watch PPG/BPM/temperature, Kubios-inspired PRV (`PPI`, `RMSSD`, `SDNN`, `pNN50`, `SD1/SD2`, *Poincaré plot*), and optional opt-in camera observation.
- **Psychometric Bank (`40` Instruments) & `AI+` Offline RAG:** Deterministic scoring, unified `MotionEvent` projective drawing canvas, and cited counseling assistance via local *Gemma 4 E2B*.
- **Home Screen Widget Suite:** Two resizable Material 3 Day/Night widgets (**Stress & Biometrik** for latest stress state, weekly/monthly aggregation toggle, and synced Galaxy Watch skin temperature; **AI+ & Pengingat REBT/CBT** for quick non-diagnostic counselor prompts and rotating daily REBT/CBT exercise reminders via `WorkManager` + boot reconciliation).

> **Clinical & Scientific Guardrails:** All outputs support human observation and research education only (**decision-support**). The app does **not** perform clinical diagnosis, lie detection, emotion classification, biometric identification, or cross-modal psychological scoring. Camera blendshapes and research ONNX AU outputs stay explicitly separated from validated human-coded FACS benchmarks (`FACS_AU_ENABLED = false`), and zero raw video frames are saved (`RESEARCH_VIDEO_ENABLED = false`).

---

## Menu & Feature Screenshots

Main menu screenshots come from physical **POCO X7 Pro + Samsung Galaxy Watch5 Pro (`SM-R920`)** (`v0.1.8-rc1`). Opt-in visual observation screens come from **Samsung Galaxy S20 Ultra (`SM-G988B`, Android 13)**.

### 1. Home — Live PPG & 5-Minute Stress Result

| Live PPG Green & IR (`Watch5 Pro`) | Independent 5-Minute ONNX Result |
| :---: | :---: |
| <img src="docs/screenshots/home-monitoring-watch5pro.png" alt="Home — Live PPG Green dan IR dari Galaxy Watch5 Pro" width="250" /> | <img src="docs/screenshots/home-result-watch5pro.png" alt="Home — Hasil inferensi ONNX Green dan IR independen" width="250" /> |

### 2. History & Verbatim+ Physiological / PRV Telemetry

| History PRV Trends | Live PRV & Skin Temperature (`35.0 °C`) | Kubios-Inspired Poincaré Plot |
| :---: | :---: | :---: |
| <img src="docs/screenshots/history-prv-trends.png" alt="History — Tren PRV Terbanding" width="220" /> | <img src="docs/screenshots/verbatim-live-skintemp-watch5pro.png" alt="Verbatim+ — Live PPG dan Suhu Kulit" width="220" /> | <img src="docs/screenshots/verbatim-prv-poincare-watch5pro.png" alt="Verbatim+ — Poincare plot PRV" width="220" /> |

### 3. Verbatim+ Opt-In Visual & Behavioral Observation

| Opt-In Setup & Lens Toggle | Live Observation (Landmarks & Thermal Mode) | Multi-Lane Timeline & Review |
| :---: | :---: | :---: |
| <img src="docs/evidence/visual-observation/after-setup-opt-in.png" alt="Verbatim+ Setup — Opt-in preview kamera dan lensa" width="220" /> | <img src="docs/evidence/visual-observation/after-live-visual.png" alt="Verbatim+ Live — Landmark wajah, postur bahu, dan mode hemat panas aktif" width="220" /> | <img src="docs/evidence/visual-observation/after-review-visual.png" alt="Verbatim+ Review — Timeline observasi visual multi-jalur" width="220" /> |

### 4. AI+ Offline Counselor, Psychometric Bank & Profile Vault

| Psychometric Bank (`40` Tests) | `AI+` Offline Gemma 4 RAG | Profile & Encrypted Vault |
| :---: | :---: | :---: |
| <img src="docs/screenshots/phone-assessments-v0.1.8-rc1.png" alt="Bank Psikotes 40 Instrumen" width="220" /> | <img src="docs/screenshots/phone-ai-counselor-v0.1.8-rc1.png" alt="AI Counselor Gemma 4 Offline" width="220" /> | <img src="docs/screenshots/phone-profile-v0.1.8-rc1.png" alt="Profile — Kesiapan model offline dan arsip SAF ZIP" width="220" /> |

---

## Architecture & Visual Pipeline

```mermaid
flowchart TD
    W["Galaxy Watch (Wear OS)<br/>PPG Green/IR/Red, HR, ACC & Skin Temp"] -->|Wear Data Layer| P["PPG Processor & ONNX Engine<br/>5-Min Stress Detection (Home & History)"]
    U["Psychometric Bank (40 Tests)<br/>Deterministic & Projective Canvas"] --> S["Scoring & Kinematics"]
    W -->|Live PPG, PRV & Temp| VP["Verbatim+ Workspace<br/>Audio, F0, Sherpa STT/Diarization, PRV & Opt-In Camera"]
    C["Opt-In Camera (CameraX)<br/>MediaPipe 478 + LibreFace 2.0 INT8 + MoveNet LiteRT"] -->|Transient Memory Frames| VE["VisualObservationEngine<br/>30s Median+MAD, Thermal Policy & Batch Flush"]
    VE -->|Encrypted Evidence Events| VP
    P & S & VP -->|Consented Context Only| AI["AI+ Offline Counselor<br/>Local Gemma 4 E2B + Hybrid RAG"]
    P & S & VP & AI --> DB["Encrypted Local Storage (Room v27 + SQLCipher)<br/>PDF/CSV/TXT Export & SHA-256 SAF ZIP Archive"]
```

### Shared-Backbone Visual Processing & Robust Baseline

Running multiple full vision backbones simultaneously drains battery and heats mobile devices quickly. **Verbatim+ (`multimodal-behavior-v4`)** runs MediaPipe `FaceLandmarker` (`478` landmarks + iris gaze) once per frame, feeds a `224×224` aligned face crop into dynamic-INT8 **LibreFace 2.0 ONNX**, decimates pose tracking (`160 ms`) through TFHub **MoveNet Lightning INT8** (`2.89 MB`) / **Thunder FP16** (`12.58 MB`) on LiteRT (`1.4.2`), buffers `64` frames in `Megc2026TemporalSpotter`, and steps down cleanly under [`VisualThermalPolicy.kt`](app/src/main/java/com/stressdetector/mobile/visual/processing/VisualThermalPolicy.kt).

<details>
<summary><strong>Movement Calibration & Hysteresis Details (`MovementDetector.kt`)</strong></summary>

Each visual signal stream spends `CALIBRATION_MS = 30,000 ms` collecting calm resting frames, computes the median `b` and median absolute deviation `MAD = median(|samples - b|)`, and scales deviations with a per-feature noise floor `ε`:

$$z = \frac{|x - b|}{1.4826 \times \mathrm{MAD} + \varepsilon}$$

An observation candidate opens when `z >= 3.5` (`ON_Z`), records its apex, and closes when `z < 2.0` (`OFF_Z`). Pause/resume preserves existing calibration, while continuous tracking gaps `>= 5,000 ms` (`RESET_GAP_MS`) reset baseline calibration. Clinician review decisions and notes live in append-only encrypted revisions (`VisualReviewRevision`) with reversible undo (`Urungkan`) and are excluded from CSV and PDF exports.

</details>

---

## System Requirements & Build

- **Phone:** Android `8.0+` (API `26+`), ARM64 recommended, camera optional (audio-only works without camera permission).
- **Watch (optional):** Samsung Galaxy Watch4/5/6 running Wear OS `3.0+`.
- **Host:** JDK `17`, Android SDK (`compileSdk 35`, `NDK 28.0.13004108`, `CMake 3.22.1`), Python `3.12+` with `pyyaml`, `onnx`, `onnxruntime` for visual model setup.

```powershell
# Build debug & R8 release APKs (Phone + Wear)
.\gradlew.bat -PverbatimVisualAvailable=true :app:assembleProductionDebug :app:assembleProductionRelease :wear:assembleProductionDebug :wear:assembleProductionRelease

# Run all 1,129 JVM unit & parity tests + Lint
.\gradlew.bat -PverbatimVisualAvailable=true :shared:test :inference:testProductionDebugUnitTest :wear:testProductionDebugUnitTest :app:testProductionDebugUnitTest :app:lintProductionDebug :wear:lintProductionDebug

# Rollback compile with visual capture disabled (preserves Room v27 compatibility)
.\gradlew.bat -PverbatimVisualAvailable=false :app:compileProductionDebugKotlin

# Publication safety unit suite
python scripts/test_publication_safety.py
```

---

## Verification, Limitations & License

- **Verified (`v0.1.12-rc1`, build `14`):** `:app:ktlintCheck`, `:shared:ktlintCheck`, `:shared:test` (`45/45`), `:app:testProductionDebugUnitTest` (`1,028/1,028`), `:app:lintProductionDebug`, R8 release APK ([`SHA256SUMS-v0.1.12-rc1.txt`](docs/releases/SHA256SUMS-v0.1.12-rc1.txt)), physical POCO X7 Pro `connectedProductionDebugAndroidTest` (`14/14`), and live `1.0x`/`1.3x` font-scale screenshot verification. See [`android-v0.1.12-rc1.md`](docs/releases/android-v0.1.12-rc1.md).
- **Verified (`v0.1.11-rc1`, build `13`):** `:app:ktlintCheck`, `:shared:ktlintCheck`, `:shared:test` (`45/45`), `:app:testProductionDebugUnitTest` (`1,028/1,028`), `:app:lintProductionDebug`, R8 release APK ([`SHA256SUMS-v0.1.11-rc1.txt`](docs/releases/SHA256SUMS-v0.1.11-rc1.txt)), physical POCO X7 Pro `connectedProductionDebugAndroidTest` (`13/13`), and live widget deep-link launches (`0` fatal crashes). See [`android-v0.1.11-rc1.md`](docs/releases/android-v0.1.11-rc1.md).
- **Verified (`v0.1.10-rc1`, build `12`):** Built `:app:assembleProductionDebug` (`384,301,051` B) & R8 `:app:assembleProductionRelease` (`354,704,441` B, [`SHA256SUMS-v0.1.10-rc1.txt`](docs/releases/SHA256SUMS-v0.1.10-rc1.txt)), installed fresh debug APK (`adb install -r -d`) onto physical **POCO X7 Pro** (`2412DPC0AG`, Android 16 / API 36) with `0` crashes (`Thermal Status: 0`, `32.7 °C` skin/battery, `311,589 KB` PSS), passed `:app:connectedProductionDebugAndroidTest` (`25` passed, `1` skipped interactive SAF picker, `0` failed) and `:app:ktlintCheck :shared:ktlintCheck`, and verified **Samsung Galaxy Watch5 Pro** (`SM-R920`) on Wear OS `0.1.2-rc1`. See [`android-v0.1.10-rc1.md`](docs/releases/android-v0.1.10-rc1.md).
- **Verified (`v0.1.9-rc2`):** `1,129 / 1,129` JVM unit tests PASS (`:shared` 45, `:inference` 34, `:wear` 36, `:app` 1,014), Android Lint PASS, R8 release APKs verified ([`SHA256SUMS-v0.1.9-rc2.txt`](docs/releases/SHA256SUMS-v0.1.9-rc2.txt)), `33 / 33` physical Galaxy S20 Ultra (`SM-G988B`, Android 13) instrumentation tests PASS (`64.675 s`; CPU `P50 83.76 ms` / `P95 131.17 ms` / `11.05 fps` / `PSS +57,993 KB` / thermal `0`; GPU `P50 91.24 ms` / `P95 111.20 ms` / `10.98 fps` / thermal `0`), with `Active Camera Clients: []` and `0` raw stored media files. See [`android-v0.1.9-rc2.md`](docs/releases/android-v0.1.9-rc2.md).
- **Blocked / Open:** Paired Watch5 Pro soak runs (`60/120` min & live concurrent A/B/C benchmarks), `S Pen` hardware checks, human-coded FACS benchmarks (`DISFA`/`BP4D`), `>=60 FPS` spotting (`SAMM`/`CAS(ME)3`), external `openface3_multitask`/`pyfeat_student_au`/`megc2026_tcn` weights, physical tablet TalkBack sweep, and public model redistribution review.
- **License:** [**Research, Educational and Non-Commercial Use Only License**](LICENSE) (source-available non-commercial; not OSI Open Source). See [**`THIRD_PARTY_NOTICES.md`**](THIRD_PARTY_NOTICES.md). Copyright © 2026 **Adrian Syah Abidin**.
