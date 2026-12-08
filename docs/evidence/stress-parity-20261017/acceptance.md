# Stress-result investigation and preprocessing repair

## Evidence boundary

The three reported Xiaomi sessions contain real, varying ONNX probabilities,
not a constant Stress label. The installed model index, manifests and ONNX
graphs match run `20260916T132736Z`. Green and IR decisions remain independent;
Red remains diagnostic. Actual PPG/SQLite captures are private outside Git.

A new complete 300-second Watch recording was captured during the user's
reported seated rest. There were seven evaluated windows per channel and no
debug-capture write loss. Python reproduced Android features and ONNX outputs
when given Android's filtered input. That initially passing v2 receipt was
**not full preprocessing parity**: it did not independently recompute filtering.

## Confirmed defects and fixes

1. Android used cohort-median rates (Green 24.919297 Hz / IR 99.677206 Hz)
   for filtering and features, whereas model-bound Gold uses recording-rate
   core filtering and observed endpoint cadence for features. The same real recording
   exposes filter differences (maximum absolute difference approximately
   104.33 Green / 19.63 IR in sensor units). Using the old rate in Python
   matches the old Android filter to numerical precision. The repair uses
   validated Watch recording rates (25/100 Hz) and actual selected sample
   count minus one divided by the observed endpoint span,
   retaining gap rejection and without manufacturing samples.
2. Session preprocessing lineage was null whenever different windows had
   different fingerprints. It now binds ordered, indexed window fingerprints;
   absent/invalid evidence still remains null. Per-window evidence is preserved.
   SQA uses recording cadence for missing/gap accounting, not the independent
   window feature rate; this avoids falsely counting an observed boundary
   sample as missing. Quality thresholds are not relaxed.
3. The live oracle now reconstructs and filters the complete observed raw core
   itself. Old captures correctly fail the new raw-to-clean check. Receipt v3
   requires independent preprocessing verification; v2 evidence is historical.

Independent sub-agent review compared the recorded Git base with actual frozen
Silver/Gold before installation. The base revision
`f50c59d0928a5ae2508185fb151e57d7a7f3c5e6` uses N/180 and full-phase filtering,
but the run records a dirty source tree. Its model-bound Gold checksum is
`b34c6c5873a539d83852f803cb30b1eec7a724b84c5cec8e12bdb04ab6b62c7b`.
Replaying ID-01 relax Green/IR at their recorded feature rates reproduces all
14/13 ordered features exactly; N/180 differs. Filtering their raw core at
25/100 Hz reproduces stored Silver exactly; full-phase filtering then cropping
does not. The temporary N/180 proposal was withdrawn before deployment.
Artifacts, not an incomplete base commit, establish this pinned run's behavior.
Integer-millisecond reconstruction has a small IR rate precision difference
(about 2.7e-7 Hz on that development window), so tolerances remain explicit.
The published IBI-ratio gate and historical config also differ, but every
inspected live window clears both; no gate was silently retuned.

| Development artifact check (ID-01 relax only) | Green | IR |
| --- | ---: | ---: |
| Recording/filter rate | 25 Hz | 100 Hz |
| Stored feature-window rate | 24.9188636465 Hz | 99.6744374801 Hz |
| Core-filter vs stored Silver max absolute difference | 0 | 0 |
| Model-ordered feature count | 14 | 13 |
| Recomputed vs stored ordered Gold feature max absolute difference | 0 | 0 |

These checks validate two channel recordings/first Gold windows, not all
participants or clinical performance. ID-29..ID-32 were not re-evaluated.

The installed-APK opt-in replay test reads actual app-private Watch batches,
runs the shared preprocessor, SQA and ONNX runtime, and emits a separate private
replay artifact. It does not create a new stress-history entry or claim new
sensor acquisition. The oracle marks replay separately from fresh capture;
the frozen readiness receipt is not overwritten.

Known contract debt: the general training guidance in `AGENTS.md` recommends
filtering before core crop. The existing Android path and this pinned model's
actual Silver instead use core-first filtering. This repair preserves the
verified model-bound behavior rather than silently changing its input. A future
pipeline/model revision must reconcile that guidance and revalidate/export the
result; this update does not claim that broader migration is complete.

The correction does **not** make the captured resting session Normal: both
processing paths still cross the trained thresholds. The magnitude of the
probability change is small on this one recording. A software parity repair
alone cannot resolve the observed false-positive concern.

## Model limitations and August comparison

