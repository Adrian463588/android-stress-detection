# Release Notes — Stress Detector Android `v0.1.9-rc2` & Galaxy Watch `v0.1.2-rc1`

**Release Status:** Release Candidate (local source build, unit suite, and Samsung Galaxy S20 Ultra physical QA verified; paired Watch5 Pro soaks and human-coded FACS dataset benchmarks remain `BLOCKED`)  
**Git Tag:** `android-v0.1.9-rc2`  
**Date:** 7 December 2026

---

## Summary of Changes Since `v0.1.8-rc1` (Including `v0.1.9-rc1` & `v0.1.9-rc2`)

1. **Opt-In Verbatim+ Visual & Behavioral Observation (`multimodal-behavior-v4`)**
   - Added session-scoped, default-off camera observation in **Verbatim+** (`CameraX 1.4.1`) with separate local consent, explicit target role (`CLIENT` / `CLINICIAN`), front/back lens selection, mid-session activation (`VisualLiveEnableCard`), tap-to-lock ROI calibration, and independent microphone/Watch permission isolation.
   - Enforced zero raw video storage (`RESEARCH_VIDEO_ENABLED = false`), strict non-diagnostic scope (`FACS_AU_ENABLED = false`, `HIGH_FPS_SPOTTING_ENABLED = false`), zero biometric identity embeddings, and zero cross-modal psychological fusion scores.

2. **Shared-Backbone Multi-Head Mobile Pipeline**
   - **MediaPipe Face Landmarker (`478` landmarks / `52` blendshapes) & Pose Landmarker Lite** + pinned **LibreFace 2.0.0 INT8 ONNX** (`libreface_au_encoder_int8.onnx`, `libreface_au_intensity.onnx`, `libreface_au_presence.onnx`) + **TFHub MoveNet v4 LiteRT** (`Lightning INT8` and `Thunder FP16`) orchestrated by `VisualModelManifest` with fail-fast SHA-256 verification.
   - Added `Megc2026TemporalSpotter` (`64`-frame sliding buffer with automatic `< 60 FPS` label downgrade) and `ForensicBehaviorClassifier` (`5` blocking zones, `5` self-adaptor pacifying gestures, and postural freeze arousal).
   - Registered `openface3_multitask`, `pyfeat_student_au`, and `megc2026_tcn` as `EXTERNAL_WEIGHT_REQUIRED` until licensed external weights are bundled.

3. **4-Tier Adaptive Thermal Throttling & Batched Room Persistence**
   - Replaced hard camera shutdowns with `VisualThermalPolicy`: Tier 0 (`NOMINAL`), Tier 1 (`ADAPTIVE_STEP_DOWN`), Tier 2 (`FACE_ONLY` with `GAP(BODY, THERMAL_THROTTLED)` logging), and Tier 3 (`CRITICAL_PAUSED` with hysteresis auto-recovery and manual override CTA).
   - Added single-writer batched encrypted writes (`VisualObservationDao.insertEvidenceBatch`, max `32` rows/transaction) backed by `Room v27` (`SQLCipher`) and flush barriers on pause/stop.

4. **Append-Only Clinician Review History & Undo (`v0.1.9-rc2`)**
   - Added full encrypted `VisualReviewRevision` history tracking on `VisualRecord` without changing the `Room v27` database schema.
   - Added `VisualObservationRepository.undoLastReview(...)` so reverting a review writes a new revision instead of mutating prior records or raw observation evidence.
   - Updated `VisualReviewPanel` with an inline `"Urungkan"` action on save, collapsible `"Riwayat tinjauan (N)"` history inside `EvidenceDialog`, `"Urungkan perubahan terakhir"`, and explicit separation between measured evidence and clinician notes.
   - Kept clinician notes and review history excluded from `VisualCsvExport` (`schema_version = 4`) and session PDF reports.

