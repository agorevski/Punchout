# HAYMAKER

**An original, motion-controlled retro arcade boxing game for Android.** Prop your phone up, step back, put your
hands up, and punch. The front camera tracks your body, an on-device pose model reads your jabs, hooks, slips and
ducks, and a pixel-art opponent fights back with readable, dodgeable attacks.

Everything runs on the phone: no cloud, no accounts, no internet permission.

![Procedurally generated scene](docs/art/scene.png)

| Opponents | More opponents | Arenas |
|---|---|---|
| ![Curated opponents](docs/art/curated_opponents.png) | ![Curated extras](docs/art/curated_extras.png) | ![Arenas](docs/art/arenas.png) |

All art is procedurally generated in code (`:pixelart`) and all music/SFX are synthesized in code (`:audio`).
Haymaker is an original game and contains no Nintendo or Punch-Out!! material.

## Features

- **Motion controls**: jab, cross, hook, uppercut, body shots, high/body guard, slip, duck, weave, footwork. Recognition
  is a deterministic geometric engine on top of MediaPipe Pose (33 landmarks), not a black-box classifier.
- **23 original opponents in 5 leagues**, each with telegraphed attacks, a signature move and an exploitable weakness.
- **Career** ladder with story beats, scouting cards, belts and unlocks; **Arcade** survival runs with high scores.
- **Training Gym**: punch, defense and combo drills plus sparring.
- **Movement Recognition Test**: an in-app tool to measure how well the game recognizes *you*.
- **Customization** (boxer archetypes and cosmetics) and **multiple local profiles**, each with its own calibration,
  settings and progress.
- **Chiptune music and SFX** synthesized at runtime, haptic feedback, and an over-the-top ring **announcer** using the
  device's offline text-to-speech voice (silent if none is installed).
- **External display** support: show the fight on a TV/monitor while the phone shows a compact HUD and your skeleton.
- **Phone-first fight card:** see your next career opponent, enter Arcade or head to Training from one program.
- **Portrait and landscape** layouts rotate live. The clock stays between the two health bars; attack warnings
  show the opponent's wind-up and when to move, without relying on colour alone.
- **Tracking-pause fairness**: if the camera loses you, the fight pauses instead of punishing you.

## How to play

1. **Place the phone** upright (stand or stack of books) at roughly chest height, **6-10 ft (about 2-3 m) away**, with
   the front camera facing you. Your upper body (head to hips) must be in frame; feet are optional.
2. **Light the room** from the front or above; avoid a bright window behind you.
3. **Calibrate** (guided, a few seconds per profile): the game learns your shoulder width, arm length, guard height and
   ducking depth. Diagnostics shows live positioning advice.
4. **Fight.** Movements:

| Move | What to do |
|---|---|
| Jab / Cross | Straight punch with the lead / rear hand |
| Hook | Arm bent, swinging around from the side |
| Uppercut | Punch rising upward from low |
| Body shot | Punch aimed low, bending the knees |
| High guard / Body guard | Hold both fists up by the face / lower at the torso |
| Slip | Lean your head left or right |
| Duck | Drop your whole upper body |
| Weave | Lean-and-dip left or right |

Watch the opponent's telegraph, then dodge or block on time, then counter. Punch zones the opponent leaves open. If you
get knocked down, throw punches to get up before the count ends.

## Privacy

On-device only. Camera frames are processed in memory by MediaPipe and discarded; nothing is recorded, stored or
uploaded. The manifest requests only `CAMERA` and `VIBRATE` and explicitly removes `INTERNET` and
`ACCESS_NETWORK_STATE`. Saves live in app-private storage and backups are disabled. No analytics, ads or tracking SDKs.
See [docs/LICENSES.md](docs/LICENSES.md).

## Requirements

- Android 8.0+ (minSdk 26), device with a front camera. arm64 phones are the target (x86_64 emulator ABI also built).
- Camera permission. A GPU is recommended; the app starts on CPU and hot-swaps to GPU when ready.
- Offline TTS voice installed (optional) for the announcer.
- Developed and tested on a Pixel 8 Pro. Other devices are untested.

## Build

Prerequisites: JDK 17 or newer (21 works), Android SDK with platform 35 (compileSdk/targetSdk 35). Create
`local.properties` in the repo root (it is not committed):

```
sdk.dir=/path/to/Android/Sdk
```

```bash
./gradlew :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Release builds (`:app:assembleRelease`) compile, but **release signing is not configured**, so the result is unsigned
and not installable as-is. See [docs/KNOWN_LIMITATIONS.md](docs/KNOWN_LIMITATIONS.md).

## Install

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.agorevski.haymaker/.MainActivity
```

## Run tests

```bash
./gradlew :motion:test :game:test :pixelart:test :audio:test :app:testDebugUnitTest
```

Details, on-device procedures and the recognition test are in [docs/TESTING.md](docs/TESTING.md).

## Project structure

```
motion/    pure Kotlin: pose frames -> combat events, calibration, quality checks, synthetic boxer
game/      pure Kotlin: fight engine, opponent AI, roster, career/arcade/training, progression, saves
pixelart/  pure Kotlin: procedural sprites, arenas, logo, pixel font
audio/     pure Kotlin: chiptune synth, sequencer, songs, SFX
app/       Android: camera, MediaPipe, renderer, Compose UI, audio output, haptics, persistence, external display
docs/      documentation and generated art
```

## Documentation

| Doc | Contents |
|---|---|
| [INSTRUCTIONS.md](INSTRUCTIONS.md) | Original product/engineering specification |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Modules, data flow, threading, rendering, extension points |
| [docs/TESTING.md](docs/TESTING.md) | Test suites, device testing, accuracy and performance procedures |
| [docs/KNOWN_LIMITATIONS.md](docs/KNOWN_LIMITATIONS.md) | Honest list of what is unmeasured or incomplete |
| [docs/TECH_ASSESSMENT.md](docs/TECH_ASSESSMENT.md) | Technology choices and rationale |
| [docs/LICENSES.md](docs/LICENSES.md) | Dependency and license inventory, privacy statement |
| [docs/CONTRACTS.md](docs/CONTRACTS.md) | Cross-module API contracts |
| [docs/STATUS.md](docs/STATUS.md) | Project status and measurements log |
| [AGENTS.md](AGENTS.md) | Conventions for contributors and coding agents |

Module READMEs: [motion](motion/README.md), [game](game/README.md), [pixelart](pixelart/README.md),
[audio](audio/README.md), [app](app/README.md).

## License

**No `LICENSE` file has been chosen by the repository owner yet**, so by default all rights are reserved and the code
is not licensed for reuse. Recommendation: choose one (for example MIT or Apache-2.0 for the code; consider CC-BY 4.0
for the generated art) and add it as `LICENSE` before publishing. Third-party components and their licenses are listed
in [docs/LICENSES.md](docs/LICENSES.md).
