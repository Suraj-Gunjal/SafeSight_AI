# SafeSight Project Handoff

Repository inspection date: 2026-09-21

This document describes the repository as found, not an intended future design. Where the code does not establish an answer, it says so explicitly.

## 1. Project Overview

SafeSight is an Android safety-monitoring application. The current implementation uses the phone camera to detect objects on-device, track their movement, compare their positions with user-drawn safety zones, calculate a risk score, and verify sustained risky conditions before alerting.

The apparent target users are people monitoring a physical space with a phone or tablet camera. The app also exposes an optional local-Wi-Fi browser dashboard so another device can view verified alerts. The repository does not contain product requirements, user research, or a separate backend specification, so the precise target market and deployment context are not determined from the current repository.

## 2. Current Project Status

### Completed

- The Android application module compiles and produces a debug APK after correcting the TensorFlow Lite `Category` import in `MainActivity.java`.
- The launcher screen displays a live CameraX preview and a custom detection overlay.
- The bundled TensorFlow Lite model is loaded from `app/src/main/assets/efficientdet_lite0.tflite`.
- Camera frames are converted from RGBA to `Bitmap`, rotated using the frame rotation, and passed to TensorFlow Lite Task Vision object detection.
- Detected objects are tracked with synthetic IDs when the detector does not provide tracking IDs.
- Users can draw one normalized rectangle for each `SAFE`, `WARNING`, `RESTRICTED`, and `HAZARD` zone.
- Zones persist in `SharedPreferences` and zone priority is hazard, restricted, warning, then safe.
- Risk scoring considers zone, dwell duration, movement toward zones, and proximity to a hazard zone.
- Risk scores map to `LOW`, `MEDIUM`, `HIGH`, and `CRITICAL` levels.
- A verification state machine delays alerting and applies a 30-second per-track cooldown.
- Verified events can produce Android notifications, SQLite event records, snapshots, and local-dashboard events.
- Event history displays up to the 100 most recent SQLite records; snapshot retention prunes database history beyond 200 records.
- A local HTTP server on port 8080 serves a token-protected browser dashboard, device registration, and JSON event polling.
- The local dashboard now embeds a token-protected MJPEG stream of analyzed camera frames at `/video?token=...`.
- Saved zones are pushed to the overlay immediately after drawing, independent of inference result delivery.
- Camera frames are published to the local stream before detector inference, and detector failures are shown as `AI: DETECTOR ERROR` instead of leaving the UI silently idle.
- The live analyzer uses ML Kit `STREAM_MODE` on CameraX `MediaImage`; the synchronous TensorFlow Lite bitmap path is not used by the current runtime pipeline.
- Successful empty ML Kit results are shown as `AI: ACTIVE (NO OBJECTS)`, while detector failures remain `AI: DETECTOR ERROR`.
- `PerformanceMonitor` now converts process CPU nanoseconds to milliseconds before calculating CPU percentage; the previous implementation could incorrectly clamp the displayed value to 100%.
- Motion inside the saved HAZARD zone is sampled independently from object recognition; a pending motion alert can be confirmed or dismissed from the laptop dashboard.
- A debug APK and lint report exist in `app/build/` from the inspected build state.

### Partially completed

- The main monitoring screen coordinates most application behavior directly in one activity; there are no ViewModels or repositories separating UI and domain/data concerns.
- The local alert server is functional but intentionally minimal: it uses raw sockets and hand-built HTML/JSON, keeps browser events in memory, and is not a general backend service.
- Risk settings expose setter/getter methods in `RiskEngine`, but the current UI has no settings screen for changing weights, thresholds, dwell values, or hazard proximity.
- Notification permission is requested on Android 13+ and notifications are sent when permitted, but the notification UX and channel configuration are minimal.
- The app has a DayNight AppCompat parent theme, but all layouts use hardcoded dark colors and there are no light/night resource variants or theme toggle.
- The detector uses ML Kit object detection in `STREAM_MODE` with multiple objects and classification enabled. The source does not filter detections to a person category.
- TensorFlow Lite Task Vision remains declared and the model asset remains in the repository, but the current runtime camera pipeline does not use it.

