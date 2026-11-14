package com.agorevski.haymaker.game

import com.agorevski.haymaker.motion.CombatEvent
import com.agorevski.haymaker.motion.DefenseType
import com.agorevski.haymaker.motion.Hand
import com.agorevski.haymaker.motion.MotionUpdate
import com.agorevski.haymaker.motion.PunchTarget
import com.agorevski.haymaker.motion.PunchType
import com.agorevski.haymaker.motion.TrackingIssue
import com.agorevski.haymaker.motion.TrackingState
import com.agorevski.haymaker.pixelart.OpponentPose
import com.agorevski.haymaker.pixelart.PlayerPose
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Deterministic fight engine (same config + seed + inputs => same fight).
 *
 * Phase flow: INTRO -> ROUND_START -> FIGHTING -> (KNOCKDOWN_COUNT -> FIGHTING)* -> ROUND_BREAK
 * -> ROUND_START ... -> ENDED. TRACKING_PAUSE / USER_PAUSE can interrupt any active phase and
 * return to it. Time only advances through [tick]; all randomness comes from the seeded [rng].
 *
 * Fairness (INSTRUCTIONS §8): tracking LOST (or no motion for > [NULL_MOTION_PAUSE_MS]) pauses
 * immediately, freezes all timers, cancels the opponent's in-flight attack without damage, and
 * resumes only after [RESUME_STABLE_MS] of stable tracking plus a READY/FIGHT countdown.
 * Imperfect recognition is mitigated by the defense sampling window (see [DefenseResolver]).
 */
class FightEngine(override val config: FightConfig, val behavior: OpponentBehavior) : Fight {

    companion object {
        const val INTRO_MS = 4000L
        const val ROUND_START_MS = 2200L
        const val ROUND_BANNER_MS = 1400L
        const val ROUND_BREAK_MS = 6000L
        const val COUNT_FIRST_MS = 800L
        const val COUNT_TICK_MS = 900L
        const val NULL_MOTION_PAUSE_MS = 300L
        const val RESUME_STABLE_MS = 1000L
        const val RESUME_COUNTDOWN_MS = 1500L
        const val DEFENSE_LOOKBACK_MS = 150L
        const val DEFENSE_GRACE_MS = 100L
        const val PERFECT_DODGE_MS = 300L
        const val COMBO_WINDOW_MS = 700L
        const val PLAYER_MAX_HEALTH = 100f
        const val PLAYER_MAX_STAMINA = 100f
        const val PLAYER_STAMINA_REGEN = 14f
        const val STEP_MS = 20L
        const val RESTART_PAUSE_THRESHOLD = 3
        const val RESTART_PAUSE_TIME_MS = 10_000L
    }

    private enum class OppState { NEUTRAL, TELEGRAPH, STRIKE, RECOVERY, BLOCK, DODGE, HIT, STUNNED, TIRED, TAUNT, DOWN, GETUP }

    private data class RoundStart(
        val pHealth: Float, val pStamina: Float, val pKdTotal: Int,
        val oHealth: Float, val oStamina: Float, val oKdTotal: Int,
        val secondWindUsed: Boolean, val score: Long, val stats: StatsAcc,
    )

    private data class StatsAcc(
        val thrown: MutableMap<PunchType, Int> = mutableMapOf(),
        val landed: MutableMap<PunchType, Int> = mutableMapOf(),
        var punchesBlocked: Int = 0, var maxCombo: Int = 0, var kdScored: Int = 0, var kdSuffered: Int = 0,
        var dodged: Int = 0, var blocked: Int = 0, var hitsTaken: Int = 0, var dealt: Float = 0f, var taken: Float = 0f,
    ) {
        fun deepCopy() = copy(thrown = thrown.toMutableMap(), landed = landed.toMutableMap())
    }

    private val rng = Random(config.seed)
    private val tuning = config.difficulty.tuning()
    private val profile = config.opponent

    // ---- fight / round state
    private var phase = FightPhase.INTRO
    private var phaseMs = 0L
    private var round = 1
    private var roundTimeLeft = config.roundLengthMs
    private var outcome = FightOutcome.NONE
    private var score = 0L
    private var totalActiveMs = 0L
    /** Clock that only advances while combat is live (paused time never counts). */
    private var activeClock = 0L
    private var banner: String? = null
    private var bannerMs = 0L
    private var stats = StatsAcc()
    private var trackingPauses = 0
    private lateinit var roundStart: RoundStart

    // ---- player
    private var pHealth = PLAYER_MAX_HEALTH
    private var pStamina = PLAYER_MAX_STAMINA
    private var pKdRound = 0
    private var pKdTotal = 0
    private var sinceLastPunch = 10_000L
    private var punchPose: PlayerPose? = null
    private var punchPoseMs = 0L
    private var hitPoseMs = 0L
    private var lastDefense = DefenseType.NONE
    private var lastTracking = TrackingState.GOOD
    private var lastIssues: Set<TrackingIssue> = emptySet()
    private var lastMotionClock = 0L
    private var combo = 0
    private var sinceLastLanded = 10_000L
    private val punchTypeCounts = IntArray(PunchType.entries.size)
    private var playerPoseKey: PlayerPose = PlayerPose.IDLE
    private var playerPoseMs = 0L

    // ---- opponent
    private val oMax = behavior.maxHealth * tuning.healthScale
    private var oHealth = oMax
    private var oStamina = behavior.stamina.max
    private var oKdRound = 0
    private var oKdTotal = 0
    private var oState = OppState.NEUTRAL
    private var oStateMs = 0L
    private var oStateDur = 0L
    private var attack: AttackDef? = null
    private var feint = false
    private var teleDur = 0L
    private var impactAt = 0L
    private var resolved = false
    private var lastOutcome = DefenseOutcome.HIT
    private val queue = ArrayDeque<AttackStep>()
    private var idleLeft = 1500L
    private var stance = behavior.defense.stance
    private var stanceTimer = 0L
    private var consecutiveHits = 0
    private var oPoseOverride: OpponentPose? = null
    private var hitFlashMs = 0L
    private var hitFlashPose = OpponentPose.HIT_BODY
    private var openWindowLeft = 0L
    private var secondWindUsed = false
    private var tauntText: String? = null
    private var recoveryBonus = 1f
    private var pendingCounter = false
    private var oPoseKey: OpponentPose = OpponentPose.IDLE
    private var oPoseMs = 0L

    // ---- knockdown
    private var downIsPlayer = false
    private var count = 0
    private var countTimer = 0L
    private var oGetUpAt = 11
    private var getUpProgress = 0
    private var getUpNeeded = 0

