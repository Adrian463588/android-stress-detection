# Stress Detector Android `v0.1.10-rc1` (`versionCode 12`)

Companion Android release candidate paired with **Windows Desktop `v0.1.2`** and **Wear OS `v0.1.2-rc1` (`versionCode 3`)**.

## Artifacts & SHA-256

| Artifact | Version | Bytes | SHA-256 |
| --- | --- | ---: | --- |
| `stress-detector-android-v0.1.10-rc1.apk` | `0.1.10-rc1` (`12`) | `354,704,441` | `c3b994282d3dc38f007632f878cd8cb4f19a6ab118646d9e1841eb0e2c7a4ebd` |
| `stress-detector-wear-v0.1.2-rc1.apk` | `0.1.2-rc1` (`3`) | `1,913,146` | `58b1868015d720f47ed4f86a333cab910e05af530c7e840ce591f7f2c12a6cdc` |

## Device & Quality Verification Summary

- **Target Device Tested:** Physical **POCO X7 Pro (`2412DPC0AG`, Android 16 / API 36)** via ADB + `connectedProductionDebugAndroidTest`.
  - Installed fresh debug APK (`384,301,051` B, `versionCode=12`, `versionName=0.1.10-rc1`) with zero fatal `AndroidRuntime` logcat exceptions.
  - Observed live launch metrics: `Thermal Status: 0`, `SKIN 32.7 °C`, `BATTERY 32.7 °C`, `TOTAL PSS: 311,589 KB`.
  - Passed targeted on-device `connectedProductionDebugAndroidTest` (`25` passed, `1` skipped interactive SAF picker, `0` failed) across `AppNavigationResponsiveTest`, `StressDatabaseMigration26To27Test`, `PortableUserDataArchiveInstrumentedTest`, and `HomeSessionStatusCardTest`.
- **Wear OS Companion (`SM-R920`):** Installed & running `0.1.2-rc1` (`versionCode 3`), `Thermal Status: 0`.
- **Static & Unit Checks:** `:app:ktlintCheck`, `:shared:ktlintCheck`, and `:app:assembleProductionRelease` R8 build all pass cleanly.
- **Open Blockers:** Sustained paired Watch5 Pro battery/thermal soak (`#7`), Wi-Fi AP failover soak (`#8`), external visual weights (`#9`), and 600dp tablet TalkBack / clinician walkthrough (`#10`).
