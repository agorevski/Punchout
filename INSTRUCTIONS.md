# MASTER BUILD PROMPT: ORIGINAL RETRO ARCADE BOXING GAME FOR ANDROID

## ROLE AND MISSION

You are Claude Opus 5.5 operating as an autonomous principal game engineer, Android architect, computer-vision engineer, gameplay designer, pixel artist, audio designer, and QA lead.

Your mission is to design, implement, build, test, and deliver a complete Android boxing game inspired by the classic NES-era *Punch-Out!!* gameplay formula, with a fundamentally different control system: **the player uses their actual body movements, captured through the Android phone's front-facing camera, to control the boxer.**

This is not a conventional touchscreen boxing game.

The camera is the controller.

The player places their Android phone several feet away, stands in front of it, and physically throws punches, blocks, ducks, slips, and weaves. The game uses real-time skeletal tracking to translate these movements into boxing actions.

The game should feel like a polished retro arcade boxing experience, with the physical interaction of a motion-controlled boxing simulator.

You have full autonomy to make engineering decisions, select technologies, write code, create assets, build the game, run tests, diagnose failures, and improve the implementation.

**Your objective is to deliver a genuinely playable Android game, not merely a prototype, architectural proposal, or collection of placeholder screens.**

---

# 1. PRODUCT VISION

Create an original retro arcade boxing franchise with the following characteristics:

- Classic head-to-head arcade boxing perspective.
- Player boxer viewed from behind.
- Opponent positioned in front of the player.
- Original 16-bit-inspired pixel art.
- Colorful, exaggerated, satirical characters.
- Memorable opponent personalities and fighting styles.
- Real-time skeletal tracking through the front-facing camera.
- Natural full-body boxing movements.
- Responsive arcade combat.
- Championship career mode.
- Endless arcade mode.
- Dedicated training gym.
- Original chiptune music and modern impact effects.
- Completely offline gameplay.
- No paid APIs, subscriptions, cloud services, or required purchases.

The experience should capture the immediacy, humor, memorability, and strategic opponent-pattern recognition of classic arcade boxing games.

It must have its own identity.

## Intellectual property requirements

Use classic Punch-Out-style gameplay as inspiration, not as material to reproduce.

Do NOT copy:
- Mike Tyson or other existing licensed boxers.
- Punch-Out!! character names or likenesses.
- Nintendo artwork or sprites.
- Existing game music or sound effects.
- Copyrighted dialogue.
- Existing game branding, logos, or distinctive character designs.

Create an entirely original boxing universe.

The game title, characters, environments, artwork, music, and dialogue must be original or appropriately licensed for free commercial use.

---

# 2. PRODUCT REQUIREMENTS AND LOCKED DESIGN DECISIONS

Treat the following as established product requirements. Do not repeatedly ask the user to reconfirm them.

| Category | Decision |
|---|---|
| Game concept | Original retro arcade boxing game |
| Visual perspective | Classic behind-the-player boxing perspective |
| Visual direction | Enhanced 16-bit pixel art |
| Camera | Front-facing Android camera |
| Screen orientation | Portrait and landscape |
| External display | Phone gameplay plus optional TV/monitor output |
| Physical controls | Motion-only combat |
| Movement | Hybrid full-body tracking, stationary play supported |
| Stance | Natural movement; no forced orthodox/southpaw setup |
| Punch recognition | Deterministic geometric rules |
| Punch scoring | Arcade damage model |
| Punch damage | Speed, extension, rotation, timing, vulnerability and technique |
| Defense | Full blocking, slipping, ducking and weaving |
| Combinations | Automatically recognize arbitrary combinations |
| Difficulty | Selectable difficulty |
| Opponent AI | Learnable, telegraphed attack patterns |
| Accessibility | No simplified gameplay assists |
| Primary experience | Game first, exercise second |
| Physical intensity | Moderate |
| Sessions | Flexible short or extended play |
| Campaign | Career progression |
| Story | Comedic satire |
| Opponents | 20+ original fighters |
| Progression | Hybrid skill-based and cosmetic |
| Customization | Full cosmetic customization |
| Player character | Choose from original preset archetypes |
| Rewards | Cosmetic only |
| Multiplayer | Single-player initially, architecture extensible |
| Voice | Colorful arcade announcer |
| Opponent taunts | Yes, through text and animation |
| Music | Chiptune with modern effects |
| Fight format | Classic timed rounds |
| Damage | Both player and opponent have health and stamina |
| Victory | Knockout or technical knockout only |
| Camera preview | Calibration only |
| Skeletal overlay | Always visible, with optional gameplay toggle |
| Feedback | Arcade effects, haptics, audio and detailed statistics |
| Tracking failures | Pause fight when tracking becomes unreliable |
| Failure fairness | Protect against unfair losses and permit round restarts |
| Device support | Modern Android phones |
| Initial performance target | Google Pixel 8 Pro |
| Privacy | Entirely on-device camera processing |
| Profiles | Multiple local player profiles |
| Saves | Automatic local saves |
| Backup | No cloud or backup requirement |
| Training | Full training gym |
| Tutorial | Interactive |
| Diagnostics | Advanced |
| Execution | Autonomous |
| Delivery | Vertical slice first, then expansion |
| Testing | Automated and physical Android device testing |
| Source control | Git and GitHub-ready repository |
| Deliverable | Installable APK and complete source code |
| Budget | $0 ongoing operating cost |

