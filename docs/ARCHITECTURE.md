# Haymaker Architecture

Native Android (Kotlin). Four pure-JVM modules hold all game logic (fast unit tests, no Android dependencies); `:app`
is the platform layer. Rationale: [TECH_ASSESSMENT.md](TECH_ASSESSMENT.md). API details: [CONTRACTS.md](CONTRACTS.md).

## Modules

```
            +----------------------------- :app (Android) -----------------------------+
            |  camera  tracking  fight  render  display  ui  data  platform             |
            +--+---------+---------+---------+---------+---------------------------------+
               |         |         |         |
               v         v         v         v
           :motion <--- :game ---> :pixelart       :audio
         (contracts)  (uses motion    (BoxerLook,   (independent;
                       + pixelart      ArenaStyle)    app plays PCM)
                       contracts)
```

`:app` depends on all four. `:game` depends only on the *contracts* of `:motion` and `:pixelart`. `:motion`,
`:pixelart` and `:audio` are independent of each other. Every module exposes its API via `Contracts.kt` and a `Factory.kt`
entry object (`Motion`, `Game`, PixelArt factory, ChipAudio factory).

| Module | Key classes |
|---|---|
| `:motion` | `GeometricMotionEngine` (per-frame pipeline), `LandmarkSmoother` (One Euro), `ArmTracker`, `PunchClassifier`, `DefenseDetector`, `Trackers` (tracking hysteresis, combos, footwork), `MotionTuning` (all thresholds), `GuidedCalibrator`, `DefaultFrameQualityChecker`, `RecognitionTestSession`, `SyntheticBoxer` |
| `:game` | `Fight`/`FightEngine` (phases, deterministic by seed), `DamageModel`, `DefenseResolver`, `Behavior` (opponent AI), `OpponentRoster` (23 opponents, 5 leagues), `Career`, `ArcadeRun`/`ArcadeScores`, `Drills`/`DrillSession`, `Progression`, `Cosmetics`, `SaveCodec` |
| `:pixelart` | `Painter`, `ImageOps`, rig-based `FrontBoxer`/`PlayerBack`/`OpponentPoses`, `Heads`, `Backdrops`/`Arena`, `Effects`, `Logo`, `Font` |
| `:audio` | `Synth`, `Song`/`Songs`, `SfxBank`, `ChipMusicPlayer` |
| `:app` | `TrackingHub`, `PoseLandmarkerHelper`, `CameraController`, `FightSession`, `FightRenderer`, `FightLayout`, `FxSystem`, `ExternalDisplayController`, `AudioEngine`, `Announcer`, `Haptics`, `ProfileRepository`, `GameProfileStore`, `FightHandoff`, `Navigator`/`ScreenHost`, mode flows in `ui.modes` |

## Data flow

```
CameraX front camera (ImageAnalysis, RGBA, KEEP_ONLY_LATEST)
  -> MediaPipe Pose Landmarker (LIVE_STREAM, 33 landmarks)
  -> PoseFrame            (mirror-view x, anatomical L/R, nanoTime stamps)
  -> MotionEngine.process -> MotionUpdate (events, continuous defense, tracking state, smoothed landmarks)
  -> TrackingHub          (latest-value slot + event queue)
  -> FightSession game loop: MotionFeed -> Fight.tick(dt, motionUpdate)
  -> FightSnapshot + List<FightEvent>
  -> FightRenderer (low-res target -> integer upscale) | FightCues -> AudioEngine / Haptics / Announcer
```

Recognition is separated from effectiveness: `:motion` says *what* the player did (type, hand, target, speed,
extension, rotation, technique, confidence, latency); `:game` decides what it is worth (timing, opponent guard, stamina,
combos). The player never "presses" anything; punch events are timestamped to the movement, not the frame they were
detected on, so defense windows are corrected for latency.

## Threading model