### Not implemented or not found

- No login, user account, cloud backend, external API, Firebase integration, or remote synchronization.
- No Room database, DataStore, content provider, or migration layer.
- No Kotlin, Jetpack Compose, fragments, ViewModels, navigation graph, adapters beyond `ArrayAdapter`, or repository layer.
- No location, sensor, geofencing, foreground service, background worker, or long-running service implemented by the app. The manifest has no application-defined service.
- No automated unit tests or instrumentation tests were found under `app/src/test` or `app/src/androidTest`.
- No documented API contract, product requirements, or release/signing configuration beyond the local Gradle files.
- No confirmed release build, device test, or end-to-end browser-dashboard test was established by repository inspection. These are not determined from the current repository.

### Known issues and limitations

- The inspected lint report contains 69 warnings, including hardcoded/unlocalized UI text, small text sizes, button styling, root-background overdraw, a missing explicit application icon, fixed portrait orientation, a custom-view accessibility warning, and the unnecessary SDK check in `AlertNotifier` for the min SDK of 26.
- The lint report also flags older available versions for AppCompat and CameraX; dependency upgrades have not been validated and should not be done casually.
- `LocalAlertServer` silently stops if binding or accepting on port 8080 fails, so the UI has no explicit server error state.
- Browser dashboard events are stored only in the server's in-memory list (up to 30), while the on-device event history is stored separately in SQLite. They are not synchronized and browser events disappear when the process/server state is lost.
- The repository working tree is already dirty, with tracked source/configuration changes and extensive generated `app/build`/`.gradle` changes plus untracked application files. Do not discard or normalize that state without explicit instruction.

## 3. Technology Stack

- Android Gradle application module, namespace/application ID `com.safesight.ai`.
- Android Gradle Plugin `8.7.3` and Gradle wrapper `8.14`.
- Java 17 source and target compatibility.
- Compile SDK 35, target SDK 35, minimum SDK 26.
- AndroidX AppCompat `1.7.0`.
- CameraX `1.5.3`: core, camera2, lifecycle, and view.
- Google ML Kit object detection `17.0.2` is declared but not directly used by app source.
- TensorFlow Lite Task Vision `0.4.4` for object detection.
- Android framework `SharedPreferences`, SQLite via `SQLiteOpenHelper`, notifications, clipboard, and raw Java networking.
- XML layouts; no Compose dependency or source was found.

## 4. Android Architecture

### Activities

- `MainActivity` is the launcher and owns the camera preview, image analyzer, detector, overlay, tracking/risk pipeline, notifications, event persistence, and navigation buttons.
- `AlertAccessActivity` starts/refreshes the local alert server, displays the tokenized URL, copies it to the clipboard, resets access, and lists registered devices.
- `EventHistoryActivity` reads recent SQLite records and renders them in a `ListView` using `ArrayAdapter` and `item_event.xml`.

### UI and navigation

The app uses `setContentView` with XML layouts and explicit `Intent` navigation from `MainActivity` to the two secondary activities. There are no fragments or navigation components.

### Domain and processing classes

- `DetectionOverlay`: custom `View` that draws zones, tracked boxes, trajectories, labels, dwell time, risk, and verification state; it also handles drag-to-draw zone input.
- `TrackingManager` and `TrackedObject`: synthetic-ID tracking, recent center-point history, movement classification, zone membership, and dwell start time.
- `ZoneManager`, `SafetyZone`, and `ZoneType`: normalized rectangle persistence and zone lookup/priority.
- `RiskEngine`, `RiskResult`, and `RiskLevel`: configurable score calculation and severity mapping.
- `VerificationManager` and `VerificationState`: delayed state transitions from normal through verification, alerting, and cooldown.
- `AdaptiveInferenceController` and `InferenceMode`: target inference rates of 2, 5, or 9 FPS based on current context. The analyzer skips frames until the current interval allows another inference.
- `PerformanceMonitor`: latency, skipped frames, approximate process CPU, and heap measurements.

