package com.paplu.fighter.ui

/**
 * Joint angles in degrees. Limbs are measured from straight down and the torso
 * from straight up; positive values point the way the fighter faces.
 * "f" is the front limb, "b" the back limb.
 */
class Pose(
    val lean: Float,
    val fArm: Float, val fFore: Float,
    val bArm: Float, val bFore: Float,
    val fThigh: Float, val fShin: Float,
    val bThigh: Float, val bShin: Float,
    /** Rotation of the whole body, used when falling. */
    val spin: Float = 0f,
    /** Height off the ground, used by jumping moves in the menu. */
    val lift: Float = 0f,
) {
    fun mix(o: Pose, t: Float): Pose {
        fun m(a: Float, b: Float) = a + (b - a) * t
        return Pose(
            m(lean, o.lean), m(fArm, o.fArm), m(fFore, o.fFore), m(bArm, o.bArm), m(bFore, o.bFore),
            m(fThigh, o.fThigh), m(fShin, o.fShin), m(bThigh, o.bThigh), m(bShin, o.bShin),
            m(spin, o.spin), m(lift, o.lift),
        )
    }
}

object Poses {
    val GUARD = Pose(8f, 45f, 140f, 25f, 130f, 22f, 2f, -18f, -30f)
    val GUARD_BREATHE = Pose(11f, 49f, 140f, 29f, 130f, 26f, 0f, -20f, -34f)
    val BLOCK = Pose(-6f, 75f, 170f, 60f, 165f, 30f, -5f, -22f, -40f)
    val JUMP = Pose(10f, 70f, 130f, -20f, 40f, 75f, -20f, 20f, -75f)
    val HURT = Pose(-28f, -20f, 40f, -50f, -10f, 15f, -5f, -25f, -30f)
    val DOWN = Pose(-5f, 150f, 160f, 120f, 140f, 25f, 10f, -10f, -20f, spin = -90f)
    val WIN = Pose(0f, 165f, 180f, -30f, 40f, 15f, 0f, -15f, -5f)
    val JAB_BACK = Pose(5f, 20f, 150f, 25f, 130f, 22f, 2f, -18f, -30f)
    val JAB_OUT = Pose(18f, 92f, 92f, 20f, 140f, 32f, 2f, -24f, -30f)
    val CROSS_BACK = Pose(0f, 45f, 140f, -10f, 120f, 22f, 2f, -18f, -30f)
    val CROSS_OUT = Pose(24f, 30f, 150f, 92f, 92f, 36f, 0f, -30f, -36f)
    val UPPER_BACK = Pose(25f, 0f, 70f, 30f, 130f, 50f, -20f, -10f, -60f)
    val UPPER_OUT = Pose(-10f, 140f, 172f, -10f, 110f, 20f, 8f, -16f, -10f)
    val KICK_BACK = Pose(-8f, 45f, 140f, 25f, 130f, 80f, -30f, -5f, -10f)
    val KICK_OUT = Pose(-30f, 20f, 100f, 60f, 140f, 92f, 92f, -8f, -8f)
    val AIR_KICK_OUT = Pose(-15f, 40f, 120f, -40f, 30f, 72f, 72f, 30f, -80f)
    val SLAM_BACK = Pose(-22f, 190f, 215f, 175f, 200f, 35f, -10f, -25f, -40f)
    val SLAM_OUT = Pose(40f, 70f, 55f, 60f, 50f, 55f, -5f, -30f, -45f)
    val BLAST_BACK = Pose(-10f, -40f, 60f, -55f, 45f, 35f, -5f, -28f, -35f)
    val BLAST_OUT = Pose(20f, 88f, 95f, 78f, 92f, 40f, 0f, -30f, -36f)

