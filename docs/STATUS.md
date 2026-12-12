# HAYMAKER — Project Status & Orchestration Log

> Source of truth for progress. Read this first when resuming. Spec: `INSTRUCTIONS.md`.
> Shared API contracts: `*/src/main/kotlin/**/Contracts.kt` + `Factory.kt` (entry points) — see `docs/CONTRACTS.md`.

## Architecture (selected)
Native Android (Kotlin) — CameraX front camera → MediaPipe Pose Landmarker (on-device, 33 landmarks,
LIVE_STREAM) → `:motion` deterministic recognition engine → `:game` fight engine → `:app` custom
SurfaceView/Canvas pixel renderer + Jetpack Compose menus. Procedural original art (`:pixelart`) and
chiptune audio (`:audio`) generated in pure Kotlin. No cloud, no paid APIs.

| Module | Kind | Owner/agent | Purpose |
|---|---|---|---|
| `:motion` | JVM | opus | pose frames → semantic CombatEvents, calibration, quality checks |
| `:game` | JVM | opus | fight engine, opponent AI, roster (20+), career/arcade/training logic, save models |
| `:pixelart` | JVM | opus | procedural original pixel-art sprites, arenas, font |
| `:audio` | JVM | sonnet | chiptune synth/sequencer, music tracks, SFX |
| `:app` | Android | opus | camera+MediaPipe, rendering, UI, persistence, audio out, haptics, ext display |

Test device: Pixel 8 Pro via `adb connect 192.168.50.243:42259` (Android SDK 37). adb: `~/Android/Sdk/platform-tools/adb`.

## Waves / Todos
| Wave | Todo | Model | Status |
|---|---|---|---|
| 0 | Contracts + scaffolding (orchestrator) | — | DONE |
| 1 | motion-engine (agent 1b164e0f) | opus | DONE |
| 1 | game-engine (agent ef8801ba) | opus | DONE |
| 1 | pixelart-gen (agent 743420dd) | opus | DONE |
| 1 | audio-gen (agent 4e09ee7a) | sonnet | DONE |
| 1 | app-platform (agent b384f48d) (camera, MediaPipe, calibration/diagnostics UI, persistence, shell) | opus | DONE |
| 1 | docs-research (agent bbdb6bb4) (tech assessment, licenses, AGENTS.md) | haiku | DONE |
| 2 | fight-screen (agent 76ba30a5) integration (renderer, HUD, audio, haptics, pause/fairness) | opus | DONE |
| 2 | menus & modes (agent 5d4d9f5f) (career, arcade, training gym, customization, profiles, settings, ext display) | opus | DONE |
| 3 | device QA (agent 98725624) on Pixel 8 Pro + fixes | sonnet/opus | DONE (see "Device QA" below) |
| 3 | final docs (agent 1a9f1223)/README/status | haiku | DONE |

## Android fight-night redesign — 2026-12-12
- Reworked the title and main menu as a fight card, with a featured career bout, Arcade/Training listings, larger
  touch targets and separate scrollable columns in landscape. Updated the adaptive launcher and themed icon.
- Reframed the fight around a mirrored scoreboard and timed, text-based attack cues. The ring, ropes and gloves
  have new lighting and shadows. Camera input, combat rules and save format are unchanged.
- Debug APK built; 51 app and 21 pixel-art unit tests passed. Both Android instrumentation tests passed on the
  physical Pixel 8 Pro (Android 17 / API 37), including menu navigation in short windows at 1.5x font scale.
- Installed with ADB using `-r` (no profile wipe). On the phone: title to main menu to Career; portrait and
  landscape menus; rotation during a synthetic exhibition with live camera/GPU inference; pause, resume,
  KO, result and Continue. The render log reported 60 fps in both orientations during device checks.
  No human punched in this test; real-person recognition accuracy and latency remain unmeasured.
- Android lint still reports 12 errors in unchanged code: eight haptics API-level reports, two Compose
  `produceState` reports in PixelArtViews and two state reads in CareerScreen/TrainingScreen.