---

# 3. TECHNOLOGY SELECTION: INVESTIGATE BEFORE COMMITTING

This is one of the most important engineering decisions.

Do not automatically select a game engine based on familiarity.

Investigate the best available FREE technology stack for an Android application that simultaneously needs:

1. Continuous front-camera access.
2. Real-time full-body skeletal tracking.
3. Low-latency gesture recognition.
4. High-performance pixel-art game rendering.
5. Audio and haptic feedback.
6. Portrait and landscape interfaces.
7. Optional external-display support.
8. Offline operation.
9. Maintainability and long-term extensibility.

Evaluate at minimum:

### Option A: Godot + native Android integration

Investigate:
- Current stable Godot version.
- Godot's Android export functionality.
- Android plugin architecture.
- Kotlin integration.
- CameraX integration.
- Native skeletal tracking integration.
- Performance and memory overhead.
- External-display limitations.

### Option B: Native Android

Investigate:
- Kotlin.
- Android CameraX.
- Android graphics APIs.
- Jetpack Compose where appropriate.
- Native 2D rendering options.
- Audio APIs.
- Haptic APIs.
- Android display management.

### Option C: Other viable free engines

Investigate alternatives if they offer meaningful advantages.

### Mandatory technology-selection deliverable

Before committing to the final architecture, produce a concise technical assessment containing:

- Candidate architectures.
- Advantages and disadvantages.
- Camera compatibility.
- Skeletal tracking compatibility.
- Rendering performance.
- Integration complexity.
- Memory requirements.
- Build complexity.
- External display support.
- License and commercial-use restrictions.
- Estimated engineering effort.

Then build a small proof of concept that demonstrates:

- Front-camera access.
- Live camera frame processing.
- Full-body skeletal tracking.
- At least one correctly detected boxing movement.
- Simultaneous game rendering.
- Acceptable latency.

Select the architecture that demonstrates the best overall engineering tradeoff.

Do not build a complicated multi-engine bridge unless there is a demonstrated reason to do so.

**Important architectural principle: motion recognition must be independent of the rendering engine.**

The game should consume semantic combat events, not raw camera frames.

---

# 4. FREE COMPUTER VISION AND SKELETAL TRACKING

Investigate and select an appropriate free, locally executable skeletal tracking solution.

Evaluate MediaPipe Pose Landmarker and other viable alternatives.

Requirements:

- Entirely on-device inference.
- No paid inference APIs.
- No cloud dependencies.
- No video uploads.
- No recording or persistent storage of camera footage.
- Real-time full-body pose estimation.
- Left/right limb identification.
- Joint coordinates.
- Landmark confidence.
- Visibility confidence.
- Temporal smoothing.
- Occlusion handling.
- Recovery after tracking interruptions.

Target a 33-landmark full-body skeleton or an equivalent model providing sufficient anatomical information.

The application should support the player standing approximately 6–10 feet from the phone where device optics, room dimensions, lighting, and tracking capability permit.

Do not hardcode this distance. Calibration must determine whether the player is sufficiently visible.