    // Used only by the menu showcase.
    val NAMASTE = Pose(2f, 25f, 155f, 18f, 160f, 6f, 0f, -6f, 0f)
    val BOW = Pose(45f, 40f, 160f, 34f, 165f, 6f, 0f, -6f, 0f)
    val HORSE = Pose(0f, 90f, 90f, 40f, 150f, 62f, -4f, -62f, 4f)
    val HORSE_PUNCH = Pose(0f, 40f, 150f, 92f, 92f, 62f, -4f, -62f, 4f)
    val CRANE = Pose(-4f, 140f, 185f, -110f, -150f, 95f, -5f, -4f, 0f)
    val TIGER = Pose(28f, 80f, 120f, 50f, 110f, 68f, -10f, -40f, -55f)
    val HIGH_KICK = Pose(-38f, 20f, 100f, 70f, 140f, 135f, 135f, -6f, -6f)
    val SQUAT = Pose(30f, 90f, 90f, 80f, 85f, 85f, -40f, 75f, -48f)
    val STAND = Pose(0f, 8f, 12f, -8f, -4f, 7f, 0f, -7f, 0f)
    val ARMS_UP = Pose(-4f, 170f, 180f, 190f, 180f, 7f, 0f, -7f, 0f)
    val TOE_TOUCH = Pose(112f, 12f, 8f, 4f, 2f, 7f, 0f, -7f, 0f)
    val LUNGE = Pose(8f, 100f, 100f, -100f, -100f, 80f, 0f, -45f, -55f)
    val JUMP_UP = JUMP.mix(AIR_KICK_OUT, 0f).let {
        Pose(it.lean, it.fArm, it.fFore, it.bArm, it.bFore, it.fThigh, it.fShin, it.bThigh, it.bShin, lift = 70f)
    }
    val FLYING_KICK = Pose(-18f, 40f, 120f, -40f, 30f, 88f, 88f, 30f, -80f, lift = 100f)
}

/** One step of a routine: move into [pose] over [move] ticks, then hold it for [hold] ticks. */
private class Step(val pose: Pose, val move: Int, val hold: Int = 0)

class Routine private constructor(val title: String, private val steps: List<Step>) {
    val length = steps.sumOf { it.move + it.hold }

    fun poseAt(tick: Int): Pose {
        var left = tick
        var from = Poses.GUARD
        for (step in steps) {
            if (left < step.move) {
                val t = left.toFloat() / step.move
                return from.mix(step.pose, t * t * (3f - 2f * t))
            }
            left -= step.move
            if (left < step.hold) return step.pose
            left -= step.hold
            from = step.pose
        }
        return Poses.GUARD
    }

    companion object {
        val all: List<Routine> = with(Poses) {
            listOf(
                Routine(
                    "PUNCH KATA",
                    listOf(
                        Step(JAB_BACK, 12), Step(JAB_OUT, 7, 12), Step(CROSS_OUT, 9, 12), Step(JAB_OUT, 8, 6),
                        Step(UPPER_BACK, 14, 8), Step(UPPER_OUT, 8, 30), Step(HORSE, 20, 8),
                        Step(HORSE_PUNCH, 7, 10), Step(HORSE, 7), Step(HORSE_PUNCH, 7, 10), Step(GUARD, 22),
                    ),
                ),
                Routine(
                    "KICK DRILL",
                    listOf(
                        Step(KICK_BACK, 14), Step(KICK_OUT, 8, 22), Step(KICK_BACK, 10), Step(HIGH_KICK, 12, 28),
                        Step(GUARD, 18, 6), Step(SQUAT, 14), Step(JUMP_UP, 12), Step(FLYING_KICK, 10, 20),
                        Step(SQUAT, 14, 6), Step(GUARD, 18),
                    ),
                ),
                Routine(
                    "FIGHTING STANCES",
                    listOf(
                        Step(NAMASTE, 24, 36), Step(BOW, 24, 24), Step(NAMASTE, 22, 8), Step(HORSE, 26, 40),
                        Step(CRANE, 30, 55), Step(TIGER, 26, 45), Step(GUARD, 24),
                    ),
                ),
                Routine(
                    "WARM-UP EXERCISE",
                    listOf(
                        Step(STAND, 20), Step(SQUAT, 24, 8), Step(STAND, 22), Step(SQUAT, 24, 8), Step(STAND, 22),
                        Step(ARMS_UP, 22, 14), Step(TOE_TOUCH, 30, 24), Step(ARMS_UP, 30, 10),
                        Step(TOE_TOUCH, 30, 24), Step(STAND, 26), Step(LUNGE, 26, 36), Step(GUARD, 24),
                    ),
                ),
            )
        }
    }
}