## Build status
- Contracts compile (`./gradlew :game:compileKotlin :audio:compileKotlin`).
- 2026-11-13 (device QA): `./gradlew :motion:test :game:test :pixelart:test :audio:test :app:testDebugUnitTest :app:assembleDebug` green.
- `:app:assembleRelease` builds an **unsigned** APK (no keystore in the repo; minify off) — not installable as-is.
- `:app:assembleReleaseDebugSigned` = TEST-ONLY variant: release build type signed with the local debug keystore,
  applicationId suffix `.releasetest`, not debuggable. Add `-Phaymaker.minify=true` to enable R8 + resource shrinking
  (needs the Flogger keep rule now in `app/proguard-rules.pro`). Device-verified with R8 on: launch, profile creation,
  camera + GPU landmarker, fight screen, save/restore across force-stop. Default minify stays off.

## Test results
- :pixelart — 13 tests pass; ~50ms all frames per opponent. Sides = boxer anatomical (opponent LEFT punch comes from screen-right). Use arena → crowd(crowdArea) → arenaForeground → boxers. Contact sheets in docs/art/
- :game — 57 tests pass; 23 opponents / 5 leagues; scripted perfect bot beats all on Normal; passive bot loses. NOTE: FightOutcome.PLAYER_KO = player WON (use outcome.playerWon). Feed real dt (16-33ms).
- :motion — 39 tests pass; synthetic randomized accuracy 99.0% (480 movements, 0.67 FP/min, ~39ms post-peak latency). Real-camera accuracy NOT yet measured. Engine starts in LOST until 700ms of good frames.
- :audio — 9 tests pass (render ~0.9% realtime, zero-alloc render loop).
- Device QA (2026-11-13): motion 44, game 57, pixelart 21, audio 9, app 46 = **177 unit tests, all pass**
  (new: 5 phantom-skeleton tests, settings migration, profile-index rebuild, navigator process-death restore,
  font glyph folding).

### Device QA — Pixel 8 Pro (Android SDK 37), 2026-11-13
Nobody stood in front of the camera during this pass (empty room). Real-person recognition, calibration completion,
tutorial/drill completion and real-punch latency were **not** tested; fights were driven by the debug synthetic boxer
(`--ez demo true`, real motion engine, no touch input). Screenshots: `app/build/qa/` (`p_*` portrait, `l_*` landscape).

| Screen / flow | Portrait | Landscape | Notes |
|---|---|---|---|
| Title → permission (deny + allow) → first profile | PASS | PASS | fresh `pm clear` install |
| Profiles: create / switch / rename / delete | PASS | PASS | archetype descriptions were clipped (fixed) |
| Main menu | PASS | PASS | |
| Settings: toggles, persistence after `am force-stop` | PASS | PASS | orientation lock PORTRAIT/LANDSCAPE/AUTO works |
| Customize (gloves etc.), persistence after force-stop | PASS | PASS | |
| Career: story → tutorial intro → scouting card → fight → pause → recalibrate → back → quit | PASS | PASS | system back now closes dismissable dialogs |
| Arcade: start run → demo fight → TKO → continue → next stage → end run → summary → scores | PASS (after fix) | PASS | stage/score never refreshed after a win (fixed) |
| Training hub + drill (no person → "step into view" pause) | PASS | PASS | |
| Recognition test (no person → waiting/paused; rotate mid-run; back) | PASS | PASS | |
| High scores (all tabs) | PASS | PASS | |
| Calibration positioning (no person) | PASS | PASS | skeleton could draw outside the camera frame (fixed) |
| Diagnostics incl. new FIGHT RENDER section | PASS | PASS | |
| Fight (demo): intro → KO → result → rematch → pause (back key) → quit | PASS | PASS | rotation mid-fight keeps state; HUD combo overlapped stats (fixed); "—" rendered as "?" (fixed) |
| Pause menu: resume / restart (disabled w/o tracking trouble) / recalibrate / quit | PASS | PASS | added dim scrim |
| Lifecycle: HOME during (demo) fight → relaunch | — | PASS | fight frozen behind pause menu, resumes on RESUME |
| Lifecycle: HOME during calibration → relaunch | PASS | — | camera client released on HOME, re-acquired on resume |
| Camera released on menu screens (`dumpsys media.camera` → `[]`) | PASS | PASS | |
| Process killed in background → relaunch | PASS (after fix) | — | profiles intact; back stack now restored (was Title) |
| Camera permission revoked → launch | PASS | — | Title → permission screen, no crash |
| Corrupt profile JSON → `.bak` restore | PASS | — | |
| Corrupt profile + backup + index → fresh start, no crash | PASS | — | |
| Corrupt index + backup only → profiles rebuilt from profile files | PASS (after fix) | — | was: all profiles orphaned |
| Phantom person, empty room 5 min diagnostics (thresholds 0.6) | PASS | — | 0 detections; tracking stayed LOST |

