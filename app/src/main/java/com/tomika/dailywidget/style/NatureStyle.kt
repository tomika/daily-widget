package com.tomika.dailywidget.style

import com.tomika.dailywidget.R
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/** The pictures come from tools/generate_branch.py. */
enum class Season(val branch: Int, private val firstMonth: Int) {
    SPRING(R.drawable.branch_spring_touch, 3), SUMMER(R.drawable.branch_summer_touch, 6),
    AUTUMN(R.drawable.branch_autumn_touch, 9), WINTER(R.drawable.branch_winter_touch, 12);

    companion object {
        fun of(date: LocalDate) = entries.first { date.monthValue - it.firstMonth in 0..2 || it == WINTER }
    }
}

/** What the user can choose for the branch. */
enum class BranchLook(val season: Season?) { AUTO(null), SPRING(Season.SPRING), SUMMER(Season.SUMMER), AUTUMN(Season.AUTUMN), WINTER(Season.WINTER) }

/** The date on a slice of wood, under a branch that comes alive when it is touched. */
object NatureStyle : WidgetStyle {
    override val id = "nature"
    override val label = R.string.style_nature
    override val palette = PaletteOption("palette", R.string.colors, Palettes.all,
        Traits(resets = listOf("name.color", "background.color", WeatherOptions.COLOR) + ListOptions.COLORS)) { Palettes.MEADOW }
    val lists = ListOptions(ListForm.SEPARATE, 70)
    val weather = WeatherOptions()

    val dateOn = ToggleOption("date.on", R.string.show) { true }
    // The wood has the same color in every palette, and so does what is written on it.
    val date = type("date", 14, 72, { 50 }, { true }, { false }, { WidgetFont.SERIF }) { _, _ -> 0xFF4A2B14.toInt() }
    val nameOn = ToggleOption("name.on", R.string.show) { true }
    val name = type("name", 10, 40, { 24 }, { false }, { true }, { WidgetFont.SERIF }) { _, tones -> tones.ink }

    const val BRANCH = "branch"
    val branchOn = ToggleOption("branch.on", R.string.show) { true }
    val branchLook = choice("branch.season", R.string.season, BranchLook.entries, listOf(R.string.season_auto,
        R.string.season_spring, R.string.season_summer, R.string.season_autumn, R.string.season_winter)) { BranchLook.SPRING }

    val branchTouch = ToggleOption("branch.touch", R.string.branch_animate) { true }

    val background = ColorOption("background.color", R.string.color, true) { _, tones -> tones.background }
    val backgroundOpacity = opacity("background.opacity") { 100 }
    val radius = NumberOption("background.radius", R.string.corner_radius, 0, 36, NumberUnit.DP, 4) { 28 }

    override val elements = listOf(
        ElementSpec(Elements.STYLE, R.string.element_style, R.string.element_style, listOf(palette, lists.form, lists.first, SharedOptions.theme)),
        ElementSpec(Elements.DATE, R.string.section_date, R.string.section_date, date.settings, dateOn),
        ElementSpec(Elements.NAME_DAY, R.string.section_nameday, R.string.section_nameday, name.settings + SharedOptions.nameDayKeep, nameOn),
        lists.birthdayElement, lists.eventElement, weather.element,
        ElementSpec(BRANCH, R.string.element_branch, R.string.element_branch, listOf(branchLook, branchTouch), branchOn),
        ElementSpec(Elements.BACKGROUND, R.string.element_background, R.string.element_background, listOf(background, backgroundOpacity, radius))
    )

    override fun sources(values: Values) = listOfNotNull(NameDaySource.takeIf { values[nameOn] }) + lists.sources(values) + weather.sources(values)

    override fun layout(scene: Scene): WidgetPlan = Composer(scene).compose()

    private class Composer(private val s: Scene) {
        private val v = s.values
        private val out = PlanBuilder(s.width, s.height)
        private val tones = v[palette].tones(s.dark)
        private val today = s.data.today
        private val shadow = v[backgroundOpacity] < 40 && tones.ink.isLight()
        private val nameDays = s.data[NameDaySource.key].takeIf { v[nameOn] }
        private val names = nameDays?.today?.title?.ifBlank { s.texts.message(Message.NO_NAME_DAY) }
        private val forecast = WeatherBlock(s, weather, out, shadow)
        private val content = UpcomingLists(s, lists, out, tones, nameDays, 4f, shadow)
        private val slim = s.height < 104
        private val edge = if (slim) 6f else 12f