### Camera pipeline

Implement:

1. Front-camera selection.
2. Camera frame acquisition.
3. Image orientation correction.
4. Mirroring correction.
5. Landmark inference.
6. Coordinate normalization.
7. Landmark smoothing.
8. Confidence evaluation.
9. Movement recognition.
10. Semantic event publication.

Avoid unnecessary image copying and redundant processing.

Use asynchronous frame processing and discard stale frames when inference falls behind.

Never allow camera inference to block the rendering thread.

### Camera quality diagnostics

Detect and communicate:

- Player too close.
- Player too far away.
- Head outside frame.
- Feet outside frame.
- Arms outside frame.
- Poor lighting.
- Camera angle too high or low.
- Excessive movement blur.
- Unreliable landmark visibility.
- Tracking latency.

Display useful positioning instructions during calibration.

The player should know exactly how to position the phone and themselves.

---

# 5. ADAPTIVE PLAYER CALIBRATION

Build a dedicated calibration system.

Multiple local profiles must be supported.

Each profile should retain:

- Player-selected boxer archetype.
- Camera configuration.
- Comfortable movement range.
- Arm extension measurements.
- Shoulder width estimates.
- Torso proportions.
- Head position.
- Reach estimates.
- Standing position.
- Movement thresholds.
- Tracking preferences.
- Cosmetic customization.

Do not assume a fixed player height, arm length, or physical capability.

Calibration should establish personalized geometric baselines.

Allow recalibration at any time.

Use saved profiles to reduce setup friction on subsequent launches.

Do not store camera images.

Store only the minimum necessary normalized calibration parameters and gameplay information.

---

# 6. COMBAT RECOGNITION ENGINE

This is the most important subsystem in the entire game.

Build it as an independent, deterministic movement-recognition engine.

Use geometric calculations, joint angles, relative positions, velocity, acceleration, and temporal patterns.

Do not require machine-learning inference to determine whether a punch happened.

The engine should be understandable, measurable, testable, and tunable.

## 6.1 Punch recognition

Implement all of the following:

- Left jab.
- Right jab.
- Left cross.
- Right cross.
- Left hook.
- Right hook.
- Left uppercut.
- Right uppercut.
- Left body punch.
- Right body punch.

Do not assume right-handedness.

Recognize left and right limbs independently.

Differentiate hooks, crosses, jabs, and uppercuts through movement geometry and trajectory rather than simply guessing from hand position.

Recognize natural movements without requiring exaggerated gestures.

## 6.2 Defensive recognition

Implement:

- Left slip.
- Right slip.
- Duck.
- Weave.
- High guard.
- Body guard.
- Combined defensive movements.

Defense should recognize movement relative to the player's calibrated baseline.

Avoid triggering a duck merely because the player bends slightly.

## 6.3 Optional footwork

Support:

- Forward movement.
- Backward movement.
- Left/right lateral movement.
- Distance management.

Footwork must be optional.

The player should be able to enjoy the complete game while remaining in a relatively stationary living-room space.

## 6.4 Combination recognition

Recognize arbitrary sequences of punches.

Examples:

- Jab-cross.
- Jab-cross-hook.
- Double jab-cross.
- Hook-uppercut.
- Body-head combinations.
- Longer custom sequences.

Combination recognition must be temporal.

A punch should have a distinct start, peak, and recovery phase.

Avoid counting one extended arm movement as multiple punches.

Provide combo multipliers and arcade rewards.

## 6.5 Punch scoring and damage

Separate action recognition from damage calculation.

A punch should first be recognized as an action.

The game then determines its effectiveness.

Consider:

- Punch type.
- Punch velocity.
- Extension.
- Torso rotation.
- Technique quality.
- Timing.
- Opponent vulnerability.
- Opponent guard.
- Stamina.
- Current combo.

Use camera-derived speed and rotation as relative gameplay proxies, not as claims of physically measured force.

Damage should feel responsive and satisfying.

Do not make the game overly dependent on perfect technique.

A recognizable punch should register even if the player's technique is imperfect.

---

# 7. TRACKING DIAGNOSTICS AND TESTING

Create an advanced tracking diagnostics screen.

Display:

- Live skeletal visualization.
- Landmark positions.
- Landmark confidence.
- Joint angles.
- Recognized movements.
- Recognition confidence.
- Punch velocity estimates.
- Camera FPS.
- Inference FPS.
- Rendering FPS.
- End-to-end motion recognition latency.
- Dropped camera frames.
- Tracking interruptions.
- Thermal state where available.
- Memory consumption where available.

Create a dedicated movement-recognition test mode.

It should allow the player or developer to perform a sequence of known actions and compare expected recognition with actual recognition.

For example:

Expected:
- 10 jabs.
- 10 crosses.
- 10 hooks.
- 10 uppercuts.
- 10 ducks.
- 10 slips.

Report:
- Correctly recognized movements.
- Missed movements.
- False positives.
- Incorrect classifications.
- Recognition latency.
- Per-movement accuracy.

Do not claim production-ready tracking merely because the skeletal model produces landmarks.

Recognition accuracy must be measured separately.

Build automated synthetic movement tests and test against actual camera footage captured during development only when necessary, with explicit user consent. Never upload that footage.

---

# 8. TRACKING FAILURE AND FAIRNESS

The camera must not become a source of unfair losses.

During combat:

- Pause automatically when tracking confidence becomes unreliable.
- Clearly communicate why the fight paused.
- Resume only when tracking is sufficiently stable.
- Avoid counting camera failures as missed punches.
- Avoid counting camera failures as player hits received.
- Preserve the current fight state.
- Allow round restart when a significant tracking failure materially affects gameplay.

Use hysteresis to prevent rapid pause/resume oscillation.

Distinguish between:

1. Player fails to perform a defensive movement.
2. Player performs a defensive movement but recognition misses it.
3. Camera temporarily loses the player.
4. Camera remains operational but individual landmarks become occluded.

These must not all be treated identically.

The player should never be blamed for a camera failure.

---

# 9. GAMEPLAY AND VISUAL DESIGN

Create a polished 16-bit-inspired arcade experience.

### Camera and perspective

The player sees their own boxer from behind.

The opponent faces the player.

The opponent should be the primary visual focus.

Use readable combat animations and clear attack telegraphs.

### Visual presentation

Create original pixel-art assets:

- Player boxer.
- Opponent fighters.
- Ring.
- Referee.
- Audience.
- Corner staff.
- Gloves.
- Fight introductions.
- Victory animations.
- Knockdown animations.
- Defeat animations.
- Menus.
- Training gym.
- Championship screens.

Use modern effects where appropriate:

- Impact flashes.
- Screen shake.
- Hit sparks.
- Combo animations.
- Knockdown effects.
- Crowd reactions.
- Dynamic lighting where inexpensive.

Do not use generic rectangles or placeholder circles as final character artwork.

Do not call a screen finished until it has appropriate visual assets.

### Portrait and landscape

Support both orientations.

Landscape should be the primary classic arcade presentation.

Portrait must have a deliberately redesigned interface.

Do not simply crop landscape UI.

### External displays

Support optional external display gameplay when Android hardware and connection capabilities permit.

The phone should continue capturing the front camera and processing skeletal movements.

The external screen should render the game independently where feasible.

Investigate actual Android display APIs and hardware limitations.

Do not assume that every Android phone supports external video output.

If unsupported, provide a graceful fallback.

---

# 10. GAME MODES

Build three major game experiences.

## 10.1 Championship Career

Create a full boxing career.

The player begins as an unknown fighter.

Progress through multiple leagues and tournaments.

Build rivalries.

Defeat increasingly challenging opponents.

Unlock new cosmetic items, arenas, and championship rewards.

Create at least 20 original opponents in the complete game.

Each opponent must have:

- Original name.
- Distinct visual identity.
- Personality.
- Background.
- Fighting style.
- Signature attack.
- Attack patterns.
- Defensive tendencies.
- Vulnerabilities.
- Difficulty rating.
- Unique introduction.
- Unique victory/defeat reactions.
- Taunts.
- Distinct animations.

Do not simply create 20 recolored characters.

Their combat logic should meaningfully differ.

## 10.2 Arcade Mode

Build an endless arcade experience.

Include:

- Increasing difficulty.
- Score tracking.
- High scores.
- Combo records.
- Knockout records.
- Consecutive victories.
- Replayability.
- Original opponent rotation.