### Data layer

- `EventStore` extends `SQLiteOpenHelper` and creates the `events` table at schema version 1. There is an empty `onUpgrade`, so schema evolution is not implemented.
- `SharedPreferences` stores normalized zone rectangles, dwell thresholds, risk weights/thresholds/proximity, and the local alert token.
- Event snapshots are JPEG files under the app's private `files/snapshots` directory.

### Networking and alerts

`LocalAlertServer` is a singleton that starts a fixed-thread-pool `ServerSocket` on port 8080. It authenticates requests with a random token stored in `SharedPreferences`. It serves HTML for all non-API paths, `/api/register` for browser registration, and `/api/events` for JSON polling. `AlertNotifier` posts Android notifications for verified events.

### AI/ML layer

`MainActivity` creates an ML Kit object detector with `STREAM_MODE`, multiple-object detection, and classification enabled. CameraX passes the underlying `MediaImage` directly to ML Kit, avoiding an intermediate bitmap conversion. There is no separate ML abstraction or model repository. TensorFlow Lite Task Vision and `efficientdet_lite0.tflite` remain present but are not used by this runtime path.

## 5. Application Flow

1. Android launches `MainActivity` in portrait mode.
2. The activity initializes preferences-backed zones and risk settings, tracking/risk/verification/performance managers, event storage, the local alert server, and the TensorFlow Lite detector.
3. Camera permission is requested if needed. Android 13+ notification permission is requested independently.
4. CameraX binds a back-camera `Preview` and `ImageAnalysis` use case. The analyzer keeps only the latest frame.
5. An allowed frame is converted to a rotated `Bitmap` and sent synchronously to the TensorFlow Lite detector on the camera executor.
6. Detections are converted to `DetectedObjectInfo`, tracked, assigned to zones, classified for movement, scored for risk, and passed through verification.
7. The UI overlay and metrics update on the main thread. A verified event may notify Android, publish to the local dashboard, save a SQLite record, and write a JPEG snapshot.
8. The user may draw/edit zones, open `EventHistoryActivity`, or open `AlertAccessActivity` to share the local tokenized dashboard URL.

## 6. Screens

- Main live monitor: `app/src/main/res/layout/activity_main.xml`, controlled by `MainActivity.java`. Shows camera preview, overlay, zone controls, AI status, object/FPS metrics, risk, inference mode, performance, event history button, and alert access button.
- Alert access: `app/src/main/res/layout/activity_alert_access.xml`, controlled by `AlertAccessActivity.java`. Shows local URL, copy/reset controls, and authorized devices.
- Event history: `app/src/main/res/layout/activity_event_history.xml`, controlled by `EventHistoryActivity.java`. Shows empty state or a list of recent verified events using `item_event.xml`.
- Browser dashboard: HTML generated in `LocalAlertServer.dashboardHtml()`, not an Android screen. It polls `/api/events`, registers a browser device, and can enable audible alerts.

## 7. Implemented Features

### Live camera monitoring

- Files: `MainActivity.java`, `activity_main.xml`.
- CameraX uses a back-camera preview and `STRATEGY_KEEP_ONLY_LATEST` analysis with RGBA output.
- Status text reports starting, active, permission-required, unavailable, detector-error, or model-unavailable states.
- Current status: implemented in source; device-level behavior is not determined from the repository alone.

### On-device object detection

- Files: `MainActivity.java`, `app/src/main/assets/efficientdet_lite0.tflite`, `DetectedObjectInfo.java`.
- TensorFlow Lite Task Vision loads the bundled model and extracts the first category label/score from each detection.
- Current status: implemented; exact model training/classes are not determined from the current repository.

### Safety zones

