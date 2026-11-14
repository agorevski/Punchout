# Known Limitations

Honest list as of this delivery. See [STATUS.md](STATUS.md) for the live log and its Known issues section.

## Unmeasured or unproven

- **Real-human recognition accuracy has not been measured on device.** The 99.0% figure comes from synthetic poses
  only. Real bodies, clothing, lighting and camera angles will differ. Use the in-app Movement Recognition Test and
  record results.
- **Balance is tuned against scripted bots** (a perfect bot beats all opponents on Normal; a passive bot loses), not
  human playtesting. Difficulty and fight length may feel off.
- **Tested on one device**: Pixel 8 Pro. Other phones, GPUs, cameras and Android versions are untested. No emulator
  testing of the camera path.
- **External display** was verified only with Android's simulated overlay display, not a physical HDMI/cast display.
- Long-session battery, thermal and memory behavior with a person actively fighting has not been measured.

## Performance

- **GPU delegate initialization takes about 5-7 s**; the app starts on CPU (40-55 ms inference) and hot-swaps to GPU.
- A fight under heavy thermal load may drop render quality (adaptive quality governor) before inference slows.

## Tracking

- Front-camera field of view may require **6+ ft** to fit the whole upper body; small rooms may not work.
- **Feet are optional**; footwork and duck depth rely on the upper body when ankles are not visible.
- **Head vs. body punch distinction depends on camera height** relative to the player; calibrate with the phone at
  chest height.
- Phantom-person detections in an empty room were reported by QA (see STATUS.md open items); the tracking-pause logic
  can be briefly fooled.
- The engine starts in `LOST` until 700 ms of good frames, so fights begin a moment after you are in position.
- Motion blur and low light degrade pose quality; the game warns but cannot fix it.

## Product gaps

- The **announcer needs an offline TTS voice** installed on the device; otherwise it is silent. Voices requiring a
  network connection are deliberately not used.
- Single-player only; no multiplayer, networking, leaderboards or cloud saves (by design: no internet permission).
- Backups/device transfer of saves are disabled, so saves do not follow you to a new phone.

## Distribution

- **Release signing is not configured** in `app/build.gradle.kts`; `assembleRelease` produces an unsigned APK that
  cannot be installed. Only the debug APK is installable. Minification is intentionally off.
- **No `LICENSE` file has been chosen by the owner yet** (see README).
- The APK bundles pose models (`lite`, `full`) and builds only `arm64-v8a` and `x86_64`; 32-bit devices are not supported.
- The Pose Landmarker model card was not fetched directly when the license inventory was written; verify at release.
- `debug` builds expose QA intent extras (`--ez demo true`); the `screen`, `model`, `delegate`, `res` extras are
  honored in all build types.
