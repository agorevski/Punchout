# `:motion` — deterministic motion-recognition engine

Pure Kotlin/JVM. Turns MediaPipe Pose (33 landmarks) frames into semantic combat events:
punches, defenses, footwork, combos and tracking-state changes. No ML is used to decide what
happened — only geometry, velocities and temporal state machines, so every decision is
explainable, testable and tunable.

```kotlin
val engine = Motion.createEngine(profile)        // GeometricMotionEngine
val update = engine.process(poseFrame)            // every camera frame, single thread
update.events      // Punch / DefenseStarted / DefenseEnded / Footwork / Combo / TrackingChanged
update.defense     // continuous defensive posture
update.tracking    // GOOD / DEGRADED / LOST  (game must pause on LOST)
update.debug       // joint angles, wrist speeds, duck drop, lateral offset, ...

val cal = Motion.createCalibrator()               // GuidedCalibrator
val status = cal.feed(frame); if (status.done) save(cal.result())

Motion.qualityChecker().check(frame)              // positioning issues for the setup screen
```

Source map (`src/main/kotlin/com/agorevski/haymaker/motion/`):

| File | Purpose |
|---|---|
| `Contracts.kt`, `Factory.kt` | Shared API (do not break) |
| `engine/GeometricMotionEngine.kt` | Per-frame pipeline |
| `engine/MotionTuning.kt` | **All thresholds** (data class, override any) |
| `engine/LandmarkSmoother.kt`, `engine/Geometry.kt` | One Euro smoothing, math helpers |
| `engine/ArmTracker.kt` | Per-arm kinematics + punch phase state machine |
| `engine/PunchClassifier.kt` | Rule-based punch classification + technique score |
| `engine/DefenseDetector.kt` | Duck / slip / weave / guards with hysteresis |
| `engine/Trackers.kt` | Tracking hysteresis, combos, footwork |
| `quality/DefaultFrameQualityChecker.kt` | Positioning / lighting / latency issues |
| `calibration/GuidedCalibrator.kt` | Guided calibration flow |
| `RecognitionTestSession.kt` | In-app movement-recognition test mode scoring |
| `synthetic/SyntheticBoxer.kt` | Procedural 3D boxer → realistic synthetic `PoseFrame`s |

## Coordinates and units

* Input: normalized image coords, mirrored presentation (player's left on image left), `z` =
  MediaPipe relative depth (smaller = closer). Left/right always = player's anatomical side.
  The engine never assumes which image side a limb is on: the inward direction of each arm and
  the player's "left" direction are measured from the shoulders every frame.
* The engine multiplies `x` and `z` by `width/height` so all axes share one unit (image height).
* All thresholds are expressed in **S = the player's live shoulder width** (slow EMA, frozen while
  punching/defending), so recognition works at any distance and with player drift.
  Torso-relative thresholds (duck) use a live baseline torso length.
* Calibration profile lengths are in image-height units, positions are normalized image coords.
  The engine only uses ratios from it (arm/shoulder, guard height vs neutral) plus duck depth.

## Pipeline per frame

1. **Quality check** (`DefaultFrameQualityChecker`) → `issues`.
2. **Smoothing**: One Euro filter per landmark coordinate (`xyMinCutoffHz=2`, `xyBeta=1.2` per
   S/s, `z` smoothed harder, derivative cutoff 4 Hz so it re-opens quickly at direction reversals).
   Beta is divided by S so smoothing is distance-invariant. Landmarks with visibility below
   `holdVisibility` hold their last value instead of following extrapolated garbage.
   A frame gap > `resetGapMs` (250 ms) resets filters and velocity history (recovery after
   interruptions; arms then need `warmupFrames` before they can trigger).
3. **Tracking state** (`TrackingMonitor`): core = nose + both shoulders + both hips visible.
   LOST after `lostEnterMs`=300 ms of bad frames (or a single frame gap that long), back to
   GOOD/DEGRADED only after `lostExitMs`=700 ms of continuously good frames. DEGRADED = some arm
   landmark below `minVisibility`; switches with 150 ms hysteresis. The engine **starts LOST** and
   emits `TrackingChanged(GOOD)` after 700 ms of good frames. While LOST no events are produced,
   active defenses are ended and combos cleared. In DEGRADED the occluded arm is ignored
   (its state machine is reset), the other arm keeps working. Feet out of frame is only a warning.
4. **Body frame**: shoulder/hip midpoints, S, torso, yaw = atan2(zR−zL, |xR−xL|) (shoulder-line
   rotation), and a **stance/lead estimate**: EMA (`leadTauSec`) of
   `(zR_shoulder − zL_shoulder)/S + 0.5·(depthL − depthR)` while both arms are idle;
   > 0 = left lead (orthodox), < 0 = right lead (southpaw), |·| < `leadThreshold` = square/unknown.
