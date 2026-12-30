package com.paplu.fighter.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.paplu.fighter.game.Fighter
import com.paplu.fighter.game.Move
import com.paplu.fighter.game.State
import com.paplu.fighter.game.Weapon
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Joint angles in degrees. Limbs are measured from straight down and the torso
 * from straight up; positive values point the way the fighter faces.
 * "f" is the front limb, "b" the back limb.
 */
private class Pose(
    val lean: Float,
    val fArm: Float, val fFore: Float,
    val bArm: Float, val bFore: Float,
    val fThigh: Float, val fShin: Float,
    val bThigh: Float, val bShin: Float,
    /** Rotation of the whole body, used when falling. */
    val spin: Float = 0f,
) {
    fun mix(o: Pose, t: Float): Pose {
        fun m(a: Float, b: Float) = a + (b - a) * t
        return Pose(
            m(lean, o.lean), m(fArm, o.fArm), m(fFore, o.fFore), m(bArm, o.bArm), m(bFore, o.bFore),
            m(fThigh, o.fThigh), m(fShin, o.fShin), m(bThigh, o.bThigh), m(bShin, o.bShin), m(spin, o.spin),
        )
    }
}

private val GUARD = Pose(8f, 45f, 140f, 25f, 130f, 22f, 2f, -18f, -30f)
private val BLOCK = Pose(-6f, 75f, 170f, 60f, 165f, 30f, -5f, -22f, -40f)
private val JUMP = Pose(10f, 70f, 130f, -20f, 40f, 75f, -20f, 20f, -75f)
private val HURT = Pose(-28f, -20f, 40f, -50f, -10f, 15f, -5f, -25f, -30f)
private val DOWN = Pose(-5f, 150f, 160f, 120f, 140f, 25f, 10f, -10f, -20f, spin = -90f)
private val WIN = Pose(0f, 165f, 180f, -30f, 40f, 15f, 0f, -15f, -5f)
private val JAB_BACK = Pose(5f, 20f, 150f, 25f, 130f, 22f, 2f, -18f, -30f)
private val JAB_OUT = Pose(18f, 92f, 92f, 20f, 140f, 32f, 2f, -24f, -30f)
private val CROSS_BACK = Pose(0f, 45f, 140f, -10f, 120f, 22f, 2f, -18f, -30f)
private val CROSS_OUT = Pose(24f, 30f, 150f, 92f, 92f, 36f, 0f, -30f, -36f)
private val UPPER_BACK = Pose(25f, 0f, 70f, 30f, 130f, 50f, -20f, -10f, -60f)
private val UPPER_OUT = Pose(-10f, 140f, 172f, -10f, 110f, 20f, 8f, -16f, -10f)
private val KICK_BACK = Pose(-8f, 45f, 140f, 25f, 130f, 80f, -30f, -5f, -10f)
private val KICK_OUT = Pose(-30f, 20f, 100f, 60f, 140f, 92f, 92f, -8f, -8f)
private val AIR_KICK_OUT = Pose(-15f, 40f, 120f, -40f, 30f, 72f, 72f, 30f, -80f)
private val SLAM_BACK = Pose(-22f, 190f, 215f, 175f, 200f, 35f, -10f, -25f, -40f)
private val SLAM_OUT = Pose(40f, 70f, 55f, 60f, 50f, 55f, -5f, -30f, -45f)
private val BLAST_BACK = Pose(-10f, -40f, 60f, -55f, 45f, 35f, -5f, -28f, -35f)
private val BLAST_OUT = Pose(20f, 88f, 95f, 78f, 92f, 40f, 0f, -30f, -36f)

private const val HEAD = 21f
private const val TORSO = 68f
private const val UPPER_ARM = 40f
private const val FORE_ARM = 40f
private const val THIGH = 54f
private const val SHIN = 54f

/** Draws one fighter, smoothing between poses from frame to frame. */
class StickmanRenderer(private val color: Int, private val boss: Boolean = false) {
    private var shown = GUARD
    private var walkPhase = 0f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    fun draw(canvas: Canvas, f: Fighter, floorY: Float, offsetX: Float, time: Int) {
        if (f.state == State.WALK) walkPhase += 0.2f * if (f.vx * f.facing >= 0f) 1f else -1f
        val target = poseFor(f, time)
        shown = shown.mix(target, if (f.state == State.ATTACK) 0.75f else 0.35f)

        val x = offsetX + f.x
        val feet = floorY - f.y

        paint.style = Paint.Style.FILL
        paint.color = Color.argb(70, 0, 0, 0)
        val shadow = f.halfWidth * (1.8f - (f.y / 400f).coerceAtMost(1f))
        canvas.drawOval(x - shadow, floorY - 8f, x + shadow, floorY + 10f, paint)

        canvas.save()
        canvas.translate(x, feet)
        canvas.scale(f.facing * f.size, f.size)
        drawBody(canvas, shown, f)
        canvas.restore()
    }

    private fun poseFor(f: Fighter, time: Int): Pose = when (f.state) {
        State.IDLE -> {
            val breathe = sin(time * 0.08f) * 4f
            GUARD.mix(Pose(11f, 45f + breathe, 140f, 25f + breathe, 130f, 26f, 0f, -20f, -34f), sin(time * 0.08f) * 0.5f + 0.5f)
        }
        State.WALK -> {
            val s = sin(walkPhase)
            val lift = max(0f, cos(walkPhase))
            val backLift = max(0f, -cos(walkPhase))
            Pose(10f, 45f, 135f, 25f, 125f, 30f * s, 30f * s - 45f * lift - 5f, -30f * s, -30f * s - 45f * backLift - 5f)
        }
        State.JUMP -> JUMP
        State.BLOCK -> BLOCK
        State.HURT -> HURT
        State.DOWN, State.KO -> DOWN
        State.WIN -> WIN
        State.ATTACK -> attackPose(f)
    }