The current development confusion matrices, at session level, contain 8/28
relax sessions labelled Stress for Green and 2/28 for IR. These are development
results, not clinical specificity estimates. Passing SQA says the signal is
usable; it does not prove a Stress decision is correct. Lack of perceived
arousal is also not sufficient to establish the target label of this model.

The closest inspected 8 August source is `bea736715cf35c968b24ba4e17394a4391402fa8`;
the exact APK the user remembers is unidentified. Its reports describe a
different Green XGBoost model with 36 predictors and blocked release gates,
not the current 14-feature Green SVM / 13-feature IR logistic model. Some old
predictors are now forbidden. There is no evidence that rolling back that
version improves generalization; no old model was silently substituted.

Retraining/calibration would need a separate development-only, participant-safe
evaluation. Neither this person's repeated tests nor ID-29..ID-32 may be used
to select a threshold or force Normal outputs. Clinical/external validation
remains required.

## BDD, implementation and verification

[OpenSpec scenarios](../../../../openspec/changes/stress-preprocessing-parity/specs/stress-result/spec.md)
cover observed input, abstention, immutable model decisions and safe deployment.
BMAD investigation/spec/quick-dev and independent sub-agent review guide the
change; RTK, Caveman and Ponytail are authoring guidance, not runtime packages.
OpenSpec CLI is unavailable; the spec structure is reviewed manually.

Local checks: 903 JVM tests passed (app 801, inference 34, Wear 30, shared 38),
ktlint, detekt, Phone/Wear production lint and Phone/test-APK assembly passed.
Python: `ruff check .` and `ruff format --check .` passed (166 formatted files).
The final `python -m pytest -q` run on Python 3.12 with installed PyTorch
2.6.0+cu124 passed 468 tests, no skips, in 201.67 seconds. One existing
empty-slice warning comes from a stubbed-processing unit test. This supersedes
the earlier isolated-environment run with skipped DL modules. Existing algorithm
and DL safety fixtures are unit tests, not sensor evidence or a participant-model
training run. No participant model, threshold or protected-cohort evaluation was
rerun. Existing Gradle deprecation warnings remain.

The Phone APK is version 0.1.5, code 6, SHA-256
`073531f002e8f9a41fd600a0629b43916331c0bac0ccb68cff7abafae9f838d3`.
Installed APK bytes match. Signature SHA-256 remains
`fc6cc5cec1eb93984bc0cb0842b6d2f9c4bb6549f97617d42f457dc8983b55b4`.
Model index, detector contract, channel manifests and both ONNX files are
byte-identical to the pinned run.

Device: Xiaomi 2412DPC0AG, Android 16 / API 36. `adb install --user 0 -r -d`
replaced 0.1.4 in place: first install remains 2026-09-25 01:07:46; CE/DE data
inodes remain 843934 / 967746. A separate test APK was installed with `-t -r -d`
and invoked directly with `am instrument`, not a connected-Gradle task that
could uninstall the target. The real-capture replay test passed (one test).

Rollback baseline: the installed 0.1.4 APK was pulled before replacement,
SHA-256 `46c0e112416dec38d473d2c35bb1ddbd62c9b6037963c270c69c357177b2707b`.
Its verified release/source tag points to
`4e5f2ffe9b61e6e1987e540f409e607a4ac6d1b0`; pre-change worktree HEAD was
`6bf2b8ef909edc1dca70284f45e32638f081dc08`. The backup remains outside Git.

## Final device and independent-oracle evidence — 18 October

| Evidence scope | Outcome | Boundary |
| --- | --- | --- |
| Prior actual recording, replayed by installed 0.1.5 | v3 GO, 7/7 Green and 7/7 IR | `REPLAY_VERIFIED`; `actual_sensor_acquisition=false` |
| Fresh 300-second Watch recording on 0.1.5 | Green Normal, 7/7; IR 0 windows, `ppg_true_gap_detected` | Actual acquisition, but full parity receipt remains NO_GO |
| Fresh Green-only diagnostic | Cleaning max absolute difference 5.33e-9; all seven feature/probability checks pass | Scoped diagnostic only, no full-capture receipt |
| Tampered filtered-value negative check, in memory | `canonical_filter_mismatch`, NO_GO | Does not alter source captures or constitute sensor evidence |
| Persistence/UI | New report, seven indexed Green fingerprints, non-null session fingerprint; Home/History cleaned-core chart opened | No inference reconstructed from the lossy chart |
| Preservation | Three pre-update reports still present; first-install time and CE/DE inodes unchanged | No uninstall, `pm clear`, model deletion or history rewrite |

