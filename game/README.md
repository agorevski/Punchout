# :game — Haymaker fight engine, opponents, modes & saves

Pure Kotlin/JVM module (no Android deps). Depends only on the **contracts** of `:motion`
(`MotionUpdate`, `CombatEvent`, `CalibrationProfile`) and `:pixelart` (`BoxerLook`, poses, `ArenaStyle`).

```
./gradlew :game:test
```

## Entry points for `:app`

| What | API |
|---|---|
| Start a fight | `Game.createFight(FightConfig(opponent, playerLook, difficulty, mode, rounds, roundLengthMs, seed))` |
| Game loop | `fight.tick(dtMs, motionUpdateOrNull)` → `List<FightEvent>` (audio/haptics); `fight.snapshot()` → render; `fight.stats()` |
| Pause menu | `fight.userPause(true/false)`, `fight.restartRound()` (only when `snapshot.canRestartRound`), `fight.skip()` |
| Roster | `Game.roster`, `OpponentRoster.entries / leagues / byId / inLeague` |
| Archetypes & cosmetics | `Game.archetypes`, `Cosmetics.all / entrances / bySlot / lookFor(profile) / applyTo(...)` |
| Career | `Career.unlockedOpponents / nextOpponent / rivalryLine / startBeat / storyBeats`, `Career.recordFight` |
| Arcade | `ArcadeRun(seed, startDifficulty)` → `nextFightConfig(look)`, `recordResult(outcome, stats)`, `summary()`; `ArcadeScores.submit` |
| Training | `Drills.all`, `DrillSession(drill, seed).tick(dt, motion)` / `snapshot()` / `stop()` |
| Progression (one call after each activity) | `Progression.recordFight(profile, FightRecord(...))`, `recordArcadeRun`, `recordDrill` → `ProfileUpdate(profile, career, newAchievements, newCosmetics)` |
| Saves | `SaveCodec.encode(SaveFile)` / `decode(text)` / `decodeOrNull`; `CalibrationData.fromProfile(...)`/`toProfile()` |

`FightOutcome` is **winner-prefixed**: `PLAYER_KO` = the player won by KO; `OPPONENT_TKO` = the
opponent won by TKO. Use `outcome.playerWon` / `outcome.opponentWon`.

## Fight engine (`FightEngine.kt`)

* Phases: `INTRO → ROUND_START ("ROUND n", "FIGHT!") → FIGHTING ⇄ KNOCKDOWN_COUNT → ROUND_BREAK → … → ENDED`.
  `TRACKING_PAUSE`/`USER_PAUSE` can interrupt any live phase and return to it.
* Classic timed rounds; timer expiry after the last round = **DRAW**. Wins only by **KO** (fails to beat
  the 10-count) or **TKO** (3 knockdowns in one round). No judges.
* The player gets up from a knockdown by **throwing punches** during the count (3, then 5, 7 …); a
  passive player is counted out.
* Deterministic: all randomness is a `Random(config.seed)`; time only advances via `tick`. Ticks are
  internally sub-stepped at 20 ms, so feed real frame deltas (~16–33 ms).
* Opponent health values are relative; `OpponentRoster.HEALTH_SCALE` sets overall fight length.
* Round-break recovery: player regains 30 % of missing health + full stamina; opponent 20 % + full stamina.

### Damage model (`Combat.kt` → `DamageModel`)
Recognition (`CombatEvent.Punch`) is separate from effectiveness:
`base[type] × quality(speed, extension, rotation, technique ∈ [0.75, 1.2]) × opening × staminaFactor × combo × target`.
* **Opening** (timing/vulnerability): neutral 1.0, counter-hit during a telegraph window 1.6 (interrupts
  + stuns), recovery after an attack 1.25–1.5 (×1.1/×1.2 after a dodge/perfect dodge), stunned 1.3,
  tired 1.2, taunting 1.5.
* **Opponent guard**: `GuardStance.HIGH` blocks head punches with `blockGuarded` probability, body
  shots only with `blockUnguarded` (punch the open zone!). `dodge` → whiff. After `flurryLimit`
  consecutive hits they cover up (optionally counter-punch). `shellInNeutral` blocks everything until
  a vulnerability window.
* **Stamina**: punches cost stamina, regenerate after 400 ms idle; below 30 % damage scales to 50 %
  at empty. Punching is never blocked.
* **Combo**: consecutive landed punches within 0.7 s: +8 % each, max ×1.5. Resets on whiff/block/hit taken.

### Player defense & fairness (`DefenseResolver`, INSTRUCTIONS §8)
At each attack's impact frame the engine looks at every defense seen from **150 ms before** to
**100 ms after** impact (continuous `MotionUpdate.defense` samples + timestamp-corrected
`DefenseStarted` events). Each `AttackDef` lists its `correctDodges` and `blocks`:

| Attack | Dodge | Block |
|---|---|---|
| Jab / straight | any slip/weave, duck | HIGH_GUARD (10–15 % chip) |
| Hook (opponent's L hand arrives on the player's R) | slip/weave **away** (L), duck | HIGH_GUARD (20 %) |
| Uppercut | slip L/R (**ducking walks into it**) | HIGH_GUARD (35 %) |
| Body shot | slip/weave away | BODY_GUARD (10 %) — high guard doesn't help |
| Overhand | any slip/weave (not duck) | HIGH_GUARD (45 %) |
| Sweep | duck / weave | HIGH_GUARD (50 %) |

Successful dodges extend the opponent's recovery (bigger after a *perfect* dodge = dodge started in
the last 300 ms) to open a counter window.