## Performance measurements
- Pixel 8 Pro, no person, full model GPU 480x640: camera ~29.5fps, inference ~29-30fps, 25-33ms; motion engine ~0.15ms; capture→result ~100-110ms; app mem ~380-500MB; thermal normal over 2 min. CPU delegate 40-55ms. GPU init 5-7s (starts CPU, hot-swaps).
- **Device QA load test (2026-11-13)**: debug APK, demo fight (synthetic boxer) **with the live camera + MediaPipe running
  underneath** (`--ez demo true --ez democam true`), empty room, 640x480 analysis, phone on charger. Render = fight
  game/render thread (RenderMetrics), inference = TrackingHub metrics (2 s windows, CPU warm-up windows excluded).

  | Config | Duration | Render FPS mean (min window) | Frame interval p50 / p95 | Tick+render work p50 / p95 | Camera FPS | Inference FPS | Inference ms mean (max) | Capture→motion-update ms mean (max) | App CPU (top) | PSS | Thermal |
  |---|---|---|---|---|---|---|---|---|---|---|---|
  | FULL / GPU, portrait | 3.5 min | 59.7 (52.0 first window) | 16.7 / 16.7 | 2.75 / 6.4 ms | 29.5 | 30.0 | 23.4 (32.6) | 97.7 (120) | 96-121% | 472 MB | status 0, skin 37 °C |
  | FULL / GPU, landscape | 1.5 min | 59.9 (58.0) | 16.7 / 16.7 | 3.05 / 6.4 ms | 29.4 | 29.9 | 23.4 (26.8) | 94.7 (99.8) | 93-100% | 511 MB | status 0 |
  | LITE / GPU, landscape | 1.5 min | 60.0 (60.0) | 16.7 / 16.7 | 2.98 / 6.5 ms | 29.5 | 30.0 | 23.2 (30.8) | 94.0 (103) | 93-103% | 521 MB | status 0 |
  | FULL / CPU, landscape | 1.5 min | 59.8 (56.0) | 16.7 / 16.7 | 3.07 / 7.0 ms | 29.6 | 22.9 | 43.7 (54.5) | 128.5 (145) | 139-148% | 493 MB | status 0 |
  | LITE / CPU, landscape | 1.5 min | 59.9 (58.0) | 16.7 / 16.7 | 2.98 / 6.6 ms | 29.5 | 23.4 | 42.7 (52.9) | 127.6 (139) | ~140% | 540 MB | status 0 |

  Worst single frame interval: 83 ms (first window after fight start), otherwise ≤ 50 ms; render quality governor
  never dropped below level 2. Graphics PSS 175-220 MB of the total. Motion engine 0.1 ms/frame. GPU: LITE ≈ FULL
  (inference is paced by the 30 fps camera, not model cost); CPU: ~43 ms/frame for both, ~23 inferences/s, +30 ms
  latency → keep FULL/GPU default. Thermal status stayed 0 (NONE) for all ~10 min of load; headroom 0.48-0.54.
  Real punch-event latency (capture → `CombatEvent.Punch`) needs a human in front of the camera: NOT measured.
- APK sizes (arm64-v8a + x86_64): debug 56.3 MB; release (unsigned, no R8) 49.4 MB; releaseDebugSigned with R8 +
  resource shrinking 41.6 MB. Models: full 9.4 MB, lite 5.8 MB (stored uncompressed).

## Known issues
- Real-person testing not done in device QA (empty room): recognition accuracy, calibration completion, tutorial /
  drill / recognition-test completion, real punch latency and the new phantom-rejection thresholds on real bodies
  (close-up, seated, partially out of frame) still need a human tester. Watch for tracking that will not acquire.
- `adb install -r` while the app is in the foreground + immediate `am start --es screen …`: Android relaunches the
  updated app via SystemUI with CLEAR_TASK and the route extra can be dropped by the OS before the app sees it
  (app opens on Title). Not fixable in-app; `am force-stop` before installing (documented in app/README.md).
- MediaPipe Tasks bundles Google datatransport (Clearcut usage-stats logging). Uploads were already impossible (no
  INTERNET), but events were queued to a local SQLite DB. Now excluded from the build and replaced by an original
  no-op shim (`app/src/main/java/com/google/android/datatransport/`); docs/LICENSES.md should note the exclusion.
