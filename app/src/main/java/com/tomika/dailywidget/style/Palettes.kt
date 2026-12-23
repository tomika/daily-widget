package com.tomika.dailywidget.style

import androidx.annotation.StringRes
import com.tomika.dailywidget.R

class Tones(background: Long, ink: Long, accent: Long, onAccent: Long, row: Long, icon: Long) {
    val background = background.toInt()
    val ink = ink.toInt()
    val accent = accent.toInt()
    val onAccent = onAccent.toInt()
    val row = row.toInt()
    val icon = icon.toInt()
}

class Palette(val id: String, @StringRes val label: Int, private val light: Tones, private val dark: Tones) {
    fun tones(dark: Boolean) = if (dark) this.dark else light
}

object Palettes {
    val RED = Palette("red", R.string.palette_red,
        Tones(0xFFFFFFFF, 0xFF1D1B1A, 0xFFC4161C, 0xFFFFFFFF, 0xFFF5EFEC, 0xFFC4161C),
        Tones(0xFF211D1C, 0xFFF8F3F0, 0xFFC9252B, 0xFFFFFFFF, 0xFF3A3331, 0xFFFF8A85))
    val SKY = Palette("sky", R.string.palette_sky,
        Tones(0xFFCFE2FF, 0xFF08244A, 0xFF08244A, 0xFFFFFFFF, 0xFFEAF2FF, 0xFF0B57D0),
        Tones(0xFF10233F, 0xFFE4EEFF, 0xFFA9C8FF, 0xFF08244A, 0xFF1C3558, 0xFFA9C8FF))
    val PLUM = Palette("plum", R.string.palette_plum,
        Tones(0xFFF6E6F3, 0xFF35123A, 0xFF6B2F6B, 0xFFFFFFFF, 0xFFFDF6FC, 0xFF6B2F6B),
        Tones(0xFF2C1A30, 0xFFF7E9F8, 0xFFE3B4E6, 0xFF35123A, 0xFF43294A, 0xFFE3B4E6))
    val FOREST = Palette("forest", R.string.palette_forest,
        Tones(0xFFDDF0E4, 0xFF10301F, 0xFF1F6B4A, 0xFFFFFFFF, 0xFFF3FAF6, 0xFF1F6B4A),
        Tones(0xFF14271D, 0xFFE2F4E9, 0xFF8FD9B6, 0xFF10301F, 0xFF21402F, 0xFF8FD9B6))
    val SAND = Palette("sand", R.string.palette_sand,
        Tones(0xFFF6E7D3, 0xFF3A2410, 0xFF8A4B14, 0xFFFFFFFF, 0xFFFDF7EE, 0xFF8A4B14),
        Tones(0xFF2C2115, 0xFFFBEBD7, 0xFFF0BC8A, 0xFF3A2410, 0xFF45331F, 0xFFF0BC8A))
    val MEADOW = Palette("meadow", R.string.palette_meadow,
        Tones(0xFFF5F1E3, 0xFF33391F, 0xFF5B7A3A, 0xFFFFFFFF, 0xFFE4E8CD, 0xFFB8476F),
        Tones(0xFF1D281E, 0xFFF1EFDF, 0xFFB9D48F, 0xFF1D281E, 0xFF31402F, 0xFFF3A9C0))
    val WHITE_TEXT = Tones(0xFF1B1530, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF1B1530, 0xFFFFFFFF, 0xFFFFFFFF)
        .let { Palette("white_text", R.string.palette_white_text, it, it) }
    val DARK_TEXT = Tones(0xFFFFFFFF, 0xFF1B1530, 0xFF1B1530, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF1B1530)
        .let { Palette("dark_text", R.string.palette_dark_text, it, it) }
    /** The colors of the original widget: dark text by day and light text by night. */
    val PLAIN = Palette("plain", R.string.palette_plain,
        Tones(0xFFFFFFFF, 0xFF111111, 0xFF111111, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF111111),
        Tones(0xFF000000, 0xFFF5F5F5, 0xFFF5F5F5, 0xFF111111, 0xFF333333, 0xFFF5F5F5))

    val all = listOf(RED, SKY, PLUM, FOREST, SAND, MEADOW, WHITE_TEXT, DARK_TEXT)
}
