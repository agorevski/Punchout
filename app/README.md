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
| `ui.screens` | Title, Permission, Profiles, MainMenu, Calibration, Diagnostics, Settings, ComingSoon |

## Adding a screen (e.g. the fight)
1. Add `data object Fight : Screen("fight", usesCamera = true)` (or a data class with args) in `ui/nav/Navigation.kt` and to `Screen.all`.
2. Map it in `ScreenHost`. Career/Arcade/Training/Customize currently map to `ComingSoonScreen` — replace those lines.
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
`--es delegate gpu|cpu`, `--es res low|medium|high`. Metrics are logged every 2 s: `adb logcat -s Haymaker`.

## Privacy
CAMERA + VIBRATE permissions only (no INTERNET). Frames live only in two reused in-memory bitmaps; nothing is
written to disk. Backups/device-transfer of saves are disabled.
