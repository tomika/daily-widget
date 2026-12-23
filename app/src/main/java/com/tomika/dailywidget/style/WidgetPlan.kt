package com.tomika.dailywidget.style

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

/** Bounds in dp, relative to the top left corner of the widget. */
data class Bounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    fun contains(x: Float, y: Float) = x in left..right && y in top..bottom
    fun contains(other: Bounds) = contains(other.left, other.top) && contains(other.right, other.bottom)
}

data class TextLook(val font: WidgetFont, val sizeSp: Float, val bold: Boolean, val italic: Boolean, val color: Int)
data class TextRun(val text: String, val look: TextLook)

enum class Align { START, CENTER, END }
enum class Corners { ALL, LEFT, TOP }
/** Height of a digit's line without the unused space above and below it. */
const val DIGITS = .82f

sealed interface PlanItem { val bounds: Bounds }
data class Fill(override val bounds: Bounds, val color: Int, val radius: Int = 0, val corners: Corners = Corners.ALL) : PlanItem
/** Text is centered vertically unless it starts at the [top]. */
data class Label(override val bounds: Bounds, val runs: List<TextRun>, val align: Align = Align.START,
                 val maxLines: Int = 1, val shadow: Boolean = false, val top: Boolean = false) : PlanItem {
    val text get() = runs.joinToString("") { it.text }
}
data class Icon(override val bounds: Bounds, @DrawableRes val drawable: Int, val color: Int) : PlanItem
/**
 * A drawable in its own colors. With a [touchLabel] for screen readers it reacts to touch: the launcher then plays
 * the transition from the pressed state of an animated selector, without the app running.
 */
data class Picture(override val bounds: Bounds, @DrawableRes val drawable: Int, @StringRes val touchLabel: Int = 0) : PlanItem

/** Where an element ended up, so that the live canvas can select it by touch. */
data class Zone(val element: String, val bounds: Bounds)

/** Where an item of the content ended up, so that tapping it can open or dismiss it. */
data class Tap(val item: Upcoming, val bounds: Bounds)

/** A part that reacts to touch although it is no item of a list. */
enum class WidgetPart { DATE, WEATHER }
data class PartTap(val part: WidgetPart, val bounds: Bounds)

/** The finished drawing of one widget size in one color mode; items are painted in order. */
class WidgetPlan(val width: Float, val height: Float, val items: List<PlanItem>, val zones: List<Zone>,
                 val taps: List<Tap> = emptyList(),
                 val parts: List<PartTap> = emptyList()) {
    fun elementAt(x: Float, y: Float) = zones.lastOrNull { it.bounds.contains(x, y) }?.element
}

/** Text dimensions in dp, including the font scale chosen in the system settings. */
interface TextMeasurer {
    fun width(text: String, look: TextLook): Float
    fun lineHeight(look: TextLook): Float

    /** The number of lines that one paragraph takes when its words are wrapped greedily. */
    fun lines(text: String, look: TextLook, width: Float): Int {
        var lines = 1
        var line = ""
        for (word in text.split(" ")) {
            val longer = if (line.isEmpty()) word else "$line $word"
            if (width(longer, look) <= width) { line = longer; continue }
            if (line.isNotEmpty()) lines++
            line = word
            // Words longer than a line are broken anywhere.
            while (line.length > 1 && width(line, look) > width) {
                val part = (line.length - 1 downTo 1).firstOrNull { width(line.take(it), look) <= width } ?: 1
                line = line.drop(part)
                lines++
            }
        }
        return lines
    }
}

class PlanBuilder(private val width: Float, private val height: Float) {
    private val items = mutableListOf<PlanItem>()
    private val zones = mutableListOf<Zone>()
    private val taps = mutableListOf<Tap>()
    private val parts = mutableListOf<PartTap>()

    private fun clip(b: Bounds): Bounds? = Bounds(b.left.coerceIn(0f, width), b.top.coerceIn(0f, height),
        b.right.coerceIn(0f, width), b.bottom.coerceIn(0f, height)).takeIf { it.width >= 1f && it.height >= 1f }

    fun fill(bounds: Bounds, color: Int, radius: Int = 0, corners: Corners = Corners.ALL) {
        if (color ushr 24 != 0) clip(bounds)?.let { items += Fill(it, color, radius, corners) }
    }
    fun paragraph(bounds: Bounds, runs: List<TextRun>, maxLines: Int) {
        if (runs.any { it.text.isNotEmpty() }) clip(bounds)?.let { items += Label(it, runs, maxLines = maxLines, top = true) }
    }
    fun label(bounds: Bounds, text: String, look: TextLook, align: Align = Align.START, shadow: Boolean = false) {
        if (text.isNotEmpty()) clip(bounds)?.let { items += Label(it, listOf(TextRun(text, look)), align, 1, shadow) }
    }
    fun icon(bounds: Bounds, @DrawableRes drawable: Int, color: Int) { clip(bounds)?.let { items += Icon(it, drawable, color) } }
    fun picture(bounds: Bounds, @DrawableRes drawable: Int, @StringRes touchLabel: Int = 0) {
        clip(bounds)?.let { items += Picture(it, drawable, touchLabel) }
    }
    fun zone(element: String, bounds: Bounds) { clip(bounds)?.let { zones += Zone(element, it) } }
    /** Call it wherever an [item] is drawn; the settings decide whether tapping it does anything. */
    fun tap(item: Upcoming, bounds: Bounds) { if (item.id.isNotEmpty()) clip(bounds)?.let { taps += Tap(item, it) } }
    /** The same for a part of the widget. */
    fun tapPart(part: WidgetPart, bounds: Bounds) { clip(bounds)?.let { parts += PartTap(part, it) } }
    fun build() = WidgetPlan(width, height, items, zones, taps, parts)
}

/** Replaces the alpha channel with [percent]. */
fun Int.withOpacity(percent: Int) = (this and 0x00FFFFFF) or ((percent.coerceIn(0, 100) * 255 + 50) / 100 shl 24)
/** Past items step back behind what is still to come. */
fun TextLook.dimmedIf(past: Boolean) = if (past) copy(color = color.withOpacity((color ushr 24) * 100 / 255 * 6 / 10)) else this
fun Int.isLight() = (this shr 16 and 255) * .3f + (this shr 8 and 255) * .59f + (this and 255) * .11f > 160
