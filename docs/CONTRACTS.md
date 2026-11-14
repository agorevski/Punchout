# Haymaker — Module Contracts

The shared API surface between modules. The source of truth is the code:
`*/src/main/kotlin/com/agorevski/haymaker/*/Contracts.kt` (types) and `Factory.kt` (entry points).
This document describes them; if the two disagree, the code wins and this file must be updated.

**Change policy.** Changes are additive. Do not rename or remove members without updating this document and
notifying dependent modules. The contract files carry the same rule in their header comments.

## 1. Module graph

```mermaid
flowchart LR
    CAM[CameraX front camera<br/>:app] -->|ImageProxy, latest only| MP[MediaPipe Pose Landmarker<br/>LIVE_STREAM, :app]
    MP -->|PoseFrame| MOT[:motion<br/>Motion.createEngine]
    MOT -->|MotionUpdate<br/>CombatEvents + defense + tracking| GAME[:game<br/>Game.createFight]
    GAME -->|FightSnapshot| APP[:app renderer<br/>SurfaceView / Canvas]
    GAME -->|FightEvent| APP
    PIX[:pixelart<br/>PixelArt.sprites / font] -->|PixelImage| APP
    PIX -.->|sprites used by| GAME
    AUD[:audio<br/>ChipAudio] -->|PCM ShortArray| APP
    APP -->|PoseFrame / quality / calibration UI| MOT
    APP -->|tick(dtMs, MotionUpdate)| GAME
```

Compile-time dependencies (`build.gradle.kts`):

| Module | Depends on | Android deps |
|---|---|---|
| `:motion` | kotlinx-serialization (JVM) | none |
| `:pixelart` | none | none |
| `:audio` | none | none |
| `:game` | `:motion` (api), `:pixelart` (api) | none |
| `:app` | all four modules | yes (CameraX, MediaPipe, Compose, Android SDK) |

`:game` exposes `:motion` and `:pixelart` types because its public API uses them (`MotionUpdate`, `PunchType`,
`BoxerLook`, and so on). `:motion`, `:game`, `:pixelart`, and `:audio` are pure Kotlin/JVM and must not import
any `android.*` package.

## 2. Module entry points

| Module | Entry point | Main contract types | Notes |
|---|---|---|---|
| `:motion` | `object Motion` — `createEngine(calibration)`, `createCalibrator()`, `qualityChecker()` | `Landmark`, `PoseIndex`, `PoseFrame`, `MotionUpdate`, `CombatEvent` (sealed: `Punch`, `DefenseStarted`, `DefenseEnded`, `Footwork`, `Combo`, `TrackingChanged`), `TrackingState`, `TrackingIssue`, `CalibrationProfile`, `MotionEngine`, `Calibrator`, `CalibrationStatus`, `CalibrationStep`, `FrameQualityChecker` | Engine is not thread-safe. |
| `:game` | `object Game` — `createFight(config)`, `roster`, `archetypes` | `Fight`, `FightConfig`, `FightSnapshot`, `FightEvent` (sealed), `FightStats`, `FightPhase`, `FightOutcome`, `FighterStatus`, `Telegraph`, `OpponentProfile`, `PlayerArchetype`, `Difficulty`, `GameMode` | `Fight` is single-threaded; `tick()` is driven by the game loop. |
| `:pixelart` | `object PixelArt` — `sprites: SpriteFactory`, `font: PixelFont` | `PixelImage` (ARGB_8888, row-major), `SpriteFactory`, `PixelFont`, `BoxerLook`, `BodyType`, `HairStyle`, `FacialHair`, `Accessory`, `OpponentPose`, `PlayerPose`, `ArenaStyle` | Pre-render at load time; callers cache. |
| `:audio` | `object ChipAudio : AudioFactory` — `createMusicPlayer()`, `sfxBank()` | `MusicPlayer`, `MusicTrack`, `SfxBank`, `Sfx`, `SAMPLE_RATE = 44100` | Output is mono 16-bit PCM. |

**Status.** The `Factory.kt` entry points currently throw `TODO(...)` until each module's owner replaces them. The
contracts compile (`docs/STATUS.md`).

## 3. Motion data flow in detail

1. **Capture (`:app`).** CameraX front camera, `ImageAnalysis` with `STRATEGY_KEEP_ONLY_LATEST`. Frames are rotated
   and mirrored to match the player's view. Avoid redundant image copies (`INSTRUCTIONS.md` §4).
2. **Inference (`:app`).** MediaPipe `PoseLandmarker` in `LIVE_STREAM` mode. The result listener runs on
   MediaPipe's thread. The app converts results to `PoseFrame` with `timestampNanos` = camera capture time.
3. **Recognition (`:motion`).** `MotionEngine.process(frame)` returns a `MotionUpdate` containing:
   - `events`: discrete `CombatEvent`s since the last update.
   - `defense`: the currently held defensive posture (continuous state).
   - `tracking` and `issues`: quality with hysteresis.
   - `smoothed`: smoothed landmarks, for overlay and diagnostics only.
   - `debug`: diagnostic metrics.
4. **Game (`:game`).** `Fight.tick(dtMs, motion)` consumes the update and advances the simulation. It returns
   `FightEvent`s for audio, haptics, and effects.
