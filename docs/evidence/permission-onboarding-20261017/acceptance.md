# Permission onboarding — device acceptance

Date: 2026-10-17 (Asia/Jakarta)

## Release artifact

- Variant: `productionDebug`
- Package: `com.stressdetector`
- Version: `0.1.4` (`versionCode=5`)
- APK: `app-production-debug.apk` (252,548,531 bytes)
- SHA-256: `46c0e112416dec38d473d2c35bb1ddbd62c9b6037963c270c69c357177b2707b`
- Model contract: production run `20260916T132736Z`
- Release: [android-v0.1.4](https://github.com/HRVSkripsi/CleaningDataAdrian/releases/tag/android-v0.1.4); private repository access is required.

## Implemented permission behavior

Home's `Izinkan aplikasi` action opens one explanatory bottom sheet with six
categories: Location, Microphone, Bluetooth, Nearby devices, Notifications, and
Storage. `Izinkan akses yang diperlukan` requests every currently missing,
applicable runtime permission in one Android request flow, then refreshes the
actual permission state. The operating system controls which native dialogs
appear and their grouping/order.

The policy is API-aware:

| Category | Runtime behavior |
|---|---|
| Location | Requested only for legacy Bluetooth scanning on API 30 and lower; not required for this app's Watch connection on API 31+. |
| Microphone | `RECORD_AUDIO`, requested when missing for Verbatim+ and AI+ voice input. |
| Bluetooth / Nearby devices | Bluetooth runtime permissions on API 31+; Android groups these as Nearby devices. On API 30 and lower, legacy Bluetooth discovery uses Location. |
| Notifications | `POST_NOTIFICATIONS` requested on API 33+; older versions report the platform-specific state. |
| Storage | No broad storage runtime permission. User-selected files/folders use Android's Storage Access Framework (SAF). |

Watch reachability remains a separate stress-detection prerequisite. Granting
microphone/notification permissions cannot mark a Watch reachable, create a
session, or fabricate PPG. Denying optional permissions does not unlock the
corresponding voice/reminder feature and does not invent success state. Android
microphone permission is not consent to record; the existing explicit consent
for each Verbatim+ session remains required before audio capture. This run did
not test microphone recording.

## Replace-install and device test

Device: `RRCN3008VYE`, Samsung SM-G988B, Android 13 / API 33, active Android
user 0. The existing `0.1.3` installation was replaced using:

```powershell
adb -s RRCN3008VYE install --user 0 -r -d `
  D:\SEMESTER12\SkripiDump\ProsesData\android\app\build\outputs\apk\production\debug\app-production-debug.apk
```

The command returned `Success`. PackageManager reported version code 5/name
0.1.4, `lastUpdateTime=2026-10-17 12:03:27`, and retained the previous
`firstInstallTime=2026-10-17 11:21:23` and app-data inode `1731597`. No
uninstall, `pm clear`, reset, or user-data deletion was performed. This was a
preservation-sensitive replacement install, not a clean/fresh install.

Because Bluetooth permissions were already granted, the first-run gate was
reproduced reversibly by temporarily revoking only `BLUETOOTH_CONNECT`. The app
then showed `Izinkan aplikasi`; opening it displayed the six-category sheet.
Tapping its CTA produced the native Android microphone prompt followed by the
notification prompt. Bluetooth scan was already granted, so Android did not
need to show a second Nearby devices prompt; the shared Bluetooth permission
group was reflected as allowed. Location correctly appeared as not required on
API 33. Storage was described as SAF, not a runtime permission.

After the test, Bluetooth Connect was restored to granted and temporary
`USER_SET`/`USER_FIXED` flags for microphone and notifications were cleared.
Final effective state matches the pre-test state: Bluetooth scan/connect
granted; microphone/notifications denied. The app relaunched successfully.
Home truthfully showed `Watch tidak tersedia` / `Coba koneksi`; no paired Watch
was visible, so Watch handshake, PPG, stress inference, microphone capture, and
notification delivery are not claimed as accepted.

The last 500 entries in `logcat -b crash` contained a `FATAL EXCEPTION` for
`com.coffeecreator.app` at 09:28, unrelated to this package. No
`com.stressdetector` crash was found in that buffer. `dumpsys activity
exit-info` recorded only the expected process restart from permission change
and package replacement.

Physical evidence captured during this run:

- `permission-v014-after-install.png` — after in-place installation.
- `permission-gate-v014.png` — Home gate with only the Watch Connect grant temporarily revoked.
- `permission-sheet-v014.png` — all six categories and the unified CTA.
- `permission-prompt-v014.png` — native Android microphone prompt.
- `permission-next-prompt-v014.png` — native Android notification prompt.
- `permission-final-prompt-v014.png` — sheet after the prompt sequence.
- `permission-home-final-v014.png` — relaunch after restoring the initial effective permission state.

These screenshots are real device captures. The gate screenshot is a reversible
permission-state test, not proof of an actual fresh install.

## Local quality gates

The production build was validated against model run `20260916T132736Z`.

| Gate | Result |
|---|---:|
| `:shared:test` | 36 passed |
| `:inference:testProductionDebugUnitTest` | 31 passed |
| `:app:testProductionDebugUnitTest` | 788 passed |
| `:wear:testProductionDebugUnitTest` | 30 passed |
| `:app:assembleProductionDebugAndroidTest` | passed; updated instrumentation source compiled |
| `ktlintCheck` | passed |
| `detekt` | passed |
| `:app:lintProductionDebug` | passed |
| `:wear:lintProductionDebug` | passed |
| Phone APK assembly | passed |
| ADB install, launch, sheet and native permission prompts | passed on Android 13 |

The updated connected Compose instrumentation suite was assembled but not
executed on-device in this run; manual native permission flow was exercised
instead to avoid the prior test-runner package-removal behavior and preserve the
installed app data. App and Watch acceptance beyond the stated phone permission
flow remains separate.

## BDD/OpenSpec trace

`openspec/changes/complete-permission-onboarding/` specifies:

- Given at least one applicable runtime permission is missing, when the user
  taps the sheet CTA, then all missing applicable permissions are requested
  through the platform permission API.
- Given API 33 or later, when the user proceeds, then notification permission
  is included; Location is omitted when not needed by the current API policy.
- Given document access is needed, when the user selects a document, then SAF
  grants only user-selected access and no broad storage permission is requested.
- Given Watch permissions are granted but the Watch app is unreachable, when
  Home refreshes, then stress detection remains blocked.
