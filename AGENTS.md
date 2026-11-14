# AGENTS.md — Haymaker

Instructions for AI agents and contributors. Read this first, then `docs/STATUS.md` (running status) and
`docs/CONTRACTS.md` (shared APIs). Product spec: `INSTRUCTIONS.md`.

## What this is

Haymaker is an original, motion-controlled retro arcade boxing game for Android. The player boxes in front of the
phone's front camera. On-device MediaPipe Pose Landmarker tracks the body. Nothing is touched on screen during combat.

## Module layout

```
motion/     :motion     pure Kotlin/JVM. Pose frames -> CombatEvents, calibration, quality checks.
game/       :game       pure Kotlin/JVM. Fight engine, opponent AI, roster, career/arcade/training, saves.
pixelart/   :pixelart   pure Kotlin/JVM. Procedural original pixel sprites, arenas, font (IntArray images).
audio/      :audio      pure Kotlin/JVM. Chiptune synth, sequencer, music and SFX (PCM).
app/        :app        Android. CameraX, MediaPipe, SurfaceView/Canvas renderer, Compose UI, persistence,
                        audio output, haptics, external display (Presentation API).
docs/                   STATUS.md (running log), CONTRACTS.md, TECH_ASSESSMENT.md, LICENSES.md
```

Contract files: `*/src/main/kotlin/com/agorevski/haymaker/*/Contracts.kt` (types) and `Factory.kt` (entry
points: `Motion`, `Game`, `PixelArt`, `ChipAudio`).

Dependency direction: `:game` depends on `:motion` and `:pixelart`. `:app` depends on all modules. `:audio`
is independent. Do not add reverse dependencies.

## Build and test

Run from the repo root. JDK and Android SDK must be available (`ANDROID_HOME`, default `~/Android/Sdk`).

```bash
# Pure-Kotlin unit tests (fast, no emulator)
./gradlew :motion:test :game:test :pixelart:test :audio:test

# Compile the Android debug APK
./gradlew :app:assembleDebug

# Compile check for contracts
./gradlew :game:compileKotlin :audio:compileKotlin
```

Run only the modules you changed plus `:app:assembleDebug` when `:app` or any contract changed.

## Device install and test (Pixel 8 Pro)

The benchmark device is a Google Pixel 8 Pro on wireless adb. Connect first:

```bash
~/Android/Sdk/platform-tools/adb connect 192.168.50.243:42259
adb -s 192.168.50.243:42259 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s 192.168.50.243:42259 logcat
```

- Install with `-r` to replace the existing debug build. Do not uninstall unless a signing change requires it;
  that wipes local profiles.
- Grant the camera permission on first launch, or with `adb -s 192.168.50.243:42259 shell pm grant <applicationId> android.permission.CAMERA`
  (`applicationId` is set in `app/build.gradle.kts`).
- Device tests are real results only if they ran on the device. Do not record device results you did not observe.

## Conventions

- **Contracts are shared.** Change them additively: add fields with defaults, add enum values, add sealed subtypes.
  Do not rename or remove members. Update `docs/CONTRACTS.md` in the same change.
- **Pure-Kotlin modules have no Android dependencies.** Do not import `android.*`, `androidx.*`, or Compose into
  `:motion`, `:game`, `:pixelart`, or `:audio`. Platform code belongs in `:app`.
- **Motion and game are separate.** `:game` consumes `MotionUpdate`/`CombatEvent`s only. Never feed camera frames
  or raw landmarks into game logic. New gestures go into `:motion`.
- **Threading.** `MotionEngine` and `Fight` are single-threaded. Never block the render thread with camera or
  inference work. Keep only the latest camera frame; drop stale frames.
- **Coordinates.** Normalized, mirrored, y downward. Left/Right are the player's anatomical sides. See
  `docs/CONTRACTS.md` §4.
- **Never touchscreen combat.** Touch is for menus only. Do not substitute touch for punches, guards, or dodges.
- **No network.** The app must not request `INTERNET`. No analytics, ads, crash-reporting, or tracking SDKs.
  Do not upload camera data. Do not record or persist camera footage.
- **Original IP only.** No real boxers, Punch-Out!! characters, Nintendo assets, licensed music or dialogue, or
  copyrighted material. All art and audio are generated in-repo.
- **Dependencies.** Only add libraries with a clear free license (Apache-2.0, MIT, BSD, OFL, EPL for test-only).
  Add each new dependency to `docs/LICENSES.md` and `gradle/libs.versions.toml`.
- **Comments.** Comment only code that needs clarification.
- **Don't edit generated or build output** (`build/`, `.gradle/`, `.kotlin/`).

## Working agreement

- Keep the build green. Run the affected test and compile tasks before finishing.
- Update `docs/STATUS.md` when you finish a todo, change build or test status, record a known issue, or
  measure something. Status records real results only.
- Don't claim physical-device results without an actual device run. If no device is available, say so.
- Documentation changes must match the code. When behavior and docs disagree, fix the docs or raise it in
  `docs/STATUS.md` under Known issues.
