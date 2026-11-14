package com.agorevski.haymaker.game

import com.agorevski.haymaker.motion.PunchType

data class Achievement(val id: String, val name: String, val description: String)

/** Context for achievement evaluation after something happened. */
data class AchievementContext(
    val profile: PlayerProfile,
    val fight: FightRecord? = null,
    val arcadeRun: ArcadeRunSummary? = null,
    val drill: DrillResult? = null,
)

/** A finished fight, as reported to progression systems. */
data class FightRecord(
    val opponentId: String,
    val mode: GameMode,
    val difficulty: Difficulty,
    val outcome: FightOutcome,
    val stats: FightStats,
)

object Achievements {
    val all: List<Achievement> = listOf(
        Achievement("first_win", "Participation Trophy Upgrade", "Win your first fight."),
        Achievement("first_ko", "Lights Out", "Win by knockout."),
        Achievement("tko_win", "Mercy Rule", "Win by TKO (three knockdowns in a round)."),
        Achievement("untouchable", "Untouchable", "Win a fight without taking a single clean hit."),
        Achievement("comeback_kid", "Comeback Kid", "Get knocked down and still win the fight."),
        Achievement("combo_5", "Five Alarm", "Land a 5-punch combo."),
        Achievement("combo_10", "Ten Piece Meal", "Land a 10-punch combo."),
        Achievement("dodge_master", "Matrix Mode", "Dodge 20 attacks in a single fight."),
        Achievement("brick_wall", "Brick Wall", "Block 15 attacks in a single fight."),
        Achievement("body_snatcher", "Body Snatcher", "Land 20 body shots in one fight."),
        Achievement("uppercut_artist", "Elevator Going Up", "Land 10 uppercuts in one fight."),
        Achievement("full_distance", "Went the Distance", "Survive to the final bell (draw)."),
        Achievement("expert_win", "Glutton for Punishment", "Win a fight on Expert."),
        Achievement("league_0", "Tin Can Hero", "Win the Rookie Circuit."),
        Achievement("league_1", "Brass Tacks", "Win the Regional Rumble."),
        Achievement("league_2", "Golden Grin", "Win the National Showdown."),
        Achievement("league_3", "Planetary", "Win the World Circuit."),
        Achievement("league_4", "Undisputed", "Defeat Goliath Kingsley and complete the career."),
        Achievement("arcade_10k", "Coin Muncher", "Score 10,000 in one Arcade run."),
        Achievement("arcade_50k", "High Score Hero", "Score 50,000 in one Arcade run."),
        Achievement("arcade_streak_5", "On a Roll", "Win 5 Arcade fights in a row."),
        Achievement("training_first", "Gym Rat", "Complete a Training Gym drill."),
        Achievement("training_all", "Well Rounded", "Complete every Training Gym drill at least once."),
        Achievement("hundred_punches", "Centurion", "Throw 100 punches in one fight."),
    )

    fun byId(id: String): Achievement? = all.firstOrNull { it.id == id }

    /** Returns ids newly earned in this context (not already in the profile). */
    fun evaluate(ctx: AchievementContext): Set<String> {
        val earned = mutableSetOf<String>()
        val p = ctx.profile
        ctx.fight?.let { f ->
            val s = f.stats
            val won = f.outcome.playerWon
            if (won) earned += "first_win"
            if (f.outcome == FightOutcome.PLAYER_KO) earned += "first_ko"
            if (f.outcome == FightOutcome.PLAYER_TKO) earned += "tko_win"
            if (won && s.hitsTaken == 0) earned += "untouchable"
            if (won && s.knockdownsSuffered > 0) earned += "comeback_kid"
            if (s.maxCombo >= 5) earned += "combo_5"
            if (s.maxCombo >= 10) earned += "combo_10"
            if (s.attacksDodged >= 20) earned += "dodge_master"
            if (s.attacksBlocked >= 15) earned += "brick_wall"
            if ((s.punchesLanded[PunchType.BODY] ?: 0) >= 20) earned += "body_snatcher"
            if ((s.punchesLanded[PunchType.UPPERCUT] ?: 0) >= 10) earned += "uppercut_artist"
            if (f.outcome == FightOutcome.DRAW) earned += "full_distance"
            if (won && f.difficulty == Difficulty.EXPERT) earned += "expert_win"
            if (s.punchesThrown.values.sum() >= 100) earned += "hundred_punches"
        }
        for (l in 0..4) if (Career.isLeagueCleared(p.career, l)) earned += "league_$l"
        val best = maxOf(p.arcade.bestScore, ctx.arcadeRun?.score ?: 0)
        if (best >= 10_000) earned += "arcade_10k"
        if (best >= 50_000) earned += "arcade_50k"
        if (maxOf(p.arcade.bestStreak, ctx.arcadeRun?.wins ?: 0) >= 5) earned += "arcade_streak_5"
        if (ctx.drill != null || p.training.values.any { it.sessions > 0 }) earned += "training_first"
        val done = p.training.filterValues { it.sessions > 0 }.keys + listOfNotNull(ctx.drill?.drillId)
        if (Drills.all.all { it.id in done }) earned += "training_all"
        return earned - p.achievements
    }
}