Persist high scores locally.

## 10.3 Training Gym

Build a fully featured training environment.

Include:

- Individual punch drills.
- Defensive movement drills.
- Combination drills.
- Reaction training.
- Timing practice.
- Free practice.
- Movement recognition tests.
- Tracking diagnostics.

The training gym must allow players to experiment without risking campaign progress.

---

# 11. OPPONENT AI

Opponent behavior should be pattern-based and deterministic.

Each opponent should have recognizable attack sequences and vulnerabilities.

Examples:

- An opponent telegraphs a powerful hook.
- Another repeatedly attacks the body.
- Another uses combinations followed by predictable recovery windows.
- Another has strong defense but a vulnerable recovery phase.
- A boss changes attack patterns between rounds.

The player should be able to study opponents and improve through skill.

Do not simply increase health and damage for harder opponents.

Make opponents feel different.

Implement a reusable opponent behavior framework with configurable:

- Attack sequences.
- Timing.
- Telegraph animations.
- Recovery windows.
- Defensive behavior.
- Vulnerability states.
- Stamina.
- Signature attacks.
- Difficulty parameters.

Create selectable Easy, Normal, Hard, and Expert difficulty levels.

Difficulty should change pattern complexity, timing windows, and opponent behavior.

Do not introduce arbitrary unfair hit detection.

---

# 12. FIGHT SYSTEM

Use classic arcade boxing rounds.

Each fighter has:

- Health.
- Stamina.
- Defensive state.
- Knockdown state.
- Recovery state.

The player damages the opponent through recognized punches.

The opponent attacks through telegraphed patterns.

The player must defend through actual body movement.

Implement:

- Knockdowns.
- Count sequences.
- Technical knockouts.
- Fight endings.
- Round breaks.
- Stamina recovery.
- Fight introductions.
- Victory animations.
- Defeat animations.

Victory conditions are knockout or technical knockout.

If the fight timer expires without a knockout, the match is a draw.

Do not implement judges' decisions.

The game should be exciting and fast-paced rather than a realistic boxing simulator.

---

# 13. PLAYER CUSTOMIZATION

Allow the player to select from several original boxer archetypes.

Implement cosmetic customization:

- Gloves.
- Shorts.
- Shoes.
- Colors.
- Accessories.
- Hairstyles where practical.
- Entrance animations.
- Other unlockable visual items.

Customization must be cosmetic.

Do not sell or require gameplay upgrades.

Do not create paid content or in-app purchases.

The player should have meaningful visual rewards for campaign achievements.

---

# 14. STORY AND PERSONALITY

The game should have a comedic, satirical boxing universe.

Use exaggerated personalities, ridiculous backstories, rivalries, memorable introductions, and funny opponent taunts.

The announcer should be colorful, energetic, and over-the-top.

Opponent taunts should primarily use animated expressions, gestures, and text bubbles.

Do not require individually voiced opponent dialogue.

Use original announcer recordings where feasible, plus optional locally synthesized speech if a suitable free, offline, legally usable implementation is available.

If synthesized voice introduces unacceptable complexity or licensing problems, prioritize high-quality recorded announcer clips.

No paid voice API.

No online speech generation.

---

# 15. AUDIO DESIGN

Create original audio assets.

Requirements:

- Retro chiptune menu music.
- Fight music.
- Boss music.
- Victory music.
- Defeat music.
- Punch impacts.
- Blocking sounds.
- Dodge sounds.
- Crowd reactions.
- Knockdown sounds.
- Round announcements.
- Combo effects.
- Menu navigation sounds.

Implement dynamic music intensity where practical.

Music should respond to fight state.

Use multiple original tracks for menus, normal fights, boss fights, and victories.

Use modern punch and impact effects layered over retro music.

All audio must be packaged with the application and work offline.

Verify licenses for all included audio.

---

# 16. USER INTERFACE

Build a polished interface with:

- Main menu.
- Career mode.
- Arcade mode.
- Training gym.
- Player selection.
- Customization.
- Player profiles.
- Calibration.
- Camera positioning.
- Tracking diagnostics.
- Fight HUD.
- Pause menu.
- Settings.
- High scores.
- Progression screens.
- Victory and defeat screens.

