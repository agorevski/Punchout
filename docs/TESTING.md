# Testing Haymaker

## Unit tests

```bash
./gradlew :motion:test :game:test :pixelart:test :audio:test :app:testDebugUnitTest
```

Counts at last recorded run (docs/STATUS.md): motion 39, game 57, pixelart 21, audio 9, app 42. All passing then;
re-run to confirm current state.

| Module | Suites | Covers |
|---|---|---|
| `:motion` (39) | `GeometryTest`, `PunchRecognitionTest`, `DefenseAndComboTest`, `TrackingTest`, `CalibrationAndQualityTest`, `RecognitionAccuracyTest` | geometry helpers; each punch type and hand; guards, slips, ducks, weaves, combos; tracking hysteresis and LOST handling; calibration and frame-quality advice; randomized synthetic accuracy |
| `:game` (57) | `FightEngineTest`, `RosterTest`, `ModesTest` | phases, damage, defense resolution, knockdowns/TKO, determinism; roster (23 opponents / 5 leagues) and bot-vs-opponent balance; career, arcade, drills, progression, save codec |
| `:pixelart` (21) | `PixelArtTest`, `PreviewTest` | sprite/arena/font generation, determinism, speed, contact-sheet previews (docs/art) |
| `:audio` (9) | `ChipAudioTest` | synth/sequencer output validity, zero-allocation render loop, render speed |
| `:app` (42) | `ProfileRepositoryTest`, `FightCuesTest`, `MotionFeedTest`, `FightLayoutTest`, `PoseMathTest`, `ModeFlowsTest` | persistence, cue mapping, motion feed, layout math, pose math, career/arcade/tutorial/recognition-test flows |

## Synthetic motion generator and accuracy report

`motion/.../synthetic/SyntheticBoxer.kt` generates anatomically plausible `PoseFrame`s for each movement with
randomized timing, size and noise. `RecognitionAccuracyTest` feeds randomized movement scripts through the real engine
and prints a per-movement report. See it with:

```bash
./gradlew :motion:test --tests '*RecognitionAccuracyTest*' -i
```

Result recorded in STATUS.md: 99.0% accuracy over 480 movements, 0.67 false positives/min, ~39 ms post-peak latency.
**This is synthetic data only.** It proves the engine logic, not accuracy on real people.

## On-device testing

Build and install ([README](../README.md)), then use the debug shortcuts. `screen` accepts any `Screen.route`.

```bash
adb shell am start -n com.agorevski.haymaker/.MainActivity --es screen diagnostics
adb shell am start -n com.agorevski.haymaker/.MainActivity --es screen fight
adb shell am start -n com.agorevski.haymaker/.MainActivity --es screen fight --ez demo true   # debug builds only
adb shell am start -n com.agorevski.haymaker/.MainActivity --es screen diagnostics --es model full --es delegate gpu --es res medium
```

- `demo true`: a synthetic boxer drives a real motion engine through a whole fight (no progression recorded).
- `model` = `full|lite`; `delegate` = `gpu|cpu`; `res` = `low|medium|high`.
- Logs (metrics every 2 s, render quality changes, announcer status): `adb logcat -s Haymaker`
- Screenshot: `adb exec-out screencap -p > shot.png`
- Simulated external display: `adb shell settings put global overlay_display_devices 1280x720/320`, then enable
  External Display in Settings; clear with `adb shell settings delete global overlay_display_devices`.
- Rotate the device (or `adb shell settings put system user_rotation 1`) to check both layouts.
- Tracking pause: start a fight and step out of frame; it should pause and resume.

## Measuring real recognition accuracy (human procedure)

The in-app **Movement Recognition Test** (main menu) prompts a scripted list of movements and scores detected vs.
expected, including false positives and latency, then saves the report in the profile (`recognitionTests`).

1. Set up the phone 6-10 ft away with good lighting; run Calibration.
2. Open Recognition Test; perform each prompted movement naturally at normal speed (not exaggerated).
3. Repeat in different conditions (lighting, clothing, distance, portrait/landscape) and with several people.
4. Record the per-movement report and any systematically confused pairs (e.g. hook vs. cross).
5. Add real numbers to STATUS.md; do not substitute synthetic numbers.

## Performance measurement procedure

1. Install a debug build, open Diagnostics, and let it run 2+ minutes with a person in frame.
2. Read `adb logcat -s Haymaker` for camera fps, inference ms and capture-to-result latency.
3. Compare delegates and models with the `delegate`/`model` extras.
4. Fight screen: render frame time and fps are in `RenderMetrics.stats` (also logged on quality changes).
5. Memory/thermal: `adb shell dumpsys meminfo com.agorevski.haymaker`, `adb shell dumpsys thermalservice`.

Measurements on file (Pixel 8 Pro, no person in frame, full model GPU 480x640, from STATUS.md): camera ~29.5 fps,
inference ~29-30 fps at 25-33 ms, motion engine ~0.15 ms, capture-to-result ~100-110 ms, app memory ~380-500 MB,
thermal normal over 2 min; CPU delegate 40-55 ms. Fight screen: 60 fps at 2-5 ms per frame with live camera.
Not measured: long-session battery/thermal, other devices, performance with a person actively fighting.
