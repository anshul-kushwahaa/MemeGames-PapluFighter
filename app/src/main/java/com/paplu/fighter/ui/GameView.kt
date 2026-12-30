package com.paplu.fighter.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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

private enum class Screen { MENU, LEVELS, HELP, FIGHT, PAUSE, RESULT }

private enum class Pad(val label: String) {
    LEFT("◀"), RIGHT("▶"), JUMP("▲"), PUNCH("PUNCH"), KICK("KICK"), BLOCK("BLOCK"), BLAST("BLAST")
}

private class Button(val rect: RectF, val label: String, val enabled: Boolean, val onClick: () -> Unit)

private const val FLOOR = 560f
private const val TICK_MS = 1000.0 / TICKS_PER_SECOND
private const val PLAYER_COLOR = 0xFF29B6F6.toInt()

/** The whole game is drawn here, in a coordinate space at least 1280 x 720. */
class GameView(context: Context) : View(context) {
    private val progress = Progress(context)
    private val sounds = Sounds(context).also { it.enabled = progress.soundOn }
    private val backgrounds = Backgrounds()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var screen = Screen.MENU
    private var match: Match? = null
    private var playerArt = StickmanRenderer(PLAYER_COLOR)
    private var enemyArt = StickmanRenderer(Color.GRAY)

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
        invalidate()
    }

    fun release() = sounds.release()

    /** Returns false when the app should close. */
    fun handleBack(): Boolean {
        when (screen) {
            Screen.MENU -> return false
            Screen.FIGHT -> screen = Screen.PAUSE
            Screen.PAUSE -> screen = Screen.FIGHT
            Screen.LEVELS, Screen.HELP -> screen = Screen.MENU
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

    private fun tick() {
        val m = match ?: return
        if (screen != Screen.FIGHT) return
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
            screen = Screen.RESULT
            held = emptySet()
        }
    }

    private fun startLevel(number: Int) {
        val level = Levels.get(number)
        match = Match(level)
        playerArt = StickmanRenderer(PLAYER_COLOR)
        enemyArt = StickmanRenderer(level.enemyColor, level.boss)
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
            Screen.MENU -> drawMenu(canvas, next)
            Screen.LEVELS -> drawLevels(canvas, next)
            Screen.HELP -> drawHelp(canvas, next)
            Screen.FIGHT -> if (m != null) drawFight(canvas, m, next)
            Screen.PAUSE -> if (m != null) drawPause(canvas, m, next)
            Screen.RESULT -> if (m != null) drawResult(canvas, m, next)
        }
        buttons = next
        canvas.restore()
        postInvalidateOnAnimation()
    }

    private fun drawScenery(canvas: Canvas, world: World) {
        // On screens taller than 16:9 the floor moves down with the controls.
        backgrounds.draw(canvas, world, w, h, FLOOR + h - 720f, time)
    }

    private fun drawMenu(canvas: Canvas, out: MutableList<Button>) {
        drawScenery(canvas, World.TEMPLE)
        text(canvas, "PAPLU FIGHTER", w / 2f, 170f, 96f, Color.WHITE)
        text(canvas, "Stickman combat • 20 levels", w / 2f, 225f, 34f, 0xFFFFD54F.toInt())
        button(canvas, out, w / 2f, 330f, 340f, 84f, "PLAY") { screen = Screen.LEVELS }
        button(canvas, out, w / 2f, 432f, 340f, 84f, "HOW TO PLAY") { screen = Screen.HELP }
        button(canvas, out, w / 2f, 534f, 340f, 84f, if (progress.soundOn) "SOUND: ON" else "SOUND: OFF") {
            progress.soundOn = !progress.soundOn
            sounds.enabled = progress.soundOn
        }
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
            "Every 4th level is a boss. Win to unlock the next level.",
        )
        lines.forEachIndexed { i, line -> text(canvas, line, w / 2f, 165f + i * 52f, 32f, Color.WHITE) }
        button(canvas, out, w / 2f, h - 80f, 260f, 76f, "BACK") { screen = Screen.MENU }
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
        button(canvas, out, 110f, 60f, 160f, 68f, "BACK") { screen = Screen.MENU }
    }

    private fun drawWorld(canvas: Canvas, m: Match) {
        drawScenery(canvas, m.level.world)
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
        val last = number == Levels.all.size
        val title = when {
            !m.playerWon -> "YOU LOSE"
            last -> "CHAMPION!"
            else -> "YOU WIN!"
        }
        text(canvas, title, w / 2f, 190f, 92f, if (m.playerWon) 0xFFFFD54F.toInt() else 0xFFFF5252.toInt())
        if (m.playerWon) {
            text(canvas, "★".repeat(m.stars) + "☆".repeat(3 - m.stars), w / 2f, 290f, 80f, 0xFFFFCA28.toInt())
        } else {
            text(canvas, "Tip: block, then punish the recovery", w / 2f, 280f, 34f, Color.WHITE)
        }
        if (m.playerWon && !last) {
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
