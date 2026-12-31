package com.paplu.fighter.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.paplu.fighter.game.Fighter
import com.paplu.fighter.game.Move
import com.paplu.fighter.game.State
import com.paplu.fighter.game.Weapon
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

enum class Face { CALM, ANGRY, HURT, OUT, HAPPY }

private const val HEAD = 25f
private const val TORSO = 68f
private const val UPPER_ARM = 40f
private const val FORE_ARM = 40f
private const val THIGH = 54f
private const val SHIN = 54f

private class Leg(val kneeX: Float, val kneeY: Float, val footX: Float, val footY: Float)

private fun dx(angle: Float, length: Float) = sin(Math.toRadians(angle.toDouble())).toFloat() * length
private fun dy(angle: Float, length: Float) = cos(Math.toRadians(angle.toDouble())).toFloat() * length

/** Draws one dressed fighter, smoothing between poses from frame to frame. */
class StickmanRenderer(private val outfit: Outfit, private val boss: Boolean = false) {
    private var shown = Poses.GUARD
    private var walkPhase = 0f
    private var flashing = false
    private var sway = 0f

    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    fun draw(canvas: Canvas, f: Fighter, floorY: Float, offsetX: Float, time: Int) {
        if (f.state == State.WALK) walkPhase += 0.2f * if (f.vx * f.facing >= 0f) 1f else -1f
        shown = shown.mix(poseFor(f, time), if (f.state == State.ATTACK) 0.75f else 0.35f)
        flashing = f.flash > 0
        val face = when (f.state) {
            State.ATTACK, State.BLOCK -> Face.ANGRY
            State.HURT, State.DOWN -> Face.HURT
            State.KO -> Face.OUT
            State.WIN -> Face.HAPPY
            else -> Face.CALM
        }
        drawAt(canvas, shown, offsetX + f.x, floorY - f.y, f.facing, f.size, floorY, time, face, f.weapon)
    }

    /** Draws a free-standing pose, used by the menu and ending screens. */
    fun drawPose(canvas: Canvas, pose: Pose, x: Float, floorY: Float, facing: Int, size: Float, time: Int, face: Face) {
        flashing = false
        drawAt(canvas, pose, x, floorY - pose.lift * size, facing, size, floorY, time, face, Weapon.NONE)
    }

    private fun drawAt(
        canvas: Canvas, pose: Pose, x: Float, feet: Float, facing: Int, size: Float,
        floorY: Float, time: Int, face: Face, weapon: Weapon,
    ) {
        sway = sin(time * 0.09f)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(70, 0, 0, 0)
        val shadow = 30f * size * (1.8f - ((floorY - feet) / 400f).coerceIn(0f, 1f))
        canvas.drawOval(x - shadow, floorY - 8f, x + shadow, floorY + 10f, paint)

        canvas.save()
        canvas.translate(x, feet)
        canvas.scale(facing * size, size)
        drawBody(canvas, pose, face, weapon)
        canvas.restore()
    }

    private fun poseFor(f: Fighter, time: Int): Pose = when (f.state) {
        State.IDLE -> Poses.GUARD.mix(Poses.GUARD_BREATHE, sin(time * 0.08f) * 0.5f + 0.5f)
        State.WALK -> {
            val s = sin(walkPhase)
            val lift = max(0f, cos(walkPhase))
            val backLift = max(0f, -cos(walkPhase))
            Pose(10f, 45f, 135f, 25f, 125f, 30f * s, 30f * s - 45f * lift - 5f, -30f * s, -30f * s - 45f * backLift - 5f)
        }
        State.JUMP -> Poses.JUMP
        State.BLOCK -> Poses.BLOCK
        State.HURT -> Poses.HURT
        State.DOWN, State.KO -> Poses.DOWN
        State.WIN -> Poses.WIN
        State.ATTACK -> attackPose(f)
    }