5. **Arms** (`ArmTracker`) — wrist position relative to the shoulder midpoint (x, y) and wrist
   **depth** relative to its own shoulder. Depth fuses MediaPipe z with 2D **foreshortening** of
   the upper arm/forearm (`sqrt(L² − l2d²)`, segment lengths L learned from calibration and the
   running maximum of observed 2D lengths), weight `depthWeightMediaPipe`=0.5. This makes punches
   *toward the camera* measurable even when z is noisy. Also: elbow angle (3D), elbow height,
   reach (shoulder→wrist / arm length), wrist speed (`depthVelocityWeight` on the depth axis).
6. **Punch state machine** per arm: `IDLE → ACTIVE → (peak) → RECOVERY → IDLE`.
   * Start: wrist speed ≥ `punchStartSpeed` (2.5 S/s); start point = previous sample.
   * Peak: after ≥ `punchMinDurationMs`, speed < `punchPeakSpeedRatio`×max (0.35) or the wrist
     came back ≥ 0.12 S from its extreme (reversal). Motions whose max speed never reaches
     `punchMinPeakSpeed` (3.2 S/s) are dropped silently.
   * Classification at the peak (below). Rejected motions (wind-ups, uppercut dips, retractions)
     immediately allow a new motion to start from their extreme point.
   * RECOVERY: the arm re-arms only after the wrist returned `retractFraction` (50 %) of the way
     from the peak toward its learned **rest (guard) position**. A held extended arm therefore
     never counts twice. If the wrist turns around after re-arming (fast combos, double jabs),
     the next punch starts at the turnaround point.
   * Bimanual rejection: both arms making the same mirror-symmetric movement at the same time
     (raising/lowering both arms, T-pose, leaving a guard) is not a punch.
   * `latencyMs` = emit frame time − peak frame capture time (camera clock). The test harness
     also reports detection delay against ground-truth peak (≈ 40 ms on synthetic data at 30 fps).
7. **Combos**: punches whose emit times are ≤ `comboGapMs` (800 ms) apart; a `Combo` event is
   emitted whenever the sequence grows to ≥ 2.
8. **Defense** (`DefenseDetector`) relative to an adaptive neutral baseline (nose y, shoulder y,
   head/shoulder-vs-hip lateral offset, torso length; EMA `baselineTauSec`=2.5 s, adapted only
   while upright, calm, not defending):
   * `DUCK`: nose drop > `duckEnter`×torso (0.40; with calibrated duck depth `0.55×depth`,
     clamped 0.28–0.40) **and** shoulders drop > `duckShoulderMin`; exits below `duckExit` (0.22).
     A slight bend (~0.15 torso) never triggers.
   * `SLIP_LEFT/RIGHT`: lateral offset of (nose+shoulder-mid)/2 relative to hip-mid beyond
     `slipEnter`=0.45 S (exit 0.30 S), toward the player's anatomical left/right.
   * `WEAVE_LEFT/RIGHT`: ducked and lateral offset ≥ `weaveLateral`=0.28 S.
   * `HIGH_GUARD`: both wrists no lower than nose + `highGuardBelowNose` (0.22 S, or midway
     between calibrated guard and neutral wrist heights), near the face, arms retracted.
   * `BODY_GUARD`: both wrists between shoulder line + 0.4 S and ~hip level, within 0.5 S of the
     centre line, elbows bent, arms retracted.
   * Priority WEAVE > DUCK > SLIP > HIGH_GUARD > BODY_GUARD. Candidates must persist
     `defenseEnterMs` (60 ms) to start and `defenseExitMs` (90 ms) to end.
9. **Footwork** (optional, `footworkEnabled`): hip-mid lateral displacement > 0.7 S or apparent
   size (shoulder+hip width) change > 12 % vs a slow baseline → LEFT/RIGHT/FORWARD/BACKWARD,
   rate-limited by `footworkCooldownMs`, re-baselined after each event.

## Punch classification (`PunchClassifier`)

Features at the peak, in S, measured from the motion start: `forward` (depth gain toward the
camera), `up`, `inward` (toward the body centre line), elbow angle, elbow height, wrist height,
reach, rotation (max shoulder-line yaw change toward the punching side vs a short yaw baseline).

