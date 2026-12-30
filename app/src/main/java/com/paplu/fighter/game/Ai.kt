package com.paplu.fighter.game

import kotlin.math.abs
import kotlin.random.Random

/** Computer opponent. It presses the same [Input] buttons a player would. */
class Ai(private val level: LevelConfig, private val random: Random) {
    private var cooldown = 30
    private var held = Input()
    private var blockTicks = 0
    private var seenAttack = false
    private var teleportWait = 240
    private var slamWait = 200
    private var blastWait = 180
    private var comboRolled = false

    fun think(match: Match): Input {
        val me = match.enemy
        val foe = match.player
        val distance = abs(foe.x - me.x)
        val toward = if (foe.x > me.x) 1 else -1

        if (teleportWait > 0) teleportWait--
        if (slamWait > 0) slamWait--
        if (blastWait > 0) blastWait--

        // Follow up a punch that connected.
        if (me.state == State.ATTACK) {
            val move = me.move
            if (me.hitDone && !comboRolled && move != null && move.isPunch) {
                comboRolled = true
                if (random.nextFloat() < level.comboChance) return Input(punch = true)
            }
            if (!me.hitDone) comboRolled = false
            return Input()
        }

        // Decide once per incoming attack whether to block it.
        val incomingShot = match.projectiles.any {
            it.owner === foe && abs(it.x - me.x) < 260f && (me.x - it.x) * it.dir > 0f
        }
        val foeSwinging = foe.state == State.ATTACK && distance < 200f
        if (foeSwinging || incomingShot) {
            if (!seenAttack) {
                seenAttack = true
                if (random.nextFloat() < level.blockChance) blockTicks = 28
            }
        } else {
            seenAttack = false
        }
        if (blockTicks > 0) {
            blockTicks--
            return Input(block = true)
        }

        if (--cooldown > 0) return held
        cooldown = level.reaction + random.nextInt(8)
        held = Input()

        if (level.canTeleport && teleportWait == 0 && distance > 280f) {
            teleportWait = 300
            cooldown = 6
            return Input(teleport = true)
        }
        if (level.canBlast && blastWait == 0 && distance > 300f) {
            blastWait = 220
            // Enemy blasts run on a timer rather than on the energy meter.
            me.energy = BLAST_COST
            return Input(blast = true)
        }
        if (foe.invulnerable) {
            // Give a knocked-down player room to get up.
            if (distance < 200f) held = walk(-toward)
            return held
        }

        val range = me.reach(Move.JAB) + foe.halfWidth - 10f
        val roll = random.nextFloat()
        if (distance > range) {
            if (distance < 320f && roll < level.aggression * 0.2f) {
                return walk(toward).copy(jump = true)
            }
            if (roll < 0.35f + level.aggression * 0.65f) held = walk(toward)
            return held
        }

        if (roll < level.aggression) {
            if (level.canSlam && slamWait == 0) {
                slamWait = 280
                return Input(slam = true)
            }
            return if (random.nextFloat() < 0.6f) Input(punch = true) else Input(kick = true)
        }
        if (roll > 0.85f) held = walk(-toward)
        return held
    }

    private fun walk(direction: Int) = Input(left = direction < 0, right = direction > 0)
}