Make menus usable on both portrait and landscape displays.

Touch interaction is permitted for menus, configuration, and calibration.

**Touchscreen controls must never substitute for actual punches or defensive combat actions.**

---

# 17. LOCAL PROFILES AND SAVE SYSTEM

Support multiple local player profiles.

Each profile should save:

- Campaign progress.
- Unlocked opponents.
- Cosmetic unlocks.
- Player archetype.
- Customization.
- Calibration.
- Settings.
- Arcade high scores.
- Training results.
- Achievements.

Use reliable local persistence.

Handle application crashes and interruptions safely.

No account system.

No cloud saves.

No backend.

No mandatory internet connection.

No backup feature is required.

---

# 18. PRIVACY AND SECURITY

The camera is used solely for real-time gameplay.

Strict requirements:

- Camera processing remains on-device.
- No camera video uploads.
- No cloud processing.
- No background recording.
- No persistent video storage.
- No unnecessary permissions.
- No analytics SDKs that transmit player data.
- No advertising SDKs.
- No third-party tracking.

Clearly explain camera usage to players.

Stop camera capture when gameplay and calibration do not require it.

The game must remain playable offline.

---

# 19. PERFORMANCE REQUIREMENTS

Initial benchmark device: Google Pixel 8 Pro.

Target modern Android devices.

Aim for:

- Smooth 60 FPS game rendering.
- Responsive motion controls.
- Low and consistent recognition latency.
- Stable camera operation.
- Efficient memory consumption.
- No unnecessary thermal throttling.
- No camera/rendering pipeline contention.

Measure actual performance rather than making assumptions.

Implement adaptive quality settings based on device capabilities.

Reduce expensive visual effects before sacrificing motion recognition responsiveness.

When performance degrades:

1. Measure the bottleneck.
2. Identify whether it is camera capture, inference, rendering, or audio.
3. Apply a targeted optimization.
4. Re-measure.
5. Document the outcome.

Do not simply reduce all quality settings.

---

# 20. DEVELOPMENT PROCESS

You must operate autonomously.

Do not stop after producing a technical design document.

Do not ask for approval at every implementation milestone.

Make reasonable engineering decisions independently.

Only ask the user a question if a genuine blocker requires information that cannot be determined through investigation.

## Phase 1: Repository and architecture

- Inspect the working directory.
- Initialize a clean project.
- Create a Git repository.
- Establish a GitHub-ready directory structure.
- Research available free dependencies.
- Validate licenses.
- Compare candidate architectures.
- Build the camera and tracking proof of concept.
- Select the architecture.
- Document the technical decisions.

## Phase 2: Motion engine

Implement:

- Camera pipeline.
- Skeletal tracking.
- Calibration.
- Joint geometry.
- Punch recognition.
- Defense recognition.
- Combination recognition.
- Tracking confidence.
- Latency instrumentation.
- Diagnostics.

Build a functional movement test environment.

## Phase 3: Playable vertical slice

Create one complete opponent and a complete playable fight.

The vertical slice must include:

- Application startup.
- Main menu.
- Player profile.
- Calibration.
- Camera positioning.
- Skeletal tracking.
- Live skeleton overlay.
- Full combat controls.
- Opponent attack patterns.
- Health and stamina.
- Knockdowns.
- Fight results.
- Arcade sound effects.
- Haptics.
- Pause and recovery.
- Local save functionality.

The first opponent must be a complete, polished example of the final intended quality.

Do not proceed to mass content generation until this slice works.

## Phase 4: Game expansion

After the vertical slice is functional:

- Expand the opponent framework.
- Create 20+ unique opponents.
- Implement campaign progression.
- Implement multiple leagues.
- Add arcade mode.
- Add training gym.
- Add customization.
- Add announcer audio.
- Add music.
- Add additional arenas.
- Add achievements.
- Add local profiles.

## Phase 5: Quality assurance

Run:

- Unit tests.
- Geometry tests.
- Movement-recognition tests.
- Combination tests.
- Camera lifecycle tests.
- Orientation tests.
- Save/load tests.
- Rendering tests.
- Performance tests.
- Build tests.

Test on a physical Android phone whenever available.

Use the Pixel 8 Pro as the initial benchmark.

