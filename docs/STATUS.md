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
| 3 | device QA (agent 98725624) on Pixel 8 Pro + fixes | sonnet/opus | in_progress |
| 3 | final docs (agent 1a9f1223)/README/status | haiku | in_progress |

## Build status
- Contracts compile (`./gradlew :game:compileKotlin :audio:compileKotlin`).

## Test results
- :pixelart — 13 tests pass; ~50ms all frames per opponent. Sides = boxer anatomical (opponent LEFT punch comes from screen-right). Use arena → crowd(crowdArea) → arenaForeground → boxers. Contact sheets in docs/art/
- :game — 57 tests pass; 23 opponents / 5 leagues; scripted perfect bot beats all on Normal; passive bot loses. NOTE: FightOutcome.PLAYER_KO = player WON (use outcome.playerWon). Feed real dt (16-33ms).
- :motion — 39 tests pass; synthetic randomized accuracy 99.0% (480 movements, 0.67 FP/min, ~39ms post-peak latency). Real-camera accuracy NOT yet measured. Engine starts in LOST until 700ms of good frames.
- :audio — 9 tests pass (render ~0.9% realtime, zero-alloc render loop).
_(none yet)_

## Performance measurements
- Pixel 8 Pro, no person, full model GPU 480x640: camera ~29.5fps, inference ~29-30fps, 25-33ms; motion engine ~0.15ms; capture→result ~100-110ms; app mem ~380-500MB; thermal normal over 2 min. CPU delegate 40-55ms. GPU init 5-7s (starts CPU, hot-swaps).
_(none yet)_

## Known issues
_(none yet)_

## Log
- 2026-11-13: Scaffolding + contracts committed. Wave 1 dispatched.
- 2026-11-13: Wave 1 complete & committed (motion, game, pixelart, audio, app platform, docs). APK builds; on-device pipeline: ~30 inference FPS GPU (full model), ~25-33ms inference, ~100-110ms capture→result, MediaPipe upgraded to 0.10.35 (16KB pages). Added FightHandoff + GameProfileStore shared bridges and Wave 2 routes. Wave 2 dispatched (fight-screen, menus-modes).
- Fight screen done: 60fps (2-5ms/frame) on Pixel 8 Pro with live camera; synthetic demo fight (debug `--es screen fight --ez demo true`) ran intro→KO→result in both orientations; tracking-pause works with no person; external display verified via simulated overlay display. Screenshots: session files/fight-screenshots/. TODO: render FPS on Diagnostics screen (RenderMetrics.stats).
- Wave 2 committed. Full suite: motion 39, game 57, pixelart 21, audio 9, app 42 tests — all pass; debug APK builds. Wave 3 dispatched (device QA/hardening opus; delivery docs sonnet). Open items for QA: --es screen first-launch bug, render FPS on diagnostics, phantom-person detections in empty room.
