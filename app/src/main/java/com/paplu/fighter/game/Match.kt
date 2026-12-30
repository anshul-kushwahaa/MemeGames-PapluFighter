package com.paplu.fighter.game

import kotlin.math.abs
import kotlin.random.Random

const val ARENA_WIDTH = 1280f
const val TICKS_PER_SECOND = 60
const val BLAST_COST = 50f

private const val GRAVITY = 0.9f
private const val JUMP_VELOCITY = 18f
private const val WALL = 50f

enum class Phase { INTRO, FIGHTING, OVER }

enum class Event { SWING, HIT, HEAVY_HIT, BLOCK, BLAST, KO, WIN }

class Projectile(var x: Float, val y: Float, val dir: Int, val owner: Fighter, val damage: Float) {
    val speed = 11f
}

/** Where a hit landed, for spark effects. */
class Impact(val x: Float, val y: Float, val blocked: Boolean) {
    var age = 0
}

class Match(val level: LevelConfig, random: Random = Random.Default) {
    val player = Fighter(x = 340f, facing = 1, maxHp = 100f, speed = 5.2f, power = 1f)
    val enemy = Fighter(
        x = ARENA_WIDTH - 340f,
        facing = -1,
        maxHp = level.hp,
        speed = level.speed,
        power = level.power,
        size = level.size,
        weapon = level.weapon,
        armor = level.armor,
    )
    private val ai = Ai(level, random)

    val projectiles = mutableListOf<Projectile>()
    val impacts = mutableListOf<Impact>()

    /** Sounds to play; the UI drains this every tick. */
    val events = mutableListOf<Event>()

    var phase = Phase.INTRO
        private set
    var phaseTime = 0
        private set
    var ticksLeft = 90 * TICKS_PER_SECOND
        private set
    var playerWon = false
        private set
    var hitStop = 0
        private set

    val stars: Int
        get() {
            val left = player.hp / player.maxHp
            return when {
                !playerWon -> 0
                left > 0.66f -> 3
                left > 0.33f -> 2
                else -> 1
            }
        }

    fun update(input: Input) {
        if (hitStop > 0) {
            // Freeze briefly on impact, but remember presses made during the freeze.
            hitStop--
            bufferCombo(player, input)
            return
        }
        phaseTime++
        impacts.forEach { it.age++ }
        impacts.removeAll { it.age > 12 }

        when (phase) {
            Phase.INTRO -> if (phaseTime >= 90) setPhase(Phase.FIGHTING)
            Phase.FIGHTING -> {
                control(player, enemy, input)
                control(enemy, player, ai.think(this))
                if (--ticksLeft <= 0) {
                    finish(player.hp / player.maxHp > enemy.hp / enemy.maxHp)
                }
            }
            Phase.OVER -> Unit
        }

        physics(player)
        physics(enemy)
        separate()
        if (phase == Phase.FIGHTING) {
            attack(player, enemy)
            attack(enemy, player)
            moveProjectiles()
            if (player.hp <= 0f || enemy.hp <= 0f) finish(player.hp > 0f)
        }
        player.tickState()
        enemy.tickState()
    }

    private fun setPhase(next: Phase) {
        phase = next
        phaseTime = 0
    }

    private fun finish(won: Boolean) {
        playerWon = won
        setPhase(Phase.OVER)
        projectiles.clear()
        val winner = if (won) player else enemy
        val loser = if (won) enemy else player
        loser.enter(State.KO)
        loser.vy = 9f
        loser.vx = -loser.facing * 5f
        winner.enter(State.WIN)
        winner.vx = 0f
        events += Event.KO
        if (won) events += Event.WIN
    }

    private fun bufferCombo(f: Fighter, input: Input) {
        if (f.state != State.ATTACK) return
        if (input.punch) {
            when (f.move) {
                Move.JAB -> f.queue(Move.CROSS)
                Move.CROSS -> f.queue(Move.UPPERCUT)
                Move.KICK -> f.queue(Move.JAB)
                else -> Unit
            }
        } else if (input.kick && (f.move == Move.JAB || f.move == Move.CROSS)) {
            f.queue(Move.KICK)
        }
    }

    private fun control(f: Fighter, other: Fighter, input: Input) {
        if (f.state == State.JUMP) {
            if (input.punch || input.kick) f.startMove(Move.AIR_KICK)
            return
        }
        bufferCombo(f, input)
        if (!f.canAct) return

        f.facing = if (other.x >= f.x) 1 else -1
        val direction = (if (input.right) 1 else 0) - (if (input.left) 1 else 0)
        when {
            input.teleport -> {
                // Appear behind the opponent, or in front if they are against the wall.
                var target = other.x + f.facing * 130f
                if (target < WALL || target > ARENA_WIDTH - WALL) target = other.x - f.facing * 130f
                f.x = target.coerceIn(WALL, ARENA_WIDTH - WALL)
                f.facing = if (other.x >= f.x) 1 else -1
                f.enter(State.IDLE)
            }
            input.blast && f.energy >= BLAST_COST -> {
                f.energy -= BLAST_COST
                f.startMove(Move.BLAST)
            }
            input.slam -> attackWith(f, Move.SLAM)
            input.punch -> attackWith(f, Move.JAB)
            input.kick -> attackWith(f, Move.KICK)
            input.jump -> {
                f.vy = JUMP_VELOCITY
                f.y = 0.1f
                f.vx = direction * f.speed * 1.15f
                f.enter(State.JUMP)
            }
            input.block -> {
                f.vx = 0f
                if (f.state != State.BLOCK) f.enter(State.BLOCK)
            }
            direction != 0 -> {
                // Walking backwards is a little slower.
                f.vx = direction * f.speed * if (direction == f.facing) 1f else 0.75f
                if (f.state != State.WALK) f.enter(State.WALK)
            }
            else -> {
                f.vx = 0f
                if (f.state != State.IDLE) f.enter(State.IDLE)
            }
        }
    }

