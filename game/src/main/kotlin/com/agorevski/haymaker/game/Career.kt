package com.agorevski.haymaker.game

/** Comedic interstitial shown between leagues. */
data class StoryBeat(val id: String, val afterLeague: Int, val title: String, val lines: List<String>)

data class CareerResult(
    val state: CareerState,
    val won: Boolean,
    val newlyUnlocked: List<OpponentProfile>,
    val leagueCleared: League?,
    val beltAwarded: String?,
    val storyBeat: StoryBeat?,
    val careerCompleted: Boolean,
    /** Flavor text for the result screen (rematch / rivalry). */
    val flavor: String?,
)

/** Pure career progression rules. Opponents unlock in roster order; leagues end with a title fight. */
object Career {
    val storyBeats: List<StoryBeat> = listOf(
        StoryBeat("start", -1, "A Legend Is (Probably Not) Born", listOf(
            "You walk into Rusty's Discount Gym with a dream and borrowed shoes.",
            "Rusty looks you up and down. \"You'll do. Mostly because nobody else signed up.\"",
            "Your first opponent delivers newspapers. This feels winnable.",
        )),
        StoryBeat("league_0", 0, "Tin Can Champion!", listOf(
            "You're handed the Tin Can Belt. It is, technically, a tin can.",
            "A promoter in a velvet tracksuit slides you a business card that just says \"FAME?\"",
            "The Regional Rumble awaits. Somewhere, a carnival magician is practising a fake punch.",
        )),
        StoryBeat("league_1", 1, "Brass and Sass", listOf(
            "The Brass Knuckle Belt is heavy, shiny, and immediately confiscated by airport security.",
            "Television calls. They'd like you to fight on prime time, between a cooking show and a cooking show.",
            "Your mom has started telling people you're 'in sports media'.",
        )),
        StoryBeat("league_2", 2, "National Treasure", listOf(
            "You're a household name now. Mostly in households that misspell it.",
            "A cereal company puts your face on a box. It's a box of decaf.",
            "The World Circuit sends a private jet. It's a regular jet. You're in seat 41E.",
        )),
        StoryBeat("league_3", 3, "Champion of the World (Mostly)", listOf(
            "The Platinum Planet Belt glitters. Several planets have issued statements of concern.",
            "A gold envelope arrives: the Legends League requests your presence.",
            "Inside, a note from Goliath Kingsley: \"Cute.\"",
        )),
        StoryBeat("league_4", 4, "Undisputed", listOf(
            "Goliath Kingsley is down. The crown rolls across the canvas and stops at your feet.",
            "The crowd chants your name. Rusty cries into a towel that he will not be washing.",
            "You are the Undisputed Haymaker. Arcade mode is still open, though. Just saying.",
        )),
    )

    /** Rivalry/flavor lines keyed by opponent id, shown before fights once relevant. */
    private val rivalries: Map<String, String> = mapOf(
        "biff_lowry" to "Biff 'reacted' to your fight with Gus on his stream. He gave it two thumbs down.",
        "lil_tank" to "Lil' Tank says you only beat the Professor because 'the math was rigged'.",
        "duke_fitzsmythe" to "The Duke has sent a formal letter asking you to forfeit 'for the sake of decorum'.",
        "mabel_brickhouse" to "Mabel knitted you a scarf. It says 'LOSER'. It's quite warm, though.",
        "nimbus_nakamura" to "The Weatherman forecasts a 0% chance of you winning. He's been wrong before. A lot.",
        "rex_royale" to "Rex Royale has already filmed your defeat for his next movie. You're played by a mannequin.",
        "goliath_kingsley" to "Goliath bought the arena, the broadcast rights, and your hotel. The minibar is empty.",
    )

    fun leagueOf(opponentId: String): Int = OpponentRoster.byId(opponentId)?.profile?.league ?: -1

    fun isLeagueCleared(state: CareerState, league: Int): Boolean {
        val ids = OpponentRoster.inLeague(league).map { it.id }
        return ids.isNotEmpty() && ids.all { it in state.defeated }
    }