    // ---- pause
    private var resumePhase = FightPhase.FIGHTING
    private var pauseReason: String? = null
    private var stableMs = 0L
    private var nullMs = 0L
    private var countdownLeft: Long? = null
    private var userPaused = false
    private var pausesThisRound = 0
    private var pauseMidAttack = false
    private var pauseTimeThisRound = 0L

    // ---- defense sampling window (activeClock domain)
    private data class DefSample(val t: Long, val type: DefenseType, val start: Boolean)
    private val defenseLog = ArrayDeque<DefSample>()

    private var events = mutableListOf<FightEvent>()

    init {
        saveRoundStart()
    }

    // =====================================================================================
    // Public API
    // =====================================================================================

    override fun tick(dtMs: Long, motion: MotionUpdate?): List<FightEvent> {
        events = mutableListOf()
        val dt = dtMs.coerceAtLeast(0)
        watchTracking(dt, motion)
        when (phase) {
            FightPhase.INTRO -> {
                phaseMs += dt
                if (phaseMs >= INTRO_MS) startRound()
            }
            FightPhase.ROUND_START -> {
                phaseMs += dt
                observeMotion(motion)
                if (phaseMs >= ROUND_START_MS) enterPhase(FightPhase.FIGHTING)
            }
            FightPhase.FIGHTING -> fighting(dt, motion)
            FightPhase.KNOCKDOWN_COUNT -> knockdownCount(dt, motion)
            FightPhase.ROUND_BREAK -> {
                phaseMs += dt
                if (phaseMs >= ROUND_BREAK_MS) { round++; startRound() }
            }
            FightPhase.TRACKING_PAUSE, FightPhase.USER_PAUSE -> paused(dt, motion)
            FightPhase.ENDED -> phaseMs += dt
        }
        if (bannerMs > 0) { bannerMs -= dt; if (bannerMs <= 0) banner = null }
        updatePoseClocks(dt)
        return events
    }

    override fun snapshot(): FightSnapshot {
        val tele = attack?.takeIf { oState == OppState.TELEGRAPH || oState == OppState.STRIKE }?.let { a ->
            Telegraph(a.name, a.side, a.low,
                if (oState == OppState.STRIKE) 1f else (oStateMs.toFloat() / teleDur.coerceAtLeast(1)).coerceIn(0f, 1f), a.signature)
        }
        val (ox, oy) = opponentOffset()
        return FightSnapshot(
            phase = phase,
            round = round,
            maxRounds = config.rounds,
            roundTimeLeftMs = roundTimeLeft.coerceAtLeast(0),
            player = FighterStatus(pHealth, PLAYER_MAX_HEALTH, pStamina, PLAYER_MAX_STAMINA, pKdRound, pKdTotal),
            opponent = FighterStatus(oHealth, oMax, oStamina, behavior.stamina.max, oKdRound, oKdTotal),
            playerPose = playerPoseKey,
            playerPoseFrame = (playerPoseMs / 100).toInt(),
            opponentPose = oPoseKey,
            opponentPoseFrame = (oPoseMs / 120).toInt(),
            opponentOffsetX = ox,
            opponentOffsetY = oy,
            telegraph = if (phase == FightPhase.FIGHTING) tele else null,
            comboCount = combo,
            score = score,
            countdownNumber = if (phase == FightPhase.KNOCKDOWN_COUNT && count > 0) count else null,
            tauntText = currentTauntText(),
            announcerText = announcer(),
            pauseReason = if (phase == FightPhase.TRACKING_PAUSE && countdownLeft == null) pauseReason
                else if (phase == FightPhase.USER_PAUSE && countdownLeft == null) "Paused" else null,
            outcome = outcome,
            canRestartRound = canRestartRound(),
        )
    }

    override fun stats(): FightStats = FightStats(
        punchesThrown = stats.thrown.toMap(),
        punchesLanded = stats.landed.toMap(),
        punchesBlocked = stats.punchesBlocked,
        maxCombo = stats.maxCombo,
        knockdownsScored = stats.kdScored,
        knockdownsSuffered = stats.kdSuffered,
        attacksDodged = stats.dodged,
        attacksBlocked = stats.blocked,
        hitsTaken = stats.hitsTaken,
        damageDealt = stats.dealt,
        damageTaken = stats.taken,
        fightDurationMs = totalActiveMs,
        trackingPauses = trackingPauses,
        score = score,
    )

    override fun userPause(paused: Boolean) {
        if (paused) {
            if (phase == FightPhase.ENDED || phase == FightPhase.USER_PAUSE) return
            userPaused = true
            if (phase == FightPhase.TRACKING_PAUSE) return // already frozen; remember user intent
            resumePhase = phase
            cancelInFlightAttack()
            countdownLeft = null
            phase = FightPhase.USER_PAUSE
        } else {
            if (!userPaused) return
            userPaused = false
            if (phase == FightPhase.USER_PAUSE) {
                if (lastTracking == TrackingState.LOST) {
                    phase = FightPhase.TRACKING_PAUSE
                    stableMs = 0
                } else {
                    countdownLeft = if (resumePhase in setOf(FightPhase.INTRO, FightPhase.ROUND_BREAK)) 0L else RESUME_COUNTDOWN_MS
                }
            }
        }
    }

    override fun restartRound() {
        if (!canRestartRound()) return
        val s = roundStart
        pHealth = s.pHealth; pStamina = s.pStamina; pKdTotal = s.pKdTotal
        oHealth = s.oHealth; oStamina = s.oStamina; oKdTotal = s.oKdTotal
        secondWindUsed = s.secondWindUsed; score = s.score
        val keepPauses = trackingPauses
        stats = s.stats.deepCopy()
        trackingPauses = keepPauses
        userPaused = false
        outcome = FightOutcome.NONE
        startRound()
    }

    override fun skip() {
        when (phase) {
            FightPhase.INTRO -> startRound()
            FightPhase.ROUND_START -> enterPhase(FightPhase.FIGHTING)
            FightPhase.ROUND_BREAK -> { round++; startRound() }
            else -> Unit
        }
    }

    /** Whether the current situation qualifies for a fair round restart. */
    fun canRestartRound(): Boolean =
        phase != FightPhase.ENDED && (pauseMidAttack || pausesThisRound >= RESTART_PAUSE_THRESHOLD || pauseTimeThisRound >= RESTART_PAUSE_TIME_MS)

    // =====================================================================================
    // Phase helpers
    // =====================================================================================

    private fun enterPhase(p: FightPhase) {
        phase = p
        phaseMs = 0
    }