- No release keystore: `assembleRelease` output is unsigned. R8 works but is only enabled in the test-only
  `releaseDebugSigned` variant (`-Phaymaker.minify=true`).
- Diagnostics shows "STARTING..." forever if every landmarker delegate fails to initialise (seen only with broken
  R8 rules); the error is only in logcat.
- Phantom detections: before the fix, 4 logged single-frame phantoms in ~3 min of empty-room diagnostics (nose on the
  shoulder line / at the image edge, hip presence 0.1-0.3, torso:shoulder ratios outside human range); none reached
  700 ms. After raising thresholds to 0.6 + geometry gate: 0 detections in 5 min. Sample size is small.

## Log
- 2026-11-13: Scaffolding + contracts committed. Wave 1 dispatched.
- 2026-11-13: Wave 1 complete & committed (motion, game, pixelart, audio, app platform, docs). APK builds; on-device pipeline: ~30 inference FPS GPU (full model), ~25-33ms inference, ~100-110ms capture→result, MediaPipe upgraded to 0.10.35 (16KB pages). Added FightHandoff + GameProfileStore shared bridges and Wave 2 routes. Wave 2 dispatched (fight-screen, menus-modes).
- Fight screen done: 60fps (2-5ms/frame) on Pixel 8 Pro with live camera; synthetic demo fight (debug `--es screen fight --ez demo true`) ran intro→KO→result in both orientations; tracking-pause works with no person; external display verified via simulated overlay display. Screenshots: session files/fight-screenshots/. TODO: render FPS on Diagnostics screen (RenderMetrics.stats).
- Wave 2 committed. Full suite: motion 39, game 57, pixelart 21, audio 9, app 42 tests — all pass; debug APK builds. Wave 3 dispatched (device QA/hardening opus; delivery docs sonnet). Open items for QA: --es screen first-launch bug, render FPS on diagnostics, phantom-person detections in empty room.
- 2026-11-13 device QA (Pixel 8 Pro, empty room). Fixed: (1) diagnostics now shows fight render FPS / frame-time
  p50/p95 (RenderMetrics keeps last-fight stats + percentiles, logged every 3 s); (2) phantom-person hardening —
  default MediaPipe detection/presence confidence 0.5→0.6 (old saves migrated via `settingsVersion`), motion engine
  `SkeletonPlausibility` (strict core presence/in-frame/shoulder width/head-above-shoulders/torso & hip proportions/
  frame-to-frame stability to leave LOST, lenient sanity while tracked) + ≥10 consecutive good frames; per-second
  pose dump via `setprop log.tag.HaymakerPose DEBUG`; (3) arcade between-fight panel never updated after a win
  (Compose strong skipping skipped children of the mutable ArcadeFlow; strong skipping disabled for :app);
  (4) process death in background → app restarted on Title (Navigator back stack now in SavedStateHandle, fight/result
  dropped on restore); (5) corrupted index + backup orphaned all profiles (index rebuilt from profile files);
  (6) system back on dismissable dialogs (scouting card etc.) left the screen instead of closing the dialog;
  (7) pixel font drew "?" for em dash/arrows/accents (glyph folding); (8) HUD combo counter overlapped stats in
  portrait; (9) calibration skeleton drew outside the camera frame; (10) archetype descriptions clipped on profile
  create; customize descriptions ellipsized; (11) pause menu got a dim scrim; (12) MediaPipe datatransport telemetry
  excluded (local event DB no longer created); (13) R8 keep rule for Flogger; test-only `releaseDebugSigned` variant.
  QA extras: `--ez demo true` now also works on mode routes (arcade/career fights use the synthetic boxer),
  `--ez democam true` keeps the camera pipeline running under a demo fight (load testing). Route-on-first-launch
  issue diagnosed as an OS install/relaunch race (documented). Results/tables above.
- Wave 3 complete: QA hardening (phantom-person rejection, route restore after process death, profile index rebuild, font glyphs, layout fixes, datatransport telemetry excluded, releaseDebugSigned variant, R8 opt-in) + delivery docs. 177 tests pass. All screens pass smoke test in portrait+landscape on Pixel 8 Pro (synthetic demo input).
- NEXT PRIORITIES: (1) real-human session: calibration + Training ▸ Recognition Test (full 10-each) to measure true accuracy/latency and tune motion thresholds; (2) balance tuning vs humans (OpponentRoster.HEALTH_SCALE); (3) surface pose-landmarker init failure on Diagnostics; (4) real USB-C external display test; (5) choose a LICENSE.
