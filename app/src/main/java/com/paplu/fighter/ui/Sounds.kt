package com.paplu.fighter.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.paplu.fighter.R
import com.paplu.fighter.game.Event

class Sounds(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    private val byEvent = mapOf(
        Event.SWING to pool.load(context, R.raw.swing, 1),
        Event.HIT to pool.load(context, R.raw.hit, 1),
        Event.HEAVY_HIT to pool.load(context, R.raw.heavy, 1),
        Event.BLOCK to pool.load(context, R.raw.block, 1),
        Event.BLAST to pool.load(context, R.raw.blast, 1),
        Event.KO to pool.load(context, R.raw.ko, 1),
        Event.WIN to pool.load(context, R.raw.win, 1),
    )
    private val clickId = pool.load(context, R.raw.click, 1)

    private val byCue = mapOf(
        Cue.WIND to pool.load(context, R.raw.wind, 1),
        Cue.SHUTTER to pool.load(context, R.raw.shutter, 1),
        Cue.THUNDER to pool.load(context, R.raw.thunder, 1),
        Cue.RUMBLE to pool.load(context, R.raw.rumble, 1),
    )
    private val rainId = pool.load(context, R.raw.rain, 1)
    private var rainStream = 0

    var enabled = true

    fun play(cue: Cue) = play(byCue.getValue(cue))

    /** Starts or stops the looping rain. Safe to call every frame. */
    fun rain(on: Boolean) {
        val wanted = on && enabled
        if (wanted && rainStream == 0) {
            rainStream = pool.play(rainId, 0.8f, 0.8f, 2, -1, 1f)
        } else if (!wanted && rainStream != 0) {
            pool.stop(rainStream)
            rainStream = 0
        }
    }

    fun play(event: Event) = play(byEvent.getValue(event))

    fun click() = play(clickId)

    private fun play(id: Int) {
        if (enabled) pool.play(id, 1f, 1f, 1, 0, 1f)
    }

    fun release() = pool.release()
}