The four tracking situations are deliberately handled differently:
1. **Player failed to defend** — tracking fine, nothing matching in the window → hit.
2. **Recognition missed / was late** — mitigated by the ±window above.
3. **Camera lost the player** (`tracking == LOST` or no `MotionUpdate` for > 300 ms) → immediate
   `TRACKING_PAUSE`: timers/opponent frozen, in-flight attack cancelled (never counts as a hit),
   punches ignored, `pauseReason` built from `TrackingIssue`s. Resume needs 1 s of stable GOOD/DEGRADED
   tracking (hysteresis) and a 1.5 s "READY… FIGHT!" countdown. A pause during an attack, 3+ pauses,
   or 10 s+ of pause in a round sets `canRestartRound`; `restartRound()` restores both fighters,
   score and stats to the round-start snapshot. If motion data is merely missing at impact, the
   attack is voided.
4. **Individual landmarks occluded** (`DEGRADED`) → no pause; a missing guard gets the benefit of the
   doubt (block with chip) because guards rely on wrist landmarks; a *wrong* dodge still gets hit.

## Opponent behavior framework (`Behavior.kt`)

`OpponentBehavior` is pure data:
* `attacks: List<AttackDef>` — name, kind, side (opponent's hand), high/low, telegraph ms, wind-up &
  strike poses, damage, recovery ms, correct dodges/blocks, chip, signature flag, stamina cost,
  counter window, stun length, interruptible, recovery vulnerability. Use the `Attacks.*` builders.
* `patterns: List<AttackPattern>` — weighted scripted sequences (`steps("jab_l", "~hook_l", "hook_r")`,
  `~` = feint) gated by `rounds`, `minHealth..maxHealth`, `minDifficulty`, `afterKnockdown`.
  Bosses swap pattern sets per round.
* `defense: DefenseProfile` — stance, block/dodge probabilities, flurry limit, counter-punch chance +
  pattern, stance switching period, neutral shell, adaptive guard (`adaptAfter`: covers a zone you keep hitting).
* `stamina` (tired phases), `taunt` (taunts are punishable windows), `getUps`, `feintTendency`,
  per-punch/target damage multipliers, and `gimmicks`: `ENRAGE`, `SECOND_WIND`, `HEAL_ON_TAUNT`,
  `SLOW_STARTER`, `STAMINA_HOG`, `MIMIC`, `OPENS_AFTER_SIGNATURE`, `ESCALATES`, `SUPER_ARMOR`.

**Difficulty** (`Difficulty.tuning()`) changes telegraph & recovery timing, idle gaps, max pattern
length (EASY 2 … EXPERT 6), pattern pool (`minDifficulty`), feints (none on EASY/NORMAL random,
scripted feints stripped on EASY), opponent reactions, counter/stun window sizes, plus modest
health/damage scaling and score multiplier. No telegraph is ever shorter than `MIN_TELEGRAPH_MS`
(380 ms) and every attack must be defendable (`validate()` enforces both).

## Content
* `OpponentRoster` — 23 original fighters in 5 leagues (Rookie Circuit → Legends), last of each league
  is the belt holder (`isBoss`); final boss **Goliath Kingsley**. League 0's **Gus "The Paperboy"
  Pemberton** is the vertical-slice showcase.
* `PlayerArchetypes` — 6 cosmetic-only archetypes. `Cosmetics` — gloves, trunks, stripes, shoes,
  accessories, hair, hair colour, facial hair, entrances, each with an `UnlockCondition`
  (defeat opponent, clear league, achievement, arcade score/streak, training sessions, career wins).
* `Career` (story beats, rivalries/rematch lines, belts), `ArcadeRun`/`ArcadeScores`,
  `Drills`/`DrillSession` (punch, defense, combo, reaction, timing, free practice; pauses on tracking
  loss without penalty), `Achievements`, `Progression`.

## Saves (`Save.kt`)
`SaveFile(version, profiles, activeProfileId)` of `@Serializable PlayerProfile` (archetype,
customization, `CalibrationData`, `Settings`, `CareerState`, `ArcadeRecords`, training records,
achievements, unlocked cosmetics, lifetime stats). `SaveCodec` ignores unknown keys, defaults missing
ones, coerces unknown enum values, migrates legacy v0 single-profile files, and throws
`SaveFormatException` on garbage (`decodeOrNull` for a safe path). `:app` does the atomic file IO.

## Adding an opponent
1. Append a `RosterEntry(OpponentProfile(...), OpponentBehavior(...))` to `OpponentRoster.entries`
   in career order (league index ascending). Give it a unique id/name/nickname/signature tag and a
   `BoxerLook` that differs in silhouette (body/hair/accessory), not just colour.
2. Build attacks with `Attacks.jab/straight/hook/uppercut/body/overhead/sweep` (override name, timing,
   damage) and one `Attacks.signature(...)` whose name equals `signatureMove`.
3. Write patterns with `pat("id", "attack_id", "~feint_id", weight=…, rounds=…, maxHealth=…, min=…)`.
   Keep at least one always-eligible EASY pattern.
4. Pick a defense profile and gimmicks that make the fight *play* differently, and describe the
   weakness in `vulnerabilityHint`.
5. Run `./gradlew :game:test` — `RosterTest` checks completeness/uniqueness and
   `perfectPlayerBeatsEveryRosterOpponentOnNormal` checks it is beatable by skill without unfair hits.
   Optionally add cosmetic unlocks (`UnlockCondition.DefeatOpponent`) and a rivalry line in `Career`.
