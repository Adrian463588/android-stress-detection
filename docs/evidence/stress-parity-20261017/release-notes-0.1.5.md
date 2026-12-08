# Stress Detector Phone 0.1.5 — preprocessing parity debug preview

Internal prototype; not diagnosis or clinically validated stress detection.

## Changes

- Align filtering with validated Watch recording cadence and feature extraction
  with observed endpoint cadence for the pinned 16 September model artifacts.
- Preserve indexed preprocessing fingerprints for complete session lineage.
- Recompute cleaning from raw Watch batches in the independent Python oracle;
  distinguish replay proof from fresh sensor readiness.
- Add opt-in installed-APK replay coverage. No new runtime dependencies.

## Evidence and limits

- 903 JVM tests; ktlint, detekt, production Phone/Wear lint and assembly passed.
- Final Python suite: 468 passed, no skips, one warning; Ruff passed.
- In-place update on Xiaomi 2412DPC0AG preserved data. Actual prior recording
  replay: seven Green and seven IR windows pass raw-to-clean/features/ONNX parity.
- Fresh 300-second session: Green Normal, IR insufficient signal due to a gap.
  Full capture remains NO_GO because Red diagnostic boundary timestamps conflict.
  Green-only comparison passes; it is not full-channel readiness.
- Models, calibration and thresholds are unchanged. Repeated Stress/false-positive
  concerns still need development-only model evaluation; no label was forced.
- Watch 0.1.1 is unchanged and linked from the Android README. No new Watch APK.
- AI+, Verbatim+, full accessibility and all-screen E2E were not repeated here.

Phone APK SHA-256:
`073531f002e8f9a41fd600a0629b43916331c0bac0ccb68cff7abafae9f838d3`.

Install in place with `adb -s <phone-serial> install --user 0 -r -d app-production-debug.apk`.
Never uninstall or clear data for this update. Keep the prior APK as rollback;
versioned 0.1.4/older download links remain in `android/README.md`.

See `android/docs/evidence/stress-parity-20261017/acceptance.md` for provenance,
August comparison, verification boundaries and remaining work.
