package com.agorevski.haymaker.game

/** ENTRY POINT (implemented by :game owner; stubs replaced). */
object Game {
    fun createFight(config: FightConfig): Fight = TODO("fight engine")
    /** 20+ original opponents in career order. */
    val roster: List<OpponentProfile> get() = TODO("roster")
    val archetypes: List<PlayerArchetype> get() = TODO("archetypes")
}