    private fun attackPose(f: Fighter): Pose {
        val move = f.move ?: return Poses.GUARD
        val (back, out) = when (move) {
            Move.JAB -> Poses.JAB_BACK to Poses.JAB_OUT
            Move.CROSS -> Poses.CROSS_BACK to Poses.CROSS_OUT
            Move.UPPERCUT -> Poses.UPPER_BACK to Poses.UPPER_OUT
            Move.KICK -> Poses.KICK_BACK to Poses.KICK_OUT
            Move.AIR_KICK -> Poses.JUMP to Poses.AIR_KICK_OUT
            Move.SLAM -> Poses.SLAM_BACK to Poses.SLAM_OUT
            Move.BLAST -> Poses.BLAST_BACK to Poses.BLAST_OUT
        }
        val t = f.stateTime.toFloat()
        return when {
            t < move.startup -> Poses.GUARD.mix(back, t / move.startup)
            t < move.startup + move.active -> out
            else -> out.mix(Poses.GUARD, (t - move.startup - move.active) / move.recovery)
        }
    }

    // ---- Drawing helpers ----

    /** Every colour goes through here so that a hit can flash the whole fighter. */
    private fun tone(color: Int, shade: Float = 1f): Int {
        if (flashing) return Color.WHITE
        return Color.argb(
            Color.alpha(color),
            (Color.red(color) * shade).toInt().coerceAtMost(255),
            (Color.green(color) * shade).toInt().coerceAtMost(255),
            (Color.blue(color) * shade).toInt().coerceAtMost(255),
        )
    }

    private fun line(canvas: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, width: Float, color: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.color = color
        canvas.drawLine(x0, y0, x1, y1, paint)
    }

    private fun dot(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawCircle(x, y, radius, paint)
    }