    private fun startRound() {
        enterPhase(FightPhase.ROUND_START)
        roundTimeLeft = config.roundLengthMs
        pKdRound = 0; oKdRound = 0
        pausesThisRound = 0; pauseMidAttack = false; pauseTimeThisRound = 0
        countdownLeft = null; pauseReason = null
        combo = 0; consecutiveHits = 0
        resetOpponentToNeutral(initialIdle())
        tauntText = null
        hitPoseMs = 0; punchPoseMs = 0
        saveRoundStart()
        events += FightEvent.RoundStarted(round)
    }

    private fun saveRoundStart() {
        roundStart = RoundStart(pHealth, pStamina, pKdTotal, oHealth, oStamina, oKdTotal, secondWindUsed, score, stats.deepCopy())
    }

    private fun initialIdle(): Long {
        var ms = (max(1500L, behavior.idleMinMs) * tuning.idleScale).toLong()
        if (Gimmick.SLOW_STARTER in behavior.gimmicks && round == 1) ms *= 2
        return ms
    }

    private fun endRound() {
        events += FightEvent.RoundEnded(round)
        if (round >= config.rounds) {
            endFight(FightOutcome.DRAW)
            return
        }
        // Round-break recovery
        pHealth = min(PLAYER_MAX_HEALTH, pHealth + (PLAYER_MAX_HEALTH - pHealth) * 0.3f)
        pStamina = PLAYER_MAX_STAMINA
        oHealth = min(oMax, oHealth + (oMax - oHealth) * 0.2f)
        oStamina = behavior.stamina.max
        resetOpponentToNeutral(initialIdle())
        enterPhase(FightPhase.ROUND_BREAK)
    }

    private fun endFight(o: FightOutcome) {
        outcome = o
        if (o.playerWon) {
            addScore(5000f + roundTimeLeft.coerceAtLeast(0) / 50f + (config.rounds - round + 1) * 1000f)
        }
        attack = null
        queue.clear()
        enterPhase(FightPhase.ENDED)
        events += FightEvent.FightEnded(o)
    }

    private fun addScore(pts: Float) {
        score += (pts * tuning.scoreMultiplier).toLong()
    }

    private fun showBanner(text: String, ms: Long = 900) {
        banner = text; bannerMs = ms
    }

    // =====================================================================================
    // Tracking / pause (fairness)
    // =====================================================================================

    private val activePhases = setOf(FightPhase.ROUND_START, FightPhase.FIGHTING, FightPhase.KNOCKDOWN_COUNT)

    private fun watchTracking(dt: Long, motion: MotionUpdate?) {
        if (motion != null) {
            lastTracking = motion.tracking
            lastIssues = motion.issues
            nullMs = 0
        } else {
            nullMs += dt
        }
        if (phase !in activePhases) return
        val lost = motion?.tracking == TrackingState.LOST || (motion == null && nullMs > NULL_MOTION_PAUSE_MS)
        if (lost) enterTrackingPause(if (motion == null) "Camera feed interrupted" else describeIssues(motion.issues))
    }

    private fun enterTrackingPause(reason: String) {
        val wasAttacking = oState == OppState.TELEGRAPH || oState == OppState.STRIKE
        resumePhase = phase
        cancelInFlightAttack()
        if (wasAttacking) pauseMidAttack = true
        pausesThisRound++
        trackingPauses++
        phase = FightPhase.TRACKING_PAUSE
        pauseReason = reason
        stableMs = 0
        countdownLeft = null
        defenseLog.clear()
        events += FightEvent.TrackingPaused(reason)
    }

    /** The in-flight attack is discarded; it never counts as a hit on the player. */
    private fun cancelInFlightAttack() {
        if (oState == OppState.TELEGRAPH || oState == OppState.STRIKE) {
            resetOpponentToNeutral(max(800L, (1200 * tuning.idleScale).toLong()))
        }
    }

    private fun paused(dt: Long, motion: MotionUpdate?) {
        if (phase == FightPhase.TRACKING_PAUSE) pauseTimeThisRound += dt
        val trackingOk = when {
            motion != null -> motion.tracking != TrackingState.LOST
            else -> nullMs <= NULL_MOTION_PAUSE_MS && lastTracking != TrackingState.LOST
        }
        if (motion != null) lastMotionClock = activeClock
        if (phase == FightPhase.TRACKING_PAUSE) {
            if (!trackingOk) {
                stableMs = 0
                if (countdownLeft != null) countdownLeft = null
                if (motion != null) pauseReason = describeIssues(motion.issues)
                return
            }
            stableMs += dt
            if (countdownLeft == null) {
                if (stableMs >= RESUME_STABLE_MS) {
                    if (userPaused) { phase = FightPhase.USER_PAUSE; return }
                    countdownLeft = RESUME_COUNTDOWN_MS
                }
                return
            }
        } else { // USER_PAUSE
            if (countdownLeft == null) return
            if (!trackingOk) {
                countdownLeft = null
                phase = FightPhase.TRACKING_PAUSE
                pauseReason = motion?.let { describeIssues(it.issues) } ?: "Camera feed interrupted"
                stableMs = 0
                return
            }
        }
        val left = countdownLeft!! - dt
        countdownLeft = left
        if (left <= 0) {
            val wasTracking = phase == FightPhase.TRACKING_PAUSE
            countdownLeft = null
            pauseReason = null
            phase = resumePhase
            defenseLog.clear()
            if (wasTracking) events += FightEvent.TrackingResumed
        }
    }

    private fun describeIssues(issues: Set<TrackingIssue>): String {
        if (issues.isEmpty()) return "Tracking lost - step back into view"
        return issues.sortedBy { it.ordinal }.joinToString(" • ") { issueText(it) }
    }

    // =====================================================================================
    // Fighting
    // =====================================================================================

    private fun observeMotion(motion: MotionUpdate?) {
        if (motion == null) return
        lastMotionClock = activeClock
        val prev = lastDefense
        lastDefense = motion.defense
        for (e in motion.events) {
            if (e is CombatEvent.DefenseStarted) {
                val ageMs = ((motion.timestampNanos - e.timestampNanos) / 1_000_000L).coerceIn(0, 500)
                defenseLog.addLast(DefSample(activeClock - ageMs, e.type, true))
            }
        }
        if (motion.defense != DefenseType.NONE) defenseLog.addLast(DefSample(activeClock, motion.defense, prev != motion.defense))
        while (defenseLog.isNotEmpty() && defenseLog.first().t < activeClock - 2000) defenseLog.removeFirst()
    }

    private fun fighting(dt: Long, motion: MotionUpdate?) {
        observeMotion(motion)
        motion?.events?.forEach { e ->
            if (e is CombatEvent.Punch && phase == FightPhase.FIGHTING) playerPunch(e)
        }
        var rem = dt
        while (rem > 0 && phase == FightPhase.FIGHTING) {
            val s = min(rem, STEP_MS)
            stepFight(s)
            rem -= s
        }
    }