The installed-APK replay instrumented test passed again after finalizing both
embedded and standalone trace emission: one test, 6.813 seconds. The standalone
trace list equals the embedded per-window traces. The processing APK checksum
matches the deployed Phone. Old v2 receipts and the initial old-APK recording
do not become independent v3 preprocessing proof retroactively.

Maximum differences across the seven replay windows per channel, recomputed
independently from the actual raw batches:

| Quantity | Green | IR |
| --- | ---: | ---: |
| Filtered values, absolute sensor units | 4.37e-9 | 1.33e-7 |
| Model-ordered FP32 features, absolute | 0 | 0 |
| Raw ONNX probability, absolute | 8.07e-7 | 2.79e-8 |
| Calibrated probability, absolute | 4.66e-7 | 2.79e-8 |

These observed differences satisfy the declared tolerances; in particular the
probability differences remain below 1e-5. They do not estimate model accuracy.

The fresh session received 7,492 Green samples and 29,813 IR samples. Its seven
Green calibrated probabilities have median 0.3681101, below the unchanged
0.47 threshold. The prior real recording, replayed under the same new code,
still crosses the Green/IR thresholds. Different physical recordings have
different input: the new Normal result alone neither establishes accuracy nor
attributes the label change to this patch.

Independent read-only review checked all 625 fresh batch payload checksums.
Green/IR have no conflicting timestamps. Red, which is diagnostic and excluded
from inference, has three cross-batch boundary timestamps with different values
inside the core. The full oracle rejects these rather than selecting a value.
Source inspection found that Watch batch `clear()` resets the timestamp guard;
the phone buffer accepts equal timestamps and the preprocessor retains their
first occurrence. These are a documented transport/duplicate-policy follow-up,
not silently fixed or accepted by relaxing the oracle. SDK attribution and
binary-level cause remain unproven. Separately, IR's gap prevents any model
window in this fresh recording; no IR Normal/Stress prediction was invented.

The Galaxy Watch SM-R920 companion remained 0.1.1 during the recording. Its
wireless ADB endpoint later became unavailable; no further Watch installation
or new Watch-binary acceptance is claimed. The unchanged download is retained.
The debug raw-capture opt-in was restored to off after copying private evidence.
No new `com.stressdetector` crash was observed on 17–18 October; the retained
crash buffer contains an older 27 September LiteRT native crash, not this test.

The public PNG shows the actual pre-probe Home prerequisite state, not the
private health waveform. Raw batches, database copies, detailed session traces
and the actual result/History screenshot stay outside Git. Full accessibility,
AI+, Verbatim+, and reminder delivery were not revalidated in this ML-scoped
change. No additional motion correction or MADC parity is claimed by the PPG
filter/feature oracle.

An independent reviewer also noted a pre-existing limitation: short accepted
gaps are processed as a compact sample array with one window cadence. Numerical
agreement cannot establish that local beat timing around such gaps is
physiologically unbiased. The gap policy was not loosened in this patch; a
time-preserving gap-policy/model revision needs separate validation rather than
an unversioned change to the frozen training contract.

### Acceptance checklist

- [x] Actual-data provenance inspected; August source/model comparison bounded.
- [x] Confirmed filter/cadence and preprocessing-lineage defects repaired.
- [x] Actual-capture replay verified independently, including negative control.
- [x] All scoped JVM tests, Kotlin/Python lint and assembly passed.
- [x] In-place Phone deployment, history persistence and cleaned chart verified.
- [x] Model files, calibration and thresholds preserved; no forced Normal.
- [ ] Fresh full-channel sensor parity: blocked by Red conflicts and IR gap.
- [ ] Model false-positive/generalization concern: requires separate development-only evaluation.
- [ ] Watch cross-batch timestamp-guard/duplicate-value follow-up and physical revalidation.
- [ ] Validate local beat timing around short accepted gaps under a versioned model contract.
- [ ] Full-app, all-device-size accessibility and unrelated feature acceptance.

These open items are not satisfied by the passing replay, unit tests or release
publication. The release is an internal debug preview, not clinical readiness.

Git delivery, tag target and an independent re-download of the tested APK are
recorded in the [delivery receipt](delivery.md).

## Primary references

- [Canonical forward/backward SOS filtering](https://docs.scipy.org/doc/scipy/reference/generated/scipy.signal.sosfiltfilt.html).
- [Probability calibration and its evaluation](https://scikit-learn.org/stable/modules/calibration.html).
- [OpenSpec Given/When/Then specification guidance](https://github.com/Fission-AI/OpenSpec/blob/main/docs/writing-specs.md).