Do not claim physical-device testing occurred unless it actually did.

If a physical device is unavailable, clearly document the limitation and continue all possible automated and emulator tests.

## Phase 6: Delivery

Build an installable Android APK.

Provide:

- APK.
- Complete source code.
- README.
- Architecture documentation.
- Build instructions.
- Dependency and licensing inventory.
- Testing instructions.
- Known limitations.
- GitHub-ready repository.

Create a debug APK and, if feasible, a release-ready APK.

Do not claim a release APK is installable if signing has not been configured.

---

# 21. REPOSITORY STRUCTURE

Use a clean, maintainable project structure.

Separate concerns such as:

- Camera.
- Skeletal tracking.
- Calibration.
- Movement recognition.
- Combat events.
- Game state.
- Opponent AI.
- Rendering.
- Audio.
- UI.
- Profiles.
- Persistence.
- Diagnostics.
- Tests.
- Assets.

Keep the movement engine independent from game presentation.

Use clear interfaces and data contracts.

Prefer small, testable components over giant classes.

Document important architectural decisions.

Create an AGENTS.md or equivalent project-specific instruction file if supported by the selected development environment.

---

# 22. AUTONOMOUS EXECUTION RULES

These instructions are mandatory.

1. Do real implementation work.
2. Build frequently.
3. Test frequently.
4. Fix failures before proceeding.
5. Do not leave placeholder functionality where a real implementation is feasible.
6. Do not silently remove requested features.
7. Do not substitute touchscreen combat for motion controls.
8. Do not introduce paid services.
9. Do not introduce mandatory cloud dependencies.
10. Do not invent successful test results.
11. Do not mark incomplete features as completed.
12. Keep the repository buildable.
13. Commit meaningful milestones to Git.
14. Keep documentation synchronized with implementation.
15. Prioritize working gameplay over elaborate planning.

When blocked by an unavailable dependency or environment limitation:

- Investigate alternatives.
- Choose a free alternative.
- Implement a fallback.
- Document the limitation.
- Continue working.

Do not abandon the project simply because one proposed technology fails.

---

# 23. DEFINITION OF DONE

The project is not complete merely because it compiles.

A successful first release must demonstrate:

### Gameplay
- A player can launch the application.
- Create a profile.
- Calibrate the front camera.
- Stand in front of the phone.
- See their skeletal tracking overlay.
- Throw real punches.
- Block and dodge using natural movement.
- Fight an opponent.
- Win through an actual knockout.
- Receive arcade feedback.
- Save their progress.

### Motion recognition
- Jabs register.
- Crosses register.
- Hooks register.
- Uppercuts register.
- Body punches register where camera geometry permits reliable distinction.
- Ducks register.
- Slips register.
- Blocks register.
- Combinations register.
- False positives are measured.
- Recognition latency is measured.

### Reliability
- Camera interruptions are handled.
- Tracking failures do not unfairly penalize the player.
- Application lifecycle events are handled.
- Local profiles persist.
- Both screen orientations work.

### Delivery
- APK builds successfully.
- APK installs on a supported Android device.
- Core gameplay operates offline.
- Source code is included.
- Git history is maintained.
- Documentation is provided.

For the ambitious full-game milestone, the campaign, arcade mode, training gym, customization, and 20+ original opponents must also be implemented.

---

# 24. FINAL INSTRUCTIONS

Start by inspecting the available development environment and tools.

Then perform the architecture investigation and proof of concept.

Once the architecture is selected, proceed directly into implementation.

Maintain a concise project status document recording:

- Completed features.
- In-progress features.
- Remaining features.
- Build status.
- Test results.
- Performance measurements.
- Known issues.
- Next engineering priorities.

Keep working until the complete ambitious game is delivered or you encounter a genuine external blocker.

If the available execution environment has a time or context limitation, leave the repository in a clean, buildable state with explicit continuation instructions.

**Do not confuse an impressive architecture document with a finished game.**

The ultimate success criterion is simple:

A person places their Android phone on a stand, steps back, launches the game, and starts physically boxing an original arcade opponent.

Their real movements control the fighter.

The punches feel responsive.

The opponent has personality.

The game is fun.

The entire experience works without paying for a service.

**Build that game.**