    private fun stepFight(s: Long) {
        activeClock += s
        totalActiveMs += s
        roundTimeLeft -= s
        sinceLastPunch += s
        sinceLastLanded += s
        if (sinceLastPunch > 400) pStamina = min(PLAYER_MAX_STAMINA, pStamina + PLAYER_STAMINA_REGEN * s / 1000f)
        if (sinceLastLanded > COMBO_WINDOW_MS && combo > 0) combo = 0
        updateOpponent(s)
        if (phase == FightPhase.FIGHTING && roundTimeLeft <= 0) endRound()
    }

    // ---- player punches ---------------------------------------------------------------

    private fun playerPunch(p: CombatEvent.Punch) {
        stats.thrown[p.type] = (stats.thrown[p.type] ?: 0) + 1
        punchTypeCounts[p.type.ordinal]++
        pStamina = max(0f, pStamina - (DamageModel.staminaCost[p.type] ?: 4f))
        sinceLastPunch = 0
        punchPose = punchPoseFor(p.type, p.hand)
        punchPoseMs = 220

        val a = attack
        val target = p.target
        when (oState) {
            OppState.DOWN, OppState.GETUP -> return
            OppState.DODGE -> return whiff(p)
            OppState.BLOCK -> {
                val blockedZone = if (oPoseOverride == OpponentPose.BLOCK_LOW) PunchTarget.BODY else PunchTarget.HEAD
                if (blockedZone == target || behavior.defense.shellInNeutral && openWindowLeft <= 0) return blocked(p)
                land(p, OpponentOpening.NEUTRAL)
            }
            OppState.TELEGRAPH -> {
                if (a != null && inCounterWindow(a)) land(p, OpponentOpening.COUNTER) else telegraphDefense(p)
            }
            OppState.STRIKE, OppState.RECOVERY -> land(p, OpponentOpening.RECOVERY)
            OppState.HIT -> if (consecutiveHits >= behavior.defense.flurryLimit) { coverUp(p.target); blocked(p) }
                else land(p, OpponentOpening.HIT_STUN)
            OppState.STUNNED -> land(p, OpponentOpening.STUNNED)
            OppState.TIRED -> land(p, OpponentOpening.TIRED)
            OppState.TAUNT -> land(p, OpponentOpening.TAUNTING)
            OppState.NEUTRAL -> neutralDefense(p)
        }
    }

    private fun inCounterWindow(a: AttackDef): Boolean {
        if (feint || a.counterOpenFraction >= a.counterCloseFraction) return false
        // Easier difficulties widen the window slightly; harder ones narrow it.
        val widen = (tuning.windowScale - 1f) * 0.15f
        val f = oStateMs.toFloat() / teleDur.coerceAtLeast(1)
        return f >= a.counterOpenFraction - widen && f < a.counterCloseFraction + widen
    }

    /** Outside the counter window the wind-up continues; the guard still covers its zone. */
    private fun telegraphDefense(p: CombatEvent.Punch) {
        val d = behavior.defense
        val guarded = (stance == GuardStance.HIGH && p.target == PunchTarget.HEAD) || (stance == GuardStance.LOW && p.target == PunchTarget.BODY)
        if ((d.shellInNeutral && openWindowLeft <= 0) || guarded) blocked(p) else land(p, OpponentOpening.NEUTRAL)
    }

    private fun neutralDefense(p: CombatEvent.Punch) {
        val d = behavior.defense
        val open = openWindowLeft > 0
        val reaction = if (open) tuning.reaction * 0.3f else tuning.reaction
        if (consecutiveHits >= d.flurryLimit) {
            coverUp(p.target)
            return blocked(p)
        }
        if (rng.nextFloat() < (d.dodge * reaction).coerceAtMost(0.9f)) {
            setOpp(OppState.DODGE, 350)
            oPoseOverride = if (rng.nextBoolean()) OpponentPose.DODGE_LEFT else OpponentPose.DODGE_RIGHT
            return whiff(p)
        }
        if (d.shellInNeutral && !open) {
            coverUp(p.target)
            return blocked(p)
        }
        val guarded = (stance == GuardStance.HIGH && p.target == PunchTarget.HEAD) || (stance == GuardStance.LOW && p.target == PunchTarget.BODY)
        val pBlock = ((if (guarded) d.blockGuarded else d.blockUnguarded) * reaction).coerceAtMost(0.95f)
        if (rng.nextFloat() < pBlock) {
            coverUp(p.target)
            return blocked(p)
        }
        land(p, OpponentOpening.NEUTRAL)
    }

    private var zoneHits = 0

    /** Adaptive guard: repeated neutral hits to the open zone make the opponent cover it. */
    private fun adaptGuard(target: PunchTarget) {
        val n = behavior.defense.adaptAfter
        if (n <= 0) return
        val open = (stance == GuardStance.HIGH && target == PunchTarget.BODY) || (stance == GuardStance.LOW && target == PunchTarget.HEAD)
        zoneHits = if (open) zoneHits + 1 else 0
        if (zoneHits >= n) {
            stance = if (target == PunchTarget.BODY) GuardStance.LOW else GuardStance.HIGH
            stanceTimer = 0
            zoneHits = 0
        }
    }

    private fun coverUp(target: PunchTarget) {
        queue.clear()
        setOpp(OppState.BLOCK, 320)
        oPoseOverride = if (target == PunchTarget.BODY) OpponentPose.BLOCK_LOW else OpponentPose.BLOCK_HIGH
        val d = behavior.defense
        if (d.counterPatternId != null && rng.nextFloat() < d.counterPunch * tuning.reaction) pendingCounter = true
    }

    private fun blocked(p: CombatEvent.Punch) {
        stats.punchesBlocked++
        consecutiveHits = 0
        combo = 0
        events += FightEvent.PlayerPunchBlocked(p.type, p.hand)
    }

    private fun whiff(p: CombatEvent.Punch) {
        combo = 0
        events += FightEvent.PlayerPunchWhiffed(p.type, p.hand)
        if (oState == OppState.DODGE && rng.nextFloat() < behavior.taunt.onPlayerWhiff * 0.5f) pendingTaunt = true
    }

    private var pendingTaunt = false

