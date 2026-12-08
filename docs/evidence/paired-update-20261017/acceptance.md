# Paired Phone and Watch replace-install receipt — 2026-10-17

## Outcome

The current production Phone and Watch APKs were replace-installed with
`adb install --user 0 -r -d`. Both apps retained their original Package Manager
first-install time and app-data inodes. Both activities launched. This is an
install/launch smoke test only; it does not claim Wear Data Layer reachability,
PPG streaming, a stress session, or clinical validity.

## BDD / spec record

The deployment contract is captured in
[`openspec/changes/preserve-device-upgrade-2026-10-17/`](../../../../openspec/changes/preserve-device-upgrade-2026-10-17/)
with Given/When/Then scenarios for preserving Phone and Watch data, refusing
unsafe deployment, and verifying downloadable assets. The companion BMAD
spec is in the local ignored `_bmad-output/specs/spec-preserve-device-upgrade/`.
No product behavior or runtime dependency was changed.

Method references: [OpenSpec](https://github.com/Fission-AI/OpenSpec),
[OpenSpec spec-writing guidance](https://github.com/Fission-AI/OpenSpec/blob/main/docs/writing-specs.md),
and [BMAD Method](https://github.com/bmad-code-org/BMAD-METHOD).
The OpenSpec CLI is not installed in this environment; proposal/spec/design/tasks
structure and Given/When/Then coverage were reviewed manually.

## Before install and rollback baseline

| Target | Installed before | First install | Data identity before | Prior APK SHA-256 |
| --- | --- | --- | --- | --- |
| Phone, model 2412DPC0AG | `com.stressdetector` 0.1.0 (code 1) | 2026-09-25 01:07:46 | CE 843934; DE 967746 | `59fd4954c665bcd83a2058b13f6f6b739805548b82a8e9396e4bd0f2f62f5306` |
| Galaxy Watch SM-R920 | `com.stressdetector` 0.1.0 (code 1) | 2026-09-19 21:41:09 | CE 47779; DE 55634 | `08dae6df1055650f882a06591900a1808e608b35e342cfca0cec1c5beaad233f` |

The prior installed base APKs were pulled before deployment and are retained
outside the Git worktree under `../device-backups/StressDetector/2026-10-17/`.
The nearest source commit matching the old package/version pair is
`1f1d03a8a771b04343c664ffd22a3d6cb859d6cd` (2026-09-30); both Gradle files at
that commit specify `com.stressdetector`, version code 1, version name 0.1.0.

## APKs installed

| Target | Installed version | APK SHA-256 | Release asset |
| --- | --- | --- | --- |
| Phone | 0.1.4 (code 5), package `com.stressdetector` | `46c0e112416dec38d473d2c35bb1ddbd62c9b6037963c270c69c357177b2707b` | [Phone v0.1.4](https://github.com/HRVSkripsi/CleaningDataAdrian/releases/download/android-v0.1.4/app-production-debug.apk) |
| Watch | 0.1.1 (code 2), package `com.stressdetector` | `3ea5fd86c13105244350eab8ea7713cc793df0fbde8d1ba626f3b09a8bc8cf96` | [Watch v0.1.1](https://github.com/Adrian463588/android-stress-detection/releases/download/android-v0.1.1/wear-production-debug.apk) |

Both APKs use signing certificate SHA-256
`fc6cc5cec1eb93984bc0cb0842b6d2f9c4bb6549f97617d42f457dc8983b55b4`.
The Phone artifact is configured for internal model run `20260916T132736Z`.
Both local APK checksums matched their already-published release assets; no new
release version was needed. The GitHub prereleases are internal and require
repository access. Historical APK links remain on the
[Android download page](../../README.md#riwayat-unduhan).

## Install and post-install verification

Commands used:

```powershell
adb -s <verified-phone-serial> install --user 0 -r -d android/app/build/outputs/apk/production/debug/app-production-debug.apk
adb -s <verified-watch-wireless-serial> install --user 0 -r -d android/wear/build/outputs/apk/production/debug/wear-production-debug.apk
```

Package Manager after install:

| Target | Version after | First install after | Data identity after | Result |
| --- | --- | --- | --- | --- |
| Phone | 0.1.4 (code 5) | 2026-09-25 01:07:46 | CE 843934; DE 967746 | preserved |
| Watch | 0.1.1 (code 2) | 2026-09-19 21:41:09 | CE 47779; DE 55634 | preserved |

Phone launch via `monkey -p com.stressdetector 1` succeeded and
`com.stressdetector/.mobile.MainActivity` was resumed. On Watch, `monkey`
reported no activity for its MONKEY category, so the manifest-resolved entry
point was launched directly with
`am start -W -n com.stressdetector/com.stressdetector.wear.MainActivity`; Android
returned `Status: ok`, and the Wear activity was resumed. This avoids treating
the `monkey` warning as proof of a failed Watch launch.

The crash-buffer query from the install time onward returned no
`com.stressdetector` crash. The retained crash buffer does include older
Phone entries from before this update; they are not counted as new failures.
No uninstall, `pm clear`, reset, or data deletion was run.

## Verification

- `:shared:test`: 36 passed.
- `:inference:testProductionDebugUnitTest`: 31 passed.
- `:app:testProductionDebugUnitTest`: 788 passed.
- `:wear:testProductionDebugUnitTest`: 30 passed.
- Total: 885 JVM unit tests, 0 failures, 0 skipped.
- `ktlintCheck`, `detekt`, `:app:lintProductionDebug`, and
  `:wear:lintProductionDebug` passed.
- Production Phone/Watch APK assembly and Phone Android-test Kotlin compilation
  passed. Instrumented tests were not run in this deployment task.
- APK signing identity and the two published APK SHA-256 values were verified
  before install.

## Acceptance limits

This receipt proves APK replacement, data preservation, and activity launch on
the attached Phone and Watch. It does not prove that their Wear Data Layer
handshake succeeds, that the phone receives live Watch PPG/accelerometer data,
or that any stress result is valid. No sensor recording or Home stress session
was started. Those require a separate acceptance run with live signals.