    /** Fills the closed shape given as x, y pairs. */
    private fun shape(canvas: Canvas, color: Int, vararg points: Float) {
        path.rewind()
        path.moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) path.lineTo(points[i], points[i + 1])
        path.close()
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawPath(path, paint)
    }

    // ---- Body ----

    private fun drawBody(canvas: Canvas, p: Pose, face: Face, weapon: Weapon) {
        // Place the hips so that the lower foot rests on the ground.
        val reachDown = max(
            dy(p.fThigh, THIGH) + dy(p.fShin, SHIN),
            dy(p.bThigh, THIGH) + dy(p.bShin, SHIN),
        ).coerceAtLeast(30f)
        val hipY = -reachDown
        val neckX = dx(p.lean, TORSO)
        val neckY = hipY - dy(p.lean, TORSO)
        val headX = neckX + dx(p.lean, HEAD + 4f)
        val headY = neckY - dy(p.lean, HEAD + 4f)

        if (p.spin != 0f) {
            val progress = p.spin / -90f
            canvas.translate(0f, -18f * progress)
            canvas.rotate(p.spin)
        }

        if (outfit.cape != 0) drawCape(canvas, neckX, neckY, hipY)
        if (outfit.head == Head.PONYTAIL) {
            line(canvas, headX - 14f, headY - 8f, headX - 36f - sway * 5f, headY + 26f, 13f, tone(outfit.headColor))
        }

        val shoulderY = neckY + 8f
        arm(canvas, neckX - 3f, shoulderY, p.bArm, p.bFore, 0.7f)
        val back = leg(canvas, -4f, hipY, p.bThigh, p.bShin, 0.7f)
        val front = leg(canvas, 4f, hipY, p.fThigh, p.fShin, 1f)
        drawTorso(canvas, neckX, neckY, hipY)
        drawBottomCloth(canvas, hipY, front, back)
        drawHead(canvas, headX, headY, face)
        val hand = arm(canvas, neckX + 3f, shoulderY, p.fArm, p.fFore, 1f)
        drawWeapon(canvas, weapon, hand.first, hand.second, p.fFore)
    }

    private fun arm(canvas: Canvas, x: Float, y: Float, upper: Float, fore: Float, shade: Float): Pair<Float, Float> {
        val elbowX = x + dx(upper, UPPER_ARM)
        val elbowY = y + dy(upper, UPPER_ARM)
        val handX = elbowX + dx(fore, FORE_ARM)
        val handY = elbowY + dy(fore, FORE_ARM)
        val thick = if (boss) 17f else 14f
        val skin = tone(outfit.skin, shade)
        line(canvas, x, y, elbowX, elbowY, thick, skin)
        line(canvas, elbowX, elbowY, handX, handY, thick - 2f, skin)

        val cloth = tone(outfit.topColor, shade)
        when (outfit.top) {
            Top.TSHIRT -> line(canvas, x, y, x + dx(upper, UPPER_ARM * 0.65f), y + dy(upper, UPPER_ARM * 0.65f), thick + 4f, cloth)
            Top.JACKET -> {
                line(canvas, x, y, elbowX, elbowY, thick + 4f, cloth)
                line(canvas, elbowX, elbowY, elbowX + dx(fore, FORE_ARM * 0.8f), elbowY + dy(fore, FORE_ARM * 0.8f), thick + 2f, cloth)
            }
            Top.ROBE, Top.GI -> {
                line(canvas, x, y, elbowX, elbowY, thick + 6f, cloth)
                line(canvas, elbowX, elbowY, elbowX + dx(fore, FORE_ARM * 0.45f), elbowY + dy(fore, FORE_ARM * 0.45f), thick + 7f, cloth)
            }
            Top.ARMOR -> {
                dot(canvas, x, y + 2f, thick * 0.95f, tone(outfit.topColor, shade * 1.25f))
                line(canvas, elbowX, elbowY, elbowX + dx(fore, FORE_ARM * 0.7f), elbowY + dy(fore, FORE_ARM * 0.7f), thick + 3f, cloth)
            }
            else -> Unit
        }
        val fist = if (outfit.gloves != 0) tone(outfit.gloves, shade) else skin
        dot(canvas, handX, handY, if (outfit.gloves != 0) 10f else 8f, fist)
        return handX to handY
    }

    private fun leg(canvas: Canvas, x: Float, y: Float, thigh: Float, shin: Float, shade: Float): Leg {
        val kneeX = x + dx(thigh, THIGH)
        val kneeY = y + dy(thigh, THIGH)
        val footX = kneeX + dx(shin, SHIN)
        val footY = kneeY + dy(shin, SHIN)
        val thick = if (boss) 20f else 17f
        val skin = tone(outfit.skin, shade)
        line(canvas, x, y, kneeX, kneeY, thick, skin)
        line(canvas, kneeX, kneeY, footX, footY, thick - 4f, skin)

        val cloth = tone(outfit.bottomColor, shade)
        if (outfit.bottom == Bottom.PANTS) {
            line(canvas, x, y, kneeX, kneeY, thick + 5f, cloth)
            line(canvas, kneeX, kneeY, kneeX + dx(shin, SHIN * 0.85f), kneeY + dy(shin, SHIN * 0.85f), thick + 1f, cloth)
        } else if (outfit.bottom == Bottom.SHORTS) {
            line(canvas, x, y, x + dx(thigh, THIGH * 0.75f), y + dy(thigh, THIGH * 0.75f), thick + 5f, cloth)
        }

        // The foot points forward, at a right angle to the shin.
        val toeX = footX + dx(shin + 90f, 16f)
        val toeY = footY + dy(shin + 90f, 16f)
        val foot = if (outfit.shoes != 0) tone(outfit.shoes, shade) else skin
        line(canvas, footX, footY, toeX, toeY, if (outfit.shoes != 0) 14f else 9f, foot)
        return Leg(kneeX, kneeY, footX, footY)
    }

    private fun drawTorso(canvas: Canvas, neckX: Float, neckY: Float, hipY: Float) {
        val shoulder = if (boss) 24f else 19f
        val waist = if (boss) 17f else 13f
        // Unit vector across the body.
        val length = TORSO
        val ax = -(neckY - hipY) / length
        val ay = neckX / length
        val bare = outfit.top == Top.BARE
        val main = tone(if (bare) outfit.skin else outfit.topColor)
        shape(
            canvas, main,
            neckX - ax * shoulder, neckY + 8f - ay * shoulder,
            neckX + ax * shoulder, neckY + 8f + ay * shoulder,
            ax * waist, hipY + ay * waist,
            -ax * waist, hipY - ay * waist,
        )
        dot(canvas, neckX, neckY + 8f, shoulder * 0.55f, main)
        line(canvas, neckX, neckY - 4f, neckX, neckY + 8f, 12f, tone(outfit.skin))

        fun at(t: Float, across: Float) = (neckX * (1f - t) + ax * across) to (neckY + (hipY - neckY) * t + ay * across)
        fun stroke(t0: Float, a0: Float, t1: Float, a1: Float, width: Float, color: Int) {
            val (x0, y0) = at(t0, a0)
            val (x1, y1) = at(t1, a1)
            line(canvas, x0, y0, x1, y1, width, color)
        }

        val shade = tone(outfit.skin, 0.75f)
        when (outfit.top) {
            Top.BARE -> {
                // Chest and stomach lines.
                stroke(0.36f, -2f, 0.42f, 15f, 2.5f, shade)
                stroke(0.45f, 5f, 0.85f, 4f, 2f, shade)
                stroke(0.62f, 0f, 0.62f, 10f, 2f, shade)
                stroke(0.74f, 0f, 0.74f, 9f, 2f, shade)
            }
            Top.TANK -> {
                stroke(0.05f, -13f, 0.3f, -6f, 7f, tone(outfit.skin))
                stroke(0.05f, 13f, 0.3f, 6f, 7f, tone(outfit.skin))
            }
            Top.JACKET -> stroke(0.15f, 6f, 0.95f, 5f, 3f, tone(Color.rgb(220, 220, 220)))
            Top.VEST -> shape(
                canvas, tone(outfit.skin),
                at(0.08f, -4f).first, at(0.08f, -4f).second,
                at(0.08f, 14f).first, at(0.08f, 14f).second,
                at(0.95f, 5f).first, at(0.95f, 5f).second,
            )
            Top.ROBE, Top.GI -> {
                stroke(0.08f, -8f, 0.55f, 11f, 4f, tone(outfit.topColor, 1.45f))
                stroke(0.08f, 14f, 0.4f, 2f, 4f, tone(outfit.topColor, 1.45f))
            }
            Top.ARMOR -> {
                val plate = tone(outfit.topColor, 1.45f)
                stroke(0.3f, -15f, 0.36f, 15f, 4f, plate)
                stroke(0.55f, -13f, 0.6f, 13f, 4f, plate)
                stroke(0.78f, -12f, 0.82f, 12f, 4f, plate)
                stroke(0.3f, 2f, 0.8f, 2f, 3f, plate)
            }
            Top.TSHIRT -> Unit
        }
        if (outfit.belt != 0) {
            stroke(0.94f, -waist, 0.94f, waist, 10f, tone(outfit.belt))
            line(canvas, 8f, hipY - 4f, 14f + sway * 3f, hipY + 24f, 6f, tone(outfit.belt))
        }
    }

    private fun drawBottomCloth(canvas: Canvas, hipY: Float, front: Leg, back: Leg) {
        val color = tone(outfit.bottomColor)
        val waist = if (boss) 19f else 16f
        when (outfit.bottom) {
            Bottom.PANTS, Bottom.SHORTS -> line(canvas, -8f, hipY, 8f, hipY, 16f, color)
            Bottom.DHOTI -> {
                // Cloth wrapped round each leg to the calf, with pleats down the front.
                val fold = tone(outfit.bottomColor, 0.82f)
                val gold = tone(0xFFE0A100.toInt())
                for ((knee, leg) in listOf(back to 0.85f, front to 1f)) {
                    val calfX = knee.kneeX + (knee.footX - knee.kneeX) * 0.35f
                    val calfY = knee.kneeY + (knee.footY - knee.kneeY) * 0.35f
                    shape(
                        canvas, tone(outfit.bottomColor, leg),
                        -waist, hipY - 6f, waist, hipY - 6f,
                        knee.kneeX + 17f, knee.kneeY - 4f,
                        calfX + 11f, calfY, calfX - 11f, calfY,
                        knee.kneeX - 16f, knee.kneeY - 8f,
                    )
                    line(canvas, calfX - 11f, calfY, calfX + 11f, calfY, 5f, gold)
                    line(canvas, 0f, hipY + 4f, knee.kneeX, knee.kneeY, 2.5f, fold)
                }
                val tipX = (front.kneeX + back.kneeX) / 2f + 6f + sway * 3f
                val tipY = (front.kneeY + back.kneeY) / 2f + 12f
                shape(canvas, color, -2f, hipY - 2f, 14f, hipY - 2f, tipX + 7f, tipY, tipX - 7f, tipY)
                line(canvas, 6f, hipY + 2f, tipX, tipY - 2f, 2.5f, fold)
                line(canvas, tipX - 7f, tipY, tipX + 7f, tipY, 4f, gold)
                line(canvas, -waist, hipY - 4f, waist, hipY - 4f, 9f, fold)
            }
            Bottom.SKIRT -> {
                shape(
                    canvas, color,
                    -waist, hipY - 6f, waist, hipY - 6f,
                    front.kneeX + 17f, front.kneeY + 14f,
                    (front.kneeX + back.kneeX) / 2f, (front.kneeY + back.kneeY) / 2f + 2f,
                    back.kneeX - 17f, back.kneeY + 14f,
                )
                line(canvas, 0f, hipY, (front.kneeX + back.kneeX) / 2f, (front.kneeY + back.kneeY) / 2f, 2.5f, tone(outfit.bottomColor, 0.7f))
                if (outfit.belt != 0) line(canvas, -waist, hipY - 5f, waist, hipY - 5f, 9f, tone(outfit.belt))
            }
        }
    }

    private fun drawCape(canvas: Canvas, neckX: Float, neckY: Float, hipY: Float) {
        val flutter = sway * 9f
        shape(
            canvas, tone(outfit.cape),
            neckX - 4f, neckY + 2f, neckX + 10f, neckY + 6f,
            -8f, hipY + 8f,
            -30f - flutter, hipY + 62f,
            -54f - flutter, hipY + 42f,
            -60f + flutter, hipY + 58f,
            neckX - 30f, neckY + 28f,
        )
    }

    // ---- Head and face ----

    private fun drawHead(canvas: Canvas, x: Float, y: Float, face: Face) {
        val skin = tone(outfit.skin)
        val hair = tone(outfit.headColor)
        if (outfit.head == Head.HOOD) dot(canvas, x - 4f, y - 2f, HEAD + 7f, hair)
        dot(canvas, x, y, HEAD, skin)
        if (outfit.head != Head.HOOD) {
            dot(canvas, x - 11f, y + 3f, 6f, tone(outfit.skin, 0.82f))
        }
        drawFace(canvas, x, y, face)
        drawBeard(canvas, x, y)
        drawHeadwear(canvas, x, y, hair)
    }

    private fun drawFace(canvas: Canvas, x: Float, y: Float, face: Face) {
        val ink = tone(0xFF1B1B1B.toInt())
        val eyeY = y - 3f
        val eyes = floatArrayOf(x + 3f, x + 16f)

        if (face == Face.OUT) {
            for (ex in eyes) {
                line(canvas, ex - 4f, eyeY - 4f, ex + 4f, eyeY + 4f, 2.5f, ink)
                line(canvas, ex - 4f, eyeY + 4f, ex + 4f, eyeY - 4f, 2.5f, ink)
            }
        } else if (face == Face.HURT) {
            for (ex in eyes) line(canvas, ex - 4f, eyeY, ex + 4f, eyeY + 1f, 3f, ink)
        } else {
            for (ex in eyes) {
                dot(canvas, ex, eyeY, 4.5f, tone(Color.WHITE))
                dot(canvas, ex + 1.2f, eyeY, 2.6f, tone(outfit.eyes))
            }
        }

        // Eyebrows slant inwards when angry and upwards when hurt.
        val inner = when (face) {
            Face.ANGRY -> 5f
            Face.HURT, Face.OUT -> -4f
            else -> 0f
        }
        line(canvas, x - 2f, y - 11f, x + 7f, y - 11f + inner, 3f, ink)
        line(canvas, x + 12f, y - 11f + inner, x + 21f, y - 11f, 3f, ink)

        val nose = tone(outfit.skin, 0.68f)
        line(canvas, x + 12f, y - 1f, x + 17f, y + 7f, 2.5f, nose)
        line(canvas, x + 17f, y + 7f, x + 11f, y + 8f, 2.5f, nose)

        val lip = tone(0xFF7A2E2E.toInt())
        when (face) {
            Face.ANGRY -> {
                paint.style = Paint.Style.FILL
                paint.color = lip
                canvas.drawRoundRect(x + 4f, y + 12f, x + 17f, y + 18f, 3f, 3f, paint)
                line(canvas, x + 6f, y + 13.5f, x + 15f, y + 13.5f, 2f, tone(Color.WHITE))
            }
            Face.HURT, Face.OUT -> dot(canvas, x + 10f, y + 15f, 4f, lip)
            Face.HAPPY -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3f
                paint.color = lip
                canvas.drawArc(x + 2f, y + 6f, x + 18f, y + 17f, 15f, 150f, false, paint)
            }
            Face.CALM -> line(canvas, x + 5f, y + 14f, x + 16f, y + 13f, 3f, lip)
        }

        if (outfit.scar) line(canvas, x - 1f, y - 15f, x + 7f, y + 6f, 2f, tone(0xFF8E3B3B.toInt()))
        if (outfit.tikka) {
            // A red tilak with a gold base between the brows.
            line(canvas, x + 9.5f, y - 20f, x + 9.5f, y - 10f, 4.5f, tone(0xFFD50000.toInt()))
            dot(canvas, x + 9.5f, y - 9f, 2.8f, tone(0xFFFFB300.toInt()))
        }
    }

    private fun drawBeard(canvas: Canvas, x: Float, y: Float) {
        when (outfit.beard) {
            Beard.NONE -> Unit
            Beard.STUBBLE -> for (i in 0 until 9) {
                dot(canvas, x - 4f + i * 2.8f, y + 18f + (i % 3) * 2f - if (i > 6) 4f else 0f, 1.2f, tone(0xFF3A2A20.toInt()))
            }
            Beard.MOUSTACHE -> {
                val color = tone(0xFF1E120C.toInt())
                line(canvas, x + 11f, y + 10f, x + 2f, y + 15f, 4.5f, color)
                line(canvas, x + 11f, y + 10f, x + 21f, y + 14f, 4.5f, color)
            }
            Beard.LONG_WHITE -> {
                val white = tone(0xFFF5F5F5.toInt())
                shape(canvas, white, x - 8f, y + 14f, x + 20f, y + 13f, x + 14f + sway * 3f, y + 48f)
                line(canvas, x + 10f, y + 10f, x - 1f, y + 17f, 4f, white)
                line(canvas, x + 10f, y + 10f, x + 21f, y + 16f, 4f, white)
            }
        }
    }

    private fun drawHeadwear(canvas: Canvas, x: Float, y: Float, color: Int) {
        fun cover(start: Float, sweep: Float, tint: Int) {
            paint.style = Paint.Style.FILL
            paint.color = tint
            canvas.drawArc(x - HEAD - 1f, y - HEAD - 2f, x + HEAD + 1f, y + HEAD - 2f, start, sweep, false, paint)
        }
        when (outfit.head) {
            Head.BALD -> line(canvas, x - 10f, y - 18f, x - 3f, y - 21f, 3f, tone(outfit.skin, 1.2f))
            Head.SHORT_HAIR -> {
                cover(180f, 150f, color)
                dot(canvas, x - 17f, y - 9f, 9f, color)
                dot(canvas, x - 6f, y - 21f, 8f, color)
            }
            Head.CAP -> {
                cover(180f, 180f, color)
                line(canvas, x + 12f, y - 13f, x + 37f, y - 13f, 6f, color)
            }
            Head.HEADBAND -> {
                cover(190f, 140f, tone(0xFF23160F.toInt()))
                line(canvas, x - HEAD + 1f, y - 15f, x + HEAD - 2f, y - 16f, 7f, color)
                line(canvas, x - HEAD, y - 14f, x - HEAD - 20f, y - 6f + sway * 5f, 6f, color)
            }
            Head.HOOD -> cover(175f, 190f, color)
            Head.MASK -> {
                cover(175f, 180f, color)
                // Cloth over nose and mouth, leaving only the eyes.
                shape(canvas, color, x - 24f, y + 3f, x + 25f, y + 2f, x + 19f, y + 18f, x - 12f, y + 23f)
                line(canvas, x - HEAD, y - 6f, x - HEAD - 22f, y + 6f + sway * 5f, 6f, color)
            }
            Head.TOPKNOT -> {
                cover(180f, 140f, color)
                dot(canvas, x - 5f, y - HEAD - 6f, 9f, color)
                line(canvas, x - 12f, y - HEAD, x + 2f, y - HEAD, 4f, tone(0xFFB71C1C.toInt()))
            }
            Head.STRAW_HAT -> {
                shape(canvas, color, x - 44f, y - 12f, x, y - 45f, x + 44f, y - 12f)
                line(canvas, x - 44f, y - 12f, x + 44f, y - 12f, 4f, tone(outfit.headColor, 0.7f))
            }
            Head.HELMET -> {
                cover(175f, 190f, color)
                line(canvas, x - HEAD, y - 9f, x + HEAD + 2f, y - 9f, 6f, tone(outfit.headColor, 0.7f))
                line(canvas, x + 10f, y - 9f, x + 11f, y + 6f, 4f, color)
                line(canvas, x, y - HEAD - 2f, x, y - HEAD - 12f, 5f, tone(0xFFC62828.toInt()))
            }
            Head.HORNS -> {
                cover(180f, 170f, tone(0xFF3A0D00.toInt()))
                shape(canvas, color, x - 20f, y - 15f, x - 30f, y - 44f, x - 6f, y - 23f)
                shape(canvas, color, x + 8f, y - 23f, x + 27f, y - 45f, x + 22f, y - 14f)
            }
            Head.CROWN -> {
                cover(190f, 150f, tone(0xFF12060A.toInt()))
                shape(
                    canvas, color,
                    x - 19f, y - 17f, x - 22f, y - 40f, x - 9f, y - 28f, x, y - 46f,
                    x + 9f, y - 28f, x + 22f, y - 40f, x + 19f, y - 17f,
                )
                dot(canvas, x, y - 24f, 4f, tone(0xFFD50000.toInt()))
            }
            Head.PONYTAIL -> {
                cover(170f, 165f, color)
                dot(canvas, x - 19f, y - 14f, 8f, tone(0xFFFFD700.toInt()))
            }
            Head.FLAME_HAIR -> {
                val flicker = sway * 5f
                shape(
                    canvas, color,
                    x - 23f, y - 10f, x - 34f - flicker, y - 34f, x - 17f, y - 27f, x - 14f - flicker, y - 50f,
                    x - 1f, y - 30f, x + 8f + flicker, y - 47f, x + 13f, y - 25f, x + 24f, y - 33f, x + 21f, y - 13f,
                )
            }
        }
    }

    private fun drawWeapon(canvas: Canvas, weapon: Weapon, x: Float, y: Float, forearm: Float) {
        if (weapon == Weapon.NONE) return
        // The weapon sits at an angle to the forearm, pointing up in guard and out when swung.
        val ux = dx(forearm - 10f, 1f)
        val uy = dy(forearm - 10f, 1f)
        if (weapon == Weapon.STAFF) {
            line(canvas, x - ux * 55f, y - uy * 55f, x + ux * 75f, y + uy * 75f, 9f, Color.rgb(141, 90, 45))
        } else {
            line(canvas, x, y, x + ux * 78f, y + uy * 78f, 7f, Color.rgb(230, 238, 245))
            line(canvas, x - uy * 12f, y + ux * 12f, x + uy * 12f, y - ux * 12f, 7f, Color.rgb(80, 60, 40))
        }
    }
}