    private fun land(p: CombatEvent.Punch, opening: OpponentOpening) {
        combo++
        sinceLastLanded = 0
        if (combo > stats.maxCombo) stats.maxCombo = combo
        val a = attack
        val targetMult = (behavior.damageTaken[p.type] ?: 1f) * (behavior.targetDamageTaken[p.target] ?: 1f)
        val recVuln = if (opening == OpponentOpening.RECOVERY) (a?.recoveryVulnerability ?: 1.25f) * recoveryBonus else 1.25f
        val r = DamageModel.compute(p, opening, pStamina / PLAYER_MAX_STAMINA, combo, recVuln, targetMult)
        val dmg = r.damage
        oHealth -= dmg
        stats.dealt += dmg
        stats.landed[p.type] = (stats.landed[p.type] ?: 0) + 1
        val counter = opening == OpponentOpening.COUNTER
        events += FightEvent.PlayerPunchLanded(p.type, p.hand, dmg, counter, r.critical)
        if (combo >= 2) events += FightEvent.Combo(combo)
        addScore(dmg * 10f + (if (counter) 150f else 0f) + (if (r.critical) 100f else 0f) + (if (combo >= 2) combo * 15f else 0f))
        hitFlashMs = 200
        hitFlashPose = when {
            p.target == PunchTarget.BODY -> OpponentPose.HIT_BODY
            p.hand == Hand.LEFT -> OpponentPose.HIT_HEAD_RIGHT
            else -> OpponentPose.HIT_HEAD_LEFT
        }

        when (opening) {
            OpponentOpening.COUNTER -> {
                if (a != null && a.interruptible && Gimmick.SUPER_ARMOR !in behavior.gimmicks) {
                    attack = null
                    queue.clear()
                    setOpp(OppState.STUNNED, (a.counterStunMs * tuning.windowScale).toLong())
                    showBanner(if (a.signature) "SIGNATURE BROKEN!" else "COUNTER!")
                } else showBanner("COUNTER!")
            }
            OpponentOpening.NEUTRAL -> {
                consecutiveHits++
                adaptGuard(p.target)
                if (oState != OppState.TELEGRAPH) {
                    queue.clear()
                    setOpp(OppState.HIT, 240)
                }
            }
            OpponentOpening.TAUNTING -> {
                tauntText = null
                setOpp(OppState.STUNNED, (900 * tuning.windowScale).toLong())
                showBanner("PUNISHED!")
            }
            OpponentOpening.HIT_STUN -> { consecutiveHits++; setOpp(OppState.HIT, 240) }
            else -> Unit
        }

        if (Gimmick.SECOND_WIND in behavior.gimmicks && !secondWindUsed && oHealth > 0 && oHealth < oMax * 0.2f) {
            secondWindUsed = true
            oHealth += oMax * 0.25f
            showBanner("SECOND WIND!")
        }
        if (oHealth <= 0f) opponentKnockdown()
    }

    // ---- opponent AI ------------------------------------------------------------------

    private fun setOpp(s: OppState, dur: Long) {
        oState = s
        oStateMs = 0
        oStateDur = dur
        if (s != OppState.BLOCK && s != OppState.DODGE) oPoseOverride = null
    }

    private fun resetOpponentToNeutral(idle: Long) {
        attack = null
        feint = false
        queue.clear()
        pendingCounter = false
        pendingTaunt = false
        setOpp(OppState.NEUTRAL, 0)
        idleLeft = idle
    }

    private fun randomIdle(): Long {
        var lo = behavior.idleMinMs.toFloat(); var hi = behavior.idleMaxMs.toFloat()
        var scale = tuning.idleScale
        if (Gimmick.ENRAGE in behavior.gimmicks && oHealth < oMax * 0.35f) scale *= 0.7f
        if (Gimmick.SLOW_STARTER in behavior.gimmicks && round == 1) scale *= 1.6f
        if (Gimmick.ESCALATES in behavior.gimmicks) scale *= max(0.7f, 1f - 0.1f * (round - 1))
        lo *= scale; hi *= scale
        return (lo + rng.nextFloat() * (hi - lo)).toLong()
    }

    private fun telegraphExtraScale(): Float {
        var s = 1f
        if (Gimmick.ENRAGE in behavior.gimmicks && oHealth < oMax * 0.35f) s *= 0.88f
        if (Gimmick.ESCALATES in behavior.gimmicks) s *= max(0.85f, 1f - 0.05f * (round - 1))
        return s
    }

