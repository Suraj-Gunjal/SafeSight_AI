# SafeSight Agent Guide

## Project Overview

SafeSight is an Android camera-monitoring app. It runs on-device object detection, lets the user draw safety zones, tracks detected objects, calculates risk, verifies sustained risky context, and raises local notifications, saved event records, and optional local-Wi-Fi browser alerts.

## Tech Stack

- Java source only; no Kotlin source or Kotlin plugin is configured.
- Android application module using XML layouts and `AppCompatActivity`.
- AndroidX AppCompat and CameraX.
- TensorFlow Lite Task Vision object detection with the bundled `efficientdet_lite0.tflite` asset.
- Declared `com.google.mlkit:object-detection` dependency is present, but application source does not directly use its API.
- Android `SharedPreferences` for zones, risk settings, and the alert access token.
- Android `SQLiteOpenHelper`/SQLite for event history.
- Java `ServerSocket`/`Socket` for the local alert dashboard API.

No Room, Retrofit, OkHttp, Firebase, Compose, Fragments, ViewModels, location, sensor, or background-service implementation was found in the current repository.

## Android Configuration

- Namespace/application ID: `com.safesight.ai`
- Minimum SDK: 26
- Compile SDK: 35
- Target SDK: 35
- Java source/target compatibility: 17
- Android Gradle Plugin: 8.7.3
- Gradle wrapper: 8.14
- Version: 1 (`1.0`)

## Architecture

The app uses a small imperative activity-and-manager design rather than MVVM/MVI. `MainActivity` owns camera lifecycle, image analysis, UI updates, and coordinates `ZoneManager`, `TrackingManager`, `RiskEngine`, `VerificationManager`, `AlertNotifier`, `PerformanceMonitor`, `EventStore`, and `LocalAlertServer`. `AlertAccessActivity` and `EventHistoryActivity` are separate screens. Data models are plain Java classes and enums.

## Project Structure

- `app/src/main/AndroidManifest.xml`: permissions, application theme, and three activities.
- `app/src/main/java/com/safesight/ai/`: all Java application code.
- `app/src/main/res/layout/`: main monitor, alert access, event history, and event-row XML layouts.
- `app/src/main/res/values/styles.xml`: the AppCompat day/night theme and system colors.
- `app/src/main/assets/efficientdet_lite0.tflite`: bundled TensorFlow Lite model.
- `app/build.gradle`: Android configuration and dependencies.
- `gradle/`, `gradlew`, `gradlew.bat`: Gradle wrapper.
- `docs/PROJECT_HANDOFF.md`: detailed repository handoff and current status.

## Coding Conventions

Keep the existing Java style: package `com.safesight.ai`, plain classes with focused responsibilities, enums for finite states, Android callbacks/lambdas for UI actions, and `SharedPreferences` for small settings. Preserve existing public fields and simple model constructors unless a behavior change requires otherwise. Do not treat generated files under `app/build/` as source.

## UI Conventions

The current UI is dark, portrait-oriented XML. The primary background is `#101418`; green is used for active/safe states, with yellow/orange/red zone colors. Screens use simple vertical layouts, `TextView`, `Button`, `ListView`, CameraX `PreviewView`, and a custom `DetectionOverlay`. Do not redesign the UI casually.

## Important Development Rules

- Read `docs/PROJECT_HANDOFF.md` before changing behavior.
- Verify behavior from source; do not infer implementation from class names alone.
- Keep changes focused and preserve the current camera, detection, risk, verification, alert, and persistence flow.
- Do not add a backend, authentication scheme, database migration, or new permission without an explicit requirement.
- Do not commit, reset, checkout, or discard existing work unless explicitly requested.
- Keep secrets out of source and documentation. The local alert token is generated and stored at runtime; never document a live token.
- Update the handoff when significant functionality or architecture changes.

## Build and Run Commands

From the project root on Windows:

- `gradlew.bat app:assembleDebug`
- `gradlew.bat app:installDebug`
- `gradlew.bat app:lintDebug`
- `gradlew.bat app:testDebugUnitTest`
- `gradlew.bat app:connectedDebugAndroidTest`

The repository currently contains no unit-test or instrumentation-test source files, so test tasks may complete without executing tests. A device/emulator is required for install and connected tests.

## Testing

No test sources were found under `app/src/test` or `app/src/androidTest`. Use compilation, debug APK assembly, lint, and manual device testing of camera permission, model loading, zone drawing, alerts, local-Wi-Fi access, and event history until automated tests are added.

## Important Constraints

The model asset, camera image-analysis pipeline, normalized zone persistence, verification state machine, raw local HTTP server, SQLite schema, and snapshot retention behavior are coupled. Change them deliberately and validate on a real device. The manifest intentionally declares the camera feature as optional, while the launcher activity currently locks the UI to portrait.

## Security

The local alert dashboard is intended for the same Wi-Fi network and is protected by a generated token in `SharedPreferences`. It is not an HTTPS or production-grade authentication boundary. Keep tokens, device-specific addresses, signing data, and local configuration out of Git and documentation. Review query parsing, HTML/JSON escaping, and network exposure before expanding the server.