5. **CI Portability, Documentation & Banner (`v0.1.9-rc2`)**
   - Guarded `LibreFace2OnnxParityTest.int8OnnxMatchesFp32ReferenceWithinMaeBudget()` with JUnit `Assume` when Python `onnxruntime` quantization artifacts are unavailable, and updated `.github/workflows/android-ci.yml` to install `pyyaml onnx onnxruntime`.
   - Added original `1600×500` Verbatim+ README banner (`docs/assets/verbatim-plus-banner.png`, vector source `docs/assets/verbatim-plus-banner.svg`), synced [`CHANGELOG.md`](../../../CHANGELOG.md), and updated [`README.md`](../../../README.md).

---

## Built APK Artifacts & Checksums

> Note: These APKs are local release-candidate build outputs verified on host and Samsung Galaxy S20 Ultra (`SM-G988B`, Android 13). Paired Watch5 Pro verification is not complete.

| Filename | Module / Build Type | Version (`versionCode`) | Size (bytes) | SHA-256 |
|---|---|---|---:|---|
| `stress-detector-android-v0.1.9-rc2.apk` (`app-production-release.apk`) | Phone Android (`productionRelease`, R8 minified) | `0.1.9-rc2` (`11`) | `354,812,112` | `308BE2A78FBFB57FF7D93634C65C912E6D256D2D23605AAC979170C4C518DF33` |
| `app-production-debug.apk` | Phone Android (`productionDebug`) | `0.1.9-rc2` (`11`) | `384,572,078` | `6DCD4C223AA2D1C88FEA10924848B5AD2118F2A58D61EB210DFE5382FB7EF9D4` |
| `stress-detector-wear-v0.1.2-rc1.apk` (`wear-production-release.apk`) | Wear OS (`productionRelease`, R8 minified) | `0.1.2-rc1` (`3`) | `1,913,146` | `58B1868015D720F47ED4F86A333CAB910E05AF530C7E840CE591F7F2C12A6CDC` |
| `wear-production-debug.apk` | Wear OS (`productionDebug`) | `0.1.2-rc1` (`3`) | `17,605,270` | `8D5BBAA46907A318BB6E98A250EF5C43B1D6C05B424BE55122BF66238AB284AC` |

See [`SHA256SUMS-v0.1.9-rc2.txt`](SHA256SUMS-v0.1.9-rc2.txt).

---

## Verification Summary (`v0.1.9-rc2`)

| Check | Status | Observed Result |
|---|---|---|
| JVM unit tests (`:shared`, `:inference`, `:wear`, `:app`) | **PASS** | `1,129 / 1,129` PASS (`shared` 45, `inference` 34, `wear` 36, `app` 1,014; `0` failures, `0` skipped) |
| Android Lint (`:app:lintProductionDebug`, `:wear:lintProductionDebug`, `lintVitalProductionRelease`) | **PASS** | Zero lint errors; release and debug APKs built (`exit 0`) |
| Feature rollback compile (`-PverbatimVisualAvailable=false :app:compileProductionDebugKotlin`) | **PASS** | `ROLLBACK_EXIT=0` |
| Physical instrumentation (Galaxy S20 Ultra, Android 13, `adb install -r -d`) | **PASS** | `33 / 33` PASS in `64.675 s` (`VisualSetupComposeTest` 6, `VisualReviewComposeTest` 2, `VisualRuntimeBenchmarkTest` 2, `VerbatimWorkspaceControlsTest` 4, `AppNavigationResponsiveTest` 3, `StressDatabaseMigration26To27Test` 1, `PortableUserDataArchiveInstrumentedTest` 11, `VerbatimReviewCuesTest` 2, `ForegroundServiceManifestTest` 2); `Active Camera Clients: []`, `0` running services, `0` raw stored media files |
| Publication safety unit suite (`android/scripts/test_publication_safety.py`) | **PASS** | `9` tests (`8` passed, `1` skipped) |
| Paired Galaxy Watch5 Pro live session, `60/120` min soak, & `S Pen` hardware checks | **BLOCKED** | Paired Watch5 Pro & POCO X7 Pro unavailable in this session |
| Human-coded FACS AU (`DISFA`/`BP4D`) & `>= 60 FPS` micro-expression (`SAMM`/`CASME II`) benchmarks | **BLOCKED** | External research datasets and licensed external model weights not bundled |
