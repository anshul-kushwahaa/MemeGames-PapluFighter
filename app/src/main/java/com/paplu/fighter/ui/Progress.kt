package com.paplu.fighter.ui

import android.content.Context

/** Saved on the device; the game has no server. */
class Progress(context: Context) {
    private val prefs = context.getSharedPreferences("progress", Context.MODE_PRIVATE)

    fun stars(level: Int): Int = prefs.getInt("stars_$level", 0)

    fun isUnlocked(level: Int): Boolean = level == 1 || stars(level - 1) > 0

    fun record(level: Int, stars: Int) {
        if (stars > stars(level)) prefs.edit().putInt("stars_$level", stars).apply()
    }

    var soundOn: Boolean
        get() = prefs.getBoolean("sound", true)
        set(value) = prefs.edit().putBoolean("sound", value).apply()
}
