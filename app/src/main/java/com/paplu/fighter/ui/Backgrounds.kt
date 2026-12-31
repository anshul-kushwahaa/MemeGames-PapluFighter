package com.paplu.fighter.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import com.paplu.fighter.game.World
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

enum class Cue { WIND, SHUTTER, THUNDER, RUMBLE }

/**
 * When the weather does things. Everything is a function of the tick count, so
 * the pictures and the sounds stay in step. 60 ticks are one second.
 */
object Weather {
    private fun ramp(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

    /** 0 = dojo windows shut, 1 = blown fully open. */
    fun windowOpen(time: Int): Float {
        val t = (time % 720).toFloat()
        return ramp(t, 240f, 285f) - ramp(t, 500f, 516f)
    }

    /** Brightness of a lightning flash, 0 to 1. */
    fun lightning(time: Int): Float {
        val t = time % 420
        return when (t) {
            in 100..113 -> 1f - (t - 100) / 14f
            in 122..146 -> 1f - (t - 122) / 25f
            else -> 0f
        }
    }

    /** Strength of the earthquake, 0 to 1. */
    fun quake(time: Int): Float {
        val t = (time % 660).toFloat()
        return ramp(t, 300f, 340f) - ramp(t, 450f, 500f)
    }

    /** Ticks since the latest eruption began, or -1 when the volcano is quiet. */
    fun eruption(time: Int): Int {
        val t = time % 660 - 330
        return if (t in 0..220) t else -1
    }

    /** 0 = temple fully lit, 1 = pitch dark. The flames flicker just before. */
    fun darkness(time: Int): Float {
        val t = (time % 900).toFloat()
        if (t in 560f..600f) return if ((time / 5) % 2 == 0) 0.45f else 0f
        return ramp(t, 600f, 615f) - ramp(t, 720f, 750f)
    }

    fun cue(world: World, time: Int): Cue? = when (world) {
        World.DOJO -> when (time % 720) { 240 -> Cue.WIND; 512 -> Cue.SHUTTER; else -> null }
        World.ROOFTOP -> if (time % 420 == 118) Cue.THUNDER else null
        World.FOREST -> if (time % 500 == 200) Cue.WIND else null
        World.VOLCANO -> if (time % 660 == 300) Cue.RUMBLE else null
        World.TEMPLE -> if (time % 900 == 590) Cue.WIND else null
    }
}

/** Animated scenery for each world. */
class Backgrounds {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val gradients = HashMap<Long, LinearGradient>()
    private val glow = RadialGradient(
        0f, 0f, 1f, intArrayOf(0xFFFFFFFF.toInt(), 0x66FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP,
    )

    private var w = 1280f
    private var h = 720f
    private var floor = 560f

    /** Draws everything behind the fighters. */
    fun draw(canvas: Canvas, world: World, width: Float, height: Float, floorY: Float, time: Int) {
        w = width
        h = height
        floor = floorY
        paint.style = Paint.Style.FILL
        paint.strokeCap = Paint.Cap.ROUND
        when (world) {
            World.DOJO -> dojo(canvas, time)
            World.ROOFTOP -> rooftop(canvas, time)
            World.FOREST -> forest(canvas, time)
            World.VOLCANO -> volcano(canvas, time)
            World.TEMPLE -> temple(canvas, time)
        }
    }

    /** Draws weather that passes in front of the fighters. */
    fun drawFront(canvas: Canvas, world: World, width: Float, height: Float, time: Int) {
        w = width
        h = height
        paint.style = Paint.Style.FILL
        paint.strokeCap = Paint.Cap.ROUND
        when (world) {
            World.DOJO -> {
                // Leaves and dust blown in while the windows are open.
                val open = Weather.windowOpen(time)
                if (open > 0.3f) repeat(14) {
                    val x = (noise(it, 1) * w + time * (6f + noise(it, 2) * 5f)) % w
                    val y = 180f + noise(it, 3) * 420f + sin(time * 0.1f + it) * 18f
                    leaf(canvas, x, y, 8f, time * 9f + it * 50f, fade(0xFFB5651D, open * 0.85f))
                }
            }
            World.ROOFTOP -> {
                val count = (w / 7f).toInt()
                repeat(count) {
                    val speed = 22f + noise(it, 5) * 10f
                    val y = (noise(it, 6) * h + time * speed) % h
                    val x = (noise(it, 4) * (w + 200f) - y * 0.22f + 200f) % (w + 200f) - 40f
                    stroke(canvas, x, y, x - 7f, y + 30f, 2f, 0x66B3E5FC.toInt())
                }
                val flash = Weather.lightning(time)
                if (flash > 0f) fill(canvas, 0f, 0f, w, h, fade(0xFFE8F0FF, flash * 0.45f))
            }
            World.FOREST -> repeat(16) {
                falling(canvas, it + 100, time, 11f + noise(it, 9) * 6f, 1.5f)
            }
            World.VOLCANO -> {
                repeat(50) {
                    val y = (noise(it, 3) * h + time * (1f + noise(it, 4) * 2f)) % h
                    val x = (noise(it, 1) * w + sin(time * 0.03f + it) * 30f)
                    circle(canvas, x, y, 2f + noise(it, 2) * 2.5f, 0x88757575.toInt())
                }
                if (Weather.eruption(time) in 0..12) fill(canvas, 0f, 0f, w, h, 0x44FF6D00)
            }
            World.TEMPLE -> {
                val dark = Weather.darkness(time)
                if (dark > 0f) fill(canvas, 0f, 0f, w, h, fade(0xFF000000, dark * 0.93f))
            }
        }
    }

    // ---- Dojo ----

    private fun dojo(canvas: Canvas, time: Int) {
        val open = Weather.windowOpen(time)
        sky(canvas, 1, 0xFF3A2418, 0xFF6D4A30)
        // Wooden wall boards.
        var x = 0f
        while (x < w) {
            stroke(canvas, x, 0f, x, floor, 3f, 0x55200F05.toInt())
            x += 74f
        }
        val spacing = 430f
        var left = (w - 3 * spacing) / 2f + 105f
        var index = 0
        while (index < 3) {
            window(canvas, left, 165f, 220f, 210f, open, time)
            left += spacing
            index++
        }
        // Ceiling beam, pillars and a scroll between the windows.
        fill(canvas, 0f, 112f, w, 142f, 0xFF2E1B0F.toInt())
        var px = (w - 3 * spacing) / 2f - 10f
        repeat(4) {
            fill(canvas, px - 16f, 112f, px + 16f, floor, 0xFF4A2C17.toInt())
            px += spacing
        }
        for (side in intArrayOf(1, 2)) {
            val cx = (w - 3 * spacing) / 2f + side * spacing - 10f
            val swing = sin(time * 0.07f + side) * (2f + open * 12f)
            shape(canvas, 0xFFF3E5C3.toInt(), cx - 34f, 190f, cx + 34f, 190f, cx + 34f + swing, 370f, cx - 34f + swing, 370f)
            for (i in 0 until 4) {
                val y = 215f + i * 38f
                stroke(canvas, cx - 12f + swing * i / 4f, y, cx + 12f + swing * i / 4f, y + 14f, 7f, 0xFF222222.toInt())
            }
        }
        // Plank floor.
        fill(canvas, 0f, floor, w, h, 0xFF8A5A32.toInt())
        var y = floor
        var gap = 14f
        while (y < h) {
            stroke(canvas, 0f, y, w, y, 2f, 0xFF5C3A1E.toInt())
            y += gap
            gap += 9f
        }
        // Sunlight falling through the windows onto the floor.
        var beam = (w - 3 * spacing) / 2f + 105f
        repeat(3) {
            val strength = 0.13f + open * 0.2f
            shape(
                canvas, fade(0xFFFFE9A8, strength),
                beam, 165f, beam + 220f, 165f, beam + 90f, h, beam - 190f, h,
            )
            beam += spacing
        }
        // Dust in the light.
        repeat(40) {
            val dx = (noise(it, 7) * w + time * (0.3f + open * 3f)) % w
            val dy = 180f + noise(it, 8) * 370f + sin(time * 0.02f + it) * 14f
            circle(canvas, dx, dy, 2f, 0x55FFF3D0)
        }
    }

    private fun window(canvas: Canvas, x: Float, y: Float, width: Float, height: Float, open: Float, time: Int) {
        val bottom = y + height
        // Outside: sky, sun and swaying trees.
        fill(canvas, x, y, x + width, bottom, 0xFF8FD3F4.toInt())
        circle(canvas, x + width * 0.72f, y + 45f, 26f, 0xFFFFF3B0.toInt())
        shape(canvas, 0xFF7CB342.toInt(), x, bottom, x, bottom - 55f, x + width * 0.45f, bottom - 90f, x + width, bottom - 40f, x + width, bottom)
        val bend = sin(time * 0.12f) * (3f + open * 16f)
        stroke(canvas, x + 48f, bottom - 60f, x + 48f + bend, bottom - 120f, 9f, 0xFF5D4037.toInt())
        circle(canvas, x + 48f + bend, bottom - 132f, 32f, 0xFF388E3C.toInt())

        // Two shutters hinged at the sides; they narrow as they swing open.
        val half = width / 2f
        val panel = half * (1f - open * 0.82f)
        val flare = open * 20f
        for (side in intArrayOf(0, 1)) {
            val hinge = if (side == 0) x else x + width
            val dir = if (side == 0) 1f else -1f
            val edge = hinge + dir * panel
            shape(canvas, 0xFFE9DFC8.toInt(), hinge, y, edge, y - flare, edge, bottom + flare, hinge, bottom)
            for (i in 0..3) {
                val at = i / 3f
                stroke(canvas, hinge, y + height * at, edge, y - flare + (height + 2 * flare) * at, 5f, 0xFF5D3A1E.toInt())
            }
            stroke(canvas, edge, y - flare, edge, bottom + flare, 6f, 0xFF5D3A1E.toInt())
        }
        // Frame and sill.
        stroke(canvas, x, y, x + width, y, 12f, 0xFF3E2412.toInt())
        stroke(canvas, x, y, x, bottom, 12f, 0xFF3E2412.toInt())
        stroke(canvas, x + width, y, x + width, bottom, 12f, 0xFF3E2412.toInt())
        fill(canvas, x - 14f, bottom, x + width + 14f, bottom + 14f, 0xFF4A2C17.toInt())
    }

    // ---- Rooftop ----

    private fun rooftop(canvas: Canvas, time: Int) {
        val flash = Weather.lightning(time)
        sky(canvas, 2, 0xFF0A0F1F, 0xFF3A4560)
        // Lightning bolt.
        if (flash > 0.25f) {
            var bx = w * (0.2f + noise(time / 420, 11) * 0.6f)
            var by = 80f
            repeat(9) {
                val nx = bx + (noise(it + time / 420 * 13, 12) - 0.5f) * 90f
                val ny = by + 42f
                stroke(canvas, bx, by, nx, ny, 12f, fade(0xFF90CAF9, flash * 0.5f))
                stroke(canvas, bx, by, nx, ny, 4f, Color.WHITE)
                if (it == 4) stroke(canvas, nx, ny, nx + 70f, ny + 60f, 3f, fade(0xFFFFFFFF, flash))
                bx = nx
                by = ny
            }
        }
        // Two layers of drifting storm cloud.
        for (layer in 0..1) {
            val speed = if (layer == 0) 0.35f else 0.8f
            val tint = mix(if (layer == 0) 0xFF27304A.toInt() else 0xFF3C4763.toInt(), 0xFFB9C6E8.toInt(), flash * 0.7f)
            val span = w + 500f
            repeat(8) { i ->
                val cx = (i * span / 8f + time * speed + noise(i, layer) * 120f) % span - 250f
                val cy = 60f + layer * 70f + noise(i, layer + 3) * 55f
                circle(canvas, cx, cy, 62f, tint)
                circle(canvas, cx + 70f, cy + 12f, 50f, tint)
                circle(canvas, cx - 68f, cy + 16f, 44f, tint)
                circle(canvas, cx + 18f, cy - 30f, 48f, tint)
            }
        }
        // City.
        var x = -10f
        var i = 0
        while (x < w) {
            val width = 90f + noise(i, 20) * 90f
            val top = 260f + noise(i, 21) * 190f
            fill(canvas, x, top, x + width, floor, mix(0xFF131A2C.toInt(), 0xFF4A5578.toInt(), flash))
            stroke(canvas, x + width / 2f, top, x + width / 2f, top - 30f, 3f, 0xFF131A2C.toInt())
            var wy = top + 18f
            var row = 0
            while (wy < floor - 40f) {
                var wx = x + 14f
                var col = 0
                while (wx < x + width - 20f) {
                    if (noise(i * 97 + row * 13 + col, 22) > 0.68f) fill(canvas, wx, wy, wx + 12f, wy + 18f, 0xFFFFD66B.toInt())
                    wx += 28f
                    col++
                }
                wy += 36f
                row++
            }
            x += width + 8f
            i++
        }
        // Water tank on stilts.
        for (leg in intArrayOf(0, 40, 80)) stroke(canvas, w * 0.08f + leg, floor, w * 0.08f + leg, floor - 90f, 6f, 0xFF4E342E.toInt())
        fill(canvas, w * 0.08f - 14f, floor - 180f, w * 0.08f + 94f, floor - 88f, 0xFF6D4C41.toInt())
        shape(canvas, 0xFF4E342E.toInt(), w * 0.08f - 20f, floor - 180f, w * 0.08f + 40f, floor - 215f, w * 0.08f + 100f, floor - 180f)
        // Wet roof with puddles and ripples.
        fill(canvas, 0f, floor, w, h, 0xFF222A33.toInt())
        fill(canvas, 0f, floor, w, floor + 12f, 0xFF55606B.toInt())
        repeat(6) {
            val px = noise(it, 30) * w
            val py = floor + 30f + noise(it, 31) * (h - floor - 50f)
            paint.style = Paint.Style.FILL
            paint.color = mix(0xFF33445A.toInt(), 0xFFDCE6FF.toInt(), flash)
            canvas.drawOval(px - 70f, py - 9f, px + 70f, py + 9f, paint)
        }
        repeat(18) {
            val age = (time + (noise(it, 32) * 40).toInt()) % 40
            val px = noise(it + (time + it * 7) / 40 * 31, 33) * w
            val py = floor + 16f + noise(it, 34) * (h - floor - 24f)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = fade(0xFFB3E5FC, 1f - age / 40f)
            canvas.drawOval(px - age * 0.7f, py - age * 0.18f, px + age * 0.7f, py + age * 0.18f, paint)
            paint.style = Paint.Style.FILL
        }
    }

    // ---- Autumn bamboo forest ----

    private fun forest(canvas: Canvas, time: Int) {
        val gust = gust(time)
        sky(canvas, 3, 0xFFF6B26B, 0xFFFFE3B0)
        circle(canvas, w * 0.2f, 180f, 62f, 0xFFFFF0C2.toInt())
        // Far hills.
        for (layer in 0..1) {
            val color = if (layer == 0) 0xFFC9874F.toInt() else 0xFF9C5B32.toInt()
            path.rewind()
            path.moveTo(0f, floor)
            var x = 0f
            var i = 0
            while (x <= w + 160f) {
                path.lineTo(x, 330f + layer * 80f - noise(i, 40 + layer) * 90f)
                x += 160f
                i++
            }
            path.lineTo(x, floor)
            path.close()
            paint.color = color
            canvas.drawPath(path, paint)
        }
        // Bamboo culms bending in the wind.
        var x = 20f
        var i = 0
        while (x < w) {
            val near = noise(i, 42) > 0.5f
            val width = if (near) 22f else 13f
            val lean = sin(time * 0.025f + i) * 7f + gust * 30f
            val color = if (near) 0xFF8D8A2E.toInt() else 0xFFA8A24A.toInt()
            stroke(canvas, x, floor, x + lean, 60f, width, color)
            var y = floor - 70f
            while (y > 90f) {
                val sx = x + lean * (floor - y) / (floor - 60f)
                stroke(canvas, sx - width * 0.6f, y, sx + width * 0.6f, y, 4f, 0xFF5D5A18.toInt())
                y -= 85f
            }
            repeat(6) {
                val at = 0.45f + noise(i * 7 + it, 43) * 0.55f
                val sx = x + lean * at
                val sy = floor - (floor - 60f) * at
                val side = if (it % 2 == 0) 1f else -1f
                val tint = autumn(i + it)
                leaf(canvas, sx + side * (width + 12f) + gust * 8f, sy, 17f, side * 25f + sin(time * 0.1f + it) * 10f + gust * 30f, tint)
            }
            x += 62f + noise(i, 44) * 75f
            i++
        }
        // Ground covered in fallen leaves.
        fill(canvas, 0f, floor, w, h, 0xFF6D4C2F.toInt())
        repeat(130) {
            val lx = noise(it, 45) * w
            val ly = floor + 6f + noise(it, 46) * (h - floor)
            leaf(canvas, lx + gust * sin(time * 0.2f + it) * 6f, ly, 9f, noise(it, 47) * 180f, autumn(it))
        }
        repeat(38) { falling(canvas, it, time, 8f + noise(it, 48) * 5f, 1f) }
    }

    /** Wind strength in the forest, 0 to 1. */
    private fun gust(time: Int): Float {
        val t = time % 500
        return if (t in 200..380) sin((t - 200) / 180f * Math.PI).toFloat() else 0f
    }

    private fun falling(canvas: Canvas, seed: Int, time: Int, size: Float, speed: Float) {
        val fall = (noise(seed, 50) * h + time * speed * (1f + noise(seed, 51))) % (h + 40f) - 20f
        val x = (noise(seed, 52) * w + time * 0.8f + sin(time * 0.04f + seed) * 40f + gust(time) * 180f) % w
        leaf(canvas, x, fall, size, time * 3f + seed * 40f, autumn(seed))
    }

    private fun autumn(seed: Int): Int = when (seed % 4) {
        0 -> 0xFFD84315.toInt()
        1 -> 0xFFF57C00.toInt()
        2 -> 0xFFFBC02D.toInt()
        else -> 0xFFA1391A.toInt()
    }

    private fun leaf(canvas: Canvas, x: Float, y: Float, size: Float, angle: Float, color: Int) {
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(angle)
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawOval(-size, -size * 0.36f, size, size * 0.36f, paint)
        canvas.restore()
    }

    // ---- Volcano ----

    private fun volcano(canvas: Canvas, time: Int) {
        val eruption = Weather.eruption(time)
        val heat = 0.7f + sin(time * 0.06f) * 0.3f
        sky(canvas, 4, 0xFF160303, 0xFF8C2A0A)
        val mid = w / 2f
        val peak = 210f
        // Smoke column, thicker while erupting.
        repeat(14) {
            val age = (time * 1.6f + it * 40f) % 560f
            val size = 26f + age * 0.14f
            val sx = mid + sin(age * 0.02f + it) * 30f + age * 0.35f
            circle(canvas, sx, peak - age * 0.35f, size, fade(0xFF3A2E2E, (1f - age / 560f) * if (eruption >= 0) 0.95f else 0.6f))
        }
        halo(canvas, mid, peak, 170f + heat * 30f + if (eruption >= 0) 90f else 0f, 0xFFFF6D00.toInt(), 0.75f)
        // Mountain.
        shape(canvas, 0xFF2A1712.toInt(), mid - 520f, floor, mid - 250f, 380f, mid - 85f, peak, mid + 85f, peak, mid + 270f, 390f, mid + 540f, floor)
        shape(canvas, 0xFF1C0F0C.toInt(), mid + 85f, peak, mid + 270f, 390f, mid + 540f, floor, mid + 120f, floor)
        paint.color = mix(0xFFFF6D00.toInt(), 0xFFFFD54F.toInt(), heat)
        canvas.drawOval(mid - 85f, peak - 13f, mid + 85f, peak + 13f, paint)
        // Lava streams with bright blobs sliding down.
        lavaStream(canvas, time, floatArrayOf(mid - 40f, peak + 8f, mid - 90f, 290f, mid - 75f, 360f, mid - 170f, 450f, mid - 200f, floor))
        lavaStream(canvas, time + 20, floatArrayOf(mid + 30f, peak + 10f, mid + 45f, 300f, mid + 130f, 380f, mid + 120f, 470f, mid + 210f, floor))
        // Blast: glowing rocks thrown out of the crater.
        if (eruption >= 0) {
            repeat(34) {
                val vx = (noise(it, 60) - 0.5f) * 11f
                val vy = 6f + noise(it, 61) * 9f
                val t = (eruption - noise(it, 62) * 40f)
                if (t > 0f) {
                    val rx = mid + vx * t
                    val ry = peak - vy * t + 0.11f * t * t
                    if (ry < floor) {
                        halo(canvas, rx, ry, 18f, 0xFFFF6D00.toInt(), 0.8f)
                        circle(canvas, rx, ry, 4f + noise(it, 63) * 7f, 0xFFFFCA28.toInt())
                    }
                }
            }
        }
        // Dark ground with glowing cracks that brighten during a quake.
        fill(canvas, 0f, floor, w, h, 0xFF1A1110.toInt())
        val glowStrength = 0.55f + Weather.quake(time) * 0.45f
        repeat(11) { i ->
            var cx = i * w / 10f + noise(i, 64) * 60f - 30f
            var cy = floor + 8f
            repeat(4) { j ->
                val nx = cx + (noise(i * 5 + j, 65) - 0.5f) * 90f
                val ny = cy + (h - floor) / 4.5f
                stroke(canvas, cx, cy, nx, ny, 9f - j, fade(0xFFFF5722, glowStrength * heat))
                stroke(canvas, cx, cy, nx, ny, 3f, fade(0xFFFFD54F, glowStrength))
                cx = nx
                cy = ny
            }
        }
        // River of lava along the foot of the mountain.
        path.rewind()
        path.moveTo(0f, floor + 4f)
        var x = 0f
        while (x <= w + 40f) {
            path.lineTo(x, floor - 20f + sin(x * 0.03f + time * 0.09f) * 6f)
            x += 40f
        }
        path.lineTo(x, floor + 4f)
        path.close()
        paint.color = 0xFFFF6D00.toInt()
        canvas.drawPath(path, paint)
        repeat(26) {
            val bx = (noise(it, 66) * w + time * 1.4f) % w
            val size = 3f + abs(sin(time * 0.08f + it)) * 6f
            circle(canvas, bx, floor - 9f, size, 0xFFFFD54F.toInt())
        }
    }

    private fun lavaStream(canvas: Canvas, time: Int, points: FloatArray) {
        for (i in 0 until points.size - 2 step 2) {
            stroke(canvas, points[i], points[i + 1], points[i + 2], points[i + 3], 18f, 0xFFD84315.toInt())
            stroke(canvas, points[i], points[i + 1], points[i + 2], points[i + 3], 8f, 0xFFFF9100.toInt())
        }
        val segments = points.size / 2 - 1
        repeat(7) {
            val at = ((time * 0.012f + it / 7f) % 1f) * segments
            val s = floor(at).toInt().coerceAtMost(segments - 1)
            val f = at - s
            val x = points[s * 2] + (points[s * 2 + 2] - points[s * 2]) * f
            val y = points[s * 2 + 1] + (points[s * 2 + 3] - points[s * 2 + 1]) * f
            circle(canvas, x, y, 7f, 0xFFFFE57F.toInt())
        }
    }

    // ---- Shadow temple ----

    private fun temple(canvas: Canvas, time: Int) {
        val light = 1f - Weather.darkness(time)
        sky(canvas, 5, 0xFF06020F, 0xFF2A1245)
        repeat(70) {
            circle(canvas, noise(it, 70) * w, noise(it, 71) * 330f, 1.5f + sin(time * 0.05f + it) * 0.8f, 0xFFD1C4E9.toInt())
        }
        halo(canvas, w / 2f, 230f, 200f, 0xFF9C27B0.toInt(), 0.6f)
        circle(canvas, w / 2f, 230f, 96f, 0xFFB39DDB.toInt())
        // Temple roof and back wall.
        shape(canvas, 0xFF150C22.toInt(), w / 2f - 360f, 360f, w / 2f, 262f, w / 2f + 360f, 360f)
        fill(canvas, w / 2f - 300f, 356f, w / 2f + 300f, floor, 0xFF1B102C.toInt())
        for (i in -2..2) fill(canvas, w / 2f + i * 115f - 32f, 410f, w / 2f + i * 115f + 32f, floor, 0xFF0A0512.toInt())
        // Stone floor tiles.
        fill(canvas, 0f, floor, w, h, 0xFF2A2233.toInt())
        var tile = 0f
        while (tile < w) {
            stroke(canvas, tile, floor, tile - (w / 2f - tile) * 0.25f, h, 2f, 0xFF15101C.toInt())
            tile += 110f
        }
        stroke(canvas, 0f, floor + 55f, w, floor + 55f, 2f, 0xFF15101C.toInt())
        // Pillars topped with fire bowls.
        val count = 5
        repeat(count) { i ->
            val x = 70f + i * (w - 140f) / (count - 1)
            fill(canvas, x - 30f, 270f, x + 30f, floor, 0xFF3A3048.toInt())
            stroke(canvas, x - 12f, 282f, x - 12f, floor - 14f, 4f, 0xFF221B2D.toInt())
            stroke(canvas, x + 12f, 282f, x + 12f, floor - 14f, 4f, 0xFF221B2D.toInt())
            fill(canvas, x - 44f, floor - 16f, x + 44f, floor, 0xFF4B3F5C.toInt())
            fill(canvas, x - 42f, 258f, x + 42f, 274f, 0xFF4B3F5C.toInt())
            shape(canvas, 0xFF6D4C41.toInt(), x - 36f, 236f, x + 36f, 236f, x + 22f, 260f, x - 22f, 260f)
            if (light > 0.3f) {
                val flicker = sin(time * 0.31f + i * 2f) * 6f + sin(time * 0.53f + i) * 4f
                halo(canvas, x, 210f, 150f, 0xFFFF8F00.toInt(), 0.5f * light)
                flame(canvas, x, 238f, 33f, 76f + flicker, flicker, 0xFFE65100.toInt())
                flame(canvas, x, 238f, 22f, 55f - flicker, -flicker, 0xFFFFA000.toInt())
                flame(canvas, x, 238f, 11f, 32f + flicker, flicker * 0.5f, 0xFFFFF59D.toInt())
                repeat(5) {
                    val rise = (time * 2f + it * 23f + i * 11f) % 110f
                    circle(canvas, x + sin(rise * 0.1f + it) * 16f, 180f - rise, 2.5f, fade(0xFFFFCA28, 1f - rise / 110f))
                }
            }
        }
    }

    private fun flame(canvas: Canvas, x: Float, base: Float, half: Float, height: Float, bend: Float, color: Int) {
        path.rewind()
        path.moveTo(x - half, base)
        path.quadTo(x - half * 1.1f, base - height * 0.5f, x + bend, base - height)
        path.quadTo(x + half * 1.1f, base - height * 0.45f, x + half, base)
        path.close()
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawPath(path, paint)
    }

    // ---- Helpers ----

    /** A repeatable pseudo-random number from 0 to 1. */
    private fun noise(i: Int, salt: Int): Float {
        val v = sin(i * 12.9898 + salt * 78.233) * 43758.5453
        return (v - kotlin.math.floor(v)).toFloat()
    }

    private fun fade(color: Long, alpha: Float): Int =
        (color.toInt() and 0x00FFFFFF) or ((alpha.coerceIn(0f, 1f) * 255).toInt() shl 24)

    private fun mix(a: Int, b: Int, t: Float): Int {
        fun m(x: Int, y: Int) = (x + (y - x) * t.coerceIn(0f, 1f)).toInt()
        return Color.rgb(m(Color.red(a), Color.red(b)), m(Color.green(a), Color.green(b)), m(Color.blue(a), Color.blue(b)))
    }

    private fun sky(canvas: Canvas, key: Long, top: Long, bottom: Long) {
        paint.style = Paint.Style.FILL
        paint.color = Color.BLACK
        paint.shader = gradients.getOrPut(key) {
            LinearGradient(0f, 0f, 0f, 620f, top.toInt(), bottom.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }

    /** A soft round light. */
    private fun halo(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int, alpha: Float) {
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(radius, radius)
        paint.style = Paint.Style.FILL
        paint.color = Color.BLACK
        paint.shader = glow
        paint.colorFilter = android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN)
        paint.alpha = (alpha * 255).toInt()
        canvas.drawCircle(0f, 0f, 1f, paint)
        paint.shader = null
        paint.colorFilter = null
        canvas.restore()
    }

    private fun fill(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawRect(left, top, right, bottom, paint)
    }

    private fun circle(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawCircle(x, y, radius, paint)
    }

    private fun stroke(canvas: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, width: Float, color: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.color = color
        canvas.drawLine(x0, y0, x1, y1, paint)
        paint.style = Paint.Style.FILL
    }

    private fun shape(canvas: Canvas, color: Int, vararg points: Float) {
        path.rewind()
        path.moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) path.lineTo(points[i], points[i + 1])
        path.close()
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawPath(path, paint)
    }
}
