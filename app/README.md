# :app — Android platform layer

Camera + MediaPipe pose tracking, persistence, Compose UI shell, audio output, haptics.
Package `com.agorevski.haymaker`. Build: `./gradlew :app:assembleDebug` (unit tests: `:app:testDebugUnitTest`).

## Layout
| Package | Key classes |
|---|---|
| (root) | `HaymakerApp` (app singletons: `profiles`, `settings`, `haptics`, `audio`, `deviceStats`; `context.app`), `MainActivity` (single activity, handles rotation itself), `Modules` (safe access to :motion/:game/:pixelart/:audio factories) |
| `camera` | `CameraController` — CameraX front camera, ImageAnalysis RGBA_8888 + KEEP_ONLY_LATEST, 30 fps AE range, CameraX-side rotation, optional Preview |
| `tracking` | `TrackingHub` (pipeline singleton), `PoseLandmarkerHelper` (MediaPipe LIVE_STREAM), `TrackingMetrics`, `PoseMath`, `BasicQualityChecker` + `TrackingIssue.instruction()` |
| `data` | `ProfileRepository` (multi-profile JSON, atomic writes, autosave), `AtomicFileStore`, `CalibrationCodec`, `GameSettings`/`SettingsStore` |
| `platform` | `AudioEngine` (AudioTrack stream: ChipAudio music + mixed SFX), `Haptics`, `DeviceStats` (thermal/memory) |
| `ui.nav` | `Screen` (all routes), `Navigator` (back stack), `ScreenHost` (route → composable) |
| `ui.components` | `SkeletonPainter` (android.graphics.Canvas), `SkeletonOverlay` (Compose), `CameraSession`, retro widgets |
| `ui.screens` | Title, Permission, Profiles, MainMenu, Calibration, Diagnostics, Settings, Career (ladder, scouting card, story beats, tutorial), Arcade (run HUD + summary), Training (gym hub, drill runner, sparring), RecognitionTest, Customize, HighScores |
| `ui.modes` | UI-free mode logic (unit-tested): `ArcadeFlow`/`ArcadeSession` (run state across fights), `CareerFlow` (ladder, post-fight belt/story detection), `RecognitionTestController` + `RecognitionScript` + `SavedRecognitionReport` (profile section `recognitionTests`), `TutorialFlow`, `PromptVisuals`, `MotionFeed` (drained events + LOST when stale), `Fights` (FightHandoff launch/consume); shared composables `DrillRunner`, `TutorialRunner`, `TrackedStage` |
| `ui.art` | `ArtCache` + `Portrait`, `AnimatedOpponent`, `AnimatedPlayer`, `LogoBitmap` (PixelImage → cached ImageBitmap, generated off the main thread) |

## Fight screen (`fight`, `render`, `display`, `platform/Announcer`)
- Launch: `FightHandoff.pending = FightRequest(config, origin, meta)` then `nav.navigate(Screen.Fight)`. On end the fight
  records progression for origins `career`/`exhibition` (`Progression.recordFight`), sets `FightHandoff.lastResult`
  (unlock names, `trackingAffected`, `careerResult`), pops itself and opens `Screen.FightResult` (Continue = `nav.back()`
  to the origin; Rematch re-queues the request, hidden for `arcade`). Quit from the pause menu → `lastResult.outcome =
  ABANDONED`, back to the origin. Arcade/training record their own results.
- `FightSession` (process-wide via `FightSessions`, survives rotation/recalibration) owns the `Fight`, a dedicated
  `haymaker-game` thread paced by its own Choreographer (60 fps cap), `MotionFeed` (TrackingHub events delivered exactly
  once, `null` when no new update), `FxSystem`, audio/haptics/announcer cues (`FightCues`).
- `FightRenderer` draws into a low-res buffer (`FightLayout`: integer scale, short side ≈180 px, e.g. 428x192 on the
  Pixel 8 Pro) and upscales nearest-neighbour. Portrait stacks a mirrored scoreboard, ring, attack callout and
  tracking/stats panels. Wide screens overlay the scoreboard and place the attack cue beside the player if space
  permits; short portrait windows fall back to the overlay layout. The skeleton is drawn at native resolution.
  `RenderMetrics.stats` publishes fps/frame time/quality level.
- External display: `ExternalDisplayController` shows a `Presentation` (scene + HUD) on any presentation display when
  `settings.externalDisplay`; the phone switches to a compact HUD + large skeleton. Test with
  `adb shell settings put global overlay_display_devices 1280x720/320` (clear with `settings delete global overlay_display_devices`).
