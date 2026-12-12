package com.agorevski.haymaker.render

import com.agorevski.haymaker.game.Telegraph
import com.agorevski.haymaker.motion.Hand

/**
 * On-screen dodge suggestion for a telegraphed attack (terse, readable at 3 m). Sides: the
 * opponent faces the player, so his LEFT hand comes from screen-right; slipping away from it means
 * moving to the player's own left, which is screen-left (the player is seen from behind).
 */
object TelegraphHints {
    /** Wind-up progress after which the attack is about to land. */
    const val LATE = 0.6f

    fun isLate(t: Telegraph): Boolean = t.progress > LATE

    /** Callout headline; signature attacks are named as such, not only coloured differently. */
    fun calloutTitle(t: Telegraph): String = (if (t.isSignature) "SPECIAL " else "") + t.attackName.uppercase()

    /** Text stage so urgency never relies on colour alone. */
    fun stageLabel(t: Telegraph): String = if (isLate(t)) "NOW!" else "WIND-UP"

    /** Screen side (+1 right, -1 left) the attack comes from; null = both/centre. */
    fun incomingScreenSide(t: Telegraph): Int? = when (t.side) { Hand.LEFT -> 1; Hand.RIGHT -> -1; null -> null }

    fun dodgeHint(t: Telegraph): String? {
        val n = t.attackName.lowercase()
        return when {
            "sweep" in n || (t.side == null && !t.low) -> "DUCK!"
            "upper" in n -> if (t.side == Hand.LEFT) "<< SLIP" else if (t.side == Hand.RIGHT) "SLIP >>" else "SLIP!"
            t.side == Hand.LEFT -> if (t.low) "<< SLIP / LOW GUARD" else "<< SLIP"
            t.side == Hand.RIGHT -> if (t.low) "SLIP >> / LOW GUARD" else "SLIP >>"
            t.low -> "LOW GUARD!"
            else -> null
        }
    }
}