    private fun attackWith(f: Fighter, move: Move) {
        f.startMove(move)
        events += Event.SWING
    }

    private fun physics(f: Fighter) {
        f.x += f.vx
        if (!f.grounded || f.vy > 0f) {
            f.y += f.vy
            f.vy -= GRAVITY
            if (f.y <= 0f) {
                f.y = 0f
                f.vy = 0f
                f.vx = 0f
                if (f.state == State.JUMP || f.move == Move.AIR_KICK) f.enter(State.IDLE)
            }
        } else if (f.state != State.WALK) {
            f.vx *= 0.82f
        }
        f.x = f.x.coerceIn(WALL, ARENA_WIDTH - WALL)
    }

    /** Keeps the two bodies from overlapping. */
    private fun separate() {
        val a = player
        val b = enemy
        if (a.invulnerable || b.invulnerable) return
        if (abs(a.y - b.y) > 120f) return
        val minimum = a.halfWidth + b.halfWidth
        val gap = b.x - a.x
        if (abs(gap) >= minimum) return
        val side = if (gap >= 0f) 1f else -1f
        val push = (minimum - abs(gap)) / 2f
        a.x = (a.x - side * push).coerceIn(WALL, ARENA_WIDTH - WALL)
        b.x = (b.x + side * push).coerceIn(WALL, ARENA_WIDTH - WALL)
    }

    private fun attack(attacker: Fighter, target: Fighter) {
        val move = attacker.move ?: return
        val t = attacker.stateTime
        if (attacker.state != State.ATTACK || t < move.startup || t >= move.startup + move.active) return

        if (move == Move.BLAST) {
            if (!attacker.hitDone) {
                attacker.hitDone = true
                projectiles += Projectile(
                    x = attacker.x + attacker.facing * 70f * attacker.size,
                    y = attacker.y + 130f * attacker.size,
                    dir = attacker.facing,
                    owner = attacker,
                    damage = move.damage * attacker.power,
                )
                events += Event.BLAST
            }
            return
        }
        if (attacker.hitDone || target.invulnerable) return

        val ahead = (target.x - attacker.x) * attacker.facing
        if (ahead < -20f || ahead > attacker.reach(move) + target.halfWidth) return
        val bottom = attacker.y + move.low * attacker.size
        val top = attacker.y + move.high * attacker.size
        if (top < target.y || bottom > target.y + target.height) return

        attacker.hitDone = true
        var damage = move.damage * attacker.power
        if (move.isPunch) damage *= attacker.weapon.damageScale
        val hitY = (bottom + top) / 2f
        hit(attacker, target, move, damage, attacker.facing, target.x - attacker.facing * target.halfWidth, hitY)
    }

    private fun moveProjectiles() {
        val iterator = projectiles.iterator()
        while (iterator.hasNext()) {
            val p = iterator.next()
            p.x += p.dir * p.speed
            val target = if (p.owner === player) enemy else player
            val touching = abs(p.x - target.x) < target.halfWidth + 22f &&
                p.y >= target.y && p.y <= target.y + target.height
            if (touching && !target.invulnerable) {
                hit(p.owner, target, Move.BLAST, p.damage, p.dir, p.x, p.y)
                iterator.remove()
            } else if (p.x < -60f || p.x > ARENA_WIDTH + 60f) {
                iterator.remove()
            }
        }
    }

    private fun hit(
        attacker: Fighter,
        target: Fighter,
        move: Move,
        damage: Float,
        direction: Int,
        x: Float,
        y: Float,
    ) {
        val blocked = target.state == State.BLOCK && target.facing == -direction
        val dealt = if (blocked) damage * (if (move == Move.SLAM) 0.4f else 0.12f) else damage
        target.hp = (target.hp - dealt).coerceAtLeast(0f)
        // Blasts give no energy back to the thrower.
        if (move != Move.BLAST) attacker.energy = (attacker.energy + dealt * 1.5f).coerceAtMost(100f)
        target.energy = (target.energy + dealt * 0.9f).coerceAtMost(100f)
        impacts += Impact(x, y, blocked)

        if (blocked) {
            target.vx = direction * move.knockback * 0.5f
            events += Event.BLOCK
            return
        }
        target.flash = 6
        val heavy = move.knockdown || move == Move.BLAST || move == Move.KICK || move == Move.AIR_KICK
        events += if (heavy) Event.HEAVY_HIT else Event.HIT
        hitStop = if (heavy) 6 else 3

        val light = move == Move.JAB || move == Move.CROSS
        if (target.armor && light) return

        target.vx = direction * move.knockback
        if (move.knockdown || !target.grounded) {
            target.enter(State.DOWN)
            target.vy = 9f
            target.y = target.y.coerceAtLeast(0.1f)
        } else {
            target.enter(State.HURT)
            target.stunTime = move.stun
        }
    }
}
