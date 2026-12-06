package com.example.clock

import android.content.Context
import androidx.compose.ui.graphics.Color

object Settings {
    private fun p(c: Context) = c.getSharedPreferences("clock_prefs", 0)
    fun getBool(c: Context, k: String, d: Boolean): Boolean = p(c).getBoolean(k, d)
    fun putBool(c: Context, k: String, v: Boolean) { p(c).edit().putBoolean(k, v).apply() }
    fun getInt(c: Context, k: String, d: Int): Int = p(c).getInt(k, d)
    fun putInt(c: Context, k: String, v: Int) { p(c).edit().putInt(k, v).apply() }

    // dark-theme accent, light-theme accent
    val accents: List<Pair<Color, Color>> = listOf(
        Color(0xFF83E3C0) to Color(0xFF168C6A),
        Color(0xFF7CC4FF) to Color(0xFF1F6FB5),
        Color(0xFFFFC76B) to Color(0xFFB86E00),
        Color(0xFFFF8FB1) to Color(0xFFC2336B),
        Color(0xFFB69CFF) to Color(0xFF6B4BD6)
    )

    fun accent(i: Int, light: Boolean): Color {
        val a = accents[i.coerceIn(0, accents.size - 1)]
        return if (light) a.second else a.first
    }
}
