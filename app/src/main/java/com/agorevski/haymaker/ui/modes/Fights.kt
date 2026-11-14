package com.agorevski.haymaker.ui.modes

import com.agorevski.haymaker.data.GameSettings
import com.agorevski.haymaker.fight.FightHandoff
import com.agorevski.haymaker.fight.FightRequest
import com.agorevski.haymaker.fight.FightResult
import com.agorevski.haymaker.game.Difficulty
import com.agorevski.haymaker.game.FightConfig
import com.agorevski.haymaker.game.GameMode
import com.agorevski.haymaker.game.OpponentProfile
import com.agorevski.haymaker.pixelart.BoxerLook
import com.agorevski.haymaker.ui.nav.Navigator
import com.agorevski.haymaker.ui.nav.Screen

object FightOrigins {
    const val CAREER = "career"
    const val ARCADE = "arcade"
    const val TRAINING = "training"
    const val EXHIBITION = "exhibition"
}

fun GameSettings.difficultyEnum(): Difficulty = Difficulty.entries.firstOrNull { it.name == difficulty } ?: Difficulty.NORMAL
fun GameSettings.roundLengthMs(): Long = roundLengthSec.coerceIn(30, 300) * 1000L

val Difficulty.blurb: String get() = when (this) {
    Difficulty.EASY -> "Long telegraphs, short combos, no feints. Learn the moves."
    Difficulty.NORMAL -> "The intended experience. Read the tells, punish the openings."
    Difficulty.HARD -> "Faster attacks, longer patterns, occasional feints."
    Difficulty.EXPERT -> "Tight windows, 6-hit strings, feints everywhere. Good luck."
}

object Fights {
    /** Builds a config with menu defaults: 3 rounds (career/sparring), settings round length. */
    fun config(opponent: OpponentProfile, look: BoxerLook, settings: GameSettings, mode: GameMode, rounds: Int = 3, difficulty: Difficulty = settings.difficultyEnum()) =
        FightConfig(opponent, look, difficulty, mode, rounds, settings.roundLengthMs(), System.nanoTime())

    fun launch(nav: Navigator, config: FightConfig, origin: String, meta: Map<String, String> = emptyMap()) {
        FightHandoff.lastResult = null
        FightHandoff.pending = FightRequest(config, origin, meta)
        nav.navigate(Screen.Fight)
    }

    /** Returns and clears the last fight result if it came from [origin]. */
    fun consumeResult(origin: String): FightResult? {
        val r = FightHandoff.lastResult ?: return null
        if (r.request.origin != origin) return null
        FightHandoff.lastResult = null
        return r
    }
}
