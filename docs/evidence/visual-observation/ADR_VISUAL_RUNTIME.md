# Verbatim+ visual runtime decision

**Status** · Provisional engineering choice. Physical benchmark gate open.

CameraX 1.4.1 delivers foreground preview and bounded RGBA frame analysis (`MIN_FRAME_INTERVAL_MS = 45L`) with `CaptureCapabilityProbe` inspecting Camera2 standard/high-speed ranges and realtime clock support. MediaPipe Tasks Vision 0.10.26.1 runs Face Landmarker (every frame, with `outputFacialTransformationMatrixes = true`) and Pose Landmarker Lite (decimated to `160 ms` via `DEFAULT_POSE_DECIMATION_MS = 160L`). Tracking is capped at two detections for abstention. A single named worker runs benchmarkable CPU/GPU inference. CPU is the provisional application delegate pending the physical comparison. No YOLO dependency was added.

The current `multimodal-behavior-v3` policy (`VisualPolicy.VERSION`) tracks 18 observational movement features (`BROW_MOVEMENT`, `BROW_LOWER`, `EYE_BLINK_TIGHTEN`, `LIP_CORNER_PULL`, `LIP_CORNER_DEPRESS`, `LIP_PRESS_TIGHTEN`, `JAW_OPEN`, `HEAD_YAW`, `HEAD_PITCH`, `HEAD_ROLL`, `GAZE_HORIZONTAL`, `GAZE_VERTICAL`, `SHOULDER_TILT`, `SHOULDER_ELEVATION`, `TORSO_LEAN`, `BODY_ORIENTATION`, `HAND_ACTIVITY`, `SELF_CONTACT_PROXIMITY`), plus pure blink hysteresis/rate, bilateral asymmetry, `<= 500 ms` `BRIEF_FACIAL_SHIFT` vs `STANDARD_MOVEMENT` timing, deterministic episode confidence (`0.0..1.0`), and decoupled in-memory `VisualOverlaySnapshot` guides. Facial blendshape proxies and posture/hand/gaze estimates are reported strictly as anatomical movement proxies ("bukan FACS AU tervalidasi"); emotion, lie/trauma detection, biometric face identity, psychological diagnosis, and numeric cross-modal fusion remain explicitly disallowed. `FACS_AU_ENABLED = false`, `HIGH_FPS_SPOTTING_ENABLED = false`, and `RESEARCH_VIDEO_ENABLED = false` remain locked.

## Asset provenance

| Asset | SHA-256 |
|---|---|
| Face Landmarker float16 v1 | `64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff` |
| Pose Landmarker Lite float16 v1 | `59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a` |
| Public MediaPipe frontal portrait fixture (`business-person.png`) | `1f61cf0603cef77ffca4e24848ddf8290b5651d03b957e93b742c9ef963b5c11` |

The published runtime is Apache-2.0. The original Face Mesh V2, BlazeFace and BlazePose model cards and Google Model Garden provide model provenance. Bundle-wide redistribution terms must be confirmed before public release. The software build fetches the two official versioned bundles and validates size and SHA-256. The frontal portrait test asset (`business-person.png`) replaced `pose.jpg` locally as an ignored build input (`visualTestAssets/visual_fixture.jpg`) because distant side-profile `pose.jpg` is legitimately rejected (`NO_TARGET`) by Face Landmarker. No clinical footage or benchmarks were uploaded.

[CameraX ImageAnalysis](https://developer.android.com/media/camera/camerax/analyze) · [Face Landmarker](https://developers.google.com/edge/mediapipe/solutions/vision/face_landmarker) · [Pose Landmarker](https://developers.google.com/edge/mediapipe/solutions/vision/pose_landmarker) · [MediaPipe runtime license](https://github.com/google-ai-edge/mediapipe/blob/v0.10.26/LICENSE) · [Face Mesh V2 model card](https://storage.googleapis.com/mediapipe-assets/Model%20Card%20MediaPipe%20Face%20Mesh%20V2.pdf) · [BlazeFace model card](https://storage.googleapis.com/mediapipe-assets/MediaPipe%20BlazeFace%20Model%20Card%20%28Short%20Range%29.pdf) · [Google Model Garden](https://developers.google.com/edge/tensor-sdk/model-garden)

## Measured static replay & required live paired benchmarks

On physical Samsung Galaxy S20 Ultra (SM-G988B, Android 13), `VisualRuntimeBenchmarkTest` measured 40 frames (after 8 warmup frames) with `business-person.png` exercising Face + Pose Lite landmarks, gaze, 3D head/body yaw orientation, and overlay extraction alongside dark-frame (`OBSCURED`) and high-contrast empty-scene (`NO_TARGET`) abstention (`multimodal-behavior-v3`, 160ms pose-decimated):
- **CPU delegate:** P50 `70.22 ms`, P95 `161.47 ms`, `11.69 fps`, PSS delta `+73,264 KB`, thermal `0` (prior non-decimated baseline: `132.47 ms` P50 / `7.07 fps`).
- **GPU delegate:** P50 `76.06 ms`, P95 `176.00 ms`, `10.74 fps`, PSS delta `+184,143 KB`, thermal `0` (prior non-decimated baseline: `177.54 ms` P50 / `5.86 fps`).

CPU outperformed GPU in both latency and memory footprint on S20 Ultra, supporting CPU as the provisional default delegate. A static replay is a development check only; the physical A/B/C matrix requires Face + Pose Lite on CPU/GPU, Holistic, and Face + alternative pose running live alongside Watch5 Pro + audio capture to measure capture/inference FPS, drops, RSS/PSS, thermal, battery, and Watch interference. [Benchmark results](benchmark.csv)

The exact published Tasks Core AAR enables the Java Proto logger and Google Data Transport. This candidate verifies that AAR's digest, substitutes the public-source dummy logger factory, and removes the two remote logger implementations and their usage-logging dependency path at build time. Other application networks remain under their existing policies. A full runtime egress audit is pending.

The global build switch defaults to false. The evaluation APK uses `-PverbatimVisualAvailable=true`. The same build with `-PverbatimVisualAvailable=false` disables new capture. Existing visual archives remain readable.