- Files: `DetectionOverlay.java`, `ZoneManager.java`, `SafetyZone.java`, `ZoneType.java`, `activity_main.xml`.
- The four zone buttons select a type; a drag on the overlay stores a clamped normalized rectangle. A minimum width/height of 0.03 is required.
- Current status: implemented and persisted through `SharedPreferences`.

### Tracking and movement context

- Files: `TrackingManager.java`, `TrackedObject.java`.
- Tracks use detector IDs when available, otherwise IoU-style box matching and decreasing synthetic negative IDs. Tracks expire after 2.5 seconds unseen. Movement is `STATIONARY`, `MOVING`, or a direction toward a configured zone.
- Current status: implemented; no dedicated automated tests were found.

### Risk scoring and verification

- Files: `RiskEngine.java`, `RiskResult.java`, `RiskLevel.java`, `VerificationManager.java`, `VerificationState.java`.
- Defaults are warning +20, restricted +40, hazard +50, dwell +20, trajectory +20, proximity +15, score cap 100, verification threshold 60. Defaults for dwell are warning 5 seconds, restricted 3 seconds, hazard 2 seconds.
- Verification uses approximately 1 second observation, 1.5 second evaluation, 1 second verification, then a 30-second cooldown. These values are encoded in source.
- Current status: implemented; no settings UI exposes the configurable values.

### Android notifications

- Files: `AlertNotifier.java`, `MainActivity.java`, `AndroidManifest.xml`.
- A high-importance notification channel is created on Android O+. Notification permission is checked on Android 13+.
- Current status: implemented when permission is granted.

### Local alert dashboard

- Files: `LocalAlertServer.java`, `AlertAccessActivity.java`, `AlertDevice.java`, `AndroidManifest.xml`.
- The phone serves token-protected HTML, MJPEG video, and JSON over local Wi-Fi on port 8080. Browser devices register by name, view the analyzed camera frames, and poll current in-memory events. Access reset generates a new 12-hex-character token and clears registered devices.
- Current status: implemented as a local-only prototype service; not an external/cloud backend. The stream uses the latest analyzed frame and is intended for same-network browser viewing. The dashboard also shows pending HAZARD motion with Confirm hazard and Dismiss controls; confirmed motion is recorded as a HIGH event.

### Event history and snapshots

- Files: `EventStore.java`, `EventRecord.java`, `EventHistoryActivity.java`, `item_event.xml`, `MainActivity.java`.
- Verified events are persisted to SQLite; snapshots are compressed as JPEG at quality 70 and linked by private file path. The store retains at most 200 records/snapshots but displays the latest 100.
- Current status: implemented in source.

## 8. AI/ML Functionality

The only model found is `app/src/main/assets/efficientdet_lite0.tflite`. The source loads it with TensorFlow Lite Task Vision's `ObjectDetector.createFromFileAndOptions`. Input is a camera `Bitmap` generated from the RGBA image plane and rotated according to CameraX metadata. The detector is configured for two threads, five maximum results, and a 0.35 score threshold. Output is a list of detections; the first category label and score plus bounding box become `DetectedObjectInfo` values. Those values feed tracking, zone context, risk scoring, and verification.

The repository does not identify the model's training classes, whether it is person-specific, its tensor dimensions, preprocessing normalization details beyond the Task Vision API, or any custom postprocessing. Those details are not determined from the current repository. The model is triggered only from the live camera analyzer; no image-picker or offline inference path exists.

## 9. Backend/API

There is no remote backend or external API client. The only API is the embedded local HTTP server in `LocalAlertServer.java`:

- `GET /?token=<token>` and other non-API paths: returns the browser dashboard HTML.
- `GET /api/register?token=<token>&name=<name>`: records the connecting IP and display name, then returns `{"ok":true}`.
- `GET /api/events?token=<token>`: returns a JSON array containing in-memory events with time, level, score, zone, object ID, dwell, direction, and reason.
- `GET /video?token=<token>`: returns an MJPEG multipart stream of the latest analyzed camera frames.
- `GET /api/motion?token=<token>`: returns the current pending HAZARD motion alert, if any.
- `GET /api/resolve?token=<token>&action=confirm|dismiss`: confirms a motion alert into the verified event feed or dismisses it.

