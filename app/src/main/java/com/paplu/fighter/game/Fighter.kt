package com.paplu.fighter.game

/**
 * An attack. Times are in ticks (60 per second), distances in world units.
 * [low] and [high] are the hit band measured up from the attacker's feet.
 */
enum class Move(
    val startup: Int,
    val active: Int,
    val recovery: Int,
    val damage: Float,
    val reach: Float,
    val low: Float,
    val high: Float,
    val knockback: Float,
    val stun: Int,
    val knockdown: Boolean = false,
) {
    JAB(5, 4, 8, 5f, 100f, 120f, 190f, 4f, 18),
    CROSS(6, 4, 10, 6f, 106f, 120f, 190f, 5f, 20),
    UPPERCUT(8, 5, 18, 10f, 100f, 100f, 240f, 9f, 24, knockdown = true),
    KICK(10, 5, 16, 9f, 126f, 50f, 160f, 11f, 22),
    AIR_KICK(5, 18, 6, 10f, 112f, -30f, 110f, 9f, 22),
    SLAM(30, 6, 32, 17f, 155f, 0f, 220f, 14f, 30, knockdown = true),
    BLAST(16, 2, 22, 15f, 0f, 90f, 170f, 10f, 26);

    val total: Int get() = startup + active + recovery
    val isPunch: Boolean get() = this == JAB || this == CROSS || this == UPPERCUT
}

enum class State { IDLE, WALK, JUMP, BLOCK, ATTACK, HURT, DOWN, KO, WIN }

/** Buttons for one tick. Attack flags are true only on the tick they are pressed. */
data class Input(
    val left: Boolean = false,
    val right: Boolean = false,
    val jump: Boolean = false,
    val block: Boolean = false,
    val punch: Boolean = false,
    val kick: Boolean = false,
    val blast: Boolean = false,
    val slam: Boolean = false,
    val teleport: Boolean = false,
)

class Fighter(
    var x: Float,
    var facing: Int,
    val maxHp: Float,
    val speed: Float,
    val power: Float,
    val size: Float = 1f,
    val weapon: Weapon = Weapon.NONE,
    val armor: Boolean = false,
) {
    /** Height of the feet above the floor. */
    var y = 0f
    var vx = 0f
    var vy = 0f
    var hp = maxHp
    var energy = 0f
    var state = State.IDLE
        private set
    var stateTime = 0
        private set
    var move: Move? = null
        private set
    var hitDone = false
    var stunTime = 0
    /** Ticks left of the white "just got hit" flash. */
    var flash = 0

    private var queued: Move? = null
    private var queuedTime = 0

    val grounded: Boolean get() = y <= 0f
    val halfWidth: Float get() = 30f * size
    val height: Float get() = 215f * size
    val canAct: Boolean get() = state == State.IDLE || state == State.WALK || state == State.BLOCK
    val invulnerable: Boolean get() = state == State.DOWN || state == State.KO

    fun reach(m: Move): Float = m.reach * size + if (m.isPunch) weapon.extraReach else 0f

    fun enter(next: State) {
        state = next
        stateTime = 0
        if (next != State.ATTACK) {
            move = null
            queued = null
        }
    }

    fun startMove(m: Move) {
        enter(State.ATTACK)
        move = m
        hitDone = false
        queued = null
        if (grounded) vx = 0f
    }

    /** Remember a follow-up press so combos do not need frame-perfect timing. */
    fun queue(m: Move) {
        queued = m
        queuedTime = stateTime
    }

    /** Advances timers and finishes states that have run out. */
    fun tickState() {
        stateTime++
        if (flash > 0) flash--
        val m = move
        when (state) {
            State.ATTACK -> if (m != null) {
                val next = queued
                if (next != null && stateTime >= m.startup + m.active && stateTime - queuedTime < 16) {
                    startMove(next)
                } else if (stateTime >= m.total) {
                    enter(if (grounded) State.IDLE else State.JUMP)
                }
            }
            State.HURT -> if (stateTime >= stunTime) enter(if (grounded) State.IDLE else State.JUMP)
            State.DOWN -> if (stateTime >= 55 && grounded) enter(State.IDLE)
            else -> Unit
        }
    }
}
