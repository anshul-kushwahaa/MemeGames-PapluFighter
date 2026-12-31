package com.paplu.fighter.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import com.paplu.fighter.game.ARENA_WIDTH
import com.paplu.fighter.game.BLAST_COST
import com.paplu.fighter.game.Fighter
import com.paplu.fighter.game.Input
import com.paplu.fighter.game.Levels
import com.paplu.fighter.game.Match
import com.paplu.fighter.game.Phase
import com.paplu.fighter.game.State
import com.paplu.fighter.game.TICKS_PER_SECOND
import com.paplu.fighter.game.World
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private enum class Screen { SPLASH, ENDING, MENU, LEVELS, HELP, FIGHT, PAUSE, RESULT }

private enum class Pad(val label: String) {
    LEFT("◀"), RIGHT("▶"), JUMP("▲"), PUNCH("PUNCH"), KICK("KICK"), BLOCK("BLOCK"), BLAST("BLAST")
}

private class Button(val rect: RectF, val label: String, val enabled: Boolean, val onClick: () -> Unit)

private const val FLOOR = 560f
private const val TICK_MS = 1000.0 / TICKS_PER_SECOND
private const val PLAYER_COLOR = 0xFF29B6F6.toInt()
private const val SPLASH_TICKS = 170
private const val IDLE_TICKS = 5 * TICKS_PER_SECOND
private const val ENDING_TICKS = 12 * TICKS_PER_SECOND

/** The whole game is drawn here, in a coordinate space at least 1280 x 720. */
class GameView(context: Context) : View(context) {
    private val progress = Progress(context)
    private val sounds = Sounds(context).also { it.enabled = progress.soundOn }
    private val backgrounds = Backgrounds()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var screen = Screen.SPLASH
    /** Ticks spent on the current splash or ending screen. */
    private var screenTime = 0
    /** Ticks since the menu was last touched, and which routine comes next. */
    private var idleTicks = 0
    private var routineIndex = 0
    /** Ticks of the current fight; drives the weather. */
    private var fightTime = 0
    private var match: Match? = null
    private var playerArt = StickmanRenderer(Outfits.paplu)
    private var enemyArt = StickmanRenderer(Outfits.enemy(1))
    private val hero = StickmanRenderer(Outfits.paplu)
    private val sunset = LinearGradient(
        0f, 0f, 0f, 720f,
        intArrayOf(0xFF2A0E3A.toInt(), 0xFF8E2A3C.toInt(), 0xFFE8772E.toInt()), null, Shader.TileMode.CLAMP,
    )

    // Screen-to-game mapping.
    private var scale = 1f
    private var originX = 0f
    private var originY = 0f
    private var w = 1280f
    private var h = 720f

    private var buttons = listOf<Button>()
    private var pressedButton: Button? = null
    private var held = setOf<Pad>()
    private val tapped = mutableSetOf<Pad>()
    private val keys = mutableSetOf<Pad>()

    private var lastFrame = 0L
    private var pending = 0.0
    private var time = 0

    init {
        isFocusable = true
    }

    // ---- Lifecycle ----

    fun pause() {
        if (screen == Screen.FIGHT) screen = Screen.PAUSE
        held = emptySet()
        keys.clear()
        tapped.clear()
        lastFrame = 0L
        sounds.rain(false)
        invalidate()
    }

    fun release() = sounds.release()

    /** Returns false when the app should close. */
    fun handleBack(): Boolean {
        when (screen) {
            Screen.MENU, Screen.SPLASH -> return false
            Screen.ENDING -> restartGame()
            Screen.FIGHT -> screen = Screen.PAUSE
            Screen.PAUSE -> screen = Screen.FIGHT
            Screen.LEVELS, Screen.HELP -> open(Screen.MENU)
            Screen.RESULT -> screen = Screen.LEVELS
        }
        invalidate()
        return true
    }

