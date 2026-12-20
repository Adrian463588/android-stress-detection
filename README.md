<div align="center">

<img src="docs/assets/stress-detector-banner.png" alt="Stress Detector — Integrated Android, Galaxy Watch, and Windows Desktop Platform" width="100%" />

# Stress Detector

**Offline-first stress tracking, psychometric screening, and counseling review across Galaxy Watch5 Pro, Android, Home Screen Widgets, and Windows Desktop.**

[![Release v0.2.1](https://img.shields.io/badge/release-v0.2.1-0D9488?style=for-the-badge)](docs/releases/v0.2.1.md)
[![Windows Desktop](https://img.shields.io/badge/Windows-v0.2.1%20(MSI%2FNSIS%2FEXE)-1D4ED8?style=for-the-badge&logo=windows)](https://github.com/Adrian463588/android-stress-detection/releases/tag/v0.2.1)
[![Android Phone](https://img.shields.io/badge/Android-v0.2.1%20(16)-16A34A?style=for-the-badge&logo=android)](https://github.com/Adrian463588/android-stress-detection/releases/tag/v0.2.1)
[![Wear OS](https://img.shields.io/badge/Wear%20OS-v0.1.2--rc1%20(3)-0F766E?style=for-the-badge&logo=wearos)](wear/build.gradle)
[![Android CI](https://github.com/Adrian463588/android-stress-detection/actions/workflows/android-ci.yml/badge.svg)](https://github.com/Adrian463588/android-stress-detection/actions/workflows/android-ci.yml)
[![Publication Safety](https://github.com/Adrian463588/android-stress-detection/actions/workflows/publication-safety.yml/badge.svg)](https://github.com/Adrian463588/android-stress-detection/actions/workflows/publication-safety.yml)
[![License](https://img.shields.io/badge/license-Non--Commercial%20Research-B45309?style=for-the-badge)](LICENSE)

> **Clinical Scope Notice:** Stress Detector is a research and counseling **decision-support** workstation. PPG-derived PRV, peripheral skin temperature, acoustic arousal cues, screening psychometrics, and facial/posture movement cues are **not** medical diagnoses or deception/polygraph indicators.

</div>

---

## Quick Download & Install

| Platform | Package | Version (`versionCode`) | Notes | Download Link |
| --- | --- | --- | --- | --- |
| **Windows x64** | WiX MSI Installer (`.msi`) | `0.2.1` | Enterprise/standard Windows Installer (`12.72 MB`, unsigned) | [`stress-detector-setup-0.2.1-x64.msi`](https://github.com/Adrian463588/android-stress-detection/releases/download/v0.2.1/stress-detector-setup-0.2.1-x64.msi) |
| **Windows x64** | NSIS Setup Installer (`.exe`) | `0.2.1` | Guided desktop setup (`9.04 MB`, unsigned) | [`stress-detector-setup-0.2.1-x64.exe`](https://github.com/Adrian463588/android-stress-detection/releases/download/v0.2.1/stress-detector-setup-0.2.1-x64.exe) |
| **Windows x64** | Standalone Portable (`.exe`) | `0.2.1` | Runs offline without install (`20.39 MB`, unsigned) | [`stress-detector-desktop-0.2.1-win-x64.exe`](https://github.com/Adrian463588/android-stress-detection/releases/download/v0.2.1/stress-detector-desktop-0.2.1-win-x64.exe) |
| **Android Phone (`minSdk 26`)** | Release APK | `0.2.1` (`16`) | R8-minified monitoring, Verbatim+, AI+, Widgets (`338.44 MB`) | [`stress-detector-android-v0.2.1.apk`](https://github.com/Adrian463588/android-stress-detection/releases/download/v0.2.1/stress-detector-android-v0.2.1.apk) |
| **Android Phone (`minSdk 26`)** | Debug APK | `0.2.1` (`16`) | Device QA and logcat inspection (`366.78 MB`) | [`stress-detector-android-v0.2.1-debug.apk`](https://github.com/Adrian463588/android-stress-detection/releases/download/v0.2.1/stress-detector-android-v0.2.1-debug.apk) |
| **Galaxy Watch (`minSdk 28`)** | Wear OS APK | `0.1.2-rc1` (`3`) | Galaxy Watch4+ PPG, accel, and skin temperature (`1.82 MB`) | [`stress-detector-wear-v0.1.2-rc1.apk`](https://github.com/Adrian463588/android-stress-detection/releases/download/v0.2.1/stress-detector-wear-v0.1.2-rc1.apk) |
| **Checksums** | SHA-256 manifest | `0.2.1` | Check file integrity before installing (`622 B`) | [`SHA256SUMS-v0.2.1.txt`](https://github.com/Adrian463588/android-stress-detection/releases/download/v0.2.1/SHA256SUMS-v0.2.1.txt) |

> **Checksum & Signing Note:** Compare hashes against [`docs/releases/SHA256SUMS-v0.2.1.txt`](docs/releases/SHA256SUMS-v0.2.1.txt) before installing. Windows binaries are currently **unsigned** (SmartScreen shows `More info -> Run anyway`). Full release notes and test logs are in [`docs/releases/v0.2.1.md`](docs/releases/v0.2.1.md).

<details>
<summary>Install commands & SHA-256 checksum verification (Windows MSI/NSIS/EXE, Android, Galaxy Watch)</summary>

1. **Windows MSI Installer (interactive or silent):**

```powershell
msiexec /i .\stress-detector-setup-0.2.1-x64.msi
# Silent install:
msiexec /i .\stress-detector-setup-0.2.1-x64.msi /qn
```

2. **Android Phone & Galaxy Watch via ADB (preserves existing encrypted local sessions):**

```bash
adb install -r -d stress-detector-android-v0.2.1.apk
adb -s <watch-serial-or-ip> install -r -d stress-detector-wear-v0.1.2-rc1.apk
```

Grant `BODY_SENSORS`, `READ_HEART_RATE`, and `READ_SKIN_TEMPERATURE` on the watch, then attach your offline model directory under **Profil -> Model offline -> Folder model** on the phone.

3. **Verify SHA-256 digests locally:**

```powershell
Get-FileHash .\stress-detector-setup-0.2.1-x64.msi, .\stress-detector-setup-0.2.1-x64.exe, .\stress-detector-desktop-0.2.1-win-x64.exe, .\stress-detector-android-v0.2.1.apk, .\stress-detector-wear-v0.1.2-rc1.apk -Algorithm SHA256
```

```bash
sha256sum -c docs/releases/SHA256SUMS-v0.2.1.txt --ignore-missing
```

</details>

---

## Project Overview & Product Structure

**Stress Detector** pairs wearable biosignal recording with mobile reflection tools and an encrypted desktop review app. Everything runs locally on your device without cloud accounts.

- **Product Boundary:** **Stress Detector** is the product name across `desktop`, `android`, and `wear`. **Verbatim+** is a counseling workspace inside the app, not a separate product.
- **Locked Clinical Protocol:** 5-minute watch recordings capture `300 s` of optical PPG, analyze the `[30 s, 270 s)` core using `180 s` sliding windows (`10 s` stride), run independent `Green` and `IR` ONNX models (`Red` stays as a diagnostic reference), and filter windows through SQA quality checks.
- **How Data Stays Private:** Recordings and notes stay inside encrypted SQLCipher 4 storage (`Room v27`), portable `.spba` v2 archives (`PBKDF2-HMAC-SHA256` + `AES-256-GCM`), private-LAN TLS 1.3 links, and `127.0.0.1` loopback Ollama inference. Clinician notes and restricted psychometric answer keys never enter research CSVs or AI prompts.

```text
Stress Detector Platform
├── Wear OS App (wear, minSdk 28)
│   └── Continuous Optical PPG (Green / IR / Red), Accelerometer & Skin Temperature
├── Android Companion (app + shared + inference, minSdk 26)
│   ├── Beranda                # Live 5-minute stress monitoring & watch readiness
│   ├── Riwayat                # Daily/weekly stress & recovery trends + session log
│   ├── Verbatim+              # Dual-speaker offline ASR, live PRV/temp & optional camera cues
│   ├── AI+                    # Offline local LLM counselor, CBT/REBT prompts & knowledge base
│   ├── Profil                 # Offline model loader, encrypted .spba v2 export & PC LAN link
│   └── Home Screen Widgets    # Glance Stress & Biometrics Widget + AI/REBT-CBT Reminder Widget
└── Windows Desktop Workstation (desktop, Tauri v2 + Rust)
    ├── Sessions & Backup      # Browse imported sessions, inspect/restore .spba v2 vaults
    ├── Physiology & Scales    # PRV Poincare/Welch PSD, skin temp slope & interactive psychometrics
    ├── Verbatim+ Review       # Transcript correction, multimodal arousal timeline & CSV/HTML/PDF export
    ├── Assistive AI+ & KB     # Streaming loopback Ollama grounded in active session + 11 KB guides
    └── System & Devices       # TLS 1.3 pairing, 10-model SHA-256 registry & redacted diagnostics
```

---

## Screen-by-Screen Guide

### 1. Android Phone Companion (device captures `v0.2.0`; parity tests `v0.2.1`)

| **1. Beranda** (Home) | **2. Riwayat** (History) | **3. Verbatim+** (Setup) |
| :---: | :---: | :---: |
| <img src="docs/screenshots/v0.2.0/beranda.png" alt="Android Beranda home screen" width="220" /> | <img src="docs/screenshots/v0.2.0/riwayat.png" alt="Android Riwayat history screen" width="220" /> | <img src="docs/screenshots/v0.2.0/verbatim-setup.png" alt="Android Verbatim+ setup screen" width="220" /> |
| Monitor Galaxy Watch connection readiness, grant permissions, and launch a 5-minute stress capture. | Review daily/weekly stress & recovery trends in one calm screen with calendar toggle and direct CTA. | Start sessions above the fold (`Mulai sesi`) with auto-dated titles, language selection, Watch telemetry, and 1-tap readiness fixes. |

| **4. AI+** (Offline Counselor) | **5. Profil** (Vault & Sync) | **6. Model Offline** (Asset Manager) |
| :---: | :---: | :---: |
| <img src="docs/screenshots/v0.2.0/ai-counselor.png" alt="Android AI+ counselor screen" width="220" /> | <img src="docs/screenshots/v0.2.0/profil.png" alt="Android Profil settings screen" width="220" /> | <img src="docs/screenshots/v0.2.0/profil-models.png" alt="Android Offline Model management sheet" width="220" /> |
| Grounded offline CBT/REBT guidance with immediate access to assessments and counseling KB when offline models are absent. | Manage offline models, AI knowledge base, `.spba` v2 encrypted local backups, and Windows desktop TLS 1.3 link. | Attach local model directories and verify SHA-256 checksums for LLM, Sherpa ASR, multilingual embeddings, and Voice AI+. |

### 2. Galaxy Watch5 Pro Live Telemetry & Home Screen Widgets

| Watch Live PPG Stream | 5-Min ONNX Stress Result | Verbatim+ Skin Temp | Poincaré & Welch PRV |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home-monitoring-watch5pro.png" alt="Live Galaxy Watch5 Pro monitoring" width="190" /> | <img src="docs/screenshots/home-result-watch5pro.png" alt="5-minute Watch5 Pro stress result" width="190" /> | <img src="docs/screenshots/verbatim-live-skintemp-watch5pro.png" alt="Verbatim+ live watch skin temperature" width="190" /> | <img src="docs/screenshots/verbatim-prv-poincare-watch5pro.png" alt="Poincare scatter and Welch PRV trends" width="190" /> |

- **Stress & Biometrics Glance Widget:** Displays latest stress state, toggleable Weekly / Monthly stress summaries, and latest Galaxy Watch skin temperature via `Room` + `WorkManager`.
- **AI Counselor & REBT/CBT Reminder Widget:** Provides one-tap contextual check-in prompts into `AI+` and interactive persistent REBT/CBT therapy reminders across reboots.

### 3. Windows Desktop Workstation (`v0.2.1`, Pastel Bento UI)

Synced Android sessions (via `.spba` v2 backup or TLS 1.3 private LAN link) open in the companion **Windows Desktop Workstation** across five clinical menus:

| Menu / Step | Live Desktop Screen (`v0.2.1`) | User Flow (Input -> Action -> Persisted Output) |
| --- | --- | --- |
| **Step 1 — Sessions & Backup** | <img src="docs/screenshots/v0.2.1/desktop/workstation-sessions.png" alt="Desktop Sessions and Backup workspace" width="100%" /> | **Entry & Vault Management:** Unlock via OS keyring -> review measurement and `Verbatim+` session counts -> drop a `.spba` v2 archive to inspect table row counts or restore into SQLCipher. |
| **Step 2 — Physiology & Scales** | <img src="docs/screenshots/v0.2.1/desktop/workstation-light.png" alt="Desktop Physiology and Scales workspace" width="100%" /> | **Signal & Psychometric Review:** Pick a session -> inspect PRV Poincaré (`SD1`/`SD2`) and Welch Spectral PSD (`LF`/`HF`), verify skin temperature OLS slope + warmup-median change (`Warming +0.24 °C`), and score interactive PHQ-9 / DASS-21 / PSS-10 scales with automated Item-9 safety alerts. |
| **Step 3 — Verbatim+ Review** | <img src="docs/screenshots/v0.2.1/desktop/workstation-verbatim.png" alt="Desktop Verbatim+ Multimodal Review workspace" width="100%" /> | **Multimodal Arousal & Observable Visual Review:** Search or filter speakers (`CLIENT` / `CLINICIAN`) -> edit `cleanedText` while preserving immutable `rawText` -> filter synchronized arousal markers across **Physiological** (`+8.4 bpm`), **Sound / Acoustic** (`+7.6 dB`, `ZCR 14%`), and **Stress Model** (`78%` vs baseline `34%`) -> inspect observable-only visual geometry (`Visual Quality`, `Clock Alignment`, `Needs Human Review`, collapsible runtime/model provenance) -> record append-only clinician reviews (`save` / `undo`) -> export formula-safe CSV ZIP and HTML+PDF reports (`review` notes excluded unless opted in). |
| **Step 4 — Assistive AI+ & KB** | <img src="docs/screenshots/v0.2.1/desktop/workstation-ai.png" alt="Desktop Assistive AI+ workspace" width="100%" /> | **Grounded Local Reflection:** Choose scope (`ParticipantSession` queries real SQLCipher session summaries; `RestrictedPsychometric` fails closed) -> insert CBT/REBT/WDEP/HRV reference cards from the 11-doc SQLCipher KB -> stream loopback Ollama (`127.0.0.1`) replies with instant cancel support. |
| **Step 5 — System & Devices** | <img src="docs/screenshots/v0.2.1/desktop/workstation-system.png" alt="Desktop System and Devices workspace" width="100%" /> | **Companion Link & Integrity Audit:** Toggle default-off TLS 1.3 private LAN sync -> audit SHA-256 verification status across `10` vision/behavioral models (`7` ready offline, `3` gated for external research weights) -> download `stress-detector-diagnostics-redacted.json`. |
| **Dark Mode & Command Palette** | <img src="docs/screenshots/v0.2.1/desktop/workstation-dark.png" alt="Desktop Dark Mode WCAG AA theme" width="100%" /> | **Accessible Work Env:** Toggle WCAG 2.2 AA Light/Dark Pastel Bento themes, jump between workspaces with `Ctrl+K`, or lock the encrypted vault right away with `Ctrl+L`. |

---

## End-to-End User Flow & System Architecture

### Updated End-to-End Multimodal User Flow

```mermaid
flowchart LR
    W["1. Galaxy Watch4+<br/>Optical PPG G/IR/R · Accel · Skin Temp"] -->|Wear OS Data Layer| H["2. Android Beranda<br/>Locked 300s Capture · SQA Gate"]
    H -->|Green & IR ONNX Inference| R["3. Riwayat & Glance Widgets<br/>Weekly/Monthly Stress · REBT/CBT Reminders"]
    W -->|Live Watch Stream| V["4. Android Verbatim+<br/>Sherpa ASR · openSMILE Acoustic · Optional Camera"]
    H -->|.spba v2 Archive OR TLS 1.3 LAN| D1["5. Desktop Sessions & Backup<br/>OS Keyring Unlock · SQLCipher Vault"]
    V -->|.spba v2 Archive OR TLS 1.3 LAN| D1
    D1 --> D2["6. Desktop Physiology & Scales<br/>PRV PSD · Skin Temp · Interactive PHQ-9/DASS-21"]
    D1 --> D3["7. Desktop Verbatim+ Review<br/>Physio + Sound + Model Timeline · Notes/Undo"]
    D2 --> D4["8. Desktop Assistive AI+<br/>Loopback Ollama + CBT/REBT KB"]
    D3 --> D5["9. Auditable Clinical Outputs<br/>Formula-Safe CSV ZIP · HTML · PDF · Diagnostics JSON"]
```

### Multi-Platform System Architecture

```mermaid
flowchart TD
    subgraph RML["Offline Research ML (PipelinePython)"]
        PY["NeuroKit2 + SciPy + ONNX Export<br/>Participant-Safe Split ID-01..28 / ID-29..32"]
    end

    subgraph WEAR["Wear OS Companion (wear, minSdk 28)"]
        SH["Samsung Health Sensor SDK 1.4.1<br/>PPG Green/IR/Red · Accel · Skin Temp"]
    end

    subgraph MOB["Android Companion (app + shared + inference, minSdk 26)"]
        ORT["ONNX Runtime + Signal Parity<br/>Core [30s,270s) · 180s Window / 10s Stride"]
        NATIVE["JNI C++20 Engine<br/>openSMILE 3.0.2 Acoustic Prosody · Secure File Ops"]
        MP["MediaPipe 0.10.26.1 + LiteRT 1.4.2 + CameraX<br/>MAD Visual MovementDetector"]
        ROOM["Room v27 + SQLCipher AES-256"]
        CMP["Compose Material 3 UI + Jetpack Glance Widgets"]
    end

    subgraph XFER["Encrypted Interchange Layer"]
        SPBA[".spba v2 Portable Backup<br/>PBKDF2-HMAC-SHA256 + 64 KiB AES-256-GCM"]
        TLS["Default-Off Private LAN Link<br/>TLS 1.3 rustls + Ephemeral PIN + Cert Pinning"]
    end

    subgraph DESK["Windows Desktop Workstation (desktop, Tauri 2.13 + Rust Edition 2024)"]
        CRATES["#![forbid(unsafe_code)] Rust Crates<br/>sd-domain · sd-storage · sd-archive · sd-signal<br/>sd-psychometry · sd-visual · sd-export<br/>sd-ml-runtime · sd-link"]
        KEY["Windows Credential Keyring"]
        WEB["React 19 + TypeScript 5.7 Pastel Bento UI<br/>ts-rs Generated IPC Bindings"]
        OL["127.0.0.1 Loopback Ollama Streaming"]
    end

    PY -->|Verified ONNX Models| ORT
    SH -->|Data Layer| ORT
    ORT --> ROOM
    NATIVE --> ROOM
    MP --> ROOM
    ROOM --> CMP
    ROOM --> SPBA --> CRATES
    ROOM --> TLS --> CRATES
    KEY --> CRATES
    CRATES --> WEB
    CRATES --> OL
```

---

## Entity Relationship Diagram (`Room v27` & Desktop `SQLCipher`)

The shared encrypted schema enforces full clinical provenance across mobile Room `v27` tables and desktop operational tables (`migrations.rs`):

```mermaid
erDiagram
    STRESS_SESSIONS ||--o| STRESS_SESSION_REPORTS : summarizes
    STRESS_SESSIONS ||--o{ STRESS_WINDOW_EVALUATIONS : scores_windows
    STRESS_SESSIONS ||--o{ PRV_ANALYSES : computes_prv
    STRESS_SESSIONS ||--o{ SKIN_TEMPERATURE_SAMPLES : logs_temp

    VERBATIM_SESSIONS ||--o{ TRANSCRIPT_SEGMENTS : contains_speech
    VERBATIM_SESSIONS ||--o{ REALTIME_INFERENCE_RECORDS : tracks_model
    VERBATIM_SESSIONS ||--o{ DIVERGENCE_EVENTS : marks_arousal
    VERBATIM_SESSIONS ||--o{ VISUAL_EVIDENCE : captures_cues
    VERBATIM_SESSIONS ||--o{ ANNOTATIONS : annotates
    VISUAL_EVIDENCE ||--o{ VISUAL_REVIEWS : reviewed_by
    TRANSCRIPT_SEGMENTS ||--o{ DIVERGENCE_EVENTS : aligns_utterance

    PARTICIPANT_PROFILES ||--o{ ASSESSMENT_SESSIONS : completes
    ASSESSMENT_SESSIONS ||--o| ASSESSMENT_RESULTS : produces
    CHAT_SESSIONS ||--o{ CHAT_MESSAGES : stores_turns
    DESKTOP_KB_DOCUMENTS ||--o{ DESKTOP_KB_CHUNKS : chunks_rag

    STRESS_SESSIONS {
        text sessionId PK
        text primarySensor
        text finalLabel
        real stressProbability
        text qualityTier
    }
    STRESS_WINDOW_EVALUATIONS {
        text sessionId PK
        text channel PK
        integer windowIndex PK
        real stressProbability
        text status
    }
    PRV_ANALYSES {
        text analysisId PK
        text sessionId FK
        text channel
        real rmssdMs
        real lfHfRatio
    }
    SKIN_TEMPERATURE_SAMPLES {
        text sampleId PK
        text sessionId FK
        integer elapsedMillis
        real skinTemperatureC
        integer isValid
    }
    VERBATIM_SESSIONS {
        text sessionId PK
        text sessionName
        text languageCode
        integer durationSeconds
        text watchWearerRole
    }
    TRANSCRIPT_SEGMENTS {
        text segmentId PK
        text sessionId FK
        text speakerId
        text rawText
        text cleanedText
    }
    DIVERGENCE_EVENTS {
        text eventId PK
        text sessionId FK
        text transcriptSegmentId FK
        text markerType
        real bpmDelta
        real audioBaselineDeviationDb
        real delta
    }
    VISUAL_EVIDENCE {
        text id PK
        text sessionId FK
        text path
    }
    VISUAL_REVIEWS {
        text id PK
        text sessionId FK
        text evidenceId FK
        text path
        integer revision
    }
    ASSESSMENT_SESSIONS {
        text sessionUuid PK
        text participantId FK
        text instrumentId
        integer aiContextAllowed
        text resultId FK
    }
    DESKTOP_KB_DOCUMENTS {
        text docId PK
        text corpusScope
        text title
    }
    DESKTOP_KB_CHUNKS {
        text chunkId PK
        text docId FK
        text corpusScope
        text content
    }
```

> **Schema Integrity Guarantees:** `visual_evidence` enforces an SQLite trigger preventing updates so raw cues stay immutable; clinician reviews append revisions into `visual_reviews`; `transcript_segments` preserves original ASR `rawText` separately from clinician edits in `cleanedText`; and `RestrictedPsychometric` KB scopes fail closed before AI prompt assembly.

---

## Tech Stack & Modules

| Layer | Frameworks, Libraries & Languages | Modules / Crates | Core Responsibility |
| --- | --- | --- | --- |
| **Wear OS App** | Kotlin `2.3.0`, AGP `8.13.2`, Wear OS, Samsung Health Sensor SDK `1.4.1` | `wear` (`minSdk 28`) | Continuous 3-wavelength PPG (`Green`, `IR`, `Red`), accelerometer & skin temperature acquisition with Data Layer batching |
| **Android Companion & JNI** | Kotlin `2.3.0`, Jetpack Compose M3, Glance, WorkManager, Room `v27`, SQLCipher, ONNX Runtime, Sherpa-ONNX, CameraX `1.4.1`, MediaPipe `0.10.26.1`, LiteRT `1.4.2`, CMake `3.22.1` + openSMILE `3.0.2` | `app`, `shared`, `inference` (`minSdk 26`) | 5-min stress inference, `openSMILE` prosody/acoustic extraction, dual-speaker ASR, MAD visual movement cues, 40+ psychometric scales, offline `AI+`, two Home Widgets, `.spba` v2 & TLS 1.3 client |
| **Windows Desktop Backend** | Rust Edition `2024` (`#![forbid(unsafe_code)]`), Tauri `2.13.0`, `rusqlite 0.43.0` (SQLCipher 4), `rustls 0.23.48`, `aes-gcm 0.10.3`, `pbkdf2 0.12.2`, `keyring 3.6.3`, `reqwest 0.12.28`, `tokio 1.53.3`, `zip 2.4.2`, `ts-rs 12.0.1` | 9 `sd-*` crates + `apps/desktop/src-tauri` | OS-keyring vault isolation, `.spba` v2 / `.sdsession` decryption, PRV + thermal analysis, psychometric scoring + safety checks, multimodal timeline queries, formula-safe CSV/PDF exports, loopback Ollama streaming, TLS 1.3 LAN listener |
| **Desktop Web UI & E2E QA** | React `19`, TypeScript `5.7.2`, Vite `6.0.0`, `@tauri-apps/api 2.9.0`, Playwright `1.52.0` | `desktop/apps/desktop/src`, `desktop/apps/desktop/e2e` | Light-first Pastel Bento + WCAG AA Dark mode across 5 workspaces, typed `ts-rs` IPC bindings, command palette (`Ctrl+K`), automated E2E + accessibility verification |
| **DevSecOps & CI** | GitHub Actions, Detekt `1.23.8`, ktlint `14.2.0`, Publication safety scanner | `.github/workflows/*`, `scripts/check_publication_safety.py` | Zero committed secrets/binaries/raw data gates, strict Kotlin lints, reproducible debug/release APK + desktop cross-release manifests |

---

## End-to-End All-Stack Engineering Roadmap (PM Delivery View)

| Phase | Scope & Deliverables | Stack Layers | Verification Gate | Current Status |
| --- | --- | --- | --- | --- |
| **Phase 1 — Biosignal & ML Parity** | Independent `Green`/`IR` ONNX models (`Red` diagnostic), locked `[30s,270s)` core & SQA gating | `inference`, `shared` | Proto parity test vectors & unit assertions | **VERIFIED** |
| **Phase 2 — Wear OS & Phone Stress Pipeline** | Galaxy Watch5 Pro PPG/temp streaming, 5-min monitoring & `Riwayat` history persistence | `wear`, `app`, `shared` | `:shared:test` (`45/45`), `:wear:testProductionDebugUnitTest`, Watch APK build | **VERIFIED** (Watch HIL soak `#7` external) |
| **Phase 3 — Counseling, Psychometrics, AI+ & Widgets** | Offline Sherpa ASR + `openSMILE` prosody, 40+ psychometric scales, offline `AI+`, REBT/CBT & Stress Glance Widgets | `app`, JNI C++, Glance | `:app:testProductionDebugUnitTest` (`1,031/1,031`), POCO X7 Pro ADB install & capture | **VERIFIED** |
| **Phase 4 — Encrypted Interchange (`.spba` v2 & TLS 1.3)** | Portable AES-256-GCM archives across all tables + pinned private-LAN pairing | Android sync + Rust `sd-archive` / `sd-link` | Archive round-trip, tamper detection & loopback/RFC1918 lockout tests | **VERIFIED** |
| **Phase 5 — Desktop Backend-First Workstation** | 9 `#![forbid(unsafe_code)]` library crates + Tauri app crate, Pastel Bento UI, skin-temp warmup-median fix, multimodal `Verbatim+` arousal & `ParticipantSession` AI grounding | `desktop/crates/*`, Tauri `2.13`, React `19` | `verify_all.ps1`, `4/4` Playwright E2E + `R2-A11Y`, NSIS & portable EXE offline smoke | **VERIFIED** |
| **Phase 6 — Android UI & `v0.2.0`–`v0.2.1` Releases** | One-screen `Beranda`/`Riwayat`/`Verbatim+`/`AI+`/`Profil` redesign, P0 observable-only visual observation contract (`observable_only_v2`), WiX `.msi` + NSIS `.exe` + portable `.exe`, Release/Debug APKs & `SHA256SUMS-v0.2.1.txt` | Compose M3, WiX/NSIS, GitHub Actions | `:shared:test` (`45/45`), `:app:testProductionDebugUnitTest` (`1,038/1,038`), `verify_all.ps1` (`4/4` E2E), HTTP `200` on all 7 public assets | **VERIFIED** |
| **Phase 7 — Remaining External Hardware & Signing Gates** | Sustained Watch5 Pro HIL soak (`#7`), Wi-Fi failover soak (`#8`), external research weights & annotated NME dataset (`#9`), 600dp tablet TalkBack (`#10`), Windows EV Authenticode signing (`#11`) | Physical lab hardware & external PKI/weights | Tracked in GitHub Issues `#7`–`#11` | **BLOCKED** (External hardware/signing) |

---

## Build & Test From Source

```powershell
.\gradlew.bat :app:ktlintCheck :shared:ktlintCheck :shared:test :app:testProductionDebugUnitTest :wear:testProductionDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleProductionRelease :app:assembleProductionDebug :wear:assembleProductionRelease --no-daemon
```

> **Galaxy Watch SDK Requirement:** Building `:wear` locally requires placing `samsung-health-sensor-api-1.4.1.aar` in `wear/libs/` (gitignored under vendor licensing rules). CI safely builds and tests phone/shared modules when the `.aar` is not present.

---

## Documentation, Security & License

- [Indonesian User Manual](docs/USER_MANUAL_ID.md)
- [Release Notes `v0.2.1`](docs/releases/v0.2.1.md) & [SHA-256 Checksums](docs/releases/SHA256SUMS-v0.2.1.txt)
- [Previous Release Notes `v0.2.0`](docs/releases/v0.2.0.md) & [Checksums](docs/releases/SHA256SUMS-v0.2.0.txt)
- [Security Policy](SECURITY.md) & [Third-Party Notices](THIRD_PARTY_NOTICES.md)
- **Author:** Adrian Syah Abidin (`Adrian463588` · Monorepo `HRVSkripsi/stress-detector`)
- **License:** Non-Commercial Research & Educational License — see [`LICENSE`](LICENSE).
