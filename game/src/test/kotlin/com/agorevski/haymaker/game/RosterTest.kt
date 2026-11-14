package com.agorevski.haymaker.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RosterTest {
    private val entries = OpponentRoster.entries

    @Test fun atLeastTwentyOriginalOpponentsWithUniqueNames() {
        assertTrue(entries.size >= 20)
        assertEquals(entries.size, Game.roster.size)
        assertEquals(entries.size, entries.map { it.profile.id }.toSet().size)
        assertEquals(entries.size, entries.map { it.profile.name }.toSet().size)
        assertEquals(entries.size, entries.map { it.profile.nickname }.toSet().size)
        assertEquals(entries.size, entries.map { it.profile.signatureMove }.toSet().size)
    }

    @Test fun everyProfileIsComplete() {
        for (e in entries) {
            val p = e.profile
            val label = p.id
            listOf(p.name, p.nickname, p.hometown, p.bio, p.style, p.introLine, p.victoryLine, p.defeatLine, p.signatureMove, p.vulnerabilityHint)
                .forEach { assertTrue("$label has blank text", it.isNotBlank()) }
            assertTrue("$label taunts", p.taunts.size >= 3 && p.taunts.toSet().size == p.taunts.size)
            assertTrue("$label rating", p.difficultyRating in 1..10)
            assertTrue("$label league", p.league in OpponentRoster.leagues.indices)
            assertEquals(p.id, e.behavior.id)
            assertTrue("$label signature attack named after signatureMove",
                e.behavior.attacks.any { it.signature && it.name == p.signatureMove })
        }
    }

    @Test fun behaviorsAreValidAndMeaningfullyDistinct() {
        for (e in entries) assertEquals(e.profile.id, emptyList<String>(), e.behavior.validate())
        val prints = entries.map { OpponentRoster.fingerprint(it.behavior) }
        assertEquals("combat logic fingerprints must be unique", prints.size, prints.toSet().size)
        // Not just the same moveset with different numbers: attack-shape + gimmick/defense combos differ.
        val shapes = entries.map { e -> e.behavior.attacks.map { "${it.kind}${it.side}${it.low}" }.sorted() to e.behavior.gimmicks to e.behavior.defense.copy(blockGuarded = 0f, blockUnguarded = 0f, dodge = 0f) }
        assertEquals(shapes.size, shapes.toSet().size)
        assertTrue("several distinct gimmicks used", entries.flatMap { it.behavior.gimmicks }.toSet().size >= 7)
        assertTrue(entries.any { it.behavior.defense.shellInNeutral })
        assertTrue(entries.any { it.behavior.defense.stanceSwitchMs > 0 })
        assertTrue(entries.any { it.behavior.defense.counterPatternId != null })
        assertTrue(entries.any { e -> e.behavior.patterns.any { it.rounds != 1..99 } })
    }

    @Test fun looksAreVisuallyVariedNotRecolors() {
        val looks = entries.map { it.profile.look }
        assertEquals(looks.size, looks.toSet().size)
        val shapes = looks.map { Triple(it.body, it.hair, it.accessory) to it.facialHair }
        assertTrue("silhouette combos mostly unique", shapes.toSet().size >= entries.size - 1)
        assertTrue(looks.map { it.body }.toSet().size == com.agorevski.haymaker.pixelart.BodyType.entries.size)
        assertTrue(looks.map { it.hair }.toSet().size >= 8)
        assertTrue(looks.map { it.accessory }.toSet().size >= 10)
        assertEquals(entries.size, looks.map { it.signature }.toSet().size)
    }

    @Test fun leaguesAndBossesStructure() {
        assertTrue(OpponentRoster.leagues.size >= 4)
        OpponentRoster.leagues.forEach { l -> assertTrue(OpponentRoster.inLeague(l.index).isNotEmpty()) }
        val ratings = entries.map { it.profile.league }
        assertEquals(ratings.sorted(), ratings)
        val last = entries.last().profile
        assertTrue(last.isBoss)
        assertEquals(10, last.difficultyRating)
        OpponentRoster.leagues.forEach { l -> assertTrue(OpponentRoster.inLeague(l.index).last().isBoss) }
        assertFalse(entries.first().profile.isBoss)
        assertEquals(0, entries.first().profile.league)
        assertTrue(entries.first().profile.difficultyRating <= entries.last().profile.difficultyRating)
    }

    @Test fun archetypesAreCosmeticAndVaried() {
        val a = Game.archetypes
        assertTrue(a.size >= 5)
        assertEquals(a.size, a.map { it.id }.toSet().size)
        assertEquals(a.size, a.map { it.look }.toSet().size)
    }

    @Test fun unknownProfileGetsGenericBehavior() {
        val p = entries.first().profile.copy(id = "custom", difficultyRating = 5)
        val b = OpponentRoster.behaviorFor(p)
        assertEquals(emptyList<String>(), b.validate())
        Game.createFight(TestFights.config(opponent = p)) // does not throw
    }
}
