package com.agorevski.haymaker.fight

import com.agorevski.haymaker.game.FightConfig
import com.agorevski.haymaker.game.FightOutcome
import com.agorevski.haymaker.game.FightStats

/**
 * SHARED handoff between menu screens (career/arcade/training/exhibition) and the fight screen.
 * Menus set [pending] then navigate to Screen.Fight. The fight screen consumes it, runs the fight,
 * stores [lastResult], records progression, then navigates to Screen.FightResult. The result screen
 * calls [FightRequest.onFinished] to let the originating mode decide where to go next.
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
)

object FightHandoff {
    @Volatile var pending: FightRequest? = null
    @Volatile var lastResult: FightResult? = null
}