    /** Opponents available to fight: everyone already beaten plus the next challenger in order. */
    fun unlockedOpponents(state: CareerState): List<OpponentProfile> {
        val out = mutableListOf<OpponentProfile>()
        for (p in OpponentRoster.profiles) {
            out += p
            if (p.id !in state.defeated) break
        }
        return out
    }

    fun nextOpponent(state: CareerState): OpponentProfile? = OpponentRoster.profiles.firstOrNull { it.id !in state.defeated }

    fun isUnlocked(state: CareerState, opponentId: String): Boolean = unlockedOpponents(state).any { it.id == opponentId }

    fun rivalryLine(state: CareerState, opponentId: String): String? {
        val p = OpponentRoster.byId(opponentId)?.profile ?: return null
        val losses = state.lossesTo[opponentId] ?: 0
        if (losses > 0) {
            return when {
                opponentId in state.defeated -> "Rematch with ${p.name}! You've already beaten them once. They've been training angrily."
                losses == 1 -> "Rematch! ${p.name} beat you last time and hasn't stopped talking about it."
                else -> "Rematch #$losses! ${p.name} is getting a little too comfortable. Time to change that."
            }
        }
        return rivalries[opponentId]
    }

    fun startBeat(state: CareerState): StoryBeat? = storyBeats.first().takeIf { it.id !in state.seenStoryBeats }

    fun markSeen(state: CareerState, beat: StoryBeat) = state.copy(seenStoryBeats = state.seenStoryBeats + beat.id)

    /** Applies a career fight result. Draws and losses never remove progress. */
    fun recordFight(state: CareerState, opponentId: String, outcome: FightOutcome): CareerResult {
        val opp = OpponentRoster.byId(opponentId)?.profile
        if (opp == null || !isUnlocked(state, opponentId) || outcome == FightOutcome.NONE || outcome == FightOutcome.ABANDONED) {
            return CareerResult(state, false, emptyList(), null, null, null, state.completed, null)
        }
        val won = outcome.playerWon
        var s = when {
            won -> state.copy(wins = state.wins + 1, knockouts = state.knockouts + if (outcome == FightOutcome.PLAYER_KO) 1 else 0)
            outcome == FightOutcome.DRAW -> state.copy(draws = state.draws + 1)
            else -> state.copy(losses = state.losses + 1, lossesTo = state.lossesTo + (opponentId to ((state.lossesTo[opponentId] ?: 0) + 1)))
        }
        val before = unlockedOpponents(state).map { it.id }.toSet()
        var leagueCleared: League? = null
        var belt: String? = null
        var beat: StoryBeat? = null
        var flavor: String? = null
        if (won) {
            val firstTime = opponentId !in s.defeated
            s = s.copy(defeated = s.defeated + opponentId)
            if (firstTime && isLeagueCleared(s, opp.league)) {
                val league = OpponentRoster.leagues[opp.league]
                leagueCleared = league
                belt = league.beltName
                s = s.copy(belts = s.belts + league.beltName, currentLeague = (opp.league + 1).coerceAtMost(OpponentRoster.leagues.lastIndex))
                beat = storyBeats.firstOrNull { it.afterLeague == opp.league }
                beat?.let { s = s.copy(seenStoryBeats = s.seenStoryBeats + it.id) }
            }
            flavor = if (firstTime) "\"${opp.defeatLine}\"" else "You beat ${opp.name} again. They'd like everyone to stop bringing it up."
        } else if (outcome == FightOutcome.DRAW) {
            flavor = "A draw! ${opp.name} demands a rematch. The crowd demands a refund."
        } else {
            flavor = "\"${opp.victoryLine}\" — Rusty says: \"${opp.vulnerabilityHint}\""
        }
        val completed = OpponentRoster.profiles.all { it.id in s.defeated }
        s = s.copy(completed = completed)
        val newly = unlockedOpponents(s).filter { it.id !in before }
        return CareerResult(s, won, newly, leagueCleared, belt, beat, completed, flavor)
    }
}