        fun compose(): WidgetPlan {
            val whole = Bounds(0f, 0f, s.width, s.height)
            out.fill(whole, s.color(background).withOpacity(v[backgroundOpacity]), v[radius])
            out.zone(Elements.BACKGROUND, whole)
            when {
                slim && s.width < 112 -> tiny()
                slim -> strip()
                s.width >= 280 && s.height < 210 -> beside()
                else -> above()
            }
            return out.build()
        }

        /** Hangs from the top right corner. The petals fall behind everything that is drawn later. Returns its left edge. */
        private fun branch(size: Float): Float {
            if (!v[branchOn] || size < 30) return s.width
            val bounds = Bounds(s.width - size, 0f, s.width, size)
            out.picture(bounds, (v[branchLook].season ?: Season.of(today)).branch,
                if (v[branchTouch]) R.string.branch_touch else 0)
            out.zone(BRANCH, bounds.copy(bottom = size * TWIGS))
            return bounds.left
        }

        /** The wood with the date; large ones also have room for the month and the weekday. The [covered] top leaves the touch to the branch. */
        private fun slice(left: Float, top: Float, size: Float, covered: Float = 0f) {
            if (!v[dateOn] || size < 20) return
            val bounds = Bounds(left, top, left + size, top + size)
            out.picture(bounds, R.drawable.wood_slice)
            val number = today.dayOfMonth.toString()
            val full = size >= 88
            val look = s.fit(number, date.look(s), size * .6f, size * (if (full) .44f else .6f) / DIGITS)
            val height = s.measure.lineHeight(look)
            val middle = top + size / 2
            out.label(Bounds(left, middle - height / 2, left + size, middle + height / 2), number, look, Align.CENTER)
            if (full) listOf(s.texts.month(today) to -1, s.texts.weekday(today) to 1).forEach { (text, side) ->
                val small = s.fit(text, look.copy(sizeSp = 13f), size * .62f, size * .17f)
                val lineHeight = s.measure.lineHeight(small)
                val y = middle + side * (height * DIGITS + lineHeight) / 2
                out.label(Bounds(left + size * .16f, y - lineHeight / 2, left + size * .84f, y + lineHeight / 2), text, small, Align.CENTER)
            }
            out.zone(Elements.DATE, bounds)
            out.tapPart(WidgetPart.DATE, bounds.copy(top = max(top, covered)))
        }

        /** Leaves 2 dp to spare, because a rounding difference would cut the text. */
        private fun nameLook(width: Float, height: Float) = names?.let { s.fit(it, name.look(s), width - 2, height) }

        private fun name(area: Bounds, look: TextLook?, align: Align = Align.START) {
            if (names == null || look == null) return
            out.label(area, names, look, align, shadow)
            out.zone(Elements.NAME_DAY, area)
            nameDays?.today?.takeIf { it.title.isNotBlank() }?.let { out.tap(it, area) }
        }

        /** The [corner] is free for the weather, if there is not enough room for it above the lists. */
        private fun rows(whole: Bounds, corner: Bounds? = null) {
            if (whole.width < 90) return
            val reserve = if (content.next() == null) 0f else content.rowHeight + 4
            val height = forecast.height(whole.width, whole.height, reserve)
            val area = when {
                height == 0f -> whole
                height + reserve > whole.height && corner != null && forecast.ready != null &&
                    corner.width >= forecast.briefWidth && corner.height >= forecast.rowHeight -> whole.also { forecast.drawBrief(corner) }
                // Too low for both: the weather shares the row of what comes next.
                height + reserve > whole.height && whole.width >= 130 && content.rowHeight <= whole.height ->
                    forecast.drawBrief(whole.copy(bottom = whole.top + content.rowHeight))?.let { whole.copy(right = it - 8) } ?: whole
                else -> {
                    forecast.draw(whole.copy(bottom = whole.top + height))
                    whole.copy(top = whole.top + height + 4)
                }
            }
            val rows = content.arrange(area.width, content.capacity(area.height))
            rows.draw(area.left, area.top + max(0f, min(12f, (area.height - rows.height) / 2)))
        }

