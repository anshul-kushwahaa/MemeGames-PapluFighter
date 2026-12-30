package com.paplu.fighter.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class MatchTest {
    private fun started(level: Int): Match {
        val match = Match(Levels.get(level), Random(1))
        while (match.phase == Phase.INTRO) match.update(Input())
        return match
    }

    /**
     * A stand-in for a decent human: walks in, punches in combos, sometimes kicks,
     * blocks some swings and blasts from range.
     */
    private fun botWins(level: Int, seed: Int): Boolean {
        val random = Random(seed)
        val match = Match(Levels.get(level), Random(seed * 31 + level))
        var blocking = 0
        var decidedBlock = false
        var ticks = 0
        while (match.phase != Phase.OVER && ticks++ < 8000) {
            val me = match.player
            val foe = match.enemy
            val distance = abs(foe.x - me.x)
            val swinging = foe.state == State.ATTACK && distance < 200f
            val shot = match.projectiles.any { it.owner === foe && abs(it.x - me.x) < 200f }
            if ((swinging || shot) && !decidedBlock) {
                decidedBlock = true
                if (random.nextFloat() < 0.5f) blocking = 25
            }
            if (!swinging && !shot) decidedBlock = false

            val tap = ticks % 9 == 0
            val input = when {
                blocking > 0 && me.state != State.ATTACK -> {
                    blocking--
                    Input(block = true)
                }
                me.energy >= BLAST_COST && distance > 260f -> Input(blast = true)
                distance > me.reach(Move.JAB) + foe.halfWidth - 15f ->
                    Input(left = foe.x < me.x, right = foe.x > me.x)
                tap && random.nextFloat() < 0.75f -> Input(punch = true)
                tap -> Input(kick = true)
                else -> Input()
            }
            match.update(input)
        }
        return match.playerWon
    }

    @Test
    fun thereAreTwentyLevelsInFiveWorlds() {
        assertEquals((1..20).toList(), Levels.all.map { it.number })
        assertEquals(World.entries, Levels.all.map { it.world }.distinct())
        assertEquals(listOf(4, 8, 12, 16, 20), Levels.all.filter { it.boss }.map { it.number })
    }

    @Test
    fun punchThatConnectsDoesDamage() {
        val match = started(1)
        match.enemy.x = match.player.x + 90f
        match.update(Input(punch = true))
        repeat(12) { match.update(Input()) }
        assertTrue(match.enemy.hp < match.enemy.maxHp)
    }

    @Test
    fun walkingAwayAndIdleTimeKeepsFightersInsideTheArena() {
        val match = started(20)
        repeat(3000) {
            match.update(Input(left = true))
            for (f in listOf(match.player, match.enemy)) {
                assertTrue(f.x in 0f..ARENA_WIDTH)
                assertTrue(f.y >= 0f)
            }
        }
    }

    @Test
    fun standingStillLoses() {
        for (level in 1..20) {
            val match = started(level)
            var ticks = 0
            while (match.phase != Phase.OVER && ticks++ < 8000) match.update(Input())
            assertTrue("level $level", match.phase == Phase.OVER && !match.playerWon)
        }
    }

    @Test
    fun everyLevelCanBeWonAndLaterLevelsAreHarder() {
        val games = 60
        val rates = (1..20).map { level -> (1..games).count { botWins(level, it) } * 100 / games }
        rates.forEachIndexed { i, rate -> println("level ${i + 1}: bot wins $rate%") }
        rates.forEachIndexed { i, rate -> assertTrue("level ${i + 1} is unwinnable", rate > 0) }
        assertTrue("early levels too hard: $rates", rates.take(3).average() >= 80)
        assertTrue("late levels not harder: $rates", rates.takeLast(4).average() < rates.take(4).average() - 25)
    }
}
