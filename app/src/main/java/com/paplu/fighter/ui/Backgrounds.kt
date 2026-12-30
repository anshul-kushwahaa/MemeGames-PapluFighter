package com.paplu.fighter.ui

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import com.paplu.fighter.game.World
import kotlin.math.sin
import kotlin.random.Random

/** Scenery for each world, drawn with simple shapes. */
class Backgrounds {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val skies = HashMap<World, LinearGradient>()

    fun draw(canvas: Canvas, world: World, width: Float, height: Float, floorY: Float, time: Int) {
        val (top, bottom, ground) = when (world) {
            World.DOJO -> Triple(0xFF4E342E, 0xFF8D6E63, 0xFF5D4037)
            World.ROOFTOP -> Triple(0xFF0D1B3D, 0xFF5C4B8A, 0xFF263238)
            World.FOREST -> Triple(0xFF81C7D4, 0xFFDCEDC8, 0xFF33691E)
            World.VOLCANO -> Triple(0xFF210000, 0xFFBF360C, 0xFF1B1B1B)
            World.TEMPLE -> Triple(0xFF05010D, 0xFF35185A, 0xFF17121F)
        }
        paint.style = Paint.Style.FILL
        paint.shader = skies.getOrPut(world) {
            LinearGradient(0f, 0f, 0f, 720f, top.toInt(), bottom.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, width, height, paint)
        paint.shader = null

        val random = Random(world.ordinal + 11)
        when (world) {
            World.DOJO -> {
                var x = 40f
                while (x < width) {
                    color(0xFFD7CCC8)
                    canvas.drawRect(x, 170f, x + 180f, floorY, paint)
                    color(0xFF4E342E)
                    canvas.drawRect(x + 86f, 170f, x + 94f, floorY, paint)
                    var y = 250f
                    while (y < floorY) {
                        canvas.drawRect(x, y, x + 180f, y + 6f, paint)
                        y += 90f
                    }
                    x += 240f
                }
                color(0xFF3E2723)
                canvas.drawRect(0f, 140f, width, 170f, paint)
            }
            World.ROOFTOP -> {
                color(0xFFFFF9C4)
                canvas.drawCircle(width * 0.78f, 170f, 55f, paint)
                var x = 0f
                while (x < width) {
                    val w = 90f + random.nextInt(90)
                    val top2 = 220f + random.nextInt(220)
                    color(0xFF151A33)
                    canvas.drawRect(x, top2, x + w, floorY, paint)
                    color(0xFFFFD54F)
                    var wy = top2 + 18f
                    while (wy < floorY - 30f) {
                        var wx = x + 14f
                        while (wx < x + w - 20f) {
                            if (random.nextInt(3) == 0) canvas.drawRect(wx, wy, wx + 12f, wy + 18f, paint)
                            wx += 28f
                        }
                        wy += 36f
                    }
                    x += w + 8f
                }
            }
            World.FOREST -> {
                var x = 20f
                while (x < width) {
                    val sway = sin(time * 0.02f + x) * 8f
                    color(if (random.nextBoolean()) 0xFF689F38 else 0xFF558B2F)
                    paint.strokeWidth = 16f + random.nextInt(14)
                    canvas.drawLine(x, floorY, x + sway, 40f, paint)
                    color(0xFF33691E)
                    var y = floorY - 80f
                    while (y > 60f) {
                        val sx = x + sway * (floorY - y) / (floorY - 40f)
                        canvas.drawRect(sx - 15f, y, sx + 15f, y + 5f, paint)
                        y -= 90f
                    }
                    x += 60f + random.nextInt(80)
                }
            }
            World.VOLCANO -> {
                color(0xFF2B1B17)
                path.rewind()
                path.moveTo(width * 0.15f, floorY)
                path.lineTo(width * 0.42f, 190f)
                path.lineTo(width * 0.58f, 190f)
                path.lineTo(width * 0.85f, floorY)
                path.close()
                canvas.drawPath(path, paint)
                color(0xFFFF6D00)
                canvas.drawOval(width * 0.42f, 178f, width * 0.58f, 204f, paint)
                // Rising embers.
                repeat(40) {
                    val x = random.nextInt(width.toInt().coerceAtLeast(1)).toFloat()
                    val y = floorY - (random.nextInt(500) + time * (1 + random.nextInt(2))) % 500
                    color(0xFFFFAB40)
                    canvas.drawCircle(x + sin(time * 0.05f + it) * 12f, y, 3f, paint)
                }
            }
            World.TEMPLE -> {
                color(0xFFE1BEE7)
                repeat(60) {
                    canvas.drawCircle(random.nextInt(width.toInt().coerceAtLeast(1)).toFloat(), random.nextInt(320).toFloat(), 2f, paint)
                }
                color(0xFF7B1FA2)
                canvas.drawCircle(width / 2f, 230f, 110f, paint)
                var x = 90f
                while (x < width) {
                    color(0xFF120A1F)
                    canvas.drawRect(x, 200f, x + 56f, floorY, paint)
                    canvas.drawRect(x - 14f, 180f, x + 70f, 204f, paint)
                    color(0xFF80D8FF)
                    canvas.drawCircle(x + 28f, 320f + sin(time * 0.1f + x) * 3f, 9f, paint)
                    x += 280f
                }
            }
        }

        color(ground)
        canvas.drawRect(0f, floorY, width, height, paint)
        paint.color = 0x55FFFFFF
        canvas.drawRect(0f, floorY, width, floorY + 4f, paint)
    }

    private fun color(argb: Long) {
        paint.color = argb.toInt()
    }
}