    private fun updateOpponent(s: Long) {
        oStateMs += s
        if (hitFlashMs > 0) hitFlashMs -= s
        if (openWindowLeft > 0) openWindowLeft -= s
        if (oState != OppState.TELEGRAPH && oState != OppState.STRIKE && oState != OppState.TIRED)
            oStamina = min(behavior.stamina.max, oStamina + behavior.stamina.regenPerSec * s / 1000f)
        val sw = behavior.defense.stanceSwitchMs
        if (sw > 0) {
            stanceTimer += s
            if (stanceTimer >= sw) {
                stanceTimer = 0
                stance = if (stance == GuardStance.HIGH) GuardStance.LOW else GuardStance.HIGH
            }
        }
        when (oState) {
            OppState.NEUTRAL -> {
                if (pendingTaunt && queue.isEmpty()) { pendingTaunt = false; startTaunt(); return }
                if (queue.isEmpty() && rng.nextFloat() < behavior.taunt.chancePerSec * s / 1000f && idleLeft > 600) { startTaunt(); return }
                idleLeft -= s
                if (idleLeft <= 0) nextStep()
            }
            OppState.TELEGRAPH -> {
                val a = attack ?: return resetOpponentToNeutral(500)
                if (feint && oStateMs >= teleDur * 0.6f) {
                    attack = null
                    feint = false
                    setOpp(OppState.NEUTRAL, 0)
                    idleLeft = (queue.firstOrNull()?.gapBeforeMs ?: 0L) + 300L
                    return
                }
                if (oStateMs >= teleDur) {
                    impactAt = activeClock
                    resolved = false
                    setOpp(OppState.STRIKE, max(a.strikeMs, DEFENSE_GRACE_MS))
                }
            }
            OppState.STRIKE -> {
                val a = attack ?: return resetOpponentToNeutral(500)
                if (!resolved && oStateMs >= DEFENSE_GRACE_MS) resolveAttack(a)
                if (phase != FightPhase.FIGHTING) return
                if (resolved && oStateMs >= oStateDur) {
                    var rec = (a.recoveryMs * tuning.recoveryScale).toLong()
                    recoveryBonus = 1f
                    when (lastOutcome) {
                        DefenseOutcome.PERFECT_DODGE -> { rec += (700 * tuning.windowScale).toLong(); recoveryBonus = 1.2f }
                        DefenseOutcome.DODGED -> { rec += (350 * tuning.windowScale).toLong(); recoveryBonus = 1.1f }
                        DefenseOutcome.BLOCKED -> rec = (rec * 0.7f).toLong()
                        else -> Unit
                    }
                    setOpp(OppState.RECOVERY, rec)
                }
            }
            OppState.RECOVERY -> {
                if (oStateMs >= oStateDur) {
                    val a = attack
                    attack = null
                    if (a?.signature == true && Gimmick.OPENS_AFTER_SIGNATURE in behavior.gimmicks) {
                        openWindowLeft = (behavior.openWindowMs * tuning.windowScale).toLong()
                        showBanner("GUARD DOWN!")
                    }
                    if (oStamina <= 0f) return enterTired()
                    setOpp(OppState.NEUTRAL, 0)
                    idleLeft = queue.firstOrNull()?.let { (it.gapBeforeMs * tuning.idleScale).toLong() } ?: randomIdle()
                }
            }
            OppState.BLOCK, OppState.DODGE, OppState.HIT -> {
                // The attack clock keeps running while covering up, so pressing a shell can't freeze the AI.
                idleLeft -= s
                if (oStateMs >= oStateDur) {
                    if (oState == OppState.BLOCK) consecutiveHits = 0
                    setOpp(OppState.NEUTRAL, 0)
                    if (pendingCounter) {
                        pendingCounter = false
                        behavior.patterns.firstOrNull { it.id == behavior.defense.counterPatternId }?.let { pat ->
                            queue.clear(); queue.addAll(pat.steps.take(tuning.maxPatternSteps))
                            idleLeft = 120
                            return
                        }
                    }
                    if (idleLeft <= 0) nextStep()
                }
            }
            OppState.STUNNED -> if (oStateMs >= oStateDur) { setOpp(OppState.NEUTRAL, 0); idleLeft = (700 * tuning.idleScale).toLong(); consecutiveHits = 0 }
            OppState.TIRED -> if (oStateMs >= oStateDur) {
                oStamina = behavior.stamina.max * 0.6f
                setOpp(OppState.NEUTRAL, 0); idleLeft = 600; consecutiveHits = 0
            }
            OppState.TAUNT -> if (oStateMs >= oStateDur) {
                if (Gimmick.HEAL_ON_TAUNT in behavior.gimmicks) oHealth = min(oMax, oHealth + behavior.taunt.heal)
                tauntText = null
                setOpp(OppState.NEUTRAL, 0)
                idleLeft = (600 * tuning.idleScale).toLong()
            }
            OppState.DOWN, OppState.GETUP -> Unit
        }
    }

    private fun enterTired() {
        attack = null
        queue.clear()
        setOpp(OppState.TIRED, (behavior.stamina.tiredMs * tuning.windowScale).toLong())
        showBanner("WINDED!")
    }

    private fun startTaunt() {
        val t = profile.taunts.takeIf { it.isNotEmpty() }?.let { it[rng.nextInt(it.size)] } ?: "..."
        tauntText = t
        setOpp(OppState.TAUNT, behavior.taunt.durationMs)
        events += FightEvent.Taunt(t)
    }

    private fun choosePattern(): AttackPattern? {
        val hp = oHealth / oMax
        val eligible = behavior.patternsFor(config.difficulty).filter {
            round in it.rounds && hp >= it.minHealth && hp <= it.maxHealth && (!it.afterKnockdown || oKdTotal > 0)
        }.ifEmpty { behavior.patterns.take(1) }
        val total = eligible.sumOf { it.weight }
        if (total <= 0) return eligible.firstOrNull()
        var r = rng.nextInt(total)
        for (p in eligible) { r -= p.weight; if (r < 0) return p }
        return eligible.last()
    }

    private fun mimicStep(): AttackStep? {
        if (Gimmick.MIMIC !in behavior.gimmicks) return null
        val fav = PunchType.entries.maxByOrNull { punchTypeCounts[it.ordinal] } ?: return null
        if (punchTypeCounts[fav.ordinal] < 3 || rng.nextFloat() > 0.45f) return null
        val kind = when (fav) {
            PunchType.JAB -> AttackKind.JAB
            PunchType.CROSS -> AttackKind.STRAIGHT
            PunchType.HOOK -> AttackKind.HOOK
            PunchType.UPPERCUT -> AttackKind.UPPERCUT
            PunchType.BODY -> AttackKind.BODY
        }
        val options = behavior.attacks.filter { it.kind == kind && !it.signature }
        if (options.isEmpty()) return null
        return AttackStep(options[rng.nextInt(options.size)].id)
    }

    private fun nextStep() {
        if (queue.isEmpty()) {
            val m = mimicStep()
            if (m != null) queue.add(m) else {
                val p = choosePattern() ?: return
                var stepsList = p.steps
                if (config.difficulty == Difficulty.EASY) stepsList = stepsList.filterNot { it.feint }
                queue.addAll(stepsList.take(tuning.maxPatternSteps))
            }
        }
        val step = queue.removeFirstOrNull() ?: return
        val a = behavior.attacks.firstOrNull { it.id == step.attackId } ?: return
        if (oStamina <= 0f) return enterTired()
        val cost = a.staminaCost * (if (Gimmick.STAMINA_HOG in behavior.gimmicks) 2f else 1f)
        oStamina = max(0f, oStamina - cost)
        attack = a
        consecutiveHits = 0
        feint = step.feint || (!a.signature && rng.nextFloat() < tuning.feintChance * behavior.feintTendency)
        teleDur = a.effectiveTelegraphMs(config.difficulty, telegraphExtraScale())
        setOpp(OppState.TELEGRAPH, teleDur)
        tauntText = null
        events += FightEvent.OpponentAttackStarted(a.name, a.signature)
    }

    // ---- attack resolution ------------------------------------------------------------

