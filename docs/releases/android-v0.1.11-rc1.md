# Stress Detector Android `v0.1.11-rc1` (`versionCode 13`)

Companion Android release adding the **Home Screen Widget Suite** (Stress & Biometrics Status Widget + AI Counselor & REBT/CBT Reminder Widget), paired with **Windows Desktop `v0.1.2`** and **Wear OS `v0.1.2-rc1` (`versionCode 3`)**.

## What's New — Home Screen Widget Suite

- **Stress & Biometrics Status Widget (`StressStatusWidgetProvider`):**
  - Displays the latest PPG stress status, probability, and age alongside toggleable **Weekly (7-day)** and **Monthly (30-day)** stress rate & trend direction backed directly by `StressSessionDao` and `LocalDayBoundaryProvider`.
  - Surfaces synced **Galaxy Watch skin temperature** (`°C`) from `SkinTemperatureDao` and live `SKIN_TEMPERATURE_LIVE` batches with explicit stale (`>= 6h`) and watch-disconnected fallbacks.
  - Supports manual widget refresh and 30-minute `WorkManager` periodic sync (`WidgetSyncWorker`).
- **AI Counselor & REBT/CBT Reminder Widget (`CounselorCompanionWidgetProvider`):**
  - Provides one-tap quick prompts (*"Lagi stres"*, *"Ubah pikiran"*, *"Check-in"*) that launch **AI+** (`MainActivity.ACTION_OPEN_AI_COUNSELOR_PROMPT`) with the prompt pre-filled in the composer.
  - Shows rotating non-diagnostic **REBT (ABCDE)** / **CBT (Catatan Pikiran & Grounding)** exercises merged with any pending in-app `AiReminderRecord`, supports marking exercises complete and scheduling the next occurrence, and reconciles reminders across device reboots via `AiReminderSystemReceiver` + `TherapyReminderWorker`.

## Artifacts & SHA-256

| Artifact | Version | Bytes | SHA-256 |
| --- | --- | ---: | --- |
| `stress-detector-android-v0.1.11-rc1.apk` | `0.1.11-rc1` (`13`) | `354,770,305` | `124e832c6a3ef1bd0f495ffba60e18408726bf1bde5ea321bac1c152c80dba01` |
| `stress-detector-wear-v0.1.2-rc1.apk` | `0.1.2-rc1` (`3`) | `1,913,146` | `58b1868015d720f47ed4f86a333cab910e05af530c7e840ce591f7f2c12a6cdc` |

## Device & Quality Verification Summary

- **JVM & Static Gates:** `:app:ktlintCheck`, `:shared:ktlintCheck`, `:shared:test` (`45/45`), `:app:testProductionDebugUnitTest` (`1,028/1,028` incl. `14` widget domain/mapper/formatter/reminder tests), `:app:lintProductionDebug`, and `:app:assembleProductionRelease` (R8) all pass (`BUILD SUCCESSFUL`).
- **Physical Device Verification — POCO X7 Pro (`2412DPC0AG`, Android 16 / API 36):**
  - Fresh debug APK install (`384,384,983` B, `versionCode=13`, `versionName=0.1.11-rc1`) succeeded; `dumpsys appwidget` confirms both `StressStatusWidgetProvider` and `CounselorCompanionWidgetProvider` registered under `com.stressdetector`.
  - Targeted `connectedProductionDebugAndroidTest` passed (`13/13`, `0` skipped, `0` failed) across `HomeScreenWidgetsInstrumentedTest`, `StressDatabaseMigration26To27Test`, and `HomeSessionStatusCardTest`.
  - Live `am start` deep-link checks for `ACTION_OPEN_AI_COUNSELOR_PROMPT` (`COLD`, `1853 ms`) and `ACTION_OPEN_STRESS_HISTORY` (`WARM`, `165 ms`) completed cleanly with `0` fatal `AndroidRuntime` crashes (`Thermal Status: 0`, `SKIN 32.7 °C`, `BATTERY 32.7 °C`, `TOTAL PSS: 256,125 KB`).
- **Wear OS Companion (`SM-R920`):** Installed & live on `0.1.2-rc1` (`versionCode 3`).
- **Open Blockers:** Sustained paired Watch5 Pro battery/thermal soak (`#7`), Wi-Fi AP failover soak (`#8`), external visual weights (`#9`), and 600dp tablet TalkBack / clinician walkthrough (`#10`).