| Thread | Work |
|---|---|
| Camera analysis (`haymaker-analysis` executor) | CameraX analyzer; hands each frame to MediaPipe; runs the motion engine (single-threaded, not thread-safe) and publishes `MotionUpdate` |
| MediaPipe inference | LIVE_STREAM callback; starts on the CPU delegate and hot-swaps to GPU after GPU init on `haymaker-gpu-init` |
| Game (`haymaker-game`, Choreographer-paced, 60 fps cap) | `FightSession`: `Fight.tick`, effects, cues; publishes immutable `FightSnapshot` |
| Render | SurfaceView renderer reads the latest snapshot; no game logic or pose work |
| Audio (`haymaker-audio`) | `AudioTrack` writer mixing music and pre-rendered SFX (`haymaker-sfx-prerender` at startup) |
| Main | Compose menus only |
| `haymaker-autosave`, `haymaker-scene` | Debounced profile writes; scene/asset generation off the main thread |

Cross-thread handoffs use immutable values or single latest-value slots (`TrackingHub.latestMotion()`, `drainEvents()`).

## Fairness and tracking pause

`MotionUpdate.tracking` is `GOOD`/`DEGRADED`/`LOST` with hysteresis; the engine starts in `LOST` until 700 ms of good
frames. When tracking is `LOST` the fight enters `TRACKING_PAUSE` (timers, opponent and damage frozen) and resumes when
good frames return; stats flag `trackingAffected`. Pose/defense timing is judged by `DefenseResolver`, which looks at
defenses from 150 ms before to 100 ms after each attack's impact frame, so camera latency does not make dodges
unfair. Opponent attacks are telegraphed and each lists its valid dodges and blocks. See `game/README.md`.

## Persistence

`ProfileRepository` stores multiple profiles as JSON sections per profile (`calibration`, `settings`, `game`, plus
recognition test reports), written atomically (`AtomicFileStore`) with debounced autosave and `flush()` on stop.
`GameProfileStore` bridges `:game`'s `SaveCodec` string into the `game` section. Storage is app-private; backup and
device transfer are disabled. Camera frames are never written to disk.

## Rendering pipeline

`FightLayout` picks an integer scale so the short side is about 180 px (428x192 logical on a Pixel 8 Pro).
`FightRenderer` draws backdrop, crowd, boxers, effects and HUD into the low-res offscreen buffer, then upscales with
nearest-neighbour for crisp pixels. Landscape uses a classic arcade HUD; portrait stacks bars, scene, and a camera plus
stats panel. The player skeleton overlay is drawn at native resolution. All sprites come from `:pixelart` and are
cached (`FightAssets`, `ArtCache`); nothing is generated per frame.

**Adaptive quality** (`RenderMetrics`): a governor tracks frame time against the 60 fps budget. After sustained slow
windows it lowers quality (cheap effects first); after a longer run of fast windows it raises it again (levels 0-2).

## External display

`ExternalDisplayController` shows an Android `Presentation` (scene + HUD) on any presentation display when the setting is
enabled; the phone then shows a compact HUD with a large skeleton for positioning. Verified only on a simulated
overlay display (see KNOWN_LIMITATIONS).

## Extension points

- **Add an opponent**: add an `OpponentProfile` entry in `OpponentRoster` (stats, `Behavior`/attack definitions with
  telegraphs and counters, look). Add a `BoxerLook`/head to `:pixelart` if needed. `RosterTest` checks roster invariants
  and that the scripted bot can beat it.
- **Add a drill**: add a `DrillDefinition` to `Drills.all` in `Training.kt` using `DrillPrompt`s; the gym UI lists it
  automatically.
- **Tuning recognition**: every threshold is in `MotionTuning`; verify with `RecognitionAccuracyTest` and the in-app
  Recognition Test.
- **New screens**: add a `Screen` route and map it in `ScreenHost` (see `app/README.md`).
- **Multiplayer extensibility**: `Fight` is deterministic from `FightConfig.seed` and advances only through `tick`, and
  inputs are plain `MotionUpdate`s. A second human could be modelled by replacing the opponent `Behavior` with a
  remote `MotionUpdate` stream, or by lock-step exchange of inputs. This is a design affordance only; no networking or
  multiplayer code exists, and the app deliberately has no network permission.