    // ---- Layout ----

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        // Keep the controls clear of camera cut-outs.
        if (Build.VERSION.SDK_INT >= 28) {
            val cutout = insets.displayCutout
            setPadding(cutout?.safeInsetLeft ?: 0, cutout?.safeInsetTop ?: 0, cutout?.safeInsetRight ?: 0, cutout?.safeInsetBottom ?: 0)
            updateTransform()
        }
        return insets
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) = updateTransform()

    private fun updateTransform() {
        val usableW = (width - paddingLeft - paddingRight).toFloat()
        val usableH = (height - paddingTop - paddingBottom).toFloat()
        if (usableW <= 0f || usableH <= 0f) return
        scale = min(usableW / 1280f, usableH / 720f)
        w = usableW / scale
        h = usableH / scale
        originX = paddingLeft.toFloat()
        originY = paddingTop.toFloat()
    }

    // ---- Loop ----

    private fun step() {
        val now = SystemClock.uptimeMillis()
        if (lastFrame != 0L) pending += (now - lastFrame).coerceAtMost(100L).toDouble()
        lastFrame = now
        while (pending >= TICK_MS) {
            pending -= TICK_MS
            time++
            tick()
        }
    }

    /** Changes screen and restarts its timers. */
    private fun open(next: Screen) {
        screen = next
        screenTime = 0
        idleTicks = 0
    }

    private fun restartGame() {
        match = null
        routineIndex = 0
        open(Screen.SPLASH)
    }

    private fun tick() {
        screenTime++
        when (screen) {
            Screen.SPLASH -> if (screenTime >= SPLASH_TICKS) open(Screen.MENU)
            Screen.ENDING -> if (screenTime >= ENDING_TICKS) restartGame()
            Screen.MENU -> idleTicks++
            else -> Unit
        }
        val m = match ?: return
        if (screen != Screen.FIGHT) return
        fightTime++
        Weather.cue(m.level.world, fightTime)?.let(sounds::play)
        val fresh = tapped.toSet()
        tapped.clear()
        val down = held + keys
        m.update(
            Input(
                left = Pad.LEFT in down,
                right = Pad.RIGHT in down,
                jump = Pad.JUMP in down || Pad.JUMP in fresh,
                block = Pad.BLOCK in down,
                punch = Pad.PUNCH in fresh,
                kick = Pad.KICK in fresh,
                blast = Pad.BLAST in fresh,
            ),
        )
        m.events.forEach(sounds::play)
        m.events.clear()
        if (m.phase == Phase.OVER && m.phaseTime >= 130) {
            if (m.playerWon) progress.record(m.level.number, m.stars)
            held = emptySet()
            // Winning the last level ends the game.
            if (m.playerWon && m.level.number == Levels.all.size) open(Screen.ENDING) else open(Screen.RESULT)
        }
    }

    private fun startLevel(number: Int) {
        val level = Levels.get(number)
        match = Match(level)
        playerArt = StickmanRenderer(Outfits.paplu)
        enemyArt = StickmanRenderer(Outfits.enemy(number), level.boss)
        fightTime = 0
        screen = Screen.FIGHT
        held = emptySet()
        tapped.clear()
        pending = 0.0
    }

    // ---- Drawing ----

    override fun onDraw(canvas: Canvas) {
        step()
        canvas.drawColor(Color.BLACK)
        canvas.save()
        canvas.translate(originX, originY)
        canvas.scale(scale, scale)

        val next = mutableListOf<Button>()
        val m = match
        when (screen) {
            Screen.SPLASH -> drawSplash(canvas)
            Screen.ENDING -> drawEnding(canvas, next)
            Screen.MENU -> drawMenu(canvas, next)
            Screen.LEVELS -> drawLevels(canvas, next)
            Screen.HELP -> drawHelp(canvas, next)
            Screen.FIGHT -> if (m != null) drawFight(canvas, m, next)
            Screen.PAUSE -> if (m != null) drawPause(canvas, m, next)
            Screen.RESULT -> if (m != null) drawResult(canvas, m, next)
        }
        buttons = next
        sounds.rain(screen == Screen.FIGHT && m?.level?.world == World.ROOFTOP)
        canvas.restore()
        postInvalidateOnAnimation()
    }

    private fun drawScenery(canvas: Canvas, world: World) {
        // On screens taller than 16:9 the floor moves down with the controls.
        backgrounds.draw(canvas, world, w, h, FLOOR + h - 720f, time)
    }

    private fun drawSplash(canvas: Canvas) {
        backdrop(canvas)
        val floor = h - 120f
        val routine = Routine.all[1]
        hero.drawPose(canvas, routine.poseAt(screenTime % routine.length), w / 2f, floor - 40f, 1, 1.35f, time, Face.ANGRY)
        text(canvas, "PAPLU FIGHTER", w / 2f, 130f, 92f, 0xFFFFD54F.toInt())
        text(canvas, "The dojo awaits", w / 2f, 180f, 30f, Color.WHITE)
        val loaded = (screenTime / SPLASH_TICKS.toFloat()).coerceAtMost(1f)
        panel(canvas, w / 2f - 260f, floor + 30f, w / 2f + 260f, floor + 48f, 9f, 0x66000000)
        panel(canvas, w / 2f - 260f, floor + 30f, w / 2f - 260f + 520f * loaded, floor + 48f, 9f, 0xFFFF9800.toInt())
        text(canvas, "Loading…  ${(loaded * 100).toInt()}%", w / 2f, floor + 82f, 24f, Color.WHITE)
    }

    private fun drawMenu(canvas: Canvas, out: MutableList<Button>) {
        backdrop(canvas)
        val left = w / 2f - 390f
        text(canvas, "PAPLU", left, 120f, 96f, 0xFFFFD54F.toInt())
        text(canvas, "FIGHTER", left, 208f, 84f, Color.WHITE)
        text(canvas, "Stickman combat • 20 levels", left, 254f, 28f, 0xFFFFCC80.toInt())
        button(canvas, out, left, 345f, 370f, 100f, "▶  PLAY") { open(Screen.LEVELS) }
        button(canvas, out, left, 458f, 370f, 82f, "HOW TO PLAY") { open(Screen.HELP) }
        button(canvas, out, left, 554f, 370f, 82f, if (progress.soundOn) "SOUND: ON" else "SOUND: OFF") {
            progress.soundOn = !progress.soundOn
            sounds.enabled = progress.soundOn
        }
        val stars = Levels.all.sumOf { progress.stars(it.number) }
        text(canvas, "★ $stars / ${Levels.all.size * 3}", left, h - 50f, 30f, 0xFFFFCA28.toInt())

        // Paplu shows off beside the buttons once the screen has been left alone.
        val x = w / 2f + 250f
        val floor = h - 90f
        panel(canvas, x - 250f, floor - 4f, x + 250f, floor + 26f, 15f, 0x55FFC107)
        var idle = idleTicks - IDLE_TICKS
        var index = routineIndex
        var pose = Poses.GUARD.mix(Poses.GUARD_BREATHE, sin(time * 0.08f) * 0.5f + 0.5f)
        var title = "PAPLU"
        var face = Face.HAPPY
        if (idle >= 0) {
            // Routines take turns, with a rest of the same length between them.
            while (idle >= Routine.all[index % Routine.all.size].length + IDLE_TICKS) {
                idle -= Routine.all[index % Routine.all.size].length + IDLE_TICKS
                index++
            }
            val routine = Routine.all[index % Routine.all.size]
            if (idle < routine.length) {
                pose = routine.poseAt(idle)
                title = routine.title
                face = if (index % Routine.all.size < 2) Face.ANGRY else Face.CALM
            }
        }
        hero.drawPose(canvas, pose, x, floor, -1, 1.75f, time, face)
        text(canvas, title, x, floor + 66f, 28f, Color.WHITE)
    }

    private fun drawEnding(canvas: Canvas, out: MutableList<Button>) {
        backdrop(canvas)
        val routine = Routine.all[screenTime / 200 % 2]
        val pose = if (screenTime < 150) Poses.WIN else routine.poseAt(screenTime % routine.length)
        hero.drawPose(canvas, pose, w / 2f, h - 130f, 1, 1.5f, time, Face.HAPPY)
        repeat(60) {
            paint.style = Paint.Style.FILL
            paint.color = Color.HSVToColor(floatArrayOf(it * 47f % 360f, 0.8f, 1f))
            val x = (it * 137f + sin(time * 0.05f + it) * 30f).mod(w)
            val y = (it * 89f + time * (2f + it % 3)).mod(h)
            canvas.drawRect(x, y, x + 9f, y + 15f, paint)
        }
        text(canvas, "CHAMPION!", w / 2f, 130f, 100f, 0xFFFFD54F.toInt())
        text(canvas, "Paplu has beaten all ${Levels.all.size} fighters", w / 2f, 185f, 32f, Color.WHITE)
        val seconds = ((ENDING_TICKS - screenTime) / TICKS_PER_SECOND).coerceAtLeast(0) + 1
        button(canvas, out, w / 2f, h - 60f, 420f, 74f, "PLAY AGAIN ($seconds)") { restartGame() }
    }

    /** Evening sky and temple silhouette behind the splash, menu and ending. */
    private fun backdrop(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = Color.BLACK
        paint.shader = sunset
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        paint.color = 0x33FFE082
        canvas.drawCircle(w / 2f + 250f, h - 300f, 230f + sin(time * 0.03f) * 8f, paint)
        canvas.drawCircle(w / 2f + 250f, h - 300f, 170f, paint)
        paint.color = 0xFF1A0B14.toInt()
        var x = 0f
        var i = 0
        while (x < w) {
            val top = h - 150f - (i * 53 % 90)
            canvas.drawRect(x, top, x + 130f, h, paint)
            canvas.drawRect(x + 20f, top - 24f, x + 110f, top, paint)
            x += 150f
            i++
        }
        canvas.drawRect(0f, h - 90f, w, h, paint)
        repeat(26) {
            paint.color = 0x88FFAB40.toInt()
            val px = (it * 211f + sin(time * 0.02f + it) * 40f).mod(w)
            val py = h - (it * 97f + time * (0.6f + it % 3 * 0.3f)).mod(h)
            canvas.drawCircle(px, py, 3f, paint)
        }
    }

    private fun panel(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, radius: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint)
    }

    private fun drawHelp(canvas: Canvas, out: MutableList<Button>) {
        drawScenery(canvas, World.DOJO)
        shade(canvas)
        text(canvas, "HOW TO PLAY", w / 2f, 90f, 60f, Color.WHITE)
        val lines = listOf(
            "◀ ▶  move          ▲  jump",
            "Keyboard: A D move, W jump, S block, J punch, K kick, L blast",
            "PUNCH: tap 3 times for jab, cross, uppercut",
            "KICK: longer reach. Punch then kick also combos",
            "Jump, then PUNCH or KICK for a flying kick",
            "BLOCK: hold to take much less damage",
            "BLAST: fire energy when the blue bar is half full",
            "Every 4th level is a boss. All levels are open.",
        )
        lines.forEachIndexed { i, line -> text(canvas, line, w / 2f, 165f + i * 52f, 32f, Color.WHITE) }
        button(canvas, out, w / 2f, h - 80f, 260f, 76f, "BACK") { open(Screen.MENU) }
    }

    private fun drawLevels(canvas: Canvas, out: MutableList<Button>) {
        drawScenery(canvas, World.ROOFTOP)
        shade(canvas)
        text(canvas, "SELECT LEVEL", w / 2f, 68f, 52f, Color.WHITE)
        val cellW = 200f
        val cellH = 100f
        val left = w / 2f - cellW * 2f + 60f
        World.entries.forEachIndexed { row, world ->
            val y = 150f + row * 112f
            text(canvas, world.title, left - 120f, y + 9f, 26f, 0xFFFFD54F.toInt(), Paint.Align.RIGHT)
            for (column in 0 until 4) {
                val level = Levels.get(row * 4 + column + 1)
                val unlocked = progress.isUnlocked(level.number)
                val x = left + column * cellW
                val label = if (level.boss) "${level.number} BOSS" else "${level.number}"
                button(canvas, out, x, y, cellW - 20f, cellH - 8f, "", unlocked) { startLevel(level.number) }
                text(canvas, label, x, y - 2f, 34f, if (unlocked) Color.WHITE else Color.GRAY)
                val stars = progress.stars(level.number)
                val below = if (unlocked) "★".repeat(stars) + "☆".repeat(3 - stars) else "locked"
                text(canvas, below, x, y + 32f, 24f, if (unlocked) 0xFFFFCA28.toInt() else Color.GRAY)
            }
        }
        button(canvas, out, 110f, 60f, 160f, 68f, "BACK") { open(Screen.MENU) }
    }

    private fun drawWorld(canvas: Canvas, m: Match) {
        val world = m.level.world
        canvas.save()
        if (world == World.VOLCANO) {
            // The earthquake shakes the whole arena, fighters included.
            val quake = Weather.quake(fightTime)
            canvas.translate(sin(fightTime * 2.3f) * 9f * quake, sin(fightTime * 3.1f) * 6f * quake)
        }
        backgrounds.draw(canvas, world, w, h, FLOOR + h - 720f, fightTime)
        val offsetX = (w - ARENA_WIDTH) / 2f
        val floor = FLOOR + h - 720f
        enemyArt.draw(canvas, m.enemy, floor, offsetX, time)
        playerArt.draw(canvas, m.player, floor, offsetX, time)

        paint.style = Paint.Style.FILL
        for (p in m.projectiles) {
            val tint = if (p.owner === m.player) PLAYER_COLOR else m.level.enemyColor
            val x = offsetX + p.x
            val y = floor - p.y
            paint.color = tint and 0x00FFFFFF or 0x66000000
            canvas.drawCircle(x - p.dir * 26f, y, 18f, paint)
            canvas.drawCircle(x, y, 32f + sin(time * 0.6f) * 4f, paint)
            paint.color = tint
            canvas.drawCircle(x, y, 22f, paint)
            paint.color = Color.WHITE
            canvas.drawCircle(x, y, 11f, paint)
        }
        for (impact in m.impacts) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 6f
            val alpha = 255 - impact.age * 19
            paint.color = if (impact.blocked) Color.argb(alpha, 144, 202, 249) else Color.argb(alpha, 255, 235, 59)
            val x = offsetX + impact.x
            val y = floor - impact.y
            val inner = 8f + impact.age * 3f
            val outer = inner + if (impact.blocked) 12f else 26f
            for (i in 0 until 8) {
                val a = i * Math.PI / 4
                val cos = kotlin.math.cos(a).toFloat()
                val sin = kotlin.math.sin(a).toFloat()
                canvas.drawLine(x + cos * inner, y + sin * inner, x + cos * outer, y + sin * outer, paint)
            }
        }
        canvas.restore()
        backgrounds.drawFront(canvas, world, w, h, fightTime)
    }

    private fun drawFight(canvas: Canvas, m: Match, out: MutableList<Button>) {
        drawWorld(canvas, m)
        drawHud(canvas, m)
        button(canvas, out, w / 2f, 118f, 90f, 52f, "II") { screen = Screen.PAUSE }

        for (pad in Pad.entries) {
            val (x, y, r) = padCircle(pad)
            val active = pad in held || pad in keys
            val ready = pad != Pad.BLAST || m.player.energy >= BLAST_COST
            paint.style = Paint.Style.FILL
            paint.color = when {
                active -> 0xAAFFFFFF.toInt()
                pad == Pad.BLAST && ready -> 0xBB0288D1.toInt()
                else -> 0x55000000
            }
            canvas.drawCircle(x, y, r, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4f
            paint.color = if (ready) 0xCCFFFFFF.toInt() else 0x55FFFFFF
            canvas.drawCircle(x, y, r, paint)
            val size = if (pad.label.length > 1) 27f else 46f
            text(canvas, pad.label, x, y + size * 0.36f, size, if (ready) Color.WHITE else Color.GRAY)
        }

        if (m.phase == Phase.INTRO) {
            val title = if (m.phaseTime < 55) "LEVEL ${m.level.number}: ${m.level.enemyName}" else "FIGHT!"
            text(canvas, title, w / 2f, 260f, 66f, Color.WHITE)
        } else if (m.phase == Phase.OVER) {
            text(canvas, if (m.enemy.hp <= 0f || m.player.hp <= 0f) "K.O." else "TIME UP", w / 2f, 270f, 100f, 0xFFFF5252.toInt())
        }
    }

    private fun drawHud(canvas: Canvas, m: Match) {
        bar(canvas, m.player, 30f, false, "YOU", PLAYER_COLOR)
        bar(canvas, m.enemy, w - 30f, true, m.level.enemyName, m.level.enemyColor)
        text(canvas, "${(m.ticksLeft + TICKS_PER_SECOND - 1) / TICKS_PER_SECOND}", w / 2f, 70f, 54f, Color.WHITE)
    }

    private fun bar(canvas: Canvas, f: Fighter, edge: Float, mirrored: Boolean, name: String, color: Int) {
        val length = 470f
        fun rect(top: Float, bottom: Float, fraction: Float, c: Int) {
            paint.style = Paint.Style.FILL
            paint.color = c
            val width = length * fraction
            if (mirrored) canvas.drawRect(edge - width, top, edge, bottom, paint)
            else canvas.drawRect(edge, top, edge + width, bottom, paint)
        }
        rect(30f, 62f, 1f, 0x99000000.toInt())
        val health = f.hp / f.maxHp
        rect(30f, 62f, health, if (health > 0.3f) 0xFF43A047.toInt() else 0xFFE53935.toInt())
        rect(68f, 80f, 0.6f, 0x99000000.toInt())
        rect(68f, 80f, 0.6f * f.energy / 100f, 0xFF29B6F6.toInt())
        text(canvas, name, edge, 114f, 30f, color, if (mirrored) Paint.Align.RIGHT else Paint.Align.LEFT)
    }

    private fun drawPause(canvas: Canvas, m: Match, out: MutableList<Button>) {
        drawWorld(canvas, m)
        shade(canvas)
        text(canvas, "PAUSED", w / 2f, 200f, 80f, Color.WHITE)
        button(canvas, out, w / 2f, 320f, 320f, 84f, "RESUME") { screen = Screen.FIGHT }
        button(canvas, out, w / 2f, 422f, 320f, 84f, "RESTART") { startLevel(m.level.number) }
        button(canvas, out, w / 2f, 524f, 320f, 84f, "LEVELS") { screen = Screen.LEVELS }
    }

    private fun drawResult(canvas: Canvas, m: Match, out: MutableList<Button>) {
        drawWorld(canvas, m)
        shade(canvas)
        val number = m.level.number
        val title = if (m.playerWon) "YOU WIN!" else "YOU LOSE"
        text(canvas, title, w / 2f, 190f, 92f, if (m.playerWon) 0xFFFFD54F.toInt() else 0xFFFF5252.toInt())
        if (m.playerWon) {
            text(canvas, "★".repeat(m.stars) + "☆".repeat(3 - m.stars), w / 2f, 290f, 80f, 0xFFFFCA28.toInt())
        } else {
            text(canvas, "Tip: block, then punish the recovery", w / 2f, 280f, 34f, Color.WHITE)
        }
        if (m.playerWon && number < Levels.all.size) {
            button(canvas, out, w / 2f, 370f, 360f, 84f, "NEXT LEVEL") { startLevel(number + 1) }
        }
        button(canvas, out, w / 2f, 470f, 360f, 84f, if (m.playerWon) "REPLAY" else "TRY AGAIN") { startLevel(number) }
        button(canvas, out, w / 2f, 570f, 360f, 84f, "LEVELS") { screen = Screen.LEVELS }
    }

    private fun shade(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = 0x99000000.toInt()
        canvas.drawRect(0f, 0f, w, h, paint)
    }

    private fun text(
        canvas: Canvas,
        value: String,
        x: Float,
        y: Float,
        size: Float,
        color: Int,
        align: Paint.Align = Paint.Align.CENTER,
    ) {
        paint.style = Paint.Style.FILL
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = size
        paint.textAlign = align
        paint.color = color
        paint.setShadowLayer(4f, 2f, 2f, Color.BLACK)
        canvas.drawText(value, x, y, paint)
        paint.clearShadowLayer()
    }

    private fun button(
        canvas: Canvas,
        out: MutableList<Button>,
        cx: Float,
        cy: Float,
        width: Float,
        height: Float,
        label: String,
        enabled: Boolean = true,
        onClick: () -> Unit,
    ) {
        val rect = RectF(cx - width / 2f, cy - height / 2f, cx + width / 2f, cy + height / 2f)
        paint.style = Paint.Style.FILL
        paint.color = if (enabled) 0xCCC62828.toInt() else 0x88444444.toInt()
        canvas.drawRoundRect(rect, 18f, 18f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = if (enabled) Color.WHITE else Color.GRAY
        canvas.drawRoundRect(rect, 18f, 18f, paint)
        if (label.isNotEmpty()) text(canvas, label, cx, cy + 12f, 34f, Color.WHITE)
        out += Button(rect, label, enabled, onClick)
    }

    // ---- Keyboard (emulators and Chromebooks) ----

    private fun padFor(keyCode: Int): Pad? = when (keyCode) {
        KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT -> Pad.LEFT
        KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT -> Pad.RIGHT
        KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_SPACE -> Pad.JUMP
        KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN -> Pad.BLOCK
        KeyEvent.KEYCODE_J -> Pad.PUNCH
        KeyEvent.KEYCODE_K -> Pad.KICK
        KeyEvent.KEYCODE_L -> Pad.BLAST
        else -> null
    }

    /** Returns true when the key is a game control. */
    fun key(keyCode: Int, pressed: Boolean): Boolean {
        val pad = padFor(keyCode) ?: return false
        if (screen != Screen.FIGHT) {
            keys.clear()
            return false
        }
        if (!pressed) keys.remove(pad) else if (keys.add(pad)) tapped += pad
        return true
    }

    // ---- Touch ----

    private fun padCircle(pad: Pad): Triple<Float, Float, Float> = when (pad) {
        Pad.LEFT -> Triple(100f, h - 90f, 72f)
        Pad.RIGHT -> Triple(265f, h - 90f, 72f)
        Pad.JUMP -> Triple(182f, h - 235f, 64f)
        Pad.BLOCK -> Triple(w - 415f, h - 80f, 66f)
        Pad.PUNCH -> Triple(w - 260f, h - 100f, 74f)
        Pad.KICK -> Triple(w - 100f, h - 130f, 74f)
        Pad.BLAST -> Triple(w - 200f, h - 260f, 62f)
    }

    /** The control under a finger, allowing some slack around each circle. */
    private fun padAt(x: Float, y: Float): Pad? = Pad.entries
        .map { pad ->
            val (cx, cy, r) = padCircle(pad)
            pad to hypot(x - cx, y - cy) / r
        }
        .filter { it.second < 1.3f }
        .minByOrNull { it.second }
        ?.first

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        fun gameX(i: Int) = (event.getX(i) - originX) / scale
        fun gameY(i: Int) = (event.getY(i) - originY) / scale
        val action = event.actionMasked
        val index = event.actionIndex

        if (screen == Screen.MENU) {
            // Any touch sends Paplu back to his guard; the next show is a different routine.
            if (idleTicks >= IDLE_TICKS) routineIndex++
            idleTicks = 0
        }
        if (screen == Screen.SPLASH) {
            if (action == MotionEvent.ACTION_UP) open(Screen.MENU)
            return true
        }

        if (screen == Screen.FIGHT) {
            val now = mutableSetOf<Pad>()
            val lifting = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP
            if (action != MotionEvent.ACTION_CANCEL) {
                for (i in 0 until event.pointerCount) {
                    if (lifting && i == index) continue
                    padAt(gameX(i), gameY(i))?.let(now::add)
                }
            }
            tapped += now - held
            held = now
        }

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                pressedButton = buttons.firstOrNull { it.enabled && it.rect.contains(gameX(index), gameY(index)) }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val button = pressedButton
                pressedButton = null
                // Buttons are rebuilt every frame, so match on position.
                if (button != null && button.rect.contains(gameX(index), gameY(index))) {
                    sounds.click()
                    button.onClick()
                    buttons = emptyList()
                }
            }
            MotionEvent.ACTION_CANCEL -> pressedButton = null
        }
        return true
    }
}