All endpoints require the generated token query parameter. Requests without the exact token receive HTTP 403. There is no TLS, external identity provider, server-side database, request body handling, or API versioning. Never document or commit a live token.

## 10. Permissions

- `android.permission.CAMERA`: required at runtime for CameraX preview and frame analysis.
- `android.permission.POST_NOTIFICATIONS`: declared and requested at runtime on Android 13+ so verified risk events can produce notifications.
- `android.permission.INTERNET`: permits the embedded local TCP/HTTP server and network access on the local network. No external endpoint is configured.
- Camera hardware is declared with `required="false"`, although the primary feature needs a usable camera to operate.

No location, storage, phone-state, Bluetooth, microphone, or sensor permission is declared in the source manifest. Some merged generated reports show library permissions; those are not app-declared permissions and should not be treated as application features.

## 11. Data Storage

- Zones and dwell thresholds: `SharedPreferences` file `safesight_zones`.
- Risk weights, score cap, threshold, and hazard proximity: `SharedPreferences` file `safesight_risk`.
- Local alert token: `SharedPreferences` file `alert_access`.
- Verified event history: SQLite database `safesight_events.db`, table `events`, schema version 1.
- Event snapshots: private app files under `snapshots/`, named `event_<timestamp>.jpg`.
- Browser alert events and connected devices: in-memory collections inside the `LocalAlertServer` singleton.

## 12. UI/UX Design

The current visual language is a dark monitoring console. Layout backgrounds use `#101418`; text is primarily white or muted gray (`#8E99A4`/`#AAB3BE`), active/safe status uses green, and zones use translucent green, yellow, orange, and red overlays. The theme is `Theme.AppCompat.DayNight.NoActionBar` with a sans font, green accent `#00C853`, and dark status/navigation bars.

Typography is hardcoded in XML and Java, with the main title at 26sp and smaller operational labels/metrics. The main layout is a portrait vertical layout with a weighted camera area. The overlay scales content to fit the view and centers the image with offsets. There are no explicit animations, transitions, responsive alternate layouts, accessibility-specific labels, localization resources, or light/dark variants beyond the parent DayNight theme.

## 13. Important Files

- `build.gradle`: root AGP plugin declaration.
- `settings.gradle`: repositories, project name, and `:app` inclusion.
- `gradle.properties`: AndroidX and Gradle JVM settings.
- `gradle/wrapper/gradle-wrapper.properties`: Gradle 8.14 distribution.
- `app/build.gradle`: application ID, SDK levels, Java 17, and dependencies.
- `app/src/main/AndroidManifest.xml`: app permissions, theme, and activities.
- `app/src/main/java/com/safesight/ai/MainActivity.java`: launcher, camera, inference, orchestration, and event pipeline.
- `app/src/main/java/com/safesight/ai/DetectionOverlay.java`: overlay drawing and zone gestures.
- `app/src/main/java/com/safesight/ai/TrackingManager.java`: detection-to-track association and movement context.
- `app/src/main/java/com/safesight/ai/RiskEngine.java`: configurable risk scoring.
- `app/src/main/java/com/safesight/ai/VerificationManager.java`: verification state machine.
- `app/src/main/java/com/safesight/ai/ZoneManager.java`: normalized zone persistence and lookup.
- `app/src/main/java/com/safesight/ai/AlertNotifier.java`: Android notifications.
- `app/src/main/java/com/safesight/ai/LocalAlertServer.java`: local HTTP dashboard and token access.
- `app/src/main/java/com/safesight/ai/EventStore.java`: SQLite event persistence and pruning.
- `app/src/main/java/com/safesight/ai/AlertAccessActivity.java`: alert access screen.
- `app/src/main/java/com/safesight/ai/EventHistoryActivity.java`: event history screen.
- `app/src/main/res/layout/activity_main.xml`: main screen.
- `app/src/main/res/layout/activity_alert_access.xml`: alert access screen.
- `app/src/main/res/layout/activity_event_history.xml`: history screen.
- `app/src/main/res/layout/item_event.xml`: history row.
- `app/src/main/res/values/styles.xml`: theme.
- `app/src/main/assets/efficientdet_lite0.tflite`: object-detection model.
- `AGENTS.md`: concise agent instructions.