data class ProfileUpdate(
    val profile: PlayerProfile,
    val career: CareerResult? = null,
    val newAchievements: List<Achievement> = emptyList(),
    val newCosmetics: List<CosmeticItem> = emptyList(),
)

/** One-stop progression updates for :app (pure functions; persist the returned profile). */
object Progression {
    fun recordFight(profile: PlayerProfile, record: FightRecord, nowMs: Long = 0): ProfileUpdate {
        var p = profile
        val s = record.stats
        val lt = p.lifetime
        p = p.copy(lastPlayedMs = nowMs, lifetime = lt.copy(
            fights = lt.fights + 1,
            wins = lt.wins + if (record.outcome.playerWon) 1 else 0,
            losses = lt.losses + if (record.outcome.opponentWon) 1 else 0,
            draws = lt.draws + if (record.outcome == FightOutcome.DRAW) 1 else 0,
            knockouts = lt.knockouts + if (record.outcome == FightOutcome.PLAYER_KO) 1 else 0,
            punchesThrown = lt.punchesThrown + s.punchesThrown.values.sum(),
            punchesLanded = lt.punchesLanded + s.punchesLanded.values.sum(),
            attacksDodged = lt.attacksDodged + s.attacksDodged,
            attacksBlocked = lt.attacksBlocked + s.attacksBlocked,
            knockdownsScored = lt.knockdownsScored + s.knockdownsScored,
            bestCombo = maxOf(lt.bestCombo, s.maxCombo),
            totalFightMs = lt.totalFightMs + s.fightDurationMs,
        ))
        var careerResult: CareerResult? = null
        if (record.mode == GameMode.CAREER) {
            careerResult = Career.recordFight(p.career, record.opponentId, record.outcome)
            p = p.copy(career = careerResult.state)
        }
        return finish(profile, p, AchievementContext(p, fight = record), careerResult)
    }

    fun recordArcadeRun(profile: PlayerProfile, run: ArcadeRunSummary, nowMs: Long = 0): ProfileUpdate {
        val p = profile.copy(arcade = ArcadeScores.submit(profile.arcade, run, nowMs), lastPlayedMs = nowMs)
        return finish(profile, p, AchievementContext(p, arcadeRun = run), null)
    }

    fun recordDrill(profile: PlayerProfile, result: DrillResult, nowMs: Long = 0): ProfileUpdate {
        val rec = Training.record(profile.training[result.drillId], result)
        val p = profile.copy(training = profile.training + (result.drillId to rec), lastPlayedMs = nowMs)
        return finish(profile, p, AchievementContext(p, drill = result), null)
    }

    private fun finish(before: PlayerProfile, updated: PlayerProfile, ctx: AchievementContext, career: CareerResult?): ProfileUpdate {
        val newAch = Achievements.evaluate(ctx)
        var p = updated.copy(achievements = updated.achievements + newAch)
        val cos = Cosmetics.unlockedIds(p)
        val newCos = cos - before.unlockedCosmetics
        p = p.copy(unlockedCosmetics = cos)
        return ProfileUpdate(p, career, newAch.mapNotNull { Achievements.byId(it) }, newCos.mapNotNull { Cosmetics.byId(it) })
    }
}
