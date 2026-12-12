# Haymaker — Dependency and Licensing Inventory

Versions are taken from `gradle/libs.versions.toml` and the module build files. "Shipped" means the component
is included in the APK; "build/test only" means it is not in the APK.

## Third-party dependencies

| Component | Version | Used by | Scope | License | Notes |
|---|---|---|---|---|---|
| Kotlin (stdlib, Gradle plugins) | 2.0.21 | all modules | Shipped (stdlib) / build | Apache-2.0 | |
| kotlinx-coroutines-core / -android | 1.9.0 | `:motion`, `:game`, `:app` | Shipped | Apache-2.0 | |
| kotlinx-serialization-json | 1.7.3 | `:motion`, `:game` | Shipped | Apache-2.0 | Save and profile JSON. |
| Android Gradle Plugin | 8.7.3 | build | Build only | Apache-2.0 | |
| Gradle wrapper | 8.11.1 | build | Build only | Apache-2.0 | `gradle/wrapper/gradle-wrapper.properties`. |
| AndroidX core-ktx | 1.15.0 | `:app` | Shipped | Apache-2.0 | |
| AndroidX activity-compose | 1.9.3 | `:app` | Shipped | Apache-2.0 | |
| AndroidX lifecycle (runtime-ktx, runtime-compose, viewmodel-compose, process) | 2.8.7 | `:app` | Shipped | Apache-2.0 | |
| Jetpack Compose BOM (ui, ui-graphics, foundation, material3, tooling) | 2024.12.01 | `:app` | Shipped (tooling: debug only) | Apache-2.0 | |
| CameraX (core, camera2, lifecycle, view) | 1.4.1 | `:app` | Shipped | Apache-2.0 | |
| MediaPipe tasks-vision | 0.10.35 | `:app` | Shipped | Apache-2.0 | The Maven library and the MediaPipe repository are Apache-2.0. Verified against the `google-ai-edge/mediapipe` LICENSE. |
| MediaPipe Pose Landmarker model (`pose_landmarker_lite` / `full` / `heavy` `.task`) | per download | `:app` | Shipped (bundled asset) | Apache-2.0 (per Google's distribution) | **Verify the model card at download time.** The model card was not fetched directly. Keep the Apache-2.0 notice with the bundled model. |
| JUnit 4 | 4.13.2 | `:motion`, `:game`, `:pixelart`, `:audio`, `:app` tests | Build/test only | EPL-1.0 | Not shipped. |
| AndroidX test ext-junit | 1.2.1 | `:app` instrumented tests | Build/test only | Apache-2.0 | Not shipped. |
| AndroidX test runner | 1.6.2 | `:app` instrumented tests | Build/test only | Apache-2.0 | Not shipped. |
| AndroidX Espresso core | 3.7.0 | `:app` Compose instrumented tests | Build/test only | Apache-2.0 | Compatible with the Pixel's Android 17 input service. Not shipped. |
| Compose UI test (junit4, test-manifest) | via BOM | `:app` tests | Build/test only | Apache-2.0 | Not shipped. |
| Press Start 2P (pixel font, CodeMan38) | bundled `.ttf` | `:app` | Shipped (`app/src/main/res/font/press_start_2p.ttf`) | SIL OFL-1.1 | Full text in `app/src/main/assets/licenses/OFL-PressStart2P.txt`; inventory in `app/src/main/assets/licenses/README.md`. |

## Evaluated but not used

These are not in the build and not in the APK. Listed so a future change is reviewed.

| Component | License / terms | Status |
|---|---|---|
| ML Kit Pose Detection | Google APIs Terms of Service (not OSS) | Fallback only; would need terms review before adoption. |
| MoveNet | Apache-2.0 | Rejected; 17 keypoints are insufficient. |
| Godot Engine | MIT | Not selected (see `docs/TECH_ASSESSMENT.md`). |
| Unity | Proprietary runtime | Not selected. |
| Flutter / Flame | BSD-3-Clause / MIT | Not selected. |
| libGDX | Apache-2.0 | Not selected. |

## Original content

- All sprites, arenas, logos, portraits, crowd art, and effects are procedurally generated in `:pixelart` from code
  in this repository.
- All music and sound effects are procedurally synthesized in `:audio` (chiptune synth and sequencer) from code
  in this repository.
- All characters, opponents, arenas, titles, and dialogue are original to this project. No Punch-Out!! or
  Nintendo material, no licensed boxers, and no copyrighted music, sound, or dialogue is reproduced. This follows
  `INSTRUCTIONS.md` §1.
- No third-party image or audio asset files are bundled. The only bundled third-party font is Press Start 2P (OFL-1.1, see above); the in-game raster text in `:pixelart` is original procedural glyph data.

## Platform services (not bundled)

- **Android TextToSpeech** (announcer) uses the device's installed TTS engine. The engine is a system component, not
  shipped. Some engines can download voice data over the network. The app requests no network permission; `Announcer` selects only offline-installed voices (it skips voices that require a network connection or are not installed) and stays silent otherwise, and players should be told that voices come from their device.

## Privacy statement

Haymaker is designed for local, private play.

- **Camera.** The front camera is used only during calibration and gameplay for real-time pose estimation. Frames
  are processed on-device by MediaPipe and discarded after inference. Nothing is recorded, stored, or uploaded.
  Capture stops when calibration and gameplay do not need it.
- **No network.** The manifest explicitly removes `INTERNET` and `ACCESS_NETWORK_STATE` (`tools:node="remove"`) so no dependency can add them. See `app/src/main/AndroidManifest.xml`. Gameplay does not need network access and works fully offline.
- **No analytics, advertising, crash-reporting, or third-party tracking SDKs.** None are in the dependency list above.
- **Local-only data.** Player profiles and save data are stored on the device in app-private storage. They are not
  transmitted.
- **Permissions.** Camera (required) and vibrate (haptics).

Build-time network access (Maven and Gradle downloads) is a developer action and does not affect the installed app.

## Excluded transitive dependencies
MediaPipe tasks-vision transitively pulls in Google's `com.google.android.datatransport` usage-logging
stack and `firebase-encoders*`. These are **excluded** in `app/build.gradle.kts` and replaced by a
no-op stand-in, so no usage telemetry is collected or queued locally. The manifest also strips
`INTERNET`/`ACCESS_NETWORK_STATE`; the shipped app requests only `CAMERA` and `VIBRATE`.