    private fun resolveAttack(a: AttackDef) {
        resolved = true
        val from = impactAt - DEFENSE_LOOKBACK_MS
        val to = impactAt + DEFENSE_GRACE_MS
        val window = defenseLog.filter { it.t in from..to }
        val candidates = window.map { it.type }.toMutableSet().apply { add(lastDefense) }
        val perfect = window.filter { it.start && it.t >= impactAt - PERFECT_DODGE_MS }.map { it.type }
        val dataMissing = activeClock - lastMotionClock > DEFENSE_LOOKBACK_MS
        val result = DefenseResolver.resolve(a, candidates, perfect,
            degraded = lastTracking == TrackingState.DEGRADED, dataMissing = dataMissing)
        lastOutcome = result
        val dmgScale = tuning.damageScale
        when (result) {
            DefenseOutcome.PERFECT_DODGE, DefenseOutcome.DODGED -> {
                val perfectDodge = result == DefenseOutcome.PERFECT_DODGE
                stats.dodged++
                addScore(if (perfectDodge) 100f else 50f)
                events += FightEvent.OpponentPunchDodged(perfectDodge)
                if (perfectDodge) showBanner("PERFECT DODGE!", 700)
            }
            DefenseOutcome.BLOCKED -> {
                val chip = a.damage * dmgScale * a.chipFactor
                stats.blocked++
                damagePlayer(chip)
                addScore(10f)
                events += FightEvent.OpponentPunchBlocked(chip)
            }
            DefenseOutcome.VOID -> events += FightEvent.OpponentPunchBlocked(0f)
            DefenseOutcome.HIT -> {
                val dmg = a.damage * dmgScale
                stats.hitsTaken++
                combo = 0
                hitPoseMs = 350
                pStamina = max(0f, pStamina - 4f)
                events += FightEvent.OpponentPunchLanded(dmg, dmg >= 12f || a.signature)
                damagePlayer(dmg)
                if (phase == FightPhase.FIGHTING && behavior.taunt.onPlayerWhiff > 0 && a.signature && rng.nextFloat() < 0.4f) pendingTaunt = true
            }
        }
    }

    private fun damagePlayer(dmg: Float) {
        pHealth -= dmg
        stats.taken += dmg
        if (pHealth <= 0f) playerKnockdown()
    }

    // ---- knockdowns -------------------------------------------------------------------

    private fun opponentKnockdown() {
        oHealth = 0f
        oKdRound++; oKdTotal++
        stats.kdScored++
        addScore(1000f)
        events += FightEvent.Knockdown(playerDown = false)
        attack = null; queue.clear()
        setOpp(OppState.DOWN, 0)
        if (oKdRound >= 3) return endFight(FightOutcome.PLAYER_TKO)
        downIsPlayer = false
        count = 0; countTimer = 0
        oGetUpAt = if (oKdTotal > behavior.getUps) 11 else min(9, 2 + oKdTotal * 2 + rng.nextInt(3))
        enterPhase(FightPhase.KNOCKDOWN_COUNT)
        showBanner("DOWN!", 1200)
    }

    private fun playerKnockdown() {
        pHealth = 0f
        pKdRound++; pKdTotal++
        stats.kdSuffered++
        combo = 0
        events += FightEvent.Knockdown(playerDown = true)
        attack = null; queue.clear()
        resetOpponentToNeutral(0)
        if (pKdRound >= 3) return endFight(FightOutcome.OPPONENT_TKO)
        downIsPlayer = true
        count = 0; countTimer = 0
        getUpProgress = 0
        getUpNeeded = 3 + 2 * (pKdTotal - 1)
        enterPhase(FightPhase.KNOCKDOWN_COUNT)
        showBanner("DOWN! PUNCH TO GET UP!", 1500)
    }

    private fun knockdownCount(dt: Long, motion: MotionUpdate?) {
        observeMotion(motion)
        phaseMs += dt
        totalActiveMs += dt
        if (oState == OppState.GETUP) {
            oStateMs += dt
            if (oStateMs >= oStateDur) {
                resetOpponentToNeutral((900 * tuning.idleScale).toLong())
                enterPhase(FightPhase.FIGHTING)
            }
            return
        }
        if (downIsPlayer) {
            motion?.events?.forEach { if (it is CombatEvent.Punch) getUpProgress++ }
            if (getUpProgress >= getUpNeeded && count >= 1) {
                pHealth = PLAYER_MAX_HEALTH * max(0.25f, 0.6f * Math.pow(0.8, (pKdTotal - 1).toDouble()).toFloat())
                pStamina = max(pStamina, PLAYER_MAX_STAMINA * 0.5f)
                events += FightEvent.GotUp(player = true)
                showBanner("BACK ON YOUR FEET!")
                resetOpponentToNeutral((1500 * tuning.idleScale).toLong())
                enterPhase(FightPhase.FIGHTING)
                return
            }
        }
        countTimer += dt
        val nextAt = COUNT_FIRST_MS + count * COUNT_TICK_MS
        if (countTimer >= nextAt) {
            count++
            events += FightEvent.CountTick(count)
            if (!downIsPlayer && count == oGetUpAt) {
                oHealth = oMax * max(0.25f, 0.6f * Math.pow(0.85, (oKdTotal - 1).toDouble()).toFloat())
                events += FightEvent.GotUp(player = false)
                setOpp(OppState.GETUP, 700)
                showBanner("BACK UP!")
                return
            }
            if (count >= 10) endFight(if (downIsPlayer) FightOutcome.OPPONENT_KO else FightOutcome.PLAYER_KO)
        }
    }

    // =====================================================================================
    // Presentation
    // =====================================================================================

    private fun announcer(): String? = when (phase) {
        FightPhase.INTRO -> if (phaseMs < INTRO_MS / 2) "INTRODUCING... ${profile.name.uppercase()}!"
            else "\"${profile.nickname.uppercase()}\" FROM ${profile.hometown.uppercase()}!"
        FightPhase.ROUND_START -> if (phaseMs < ROUND_BANNER_MS)
            (if (round == config.rounds && round > 1) "FINAL ROUND!" else "ROUND $round") else "FIGHT!"
        FightPhase.FIGHTING -> banner
        FightPhase.KNOCKDOWN_COUNT -> banner
        FightPhase.ROUND_BREAK -> "END OF ROUND $round"
        FightPhase.TRACKING_PAUSE, FightPhase.USER_PAUSE -> countdownLeft?.let { if (it > 500) "READY..." else "FIGHT!" }
            ?: if (phase == FightPhase.TRACKING_PAUSE) "TRACKING PAUSED" else "PAUSED"
        FightPhase.ENDED -> when (outcome) {
            FightOutcome.PLAYER_KO -> "KNOCKOUT! YOU WIN!"
            FightOutcome.PLAYER_TKO -> "T.K.O.! YOU WIN!"
            FightOutcome.OPPONENT_KO -> "KNOCKED OUT!"
            FightOutcome.OPPONENT_TKO -> "T.K.O.! YOU LOSE!"
            FightOutcome.DRAW -> "TIME! IT'S A DRAW!"
            FightOutcome.ABANDONED -> "FIGHT ABANDONED"
            FightOutcome.NONE -> null
        }
    }

    private fun currentTauntText(): String? = when (phase) {
        FightPhase.INTRO -> profile.introLine
        FightPhase.ENDED -> when {
            outcome.playerWon -> profile.defeatLine
            outcome.opponentWon -> profile.victoryLine
            else -> null
        }
        else -> tauntText
    }

