# Local verification commands

Run Git and OpenSpec checks from the isolated repository root. Run Gradle from `android`. The build and device logs are retained locally in this directory. The APK files remain in Gradle's output directories.

```powershell
rtk proxy git status --short
rtk proxy git branch --show-current
rtk proxy git log -5 --oneline
rtk proxy git worktree list
rtk proxy git worktree add -b feature/verbatim-visual-behavior-analysis ../verbatim-visual-sprint c6fe4e1d88987c5c88cf8cf5d0d3817264c0387e
$env:OPENSPEC_TELEMETRY='0'
rtk proxy openspec validate add-verbatim-visual-observation --strict --no-interactive
rtk proxy .\gradlew.bat :shared:test :inference:testProductionDebugUnitTest :app:testProductionDebugUnitTest :wear:testProductionDebugUnitTest :app:lintProductionDebug :wear:lintProductionDebug :app:assembleProductionDebug :wear:assembleProductionDebug --continue --console=plain
rtk proxy .\gradlew.bat -PverbatimVisualAvailable=true :app:prepareOfflineVisualRuntime :app:prepareVisualModels --offline --max-workers=1 --console=plain
rtk proxy .\gradlew.bat -PverbatimVisualAvailable=true :app:assembleProductionDebug :wear:assembleProductionDebug :app:assembleProductionDebugAndroidTest :shared:test :inference:testProductionDebugUnitTest :wear:testProductionDebugUnitTest :app:testProductionDebugUnitTest :app:lintProductionDebug :wear:lintProductionDebug ktlintCheck detekt --continue --console=plain --max-workers=4
rtk proxy adb devices -l
```

OpenSpec was invoked through its locally cached 2.2.0 executable. The Phone and Wear debug packages share `com.stressdetector` and a debug certificate. Device commands target one platform at a time. The paired Watch tests require the same on-device signing identity and a connected supported watch. The optional test fixture comes from the MediaPipe test asset URL and is SHA-256 verified before replay. [Public fixture](https://storage.googleapis.com/mediapipe-assets/pose.jpg)

## Final local reconstruction

A previous Gradle daemon retained the inference compile JAR on Windows. The final build used an ignored inference output directory so the ordinary AGP pipeline could regenerate it alongside the pinned assets.

```powershell
$init = Join-Path $env:TEMP 'verbatim-visual-isolate-inference.gradle'
@'
gradle.beforeProject { project ->
    if (project.path == ":inference") {
        project.layout.buildDirectory.set(project.layout.projectDirectory.dir("build/verbatim-visual-repackage"))
    }
}
'@ | Set-Content -LiteralPath $init -Encoding utf8NoBOM
rtk proxy .\gradlew.bat --init-script $init -PverbatimVisualAvailable=true :app:assembleProductionDebug :wear:assembleProductionDebug :app:assembleProductionDebugAndroidTest :app:testProductionDebugUnitTest --offline --console=plain --max-workers=2
rtk proxy .\gradlew.bat -PverbatimVisualAvailable=true :app:lintProductionDebug :wear:lintProductionDebug ktlintCheck detekt --offline --continue --console=plain --max-workers=2
rtk proxy adb -s emulator-5582 install -r app/build/outputs/apk/production/debug/app-production-debug.apk
rtk proxy adb -s emulator-5582 install -r app/build/outputs/apk/androidTest/production/debug/app-production-debug-androidTest.apk
$classes=@('com.stressdetector.mobile.data.db.StressDatabaseMigration26To27Test','com.stressdetector.mobile.lifecycle.PortableUserDataArchiveInstrumentedTest#visualEvidenceAndReviewReencryptOnRestore','com.stressdetector.mobile.lifecycle.PortableUserDataArchiveInstrumentedTest#preVisualPortableManifestRestoresLegacySession','com.stressdetector.mobile.visual.VisualSetupComposeTest','com.stressdetector.mobile.visual.VisualReviewComposeTest') -join ','
rtk proxy adb -s emulator-5582 shell am instrument -w -e class $classes com.stressdetector.test/androidx.test.runner.AndroidJUnitRunner
rtk proxy adb -d install -r -d app/build/outputs/apk/production/debug/app-production-debug.apk
rtk proxy adb -d install -r -d app/build/outputs/apk/androidTest/production/debug/app-production-debug-androidTest.apk
rtk proxy adb -d shell am instrument -w -r -e class com.stressdetector.mobile.visual.VisualRuntimeBenchmarkTest com.stressdetector.test/androidx.test.runner.AndroidJUnitRunner
```

`-PverbatimVisualAvailable=false` is the rollback switch for new camera capture (verified via `:app:compileProductionDebugKotlin`). The v27 database migration should stay installed to keep existing visual archives and older sessions readable.