5. **Presentation (`:app`).** Reads `Fight.snapshot()` each render tick and draws it. Plays audio and haptics from
   `FightEvent`s. Shows calibration and quality guidance from `CalibrationStatus` and `TrackingIssue`s.

### Rule: game consumes semantic events, not frames

- `:game` never receives camera frames, `PoseFrame`s, or raw landmarks for gameplay decisions.
- The only motion input to `:game` is `MotionUpdate` (events, defense, tracking state).
- `MotionUpdate.smoothed` and `debug` exist for overlays and diagnostics. Gameplay code must not read them.
- A new gesture is added to `:motion` as a `CombatEvent` (or a `DefenseType`/`FootworkType` value), not as a
  landmark check inside `:game`.
- Tracking loss is communicated with `TrackingState.LOST`. The game pauses and does not penalise the player.

## 4. Coordinate system conventions

Applies to `Landmark` and `PoseFrame`:

- **Normalized image coordinates, after mirroring correction.** The image is presented as the player sees
  themselves in a mirror.
- `x` in `[0, 1]`, increasing to the image right.
- `y` in `[0, 1]`, increasing **downward**.
- `z` is MediaPipe's relative depth. Smaller means closer to the camera. Its scale is roughly the same as `x`.
- `visibility` and `presence` are in `[0, 1]`.
- **Left/Right are the player's anatomical sides** (MediaPipe landmark labels), not screen sides.
  `PoseIndex.LEFT_WRIST` is the player's left wrist, which appears on the screen's right in the mirrored image.
- `PoseFrame.imageWidth` and `imageHeight` give the pixel size the normalized values refer to.
- `PoseFrame.hasPerson` is true when at least 33 landmarks are present (`PoseIndex.COUNT`).

Distances in `CalibrationProfile` are normalized by shoulder width unless the field says otherwise. Values are in
image-normalized units at the calibration distance.

**Timestamps.** `PoseFrame.timestampNanos`, `CombatEvent.timestampNanos`, and `MotionUpdate.timestampNanos` all use
the monotonic `System.nanoTime()` domain (camera capture time). `CombatEvent.Punch.latencyMs` is the recognition
latency, emit time minus peak capture time.

**Pixel images.** `PixelImage` is ARGB_8888, row-major, with origin at top-left. Transparent is `0x00000000`. `:app`
creates a `Bitmap` with `Bitmap.createBitmap(pixels, w, h, ARGB_8888)` and scales with nearest-neighbour filtering.

**Pose orientation.** Player sprites are drawn from **behind** the player. Opponent sprites face the player.
`Fight.snapshot().opponentOffsetX` is in `[-1, 1]`, and `opponentOffsetY` is the vertical bob in `[-1, 1]`.

**Audio.** `SAMPLE_RATE = 44100`. `MusicPlayer.render` and `SfxBank.get` produce mono 16-bit PCM (`ShortArray`).

## 5. Threading rules

| Component | Thread / context | Rule |
|---|---|---|
| CameraX analysis | Background executor | Never blocks the render thread. Keep only the latest frame. |
| MediaPipe inference | MediaPipe internal threads | Async via `detectAsync`. Drops frames when busy. |
| `MotionEngine` | Single motion thread | `process` and `reset` are not thread-safe. Route all `PoseFrame`s to one thread (the app's motion handler). |
| `Fight` | Game loop thread | `tick`, `snapshot`, `stats`, `userPause`, `restartRound`, and `skip` are called from one thread. |
| Sprite generation | Background (at load) | `PixelArt` factories are deterministic and slow enough to pre-render. Cache results; do not generate per frame. |
| `MusicPlayer.render` | Audio thread (AudioTrack writer) | Drive from the audio thread only. Call `play`/`stop`/`intensity` through a thread-safe handoff. |
| Rendering | `SurfaceView` render thread | Reads the latest `FightSnapshot`. Does no game logic and no pose work. |
| Compose UI | Main thread | Menus and diagnostics only. Reads immutable state snapshots. |

Handoffs between threads use immutable values (`PoseFrame`, `MotionUpdate`, `FightSnapshot`) or a single latest-value
slot. No shared mutable state crosses modules.

## 5a. Later additions (verified against code)

- `CalibrationProfile` gained `hipWidth`, `neutralWristY` and `duckDepth` (all defaulted).
- `FightOutcome` is winner-prefixed: `PLAYER_KO`/`PLAYER_TKO` mean the player won; `OPPONENT_KO`/`OPPONENT_TKO` mean the
  opponent won. Use `outcome.playerWon` / `outcome.opponentWon`.
- `:app` bridges: `FightHandoff` (`pending` request in, `lastResult` out) launches a fight from any mode, and
  `GameProfileStore` connects `:game` saves to `ProfileRepository` (`SECTION_GAME`).

## 6. Versioning and evolution

- Add new enum values, data class fields (with defaults), and new `CombatEvent`/`FightEvent` subclasses.
  Consumers must use `when` with `else` or handle the new cases.
- Do not change the meaning of an existing field or coordinate convention. If the meaning must change, add a new
  member and deprecate the old one here.
- Update this document in the same change as any contract edit.