    private fun computeOpponentPose(): OpponentPose {
        if (phase == FightPhase.ENDED) return when {
            outcome.playerWon -> if (phaseMs < 700 && oState == OppState.DOWN) OpponentPose.KNOCKDOWN else OpponentPose.DEFEATED
            outcome.opponentWon -> OpponentPose.VICTORY
            else -> OpponentPose.IDLE
        }
        if (phase == FightPhase.INTRO) return OpponentPose.TAUNT
        if (phase == FightPhase.ROUND_BREAK) return OpponentPose.IDLE
        if (phase == FightPhase.KNOCKDOWN_COUNT && downIsPlayer) return OpponentPose.TAUNT
        val a = attack
        return when (oState) {
            OppState.DOWN -> if (phaseMs < 600) OpponentPose.KNOCKDOWN else OpponentPose.DOWN
            OppState.GETUP -> OpponentPose.GETUP
            OppState.TELEGRAPH -> a?.windupPose ?: OpponentPose.GUARD
            OppState.STRIKE -> a?.strikePose ?: OpponentPose.GUARD
            OppState.BLOCK, OppState.DODGE -> oPoseOverride ?: OpponentPose.BLOCK_HIGH
            OppState.HIT -> hitFlashPose
            OppState.STUNNED, OppState.TIRED -> if (hitFlashMs > 0) hitFlashPose else OpponentPose.STUNNED
            OppState.TAUNT -> OpponentPose.TAUNT
            OppState.RECOVERY -> if (hitFlashMs > 0) hitFlashPose else OpponentPose.IDLE
            OppState.NEUTRAL -> when {
                hitFlashMs > 0 -> hitFlashPose
                openWindowLeft > 0 -> OpponentPose.IDLE
                stance == GuardStance.LOW -> OpponentPose.BLOCK_LOW
                else -> OpponentPose.GUARD
            }
        }
    }

    private fun computePlayerPose(): PlayerPose {
        if (phase == FightPhase.ENDED) return if (outcome.playerWon) PlayerPose.VICTORY else if (outcome.opponentWon) PlayerPose.KNOCKDOWN else PlayerPose.IDLE
        if (phase == FightPhase.KNOCKDOWN_COUNT && downIsPlayer) return PlayerPose.KNOCKDOWN
        if (hitPoseMs > 0) return PlayerPose.HIT
        if (punchPoseMs > 0) punchPose?.let { return it }
        return when (lastDefense) {
            DefenseType.HIGH_GUARD -> PlayerPose.GUARD_HIGH
            DefenseType.BODY_GUARD -> PlayerPose.GUARD_BODY
            DefenseType.SLIP_LEFT, DefenseType.WEAVE_LEFT -> PlayerPose.SLIP_LEFT
            DefenseType.SLIP_RIGHT, DefenseType.WEAVE_RIGHT -> PlayerPose.SLIP_RIGHT
            DefenseType.DUCK -> PlayerPose.DUCK
            DefenseType.NONE -> PlayerPose.IDLE
        }
    }

    private fun updatePoseClocks(dt: Long) {
        if (phase == FightPhase.TRACKING_PAUSE || phase == FightPhase.USER_PAUSE) return
        if (hitPoseMs > 0) hitPoseMs -= dt
        if (punchPoseMs > 0) punchPoseMs -= dt
        val pp = computePlayerPose()
        if (pp != playerPoseKey) { playerPoseKey = pp; playerPoseMs = 0 } else playerPoseMs += dt
        val op = computeOpponentPose()
        if (op != oPoseKey) { oPoseKey = op; oPoseMs = 0 } else oPoseMs += dt
    }

    private fun opponentOffset(): Pair<Float, Float> {
        val x = when (oPoseKey) {
            OpponentPose.DODGE_LEFT -> -0.6f
            OpponentPose.DODGE_RIGHT -> 0.6f
            OpponentPose.HIT_HEAD_LEFT -> -0.15f
            OpponentPose.HIT_HEAD_RIGHT -> 0.15f
            OpponentPose.STUNNED -> (sin(oPoseMs / 150.0) * 0.12).toFloat()
            else -> 0f
        }
        val bob = when (oPoseKey) {
            OpponentPose.IDLE, OpponentPose.GUARD, OpponentPose.BLOCK_LOW -> (sin(totalActiveMs * 2 * PI / 1200.0) * 0.15).toFloat()
            OpponentPose.DUCK, OpponentPose.KNOCKDOWN, OpponentPose.DOWN -> 0.6f
            OpponentPose.TELEGRAPH_UPPER -> 0.25f
            else -> 0f
        }
        return x to bob
    }

    private fun punchPoseFor(type: PunchType, hand: Hand): PlayerPose = when (type) {
        PunchType.JAB -> if (hand == Hand.LEFT) PlayerPose.JAB_LEFT else PlayerPose.JAB_RIGHT
        PunchType.CROSS -> if (hand == Hand.LEFT) PlayerPose.CROSS_LEFT else PlayerPose.CROSS_RIGHT
        PunchType.HOOK -> if (hand == Hand.LEFT) PlayerPose.HOOK_LEFT else PlayerPose.HOOK_RIGHT
        PunchType.UPPERCUT -> if (hand == Hand.LEFT) PlayerPose.UPPERCUT_LEFT else PlayerPose.UPPERCUT_RIGHT
        PunchType.BODY -> if (hand == Hand.LEFT) PlayerPose.BODY_LEFT else PlayerPose.BODY_RIGHT
    }
}

/** Human-readable explanation for a tracking issue (used for pause reasons). */
fun issueText(issue: TrackingIssue): String = when (issue) {
    TrackingIssue.NO_PERSON -> "No player detected - step into view"
    TrackingIssue.TOO_CLOSE -> "Too close - step back"
    TrackingIssue.TOO_FAR -> "Too far - step closer"
    TrackingIssue.HEAD_OUT_OF_FRAME -> "Head out of frame"
    TrackingIssue.FEET_OUT_OF_FRAME -> "Feet out of frame"
    TrackingIssue.ARMS_OUT_OF_FRAME -> "Arms out of frame"
    TrackingIssue.POOR_LIGHTING -> "Lighting too dark"
    TrackingIssue.CAMERA_TOO_HIGH -> "Camera too high"
    TrackingIssue.CAMERA_TOO_LOW -> "Camera too low"
    TrackingIssue.MOTION_BLUR -> "Motion blur - improve lighting"
    TrackingIssue.LOW_VISIBILITY -> "Body not clearly visible"
    TrackingIssue.HIGH_LATENCY -> "Tracking is lagging"
    TrackingIssue.OFF_CENTER -> "Move to the center"
}
