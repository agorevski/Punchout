package com.agorevski.haymaker.ui.modes

import com.agorevski.haymaker.game.Career
import com.agorevski.haymaker.game.CareerState
import com.agorevski.haymaker.game.FightOutcome
import com.agorevski.haymaker.game.League
import com.agorevski.haymaker.game.OpponentProfile
import com.agorevski.haymaker.game.OpponentRoster
import com.agorevski.haymaker.game.StoryBeat
import com.agorevski.haymaker.game.playerWon

enum class SlotState { LOCKED, AVAILABLE, DEFEATED }

data class LadderSlot(val opponent: OpponentProfile, val state: SlotState, val losses: Int)

data class LeagueView(val league: League, val slots: List<LadderSlot>, val cleared: Boolean, val beltWon: Boolean) {
    val reachable: Boolean get() = slots.any { it.state != SlotState.LOCKED }
}

/** Snapshot of career facts taken right before a career fight, so the return can be interpreted. */
data class CareerFightMeta(val opponentId: String, val wasDefeated: Boolean, val leagueWasCleared: Boolean, val unlockedCount: Int) {
    fun toMap(): Map<String, String> = mapOf(
        "opponentId" to opponentId, "wasDefeated" to wasDefeated.toString(),
        "leagueWasCleared" to leagueWasCleared.toString(), "unlockedCount" to unlockedCount.toString(),
    )

    companion object {
        fun of(state: CareerState, opponentId: String) = CareerFightMeta(
            opponentId, opponentId in state.defeated, Career.isLeagueCleared(state, Career.leagueOf(opponentId)),
            Career.unlockedOpponents(state).size,
        )

        fun fromMap(m: Map<String, String>): CareerFightMeta? {
            val id = m["opponentId"] ?: return null
            return CareerFightMeta(id, m["wasDefeated"] == "true", m["leagueWasCleared"] == "true", m["unlockedCount"]?.toIntOrNull() ?: 0)
        }
    }
}

/** What the career map should celebrate after returning from a fight. */
data class CareerReturn(
    val won: Boolean,
    val firstWin: Boolean,
    val belt: String?,
    val beat: StoryBeat?,
    val newlyUnlocked: List<OpponentProfile>,
    val careerCompleted: Boolean,
)

/** Pure helpers for the career screen (ladder view, story beats, post-fight interpretation). */
object CareerFlow {
    fun ladder(state: CareerState): List<LeagueView> {
        val unlocked = Career.unlockedOpponents(state).map { it.id }.toSet()
        return OpponentRoster.leagues.map { lg ->
            val slots = OpponentRoster.inLeague(lg.index).map { p ->
                val st = when {
                    p.id in state.defeated -> SlotState.DEFEATED
                    p.id in unlocked -> SlotState.AVAILABLE
                    else -> SlotState.LOCKED
                }
                LadderSlot(p, st, state.lossesTo[p.id] ?: 0)
            }
            LeagueView(lg, slots, Career.isLeagueCleared(state, lg.index), lg.beltName in state.belts)
        }
    }

    /** League index the map should scroll to: the one holding the next challenger (or the last one). */
    fun focusLeague(state: CareerState): Int =
        Career.nextOpponent(state)?.league ?: OpponentRoster.leagues.lastIndex

    /** The opening story beat if unseen, else a league beat whose belt is owned but which was never shown. */
    fun pendingBeat(state: CareerState): StoryBeat? {
        Career.startBeat(state)?.let { return it }
        return Career.storyBeats.firstOrNull { b ->
            b.afterLeague >= 0 && b.id !in state.seenStoryBeats && Career.isLeagueCleared(state, b.afterLeague)
        }
    }

    fun interpretReturn(meta: CareerFightMeta, after: CareerState, outcome: FightOutcome): CareerReturn {
        val won = outcome.playerWon
        val league = Career.leagueOf(meta.opponentId)
        val clearedNow = league >= 0 && !meta.leagueWasCleared && Career.isLeagueCleared(after, league)
        val lg = OpponentRoster.leagues.getOrNull(league)
        val unlocked = Career.unlockedOpponents(after)
        return CareerReturn(
            won = won,
            firstWin = won && !meta.wasDefeated,
            belt = if (clearedNow) lg?.beltName else null,
            beat = if (clearedNow) Career.storyBeats.firstOrNull { it.afterLeague == league } else null,
            newlyUnlocked = if (unlocked.size > meta.unlockedCount) unlocked.drop(meta.unlockedCount).filter { it.id !in after.defeated } else emptyList(),
            careerCompleted = after.completed,
        )
    }

    /** "W-L-D (KO)" record line. */
    fun record(state: CareerState): String = "${state.wins}-${state.losses}-${state.draws}  KO ${state.knockouts}"
}