        private fun tiny() {
            val twigs = (s.width - branch(s.width * .62f)) * TWIGS
            val look = nameLook(s.width - 8, s.height * .22f)
            val nameHeight = look?.let(s.measure::lineHeight) ?: 0f
            val size = min(s.width - 6, s.height - nameHeight - 6)
            slice((s.width - size) / 2, 3f, size, twigs)
            name(Bounds(4f, s.height - nameHeight - 2, s.width - 4, s.height - 2), look, Align.CENTER)
        }

        private fun strip() {
            val free = min(s.width - 12, branch(min(s.height, s.width * .24f)) - 2)
            val size = min(s.height - 2 * edge, s.width * .3f)
            slice(edge, (s.height - size) / 2, size)
            val left = if (v[dateOn]) edge + size + 10 else 14f
            val weather = Bounds(free - forecast.compactWidth, edge, free, s.height - edge)
            val right = if (weather.left - left >= 100 && forecast.drawCompact(weather)) weather.left - 8 else free
            val next = content.next()
            val room = s.height - 2 * edge
            val showNext = next != null && right - left >= 90 && content.rowHeight <= room
            val look = nameLook(right - left, room - if (showNext) content.rowHeight + 2 else 0f)?.takeIf { !showNext || s.measure.lineHeight(it) + content.rowHeight + 2 <= room }
            val nameHeight = look?.let(s.measure::lineHeight) ?: 0f
            val used = nameHeight + (if (showNext) content.rowHeight else 0f) + if (showNext && look != null) 2 else 0
            val y = (s.height - used) / 2
            name(Bounds(left, y, right, y + nameHeight), look)
            if (showNext && next != null) content.drawRow(next, Bounds(left, y + used - content.rowHeight, right, y + used))
        }

        /** The slice at the left, the name day next to the branch and the lists below both. */
        private fun beside() {
            val right = branch(min(s.width * .32f, s.height * .72f))
            val size = min(s.height - 2 * edge, s.width * .34f)
            slice(edge, (s.height - size) / 2, size)
            val left = if (v[dateOn]) edge + size + 14 else 16f
            val twigs = if (right < s.width) (s.width - right) * TWIGS else 0f
            val nameRight = min(s.width - 14, right - 2)
            val look = nameLook(nameRight - left, 40f)
            val nameHeight = look?.let(s.measure::lineHeight) ?: 0f
            val nameTop = max(edge, (twigs - nameHeight) / 2)
            name(Bounds(left, nameTop, nameRight, nameTop + nameHeight), look)
            rows(Bounds(left, max(twigs, nameTop + nameHeight) + 4, s.width - 14, s.height - edge + 2))
        }

        /** The slice and the branch at the top, everything else below them. */
        private fun above() {
            val size = if (v[dateOn]) min(min(s.width * .44f, s.height * .42f), 124f) else 0f
            val left = if (size > 0) edge + size + 12 else 14f
            val twigs = min(s.width - left + 10, 150f).let { if (v[branchOn]) it else 0f }
            val right = branch(twigs)
            slice(edge, edge - 2, size)
            val bottom = max(if (size > 0) edge + size else 0f, if (right < s.width) twigs * TWIGS else 0f)
            // Wide widgets have room for the name between the branch and the lists, next to the slice.
            val top = if (right < s.width) twigs * TWIGS + 2 else edge
            val next = nameLook(s.width - 14 - left, bottom - top)?.takeIf { size > 0 && s.width - left >= 150 && s.measure.lineHeight(it) >= 18 }
            var y = max(bottom, edge - 4) + 4
            if (next != null) {
                val height = s.measure.lineHeight(next)
                val nameTop = top + (bottom - top - height) / 2
                name(Bounds(left, nameTop, s.width - 14, nameTop + height), next)
            } else nameLook(s.width - 28, 40f)?.let {
                val height = s.measure.lineHeight(it)
                name(Bounds(14f, y, s.width - 14, y + height), it)
                y += height + 4
            }
            rows(Bounds(14f, y, s.width - 14, s.height - 10), Bounds(left, top, s.width - 14, max(top, bottom)).takeIf { next == null && size > 0 })
        }
    }

    /** The part of the branch picture above the space for what falls from it. */
    private const val TWIGS = .47f
}