| Type | Rule (checked in this order) |
|---|---|
| UPPERCUT | up ≥ 0.5, up ≥ 0.8·|inward|, up ≥ 0.75·forward, elbow ≤ 145°, elbow below wrist, wrist ends above shoulder line + 0.25, forward > −0.2, started bent (start reach < 0.75) |
| HOOK | inward ≥ 0.45, inward ≥ 0.7·forward, |up| ≤ max(0.55, inward), elbow 40–145°, elbow raised (≤ 0.6 S below shoulder) |
| straight | forward ≥ 0.28, forward ≥ 0.6·inward, ends extended (reach ≥ 0.62 or elbow ≥ 115°) |
| body drive | down ≥ 0.5, forward ≥ 0.15, extended, wrist ends low |
| fallback | dominant positive axis ≥ 0.6 S with peak speed ≥ 5 S/s (imperfect punches still register, lower confidence) |

Straight → **JAB** if thrown by the lead hand, **CROSS** by the rear hand (stance measured
dynamically, no handedness assumption). With a square/unknown stance, rotation ≥
`crossRotationDeg` (10°) → CROSS. Any non-uppercut whose wrist ends lower than
shoulder line + `bodyTargetTorsoFraction`×torso → **BODY** (target BODY).

Metrics on `CombatEvent.Punch`: `speed` = peak wrist speed / 8 S/s (0–1.5), `extension` = reach
(straights/body) or path / arm length, `rotation` = rotation / 30°, `technique` ∈ [0.2, 1]
(extension, elbow angle near ideal, rotation, other hand guarding — never blocks recognition),
`confidence` = classification margin × landmark visibility.
`punchThresholdScale` / `defenseThresholdScale` in the profile scale all thresholds
(< 1 = easier). `GeometricMotionEngine.candidateListener` exposes every candidate's features
and decision for tuning screens.

## Calibration (`GuidedCalibrator`)

POSITIONING (1 s stable with no blocking issue: no person, too close/far, head/arms out, low
visibility, off-centre) → NEUTRAL_STANCE (2 s still, fists by chin: shoulder/hip width, torso,
nose & mid-points, body height, neutral wrist height) → GUARD (1 s high guard: guard wrist
height) → ARM_REACH (0.7 s arms out to the sides: true 2D arm lengths) → DUCK_DEPTH (duck and
stand up: duck depth; skipped after 10 s) → COMPLETE. GUARD/ARM_REACH fall back to defaults
after 15 s. `status.instruction` always says what to do or what to fix; `progress` is 0..1.

## Quality checker

`TOO_CLOSE` (est. body height > 92 % of frame, shoulders > 30 % or hips missing),
`TOO_FAR` (< 28 %), `HEAD_OUT_OF_FRAME`, `FEET_OUT_OF_FRAME` (warning only), `ARMS_OUT_OF_FRAME`,
`OFF_CENTER` (|shoulder-mid x − 0.5| > 0.25), `POOR_LIGHTING` (`meanLuma` ∈ [0, 40)),
`CAMERA_TOO_HIGH/LOW` (legs/torso ratio < 1.2 or > 2.5 when feet visible; body very low in frame),
`LOW_VISIBILITY` (mean core visibility < 0.6), `HIGH_LATENCY` (inference > 100 ms; the engine
also flags frame gaps > 200 ms), `NO_PERSON`.

## Testing and measured accuracy

`./gradlew :motion:test` (39 tests). `SyntheticBoxer` renders a 3D skeleton (IK arms/legs,
stance yaw, sway, bounce, MediaPipe-like depth compression, Gaussian jitter, occlusion,
dropouts, camera stalls) for orthodox/southpaw/square stances at any distance/aspect.

`RecognitionAccuracyTest` runs 12 randomized sessions (480 movements, ~9 min of motion; random
stance, distance, noise, depth compression 0.5–1.0, tempo, 40–100 % trajectory sloppiness,
chained combos) through `RecognitionTestSession`. Current result:
**99.0 % correct, 4 missed, 1 misclassified, 6 false positives (0.67/min)**; ground-truth
detection delay ≈ 39 ms. Idle sway with heavy noise for 60 s × 3 stances: **0 events**.
Engine cost ≈ 5 µs/frame on a desktop JVM.

Synthetic accuracy is an upper bound — real camera accuracy must be measured on device with the
in-app test mode (`RecognitionTestSession`): prompt each movement, call `startNext(now)`, feed
`onUpdate(update)`, then `report().format()`.

## Tuning tips

* Too many missed straight punches toward the camera → lower `straightMinForward` or raise
  `depthWeightMediaPipe` if MediaPipe z is good on the device; too many false jabs → raise it.
* Jittery wrists triggering motions → raise `punchStartSpeed`/`punchMinPeakSpeed` or lower
  `xyBeta`.
* Players with small movements → profile `punchThresholdScale`/`defenseThresholdScale` < 1.
* Ducks too hard/easy → calibrate DUCK_DEPTH or tune `duckEnter`/`duckExit`.
