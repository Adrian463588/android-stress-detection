<div align="center">

<img src="docs/assets/stress-detector-banner.png" alt="Stress Detector Android & Galaxy Watch Companion Banner" width="100%" />

# Stress Detector — Android & Wear OS Companion

**Offline-first Android and Galaxy Watch companion for 5-minute PPG stress monitoring, Home Screen therapy widgets, Verbatim+ counseling notes, 40+ psychometric scales, and local AI assistance.**

[![Android v0.2.0](https://img.shields.io/badge/Android-v0.2.0%20(15)-16A34A?style=for-the-badge&logo=android)](docs/releases/v0.2.0.md)
[![Wear OS v0.1.2-rc1](https://img.shields.io/badge/Wear%20OS-v0.1.2--rc1%20(3)-0F766E?style=for-the-badge&logo=wearos)](wear/build.gradle)
[![Android CI](https://github.com/Adrian463588/android-stress-detection/actions/workflows/android-ci.yml/badge.svg)](https://github.com/Adrian463588/android-stress-detection/actions/workflows/android-ci.yml)
[![Publication Safety](https://github.com/Adrian463588/android-stress-detection/actions/workflows/publication-safety.yml/badge.svg)](https://github.com/Adrian463588/android-stress-detection/actions/workflows/publication-safety.yml)
[![License](https://img.shields.io/badge/license-Non--Commercial%20Research-B45309?style=for-the-badge)](LICENSE)

> **Clinical Scope Notice:** Stress Detector supports self-reflection and clinical documentation. Physiological readouts (PPG-derived PRV, peripheral skin temperature, movement cues, and screening scores) are **not** medical diagnoses or deception detectors.

</div>

---

## Quick Download & Install

| App Module | Artifact | Version (`versionCode`) | Notes | Download Link |
| --- | --- | --- | --- | --- |
| **Android Phone (`minSdk 26`)** | Release APK (`354.79 MB`) | `0.2.0` (`15`) | R8-minified daily-driver build | [`stress-detector-android-v0.2.0.apk`](https://github.com/Adrian463588/android-stress-detection/releases/download/v0.2.0/stress-detector-android-v0.2.0.apk) |
| **Android Phone (`minSdk 26`)** | Debug APK (`386.25 MB`) | `0.2.0` (`15`) | QA verification & logcat debugging build | [`stress-detector-android-v0.2.0-debug.apk`](https://github.com/Adrian463588/android-stress-detection/releases/download/v0.2.0/stress-detector-android-v0.2.0-debug.apk) |
| **Galaxy Watch (`minSdk 28`)** | Wear OS APK (`1.91 MB`) | `0.1.2-rc1` (`3`) | Live PPG (`Green/IR/Red`), accel & skin temp | [`stress-detector-wear-v0.1.2-rc1.apk`](https://github.com/Adrian463588/android-stress-detection/releases/download/v0.2.0/stress-detector-wear-v0.1.2-rc1.apk) |

> Checksum manifests and cross-platform Windows Desktop release links are published in [`docs/releases/v0.2.0.md`](docs/releases/v0.2.0.md) and [`docs/releases/SHA256SUMS-v0.2.0.txt`](docs/releases/SHA256SUMS-v0.2.0.txt).

### Install in 3 Steps

1. **Install Phone APK (`Android 8.0+`)** while preserving existing encrypted Room data:

```bash
adb install -r -d stress-detector-android-v0.2.0.apk
```

2. **Optional — Install Galaxy Watch APK (`Wear OS 3.0+`)** and grant `BODY_SENSORS`, `READ_HEART_RATE`, and `READ_SKIN_TEMPERATURE`:

```bash
adb -s <watch-serial-or-ip> install -r -d stress-detector-wear-v0.1.2-rc1.apk
```

3. **Verify SHA-256 checksums & attach local models:**

```powershell
Get-FileHash .\stress-detector-android-v0.2.0.apk, .\stress-detector-wear-v0.1.2-rc1.apk -Algorithm SHA256
```

Open **Stress Detector** on your phone, connect your offline model folder under **Profil → Model offline → Folder model**, and pin both Home Screen Widgets (**Stress & Biometrik** and **AI+ & Pengingat REBT/CBT**).

---

## User Flow & System Architecture

### User Journey

```mermaid
flowchart LR
    W["Galaxy Watch4+<br/>PPG Green/IR/Red + Skin Temp"] -->|Wear OS Data Layer| H["Beranda<br/>5-Min Stress Detection"]
    H --> R["Riwayat<br/>Weekly Calm & Recovery Trends"]
    H --> V["Verbatim+<br/>Voice Transcript + Live Biometrics"]
    R --> WDG["Home Screen Widgets<br/>Stress · Temp · REBT/CBT Reminders"]
    V --> P["Profil & Sync<br/>.spba v2 Backup OR TLS 1.3 LAN Link"]
    P --> PC["Windows Desktop Workstation<br/>Sessions · Physiology · Assistive AI+"]
```

### Offline-First Architecture

```mermaid
flowchart TD
    subgraph Wear["wear (minSdk 28)"]
        SH["Samsung Health Sensor SDK 1.4.1<br/>PPG + Motion + Skin Temp"]
    end

    subgraph Phone["app + inference + shared (minSdk 26)"]
        ML["Independent Green & IR ONNX Inference<br/>Core Window [30s, 270s) · 180s/10s"]
        DB["Room v27 + SQLCipher Vault"]
        UI["Jetpack Compose Material 3<br/>Beranda · Riwayat · Verbatim+ · AI+ · Profil"]
        GL["Jetpack Glance Widgets + WorkManager"]
        LINK["Encrypted .spba v2 & TLS 1.3 Client"]
    end

    SH --> ML --> DB
    DB --> UI
    DB --> GL
    DB --> LINK
```

---

## Menu-by-Menu Visual Walkthrough (`v0.2.0`)

Captured directly on physical **POCO X7 Pro (`2412DPC0AG`, `versionCode 15`)** after clean UI/UX anti-slop redesign:

| **Beranda** (Home) | **Riwayat** (History) | **Verbatim+** (Session Setup) |
| :---: | :---: | :---: |
| <img src="docs/screenshots/v0.2.0/beranda.png" alt="Android Beranda screen v0.2.0" width="220" /> | <img src="docs/screenshots/v0.2.0/riwayat.png" alt="Android Riwayat screen v0.2.0" width="220" /> | <img src="docs/screenshots/v0.2.0/verbatim-setup.png" alt="Android Verbatim+ setup screen v0.2.0" width="220" /> |
| Sensor status, permission prompt, and 5-minute watch detection trigger. | Single-screen summary card, stress/recovery trend, and unified empty CTA. | Above-the-fold `Mulai sesi`, auto-dated title, compact Watch/camera toggles, and 1-tap readiness fix. |

| **AI+** (Offline Counselor) | **Profil** (Settings & Sync) | **Model Offline** (Local Models) |
| :---: | :---: | :---: |
| <img src="docs/screenshots/v0.2.0/ai-counselor.png" alt="Android AI+ screen v0.2.0" width="220" /> | <img src="docs/screenshots/v0.2.0/profil.png" alt="Android Profil settings screen v0.2.0" width="220" /> | <img src="docs/screenshots/v0.2.0/profil-models.png" alt="Android Offline Model sheet v0.2.0" width="220" /> |
| Direct model download action plus quick access to assessments and counseling KB when offline. | Grouped chevron navigation for models, AI KB, encrypted local backup, and desktop sync. | Folder attachment and SHA-256 verification for offline LLM, Sherpa ASR, embeddings, and Voice AI+. |

### Galaxy Watch5 Pro Live Telemetry & PRV Views

| Live Watch Monitoring | 5-Minute Stress Result | Verbatim+ Skin Temp | Poincaré & PRV Trends |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home-monitoring-watch5pro.png" alt="Live Watch5 Pro PPG monitoring" width="190" /> | <img src="docs/screenshots/home-result-watch5pro.png" alt="5-minute Watch5 Pro stress result" width="190" /> | <img src="docs/screenshots/verbatim-live-skintemp-watch5pro.png" alt="Verbatim+ live watch skin temperature" width="190" /> | <img src="docs/screenshots/verbatim-prv-poincare-watch5pro.png" alt="Poincare scatter and Welch PRV trends" width="190" /> |

---

## Core Capabilities

- **Locked 5-Minute Stress Protocol (`Home`)**: Collects `300 s` from Galaxy Watch4+, analyzes the canonical `[30 s, 270 s)` core using `180 s` sliding windows (`10 s` stride), runs independent `Green` and `IR` ONNX models (`Red` held as diagnostic reference), and applies strict SQA gating before outputting results.
- **Home Screen Widget Suite (`Glance` + `WorkManager`)**:
  - **Stress & Biometrics Widget**: Shows the latest detected stress level, toggleable Weekly / Monthly trends, and latest Galaxy Watch skin temperature.
  - **AI Counselor & REBT/CBT Reminder Widget**: Launches quick grounded check-ins (`AI+`) and tracks daily/weekly REBT & CBT therapy exercise reminders persisted across reboots.
- **Verbatim+ Counseling Workspace**: Dual-speaker offline transcription (Sherpa/Whisper), physiological marker sync, and optional opt-in visual movement cues (`Face` / `Pose` MovementDetector).
- **40+ Psychometric Scales**: Structured self-report screening tools stored inside the encrypted Room v27 SQLCipher vault with automated severity interpretation and crisis routing.
- **Private Encrypted Sync**: Portable `.spba` v2 archive (`PBKDF2-HMAC-SHA256` + `AES-256-GCM`) and optional TLS 1.3 private LAN companion sync paired via ephemeral PIN + SHA-256 certificate pinning.

---

## Compatibility Matrix & Local Verification

| Module | Package / Version | Min SDK | Verified Checks |
| --- | --- | --- | --- |
| **Phone App (`app`, `shared`, `inference`)** | `0.2.0` (`versionCode 15`) | Android 8.0 (`API 26`) | `:app:ktlintCheck`, `:shared:ktlintCheck`, `1,031` app + `45` shared + proto vector tests, `:app:lintProductionDebug`, R8 release APK, POCO X7 Pro hardware install |
| **Galaxy Watch (`wear`)** | `0.1.2-rc1` (`versionCode 3`) | Wear OS 3.0 (`API 28`) | `:wear:testProductionDebugUnitTest`, `:wear:assembleProductionRelease` (Watch thermal soak `#7` hardware-gated) |

### Build & Test From Source

```powershell
.\gradlew.bat :app:ktlintCheck :shared:ktlintCheck :shared:test :app:testProductionDebugUnitTest :wear:testProductionDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleProductionRelease :app:assembleProductionDebug :wear:assembleProductionRelease --no-daemon
```

> **Galaxy Watch SDK Requirement:** Building `:wear` locally requires placing `samsung-health-sensor-api-1.4.1.aar` in `wear/libs/` (gitignored under vendor licensing rules). CI safely falls back to building and testing phone modules when the `.aar` is not present.

---

## Documentation, Security & License

- [Indonesian User Manual](docs/USER_MANUAL_ID.md)
- [Release Notes `v0.2.0`](docs/releases/v0.2.0.md) & [SHA-256 Checksums](docs/releases/SHA256SUMS-v0.2.0.txt)
- [Security Policy](SECURITY.md) & [Third-Party Notices](THIRD_PARTY_NOTICES.md)
- **Author:** Adrian Syah Abidin (`Adrian463588`)
- **License:** Non-Commercial Research & Educational License — see [`LICENSE`](LICENSE).