    private fun attackPose(f: Fighter): Pose {
        val move = f.move ?: return GUARD
        val (back, out) = when (move) {
            Move.JAB -> JAB_BACK to JAB_OUT
            Move.CROSS -> CROSS_BACK to CROSS_OUT
            Move.UPPERCUT -> UPPER_BACK to UPPER_OUT
            Move.KICK -> KICK_BACK to KICK_OUT
            Move.AIR_KICK -> JUMP to AIR_KICK_OUT
            Move.SLAM -> SLAM_BACK to SLAM_OUT
            Move.BLAST -> BLAST_BACK to BLAST_OUT
        }
        val t = f.stateTime.toFloat()
        return when {
            t < move.startup -> GUARD.mix(back, t / move.startup)
            t < move.startup + move.active -> out
            else -> out.mix(GUARD, (t - move.startup - move.active) / move.recovery)
        }
    }

    private fun drawBody(canvas: Canvas, p: Pose, f: Fighter) {
        fun dx(angle: Float, length: Float) = sin(Math.toRadians(angle.toDouble())).toFloat() * length
        fun dy(angle: Float, length: Float) = cos(Math.toRadians(angle.toDouble())).toFloat() * length

        // Place the hips so that the lower foot rests on the ground.
        val reachDown = max(
            dy(p.fThigh, THIGH) + dy(p.fShin, SHIN),
            dy(p.bThigh, THIGH) + dy(p.bShin, SHIN),
        ).coerceAtLeast(30f)
        val hipY = -reachDown
        val neckX = dx(p.lean, TORSO)
        val neckY = hipY - dy(p.lean, TORSO)
        val headX = neckX + dx(p.lean, HEAD + 5f)
        val headY = neckY - dy(p.lean, HEAD + 5f)

        if (p.spin != 0f) {
            val progress = p.spin / -90f
            canvas.translate(0f, -16f * progress)
            canvas.rotate(p.spin)
        }

        val main = if (f.flash > 0) Color.WHITE else color
        val dark = if (f.flash > 0) Color.WHITE else Color.rgb(
            (Color.red(color) * 0.6f).toInt(),
            (Color.green(color) * 0.6f).toInt(),
            (Color.blue(color) * 0.6f).toInt(),
        )

        fun limb(x0: Float, y0: Float, a1: Float, l1: Float, a2: Float, l2: Float, c: Int): Pair<Float, Float> {
            val jx = x0 + dx(a1, l1)
            val jy = y0 + dy(a1, l1)
            val ex = jx + dx(a2, l2)
            val ey = jy + dy(a2, l2)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = if (boss) 17f else 14f
            paint.color = c
            canvas.drawLine(x0, y0, jx, jy, paint)
            canvas.drawLine(jx, jy, ex, ey, paint)
            return ex to ey
        }

        limb(neckX, neckY + 6f, p.bArm, UPPER_ARM, p.bFore, FORE_ARM, dark)
        limb(0f, hipY, p.bThigh, THIGH, p.bShin, SHIN, dark)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = if (boss) 20f else 16f
        paint.color = main
        canvas.drawLine(0f, hipY, neckX, neckY, paint)

        limb(0f, hipY, p.fThigh, THIGH, p.fShin, SHIN, main)

        paint.style = Paint.Style.FILL
        paint.color = main
        canvas.drawCircle(headX, headY, HEAD, paint)

        // Headband with a fluttering tail.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 7f
        paint.color = if (boss) Color.BLACK else Color.argb(230, 255, 255, 255)
        canvas.drawLine(headX - HEAD + 2f, headY - 6f, headX + HEAD - 2f, headY - 6f, paint)
        canvas.drawLine(headX - HEAD, headY - 6f, headX - HEAD - 22f, headY + 2f + sin(walkPhase) * 4f, paint)

        val hand = limb(neckX, neckY + 6f, p.fArm, UPPER_ARM, p.fFore, FORE_ARM, main)
        drawWeapon(canvas, f.weapon, hand.first, hand.second, p.fFore)
    }

    private fun drawWeapon(canvas: Canvas, weapon: Weapon, x: Float, y: Float, forearm: Float) {
        if (weapon == Weapon.NONE) return
        // The weapon sits at an angle to the forearm, pointing up in guard and out when swung.
        val angle = Math.toRadians((forearm - 10f).toDouble())
        val ux = sin(angle).toFloat()
        val uy = cos(angle).toFloat()
        paint.style = Paint.Style.STROKE
        if (weapon == Weapon.STAFF) {
            paint.strokeWidth = 9f
            paint.color = Color.rgb(141, 90, 45)
            canvas.drawLine(x - ux * 55f, y - uy * 55f, x + ux * 75f, y + uy * 75f, paint)
        } else {
            paint.strokeWidth = 7f
            paint.color = Color.rgb(230, 238, 245)
            canvas.drawLine(x, y, x + ux * 78f, y + uy * 78f, paint)
            paint.color = Color.rgb(80, 60, 40)
            canvas.drawLine(x - uy * 12f, y + ux * 12f, x + uy * 12f, y - ux * 12f, paint)
        }
    }
}
