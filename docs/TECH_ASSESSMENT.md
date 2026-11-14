# Haymaker — Technical Assessment

Required by `INSTRUCTIONS.md` §3 before committing to an architecture. Scope: free, offline, on-device
motion-controlled retro boxing for Android, benchmarked on a Google Pixel 8 Pro.

Status: **architecture selected (Option B)**. Performance measured on the Pixel 8 Pro (2026-11-13) — see
[Measured results](#measured-results).

---

## 1. Requirements that drive the decision

1. Continuous front-camera capture without blocking rendering.
2. Real-time full-body skeletal tracking, on-device, with per-landmark visibility.
3. Low-latency gesture recognition (punches, guards, slips, ducks, footwork).
4. High-performance pixel-art rendering at 60 FPS.
5. Audio, haptics, portrait + landscape UI, optional external display, offline operation.
6. Motion recognition must be independent of the rendering engine; the game consumes semantic
   `CombatEvent`s, never camera frames.

## 2. Candidate architectures

### Option A — Godot 4.x + Android plugin (CameraX + MediaPipe bridged)

Latest stable verified: **Godot 4.7.2-stable** (tag published 2026-08-18, MIT license).

| Criterion | Assessment |
|---|---|
| Advantages | Mature 2D/pixel-art pipeline (nearest-filter import, tilemaps, animation players); MIT license; GDScript/C# iteration speed; Android export via Gradle. |
| Disadvantages | Camera and ML must live in a native Android plugin (Kotlin/Java) with the Godot Android Plugin API; a second bridge layer between camera thread, ML, and engine main thread; engine runtime adds baseline APK/memory cost. |
| Camera compatibility | Godot has no first-class camera API on Android; CameraX runs inside the plugin and hands frames across the bridge. |
| Skeletal tracking | Works via the same native MediaPipe Android library, but results must be marshalled into Godot objects each frame. |
| Rendering performance | Good (Vulkan/OpenGL ES mobile renderers). Sprite-heavy 2D is not the constraint here. |
| Integration complexity | **High**: two toolchains (Godot export + Gradle plugin AAR), two threading models, plugin ABI maintenance across Godot versions. |
| Memory | Engine runtime plus native ML plus camera; higher baseline than native. Not measured. |
| Build complexity | Medium–high: Godot export templates, Android plugin Gradle build, signing. |
| External display | Godot runs in one main window. A second `Presentation` surface requires custom native work outside the engine's render loop — not a supported path. |
| License / commercial | Godot MIT (no runtime fees). MediaPipe still Apache-2.0. |
| Engineering effort | Medium–high: most time goes to the bridge, not gameplay. |

### Option B — Native Android (Kotlin) — **SELECTED**

Kotlin 2.0.21, AGP 8.7.3, Gradle 8.11.1 (pinned in `gradle/libs.versions.toml` / wrapper).
CameraX 1.4.1, MediaPipe tasks-vision 0.10.21, Jetpack Compose (BOM 2024.12.01) for menus.
Gameplay rendering: custom `SurfaceView`/`Canvas` renderer drawing the `:pixelart` `IntArray` sprites with
nearest-neighbour scaling.

| Criterion | Assessment |
|---|---|
| Advantages | Single toolchain; CameraX and MediaPipe are first-party Android APIs with direct threading control; `:motion`, `:game`, `:pixelart`, `:audio` are pure Kotlin JVM modules, so ~all logic is unit-testable on the JVM without an emulator; smallest runtime footprint; Compose for menus. |
| Disadvantages | No editor or scene tooling: we build our own sprite pipeline (procedural art is already planned, so this is accepted); animation and tweening are hand-written. |
| Camera compatibility | Direct CameraX `ImageAnalysis` with `STRATEGY_KEEP_ONLY_LATEST` (stale frames dropped by design); front camera selected via `CameraSelector.DEFAULT_FRONT_CAMERA`. |
| Skeletal tracking | MediaPipe Pose Landmarker in `LIVE_STREAM` mode (async callback; drops frames when busy). Same library used by the other options. |
| Rendering performance | A pixel-art 2D game at a low internal resolution with integer scaling is well within `Canvas`/`SurfaceView` capability; no engine overhead. Not measured. |
| Integration complexity | Low–medium: one process, one threading model, MediaPipe result listener is the only asynchronous boundary. |
| Memory | Lowest of the options (no engine runtime). Model memory dominated by the MediaPipe pose model. Not measured. |
| Build complexity | Low: standard Gradle; the four pure JVM modules compile and test without Android. |
| External display | Android `Presentation` via `DisplayManager` (API 17+). The phone keeps camera and tracking; the presentation renders the game independently. Requires runtime capability checks (see §4). |
| License / commercial | All components Apache-2.0 (see `docs/LICENSES.md`). No runtime fees. |
| Engineering effort | Medium: the most code is ours, but it is the most controllable and the least bridge work. |

### Option C — Other engines

| Candidate | Advantages | Disadvantages | Verdict |
|---|---|---|---|
| **Unity** (closed-source runtime) | Mature tooling; Unity Personal is free under a $200,000 revenue/funding threshold (Unity 6). The Runtime Fee was cancelled in September 2024. | Proprietary engine and runtime; Android plugin via Java/Kotlin bridge (same bridge problem as Godot); heavier APK and runtime; commercial terms can change; spec flags fee concerns. | Rejected: closed, heavier, same bridge cost, licensing risk. |
| **Flutter + Flame** + platform channels | BSD-3 / MIT; Dart productivity; Flame has a 2D game loop. | CameraX/MediaPipe still native, so frames or landmarks cross a platform channel (copies and latency); Dart GC pauses on a high-rate loop; two languages; external display support requires native work. | Rejected: extra channel hop on the latency-critical path. |
| **libGDX** (Java/Kotlin) | Apache-2.0; JVM; direct Android backend. | Low-level 2D toolkit with little tooling for pixel-art; same native camera/ML bridge needed (no advantage over B); external display still native. | Rejected: no advantage over B, which already is Kotlin/Android-native. |

## 3. Skeletal tracking options

Requirement: 33-landmark full-body skeleton with visibility, on-device, free, no cloud, no video upload.

| Option | Landmarks | License / terms | Fit | Verdict |
|---|---|---|---|---|
| **MediaPipe Pose Landmarker** (BlazePose topology) — lite / full / heavy `.task` bundles | 33, each with `x,y,z`, `visibility`, `presence` | Library: Apache-2.0 (verified from the `google-ai-edge/mediapipe` LICENSE). Models: Apache-2.0 per Google's distribution; the model card was not fetched directly — **verify at download time**. | Matches the 33-landmark requirement including hands, fingers, heels, and foot index. Official Android `tasks-vision` artifact. `LIVE_STREAM` mode fits the async, drop-stale-frames pipeline. | **Selected** |
| ML Kit Pose Detection (base / accurate SDKs) | 33 | Google APIs Terms of Service (not an OSS license); on-device; free per Google. Pose detection is labelled beta. | Same landmark topology, so it is a credible fallback. Less control over model variant and threading; terms are less clear-cut for redistribution. | Fallback only |
| MoveNet (Lightning / Thunder) | 17 | Apache-2.0 | Lacks hands, fingers, heels, and feet detail. Insufficient to distinguish guard, slip, and duck reliably. | Rejected |
| BlazePose GHUM (3D mesh research model) | 3D body mesh | Research model | Not a packaged mobile task. MediaPipe Pose Landmarker already packages the BlazePose topology for this use. | Rejected (superseded by MediaPipe) |

**Version note.** `gradle/libs.versions.toml` pins `tasks-vision` **0.10.21**. Google Maven metadata
(`dl.google.com/android/maven2/com/google/mediapipe/tasks-vision`, lastUpdated 2026-11-11) lists **1.2.3** as the
latest release. We keep 0.10.21 until a 1.x upgrade is validated on the Pixel 8 Pro; the upgrade is a tracked
follow-up, not a current change.

## 4. Platform capabilities

**External display (Pixel 8 Pro).**
- The June 2024 Pixel Feature Drop added DisplayPort-over-USB-C output to Pixel 8 Pro, Pixel 8, and Pixel 8a.
  Confirmed by Android Authority (2024-06-11). At that release it was display **mirroring** only; native
  desktop mode was not enabled by default.
- Later Android versions reportedly added a richer desktop mode for Pixel 8 and newer. **Not verified** for the
  Android build on our test device (compile SDK 37 per `docs/STATUS.md`).
- Design: at runtime, enumerate `DisplayManager.getDisplays(DISPLAY_CATEGORY_PRESENTATION)`. If present, show a
  `Presentation` with the game renderer; if absent, play on the phone. Do not assume external output exists
  on any device.
- Other Android phones: support varies by hardware and adapter. Treat as optional.

**Camera.** CameraX supports API 21+; the final `minSdk` is set by `:app` (not yet fixed in this repo). Front camera availability and maximum resolution
differ by device; the app selects the front camera and uses its own analysis resolution.

## 5. Decision

**Option B: native Android (Kotlin) + CameraX + MediaPipe Pose Landmarker (LIVE_STREAM) + pure-Kotlin `:motion`,
`:game`, `:pixelart`, `:audio` modules + custom Canvas/SurfaceView renderer + Compose menus.**

Rationale:
1. **Lowest integration risk.** Camera, ML, and rendering share one process and one threading model; no
   engine bridge on the latency-critical path.
2. **Most testable.** Motion, fight logic, sprite generation, and audio are pure JVM and run in unit tests on any
   machine. Option A and C would still need native bridges for the same core functions.
3. **Best fit for pixel art.** A pixel-art renderer on `Canvas`/`SurfaceView` with nearest-neighbour integer
   scaling is straightforward. No engine features are required.
4. **Free and offline.** Everything is Apache-2.0 or in-repo original content; no runtime fees; no cloud.
5. **External display** is supported through the platform `Presentation` API, which the other options can't do
   cleanly.

**Architectural principle (applies regardless of renderer):** motion recognition is independent of the rendering
engine. `:motion` produces `MotionUpdate`/`CombatEvent`s; `:game` consumes semantic events and never camera frames;
`:app` only renders `FightSnapshot`s. See `docs/CONTRACTS.md`.

**Estimated effort.** Medium. The bulk is game content and tuning, not plumbing. Option A would add a bridge layer
and plugin maintenance; Option C would add the same bridge plus runtime and licensing overhead.

## 6. Risks

| Risk | Mitigation |
|---|---|
| Pose inference too slow on device | Use `pose_landmarker_lite` by default; measure full/heavy in diagnostics; drop stale frames; `inferenceMs` in `PoseFrame`. |
| Camera and inference contention with rendering | Analysis on background executor; `KEEP_ONLY_LATEST`; never block the render thread. |
| Recognition latency too high | Instrument capture→emit latency (`CombatEvent.Punch.latencyMs`); tune per measured data. |
| MediaPipe version drift | Pinned version; upgrade is a tracked follow-up with on-device regression. |
| External display unavailable or inconsistent | Runtime capability check; phone-only fallback. |
| ML Kit terms if used as fallback | Keep as fallback only; re-review terms before adopting. |

## Measured results

Measured on the Pixel 8 Pro (Android SDK 37) on 2026-11-13 by device QA, debug APK, empty room (no person in
front of the camera), phone on a charger. Fight load = debug synthetic-boxer fight with the live front camera and
MediaPipe running underneath (`--es screen fight --ez demo true --ez democam true`). Raw logs: `app/build/qa/perf/`
(not committed); full table in `docs/STATUS.md` → Performance measurements.

| Metric | Value |
|---|---|
| Camera frame rate (front, 640x480 analysis) | 29.4-29.6 fps mean (CameraX AE range 30 fps) |
| Pose inference time per frame (`inferenceMs`) | GPU: full 23.4 ms, lite 23.2 ms (max ~33 ms); CPU: full 43.7 ms, lite 42.7 ms. Heavy model not shipped/measured. GPU delegate init 5.0-5.5 s (CPU used meanwhile, hot-swapped). |
| Inference throughput | GPU 30 inferences/s (camera-bound); CPU ~23/s |
| Camera capture → motion update (`e2eMs`) | GPU 94-98 ms mean (max 120 ms); CPU ~128 ms mean (max 145 ms). Motion engine itself 0.1 ms/frame. |
| Capture-to-punch-event latency (`latencyMs`) | **Not measured** — needs a real person punching. Synthetic tests: ~39 ms post-peak detection on top of the pipeline latency. |
| Render frame rate during fight, with camera running | 59.7-60.0 fps mean per run; frame interval p50 16.7 ms, p95 16.7-16.8 ms; tick+render CPU work p50 ~3 ms, p95 ~6.5 ms (budget 16.7 ms); adaptive quality stayed at max. |
| Memory (camera + model + renderer, fight) | PSS 472-540 MB (Graphics 175-220 MB, native heap ~127 MB, Java heap ~32 MB); RSS 584-650 MB |
| CPU | app process ~95-120% of one core (of 9) on GPU delegate; ~140-150% on CPU delegate |
| Thermal behaviour | ~10 min cumulative fight+camera load: thermal status 0 (NONE) throughout, headroom 0.48-0.54, skin sensor ~37 °C. A full 10-minute continuous session was not run. |
| APK size | debug 56.3 MB; release (unsigned, no R8) 49.4 MB; release with R8 + resource shrinking 41.6 MB |
| External display detected and rendering (Pixel 8 Pro + DisplayPort adapter) | Not tested with real hardware; verified earlier only with a simulated overlay display (`overlay_display_devices`). |

Conclusion: the native Kotlin pipeline meets the 60 fps rendering target with large headroom while camera +
GPU inference run at the camera's 30 fps; FULL model on GPU is the right default (LITE gives no measurable speed-up
on this device, the CPU delegate costs ~30 ms of latency and ~25% throughput).

## Sources

- Godot 4.7.2-stable release record: `api.github.com/repos/godotengine/godot/releases/tags/4.7.2-stable`.
- MediaPipe Android `tasks-vision` Maven metadata: `dl.google.com/android/maven2/com/google/mediapipe/tasks-vision/maven-metadata.xml`.
- MediaPipe license (Apache-2.0): `github.com/google-ai-edge/mediapipe/blob/master/LICENSE`.
- Pose Landmarker documentation: `developers.google.com/edge/mediapipe/solutions/vision/pose_landmarker`.
- Pixel 8 DisplayPort output: Android Authority, "Hook your Pixel 8 up to a big screen with new DisplayPort support" (2024-06-11).
- Unity Runtime Fee cancellation: `unity.com/blog/unity-is-canceling-the-runtime-fee`.
