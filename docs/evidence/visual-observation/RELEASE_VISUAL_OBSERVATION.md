# Verbatim+ Visual Observation local evaluation

**Release status · BLOCKED.** The build is verified locally on physical Samsung Galaxy S20 Ultra (SM-G988B, Android 13) without a paired Galaxy Watch5/Pro. Paired phone+watch PPG capture, 60/120-minute paired soak, public model redistribution licensing, and independent clinical/privacy review remain acceptance gates.

## Build and rollback

The isolated branch is `feature/verbatim-visual-behavior-analysis` from `c6fe4e1d`. Phone `v0.1.9-rc1` build `10` (`app-production-debug.apk`, SHA-256 `045d36cb3dd49d37d8f627e0357a322ffff681e0731890f4440ee2ffb2ffceb6`) and Wear `v0.1.2-rc1` build `3` (`wear-production-debug.apk`, SHA-256 `8d5bbaa46907a318bb6e98a250ef5c43b1d6c05b424be55122bf66238ab284ac`) share debug signing (`fc6cc5cec1eb93984bc0cb0842b6d2f9c4bb6549f97617d42f457dc8983b55b4`). Static APK inspection confirms single `libonnxruntime.so` per ABI (`arm64-v8a`, `armeabi-v7a`, `x86_64`), verified MediaPipe task digests, zero legacy model assets, and zero `RemoteLoggingClient`/`TasksStatsProtoLogger` classes in DEX. Enable evaluation capture with `-PverbatimVisualAvailable=true`; disable capture with the rollback switch `-PverbatimVisualAvailable=false` (verified compiling cleanly while retaining additive Room v27 migration compatibility).

## Verification

- **JVM unit suites (`1,110 / 1,110 PASS`):** `shared` (45), `inference` (34), `wear` (36), `app` (995 including `VisualFeatureExtractorTest`, `VisualObservationEngineTest`, `MovementDetectorTest`, `FrameClockMapperTest`, `VisualCsvExportTest`, `VerbatimPdfReportExporterTest`).
- **Physical Samsung Galaxy S20 Ultra instrumentation (`36 / 36 PASS` baseline + `19 / 19 PASS` post-`VisualLiveEnableCard` E2E run):**
  - `VisualRuntimeBenchmarkTest` (`2/2 PASS`, 160ms pose-decimated `multimodal-behavior-v3`): latest run CPU P50 `65.41 ms` / P95 `141.57 ms` / `12.69 fps` / `+89,185 KB` PSS vs GPU P50 `72.78 ms` / P95 `190.19 ms` / `10.27 fps` / `+165,199 KB` PSS, thermal `0` (prior baseline: CPU `132.47 ms` P50), exercising `BROW_MOVEMENT`, `GAZE_HORIZONTAL`, `HEAD_YAW`, `SHOULDER_TILT`, `SHOULDER_ELEVATION`, `BODY_ORIENTATION`, `OBSCURED`, and `NO_TARGET`.
  - Combined UI/Room/Archive/PDF suite: `VisualSetupComposeTest` (4 including `320dp/200%` stacked language selector, mid-session `VisualLiveEnableCard`, & gaze/blink/body orientation disclosure), `VisualReviewComposeTest` (1), `VerbatimClinicalWorkspaceTest` (8), `VerbatimWorkspaceControlsTest` (4), plus verified `StressDatabaseMigration26To27Test` (1), `PortableUserDataArchiveInstrumentedTest` (11), `VerbatimPdfExportInstrumentedTest` (1), `AppNavigationResponsiveTest` (3), `ForegroundServiceManifestTest` (2).
- **Physical E2E visual & privacy audit:** Verified mid-session audio-only start → `Aktifkan kamera` → `Klien` + consent → `Mulai kamera` live CameraX preview & tracking activation without interrupting audio, alongside [Default-off setup](after-setup-default.png), [Opt-in framing preview](after-setup-opt-in.png), [Fixed 320dp/200% dark setup](after-dark-320dp-font200.png), [Landscape setup](after-landscape.png), [Live visual behavioral panel](after-live-visual.png), and [Multi-lane review](after-review-visual.png). Verified clean camera release (`Active Camera Clients: []`), service/notification termination (`0`/`0`), intact prior session `Verbatim 2026-11-27 03:47`, and `0` raw media files on device.

| Evaluation | Evidence |
|---|---|
| Android lint & targeted KtLint | `:app:lintProductionDebug` & `:wear:lintProductionDebug` pass; `0` KtLint violations in `visual/` and sprint-modified files |
| Acceptance by requirement | [T01–T20 matrix](../../../../docsPRDPROMPT/VerbatimPlus_Visual_Observation_Sprint/TEST_MATRIX_VERBATIM_VISUAL.md) |
| Model, fixture & runtime provenance | [Runtime decision](ADR_VISUAL_RUNTIME.md) · [Scoped SBOM](visual-sbom.cdx.json) |
| Physical S20 Ultra benchmark & Watch blockers | [Benchmark matrix](benchmark.csv) · [APK checksums](apk-checksums.json) |
| Exact operations | [Local commands](COMMANDS.md) |
| Existing feature preservation | [Parity matrix](../../../../FEATURE_PARITY_MATRIX.md) |
