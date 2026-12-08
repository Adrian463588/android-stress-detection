## Stress Detector 0.1.3 — Android debug preview

- Replaces the misleading first-install Settings action with an in-app permission sheet.
- Explains Location, Microphone, Bluetooth, Nearby devices, Notifications, and Storage using Android-version-aware, feature-scoped status.
- Requests only Watch permissions from Home; microphone, notifications, and SAF access remain contextual.
- Removes the duplicate Home permission blocker and limits legacy Location declarations to Android 11 and lower.
- No sensor, inference, Watch protocol, or stress-result behavior changed.

Verified on Samsung SM-G988B / Android 13 for the permission sheet and native Nearby devices prompt. Watch connection and PPG acceptance are not included because no Watch was available. This is a debug preview, not a clinical/diagnostic release. Repository access is required to download this private release.

Source: branch `android-devsecops-20260808`, commit [`cb54898`](https://github.com/HRVSkripsi/CleaningDataAdrian/commit/cb54898b41e62d6f4a400de80ec11e154ab6477a).