## 14. Known Issues

### Build and repository state

The current worktree is dirty. `git status` shows branch `master`, HEAD `5f086136cf0726fd450e3ba9df6b2b8aa7d09646` (`Phase 3 complete`), many generated build/cache changes, modified source/configuration files, and untracked alert/history/model files. Do not reset or clean them as part of ordinary work.

`gradlew.bat app:compileDebugJavaWithJavac`, `gradlew.bat app:assembleDebug`, and `gradlew.bat app:lintDebug` pass after restoring the ML Kit stream detector. The generated debug artifact is `app/build/outputs/apk/debug/app-debug.apk`; its final checksum should be obtained from the build output after each rebuild. Physical-device inference and laptop streaming still require validation with the replacement APK. No automated test sources exist.

### Lint and UI

The existing debug lint report lists 69 warnings. Verified categories include a fixed-orientation warning, missing explicit application icon, hardcoded layout strings and Java `setText` strings, small text sizes, button-bar styling, possible root-background overdraw, and `DetectionOverlay` not implementing `performClick` alongside `onTouchEvent`.

### Runtime and architecture

`MainActivity` is a broad coordinator with direct construction of every manager and direct UI mutation. `EventStore.onUpgrade()` is empty, so future schema changes need an explicit migration strategy. The local server has no visible bind failure reporting and no TLS. Browser event state and SQLite event state are separate. The MJPEG stream uses a small fixed server thread pool and is intended for prototype/local-network use. Detector behavior still requires physical-device validation. These are current implementation limitations, not evidence of a missing feature requirement.

### AI/ML

The exact classes and training behavior of the bundled model are not documented in source. Detector availability is reported only as a status message if loading fails. No automated inference or performance tests were found.

## 15. Current Development Context

The latest commit is `Phase 3 complete`. The current working tree extends that baseline with TensorFlow Lite Task Vision wiring/model asset changes and a local alert access plus event-history flow. The most important active code path is the live-monitor pipeline in `MainActivity`: camera acquisition, inference, tracking, risk/verification, notification, snapshot, SQLite, and local-dashboard publication. There is no separate project documentation or agent guide in the inspected repository before this handoff.

## 16. Pending Work

1. Run and manually verify the debug APK on a representative Android device: camera permission, model loading, preview rotation, zone drawing, risk transitions, notification permission, snapshots, history, and local browser access.
2. Add focused tests for `ZoneManager`, IoU tracking, movement classification, risk scoring, verification timing/cooldown, event pruning, and local API authentication.
3. Confirm the model's supported categories and decide whether detection should be restricted to people or another explicitly defined class.
4. Decide whether local-Wi-Fi alerts are sufficient; if not, define a real backend and authentication/security model before implementing one.
5. Add a settings surface or documented configuration path for current risk and dwell preferences if users must tune them.
6. Establish SQLite migration/versioning before changing the event schema.
7. Address the known lint/accessibility/localization issues in a dedicated cleanup pass after behavior is covered.
8. Improve lifecycle/error handling for the camera, executors, local server, notifications, and snapshot capture.

## 17. Recommended Next Steps

Start with a device smoke test of the current debug APK and record actual failures, because the repository does not contain runtime test evidence. Then add pure Java unit tests around the risk/tracking/verification logic without changing the current architecture. Next, validate the local alert server on a second device and review its security boundary. After behavior is covered, address the highest-value correctness issues: model/category verification, lifecycle/error reporting, SQLite migration strategy, and event-state consistency. Keep this handoff and `AGENTS.md` updated after each significant behavior or architecture change.
