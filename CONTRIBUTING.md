# Contributing to MAlarm

Thanks for your interest in contributing! MAlarm is a Kotlin + Jetpack Compose Android app
(minSdk 23, targetSdk 35).

## Getting started

Requirements:

- JDK 21
- Android SDK Platform 36 + Build-Tools 36 (compileSdk 36; targetSdk stays 35)
- Gradle 8.14 (via the wrapper — no separate install needed)

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.11'   # adjust to your JDK 21 path
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
.\gradlew.bat lintDebug
```

Release builds require a personal keystore configured through
`../Resource/Key Store/signing.properties` (outside the repo). Without it, release builds
fail fast by design — debug builds and tests always work.

CI (`.github/workflows/android-ci.yml`) runs unit tests, lint and a debug build on every push/PR.
Signed releases run only on version tags via `release-android.yml`, which needs the
`MALARM_SIGNING_PROPERTIES_B64` and `MALARM_KEYSTORE_B64` repository secrets and refuses to
build without them. Instrumented tests live in `app/src/androidTest` (`connectedDebugAndroidTest`).

## Guidelines

- Keep changes focused; one feature or fix per pull request.
- New gameplay values must live in code-defined constants alongside the existing models,
  and new logic in the pure layers (`data/`, `challenge/`, `tools/`) must come with unit tests.
- Both Arabic and English strings must be added for any user-facing text (`Strings.kt`).
- Run `testDebugUnitTest` and `lintDebug` before opening a PR; both must pass with 0 failures/errors.
- Match the existing code style (Kotlin, Compose, no comments narrating obvious code).
- Verify behaviour on a physical device when you touch ringing, scheduling or notifications.

## Commit messages

Use Conventional Commits: `feat:`, `fix:`, `docs:`, `test:`, `refactor:`, `chore:`.
