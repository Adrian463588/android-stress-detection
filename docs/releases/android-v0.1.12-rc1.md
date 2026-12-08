# Stress Detector Android `v0.1.12-rc1` (`versionCode 14`)

Companion Android release refining the **History (`Riwayat`) & Typography Hierarchy**, paired with **Windows Desktop `v0.1.2`** and **Wear OS `v0.1.2-rc1` (`versionCode 3`)**.

## What's New — History UI, Typography Scale & PRV Controls

- **Material 3 Type Scale & Spacing Rhythm (`AppTheme.kt`):**
  - Tightened letter spacing, line height, and weight contrast across `headlineSmall` (`24sp`), `titleLarge` (`20sp`), `titleMedium` (`16sp`), `bodyMedium` (`14sp`), `bodySmall` (`13sp`), and `labelMedium`/`labelSmall` (`12sp`/`11sp`) with consistent `16dp` vertical section rhythm.
- **Tren PRV Terbanding (`ComparablePrvTrendSection.kt`):**
  - Replaced multi-line wrapping `FilterChip` pills with a symmetric single-row Material 3 `SingleChoiceSegmentedButtonRow` (`Semua` | `5 Menit` | `Baseline`) using `48dp` minimum touch targets.
  - Elevated filtered session count badge (`"N sesi"`), added a structured empty-state panel, flattened grouped PRV series with `HorizontalDivider`, and moved the protocol/PPG/role comparability note to a subordinate footer.
- **History Overview & Empty-State Clarity (`MainActivity.kt` & `AppBottomNavigation.kt`):**
  - Redesigned `Ringkasan hari` into a 2-tier scannable KPI layout (`Total sesi` + `Rasio stres` above `Stres`/`Normal` dot breakdown and a tonal date badge), compacted `Tren mingguan` empty height, unified empty-state framing in `Daftar sesi`, and replaced deprecated `Divider` with `HorizontalDivider`.

## Artifacts & SHA-256

| Artifact | Version | Bytes | SHA-256 |
| --- | --- | ---: | --- |
| `stress-detector-android-v0.1.12-rc1.apk` | `0.1.12-rc1` (`14`) | `354,770,305` | `4a563628e0e3270d97997b094e52c088ecea5940a2a7a863dfb1980705059274` |
| `stress-detector-wear-v0.1.2-rc1.apk` | `0.1.2-rc1` (`3`) | `1,913,146` | `58b1868015d720f47ed4f86a333cab910e05af530c7e840ce591f7f2c12a6cdc` |

## Device & Quality Verification Summary

- **JVM & Static Gates:** `:app:ktlintCheck`, `:shared:ktlintCheck`, `:shared:test` (`45/45`), `:app:testProductionDebugUnitTest` (`1,028/1,028`), `:app:lintProductionDebug`, and `:app:assembleProductionRelease` (R8) all pass (`BUILD SUCCESSFUL`).
- **Physical Device Verification — POCO X7 Pro (`2412DPC0AG`, Android 16 / API 36):**
  - Passed targeted `connectedProductionDebugAndroidTest` (`14/14`, `0` skipped, `0` failed) across `ComparablePrvTrendSectionTest`, `HomeScreenWidgetsInstrumentedTest`, `HomeSessionStatusCardTest`, and `StressDatabaseMigration26To27Test`.
  - Installed fresh debug APK (`384,401,383` B, `versionCode=14`, `versionName=0.1.12-rc1`), launched directly to **History**, and visually inspected live `1.0x` and `1.3x` font-scale screenshots with zero wrapping, clipping, or overlap.
- **Open Blockers:** Sustained paired Watch5 Pro battery/thermal soak (`#7`), Wi-Fi AP failover soak (`#8`), external visual weights (`#9`), and 600dp tablet TalkBack / clinician walkthrough (`#10`).