- Announcer: on-device `TextToSpeech`, offline voices only (manifest `<queries>` TTS_SERVICE); silent if unavailable.
- QA: `--es screen fight` (default exhibition vs roster[0]); debug builds also `--ez demo true` (synthetic boxer from
  `:motion` through a real motion engine — not touch input; no progression is recorded). `demo` also applies to fights
  launched from mode routes (e.g. `--es screen arcade --ez demo true`, then start a run). Add `--ez democam true` to
  keep the camera + MediaPipe pipeline running under a demo fight (performance load testing).

## Adding a screen (e.g. the fight)
1. Add `data object Fight : Screen("fight", usesCamera = true)` (or a data class with args) in `ui/nav/Navigation.kt` and to `Screen.all`.
2. Map it in `ScreenHost`.
3. In the composable call `CameraSession()` (camera runs only while shown + resumed, keeps screen on).
4. Game loop (any thread): `TrackingHub.drainEvents()` (CombatEvents since last call), `TrackingHub.latestMotion()` /
   `latestFrame()` (lock-free). Pass `latestMotion()` + events to `Fight.tick()`. UI can also collect
   `TrackingHub.motionUpdate`, `poseFrame`, `metrics`, `status`, `eventLog` StateFlows.
5. Draw the player skeleton in a SurfaceView renderer with `SkeletonPainter.draw(canvas, landmarks, SkeletonPainter.fitRect(...))`.

## APIs
- **TrackingHub**: `start(owner, previewView?)`/`stop()` (use `CameraSession` instead), `calibration` (setter
  updates the engine), `resetMotion()`, `addFrameListener {}` (inference thread), `applySettings()`.
  PoseFrame coordinates are mirror-view (x flipped) with anatomical left/right labels; timestamps in `System.nanoTime()`.
  GPU requested ⇒ starts on CPU (~0.2 s init) and hot-swaps to GPU when its ~5 s init finishes.
- **AudioEngine** (`app.audio`): `playMusic(MusicTrack, loop)`, `stopMusic()`, `playSfx(Sfx, gain)`, `stopAllSfx()`,
  `musicVolume`/`sfxVolume`/`intensity`. Started/stopped with the activity (onStart/onStop). Thread-safe.
- **Haptics** (`app.haptics`): `tick()`, `click()`, `punchLanded(strength, critical)`, `blocked()`, `hitTaken(heavy)`,
  `knockdown()`, `warning()`; respects the HAPTICS setting.
- **ProfileRepository** (`app.profiles`): `index` StateFlow, `create/rename/setArchetype/setActive/delete`,
  sections per profile: `readSection/writeSection` (JsonElement), `readSectionRaw/writeSectionRaw` (e.g. :game
  `SaveCodec` string → `SECTION_GAME`), `readTyped/writeTyped`, debounced `autosave(...)` + `flush()`.
  Call `app.onActiveProfileChanged()` after switching profiles. Calibration: `CalibrationCodec.save/load`.
- **Settings** (`app.settings`): `settings` StateFlow<GameSettings>, `update { it.copy(...) }` (autosaved to profile).

## QA shortcuts
`adb shell am start -n com.agorevski.haymaker/.MainActivity --es screen diagnostics` (any `Screen.route`;
activity is singleTop so this also works while running). Optional extras: `--es model full|lite`,
`--es delegate gpu|cpu`, `--es res low|medium|high`. Metrics are logged every 2 s: `adb logcat -s Haymaker`
(fight render fps / frame-time p50/p95 too). Per-second core-landmark dump (visibility/presence/geometry) for
phantom-detection debugging: `adb shell setprop log.tag.HaymakerPose DEBUG`.

Install + route race: when the app is in the foreground during `adb install -r`, Android (SystemUI) relaunches it
with `FLAG_ACTIVITY_CLEAR_TASK` a few hundred ms later; an `am start --es screen ...` that lands before that relaunch
is delivered to the dying activity record and dropped by the OS (the app never sees it, so it opens on Title).
Run `adb shell am force-stop com.agorevski.haymaker` *before* installing (or wait ~2 s after install) and the route
extra is honoured on the first launch.

## Release builds
`assembleRelease` is unsigned (no keystore in the repo). `./gradlew :app:assembleReleaseDebugSigned [-Phaymaker.minify=true]`
builds a TEST-ONLY release variant signed with the debug key (`com.agorevski.haymaker.releasetest`, separate data).

## Privacy
CAMERA + VIBRATE permissions only (no INTERNET). MediaPipe's bundled Google datatransport (usage-stats logging) is
excluded in `build.gradle.kts` and replaced by a no-op shim (`src/main/java/com/google/android/datatransport`). Frames live only in two reused in-memory bitmaps; nothing is
written to disk. Backups/device-transfer of saves are disabled.
