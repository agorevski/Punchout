package com.agorevski.haymaker.fight

import com.agorevski.haymaker.game.FightConfig
import com.agorevski.haymaker.game.FightOutcome
import com.agorevski.haymaker.game.FightStats

/**
 * SHARED handoff between menu screens (career/arcade/training/exhibition) and the fight screen.
 * Menus set [pending] then navigate to Screen.Fight. The fight screen consumes it, runs the fight,
 * stores [lastResult], records progression (career/exhibition origins only), then replaces itself with
 * Screen.FightResult, whose Continue pops back to the originating screen (which may read [lastResult]).
 * Quitting from the pause menu stores an ABANDONED result and pops straight back to the origin.
 */
data class FightRequest(
    val config: FightConfig,
    /** Free-form origin tag, e.g. "career", "arcade", "training", "exhibition". */
    val origin: String,
    /** Arcade run index / career slot etc. for the originating mode. */
    val meta: Map<String, String> = emptyMap(),
)

data class FightResult(
    val request: FightRequest,
    val outcome: FightOutcome,
    val stats: FightStats,
    /** Human-readable unlocks (achievements/cosmetics) earned by this fight. */
    val unlocks: List<String> = emptyList(),
    /** True if the fight had tracking pauses (the result screen notes it). */
    val trackingAffected: Boolean = false,
    /** Career progression outcome (career fights recorded by the fight screen), else null. */
    val careerResult: com.agorevski.haymaker.game.CareerResult? = null,
)

object FightHandoff {
    @Volatile var pending: FightRequest? = null
    @Volatile var lastResult: FightResult? = null
}
