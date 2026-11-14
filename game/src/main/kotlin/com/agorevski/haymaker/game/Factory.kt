package com.agorevski.haymaker.game

/** ENTRY POINT for the :game module. */
object Game {
    /** Creates a deterministic fight engine (behavior from the roster unless overridden in [config]). */
    fun createFight(config: FightConfig): Fight =
        FightEngine(config, config.behaviorOverride ?: OpponentRoster.behaviorFor(config.opponent))

    /** 20+ original opponents in career order. */
    val roster: List<OpponentProfile> get() = OpponentRoster.profiles
    val archetypes: List<PlayerArchetype> get() = PlayerArchetypes.all
}
