package com.tomika.dailywidget.style

import com.tomika.dailywidget.R
import kotlin.math.max
import kotlin.math.min

enum class DateForm { BLOCK, LINE, BIG }
enum class NameForm { BIG, CHIP, INLINE }
/** [padding] is the margin inside a background and [edge] the one without it. */
enum class Spacing(val gap: Float, val padding: Int, val edge: Int) { COMPACT(2f, 8, 2), NORMAL(5f, 12, 4), AIRY(8f, 16, 4) }

/** What sets one modular style apart from another; everything here is only a default the user can change. */
class ModularPreset(
    val palette: Palette, val date: DateForm, val name: NameForm, val list: ListForm,
    val rowOpacity: Int, val backgroundOpacity: Int, val rule: Boolean
)

/** Styles assembled from interchangeable building blocks: a date, a name day, lists and a background. */
class ModularStyle private constructor(override val id: String, override val label: Int, preset: ModularPreset) : WidgetStyle {
    override val palette = PaletteOption("palette", R.string.colors, Palettes.all,
        Traits(resets = listOf("date.color", "date.fill", "name.color", "name.fill", "background.color", WeatherOptions.COLOR) + ListOptions.COLORS)) { preset.palette }

    val lists = ListOptions(preset.list, preset.rowOpacity)
    val weather = WeatherOptions()

    // Style
    val spacing = choice("spacing", R.string.spacing, Spacing.entries,
        listOf(R.string.spacing_compact, R.string.spacing_normal, R.string.spacing_airy)) { Spacing.NORMAL }
    private val sideMargin: (Values) -> Int = { if (bare(it)) 0 else 14 }
    private val edgeMargin: (Values) -> Int = { if (bare(it)) it[spacing].edge else it[spacing].padding }
    val marginTop = margin("top", R.string.margin_top, edgeMargin)
    val marginRight = margin("right", R.string.margin_right, sideMargin)
    val marginBottom = margin("bottom", R.string.margin_bottom, edgeMargin)
    val marginLeft = margin("left", R.string.margin_left, sideMargin)

    // Date
    val dateOn = ToggleOption("date.on", R.string.show) { true }
    val dateForm = choice("date.form", R.string.form, DateForm.entries,
        listOf(R.string.date_form_block, R.string.date_form_line, R.string.date_form_big),
        Traits(resets = typeIds("date") + "date.color")) { preset.date }
    val date = type("date", 14, 96,
        size = { when (it[dateForm]) { DateForm.BLOCK -> 84; DateForm.LINE -> 18; DateForm.BIG -> 50 } },
        bold = { it[dateForm] != DateForm.BIG }, italic = { false },
        font = { when (it[dateForm]) {
            DateForm.BLOCK -> WidgetFont.CONDENSED; DateForm.LINE -> WidgetFont.MODERN; DateForm.BIG -> WidgetFont.SERIF } },
        color = { v, tones -> if (v[dateForm] == DateForm.BLOCK) tones.onAccent else tones.ink })
    private val whenBlock: (Values) -> Boolean = { it[dateForm] == DateForm.BLOCK }
    val dateFill = ColorOption("date.fill", R.string.fill, true, Traits(visible = whenBlock)) { _, tones -> tones.accent }
    val dateOpacity = opacity("date.opacity", Traits(visible = whenBlock)) { 100 }
    val datePrefix = affix("date.prefix", R.string.prefix) { it[dateForm] != DateForm.BLOCK }
    val dateSuffix = affix("date.suffix", R.string.suffix) { it[dateForm] != DateForm.BLOCK }

    // Name day
    val nameOn = ToggleOption("name.on", R.string.show) { true }
    val nameForm = choice("name.form", R.string.form, NameForm.entries,
        listOf(R.string.name_form_big, R.string.name_form_chip, R.string.name_form_inline),
        Traits(resets = typeIds("name") + "name.color")) { preset.name }
    val name = type("name", 10, 40,
        size = { when (it[nameForm]) { NameForm.BIG -> 22; NameForm.CHIP -> 14; NameForm.INLINE -> 19 } },
        bold = { it[nameForm] == NameForm.BIG }, italic = { it[nameForm] == NameForm.INLINE },
        font = { if (it[nameForm] == NameForm.INLINE) WidgetFont.SERIF else WidgetFont.MODERN },
        color = { v, tones -> if (v[nameForm] == NameForm.CHIP) tones.onAccent else tones.ink })
    private val whenChip: (Values) -> Boolean = { it[nameForm] == NameForm.CHIP }
    val nameFill = ColorOption("name.fill", R.string.fill, true, Traits(visible = whenChip)) { _, tones -> tones.accent }
    val nameOpacity = opacity("name.opacity", Traits(visible = whenChip)) { 100 }
    val namePrefix = affix("name.prefix", R.string.prefix)
    val nameSuffix = affix("name.suffix", R.string.suffix)

    // Background
    val background = ColorOption("background.color", R.string.color, true) { _, tones -> tones.background }
    val backgroundOpacity: NumberOption = opacity("background.opacity") { preset.backgroundOpacity }
    val radius = NumberOption("background.radius", R.string.corner_radius, 0, 36, NumberUnit.DP, 4) { 24 }
    val rule = ToggleOption("background.rule", R.string.divider) { preset.rule }

    override val elements = listOf(
        ElementSpec(Elements.STYLE, R.string.element_style, R.string.element_style, listOf(palette, lists.form, spacing, lists.first,
            marginTop, marginRight, marginBottom, marginLeft, SharedOptions.theme)),
        ElementSpec(Elements.DATE, R.string.section_date, R.string.section_date, listOf(dateForm) + date.settings +
            listOf(dateFill, dateOpacity, SharedOptions.datePattern, datePrefix, dateSuffix), dateOn),
        ElementSpec(Elements.NAME_DAY, R.string.section_nameday, R.string.section_nameday, listOf(nameForm) + name.settings +
            listOf(nameFill, nameOpacity, SharedOptions.nameDayKeep, namePrefix, nameSuffix), nameOn),
        lists.birthdayElement, lists.eventElement, weather.element,
        ElementSpec(Elements.BACKGROUND, R.string.element_background, R.string.element_background,
            listOf(background, backgroundOpacity, radius, rule))
    )

    override fun sources(values: Values) = listOfNotNull(NameDaySource.takeIf { values[nameOn] }) + lists.sources(values) + weather.sources(values)

    private fun bare(v: Values) = v[backgroundOpacity] == 0 && !(v[dateOn] && v[dateForm] == DateForm.BLOCK)
    private fun margin(side: String, label: Int, default: (Values) -> Int) =
        NumberOption("margin.$side", label, 0, 48, NumberUnit.DP, traits = Traits(advanced = true), default = default)
    override fun layout(scene: Scene): WidgetPlan = Composer(scene).compose()

    /** Works from the outside in: date block, heading, then as many list rows as the rest can hold. */
    private inner class Composer(private val s: Scene) {
        private val v = s.values
        private val out = PlanBuilder(s.width, s.height)
        private val tones = v[palette].tones(s.dark)
        private val today = s.data.today
        /** One launcher cell high: everything stands side by side. */
        private var slim = s.height < 104
        private val tiny = slim && s.width < 112
        private val gap = v[spacing].gap
        private val shadow = v[backgroundOpacity] < 40 && tones.ink.isLight()
        private val block = v[dateOn] && v[dateForm] == DateForm.BLOCK
        private val nameDays = s.data[NameDaySource.key].takeIf { v[nameOn] }
        private val names = nameDays?.today?.title?.ifBlank { s.texts.message(Message.NO_NAME_DAY) }
            ?.let { v[namePrefix] + it + v[nameSuffix] }
        private val forecast = WeatherBlock(s, weather, out, shadow)
        private val content = UpcomingLists(s, lists, out, tones, nameDays, gap, shadow, v[spacing] == Spacing.COMPACT)

        fun compose(): WidgetPlan {
            val whole = Bounds(0f, 0f, s.width, s.height)
            out.fill(whole, s.color(background).withOpacity(v[backgroundOpacity]), v[radius])
            out.zone(Elements.BACKGROUND, whole)
            if (tiny) return tiny()
            val outer = if (block) dateBlock() else whole
            val body = Bounds(outer.left + v[marginLeft], outer.top + v[marginTop],
                outer.right - v[marginRight], outer.bottom - v[marginBottom])
            if (body.width < 24 || body.height < 10) return out.build()
            // A tall heading may leave no room for rows below it, while there is some next to it.
            if (!slim && body.width >= 220 && content.hasItems && capacity(body, heading(body.width)) == 0) slim = true
            if (slim) strip(body) else column(body)
            return out.build()
        }

        /** Draws the calendar sheet at the left, or across the top of narrow widgets, and returns what is left. */
        private fun dateBlock(): Bounds {
            val side = slim || s.width >= 280
            val color = s.color(dateFill).withOpacity(v[dateOpacity])
            val number = today.dayOfMonth.toString()
            val month = s.texts.month(today)
            val day = s.texts.weekday(today)
            val small = date.look(s).copy(sizeSp = 15f)
            val smallHeight = s.measure.lineHeight(small)
            val full = side && !slim
            val limit = if (!side) min(48f, s.height * .3f) else s.height - if (full) 2 * smallHeight + 12 else 12f
            val big = s.fit(number, date.look(s), if (side) s.width * .36f else s.width * .5f, limit / DIGITS)
            val numberHeight = s.measure.lineHeight(big) * DIGITS
            if (!side) {
                val bounds = Bounds(0f, 0f, s.width, numberHeight + 12)
                out.fill(bounds, color, v[radius], Corners.TOP)
                val numberWidth = s.measure.width(number, big) + 2
                out.label(Bounds(14f, 0f, s.width - 20 - numberWidth, bounds.bottom), month, small, shadow = shadow)
                out.label(Bounds(s.width - 14 - numberWidth, 0f, s.width - 12, bounds.bottom), number, big, Align.END, shadow)
                out.zone(Elements.DATE, bounds)
                out.tapPart(WidgetPart.DATE, bounds)
                return Bounds(0f, bounds.bottom, s.width, s.height)
            }
            val inner = if (full) maxOf(s.measure.width(number, big), s.measure.width(month, small), s.measure.width(day, small))
                else s.measure.width(number, big)
            val width = min(inner + if (full) 36 else 28, s.width * .42f)
            val bounds = Bounds(0f, 0f, width, s.height)
            out.fill(bounds, color, v[radius], Corners.LEFT)
            var y = (s.height - numberHeight - if (full) 2 * smallHeight else 0f) / 2
            if (full) out.label(Bounds(2f, y, width - 2, y + smallHeight), month, small, Align.CENTER, shadow).also { y += smallHeight }
            // Digits have no descenders: their line may overlap the neighbours without touching them.
            val spare = s.measure.lineHeight(big) - numberHeight
            out.label(Bounds(2f, y - spare / 2, width - 2, y + numberHeight + spare / 2), number, big, Align.CENTER, shadow)
            y += numberHeight
            if (full) out.label(Bounds(2f, y, width - 2, y + smallHeight), day, small, Align.CENTER, shadow)
            out.zone(Elements.DATE, bounds)
            out.tapPart(WidgetPart.DATE, bounds)
            return Bounds(width, 0f, s.width, s.height)
        }

        private fun tiny(): WidgetPlan {
            val area = Bounds(4f, 4f, s.width - 4, s.height - 4)
            val name = names?.let { it to s.fit(it, name.look(s).copy(sizeSp = min(v[name.size], 13).toFloat()), area.width - 4, 20f) }
            val nameHeight = name?.let { s.measure.lineHeight(it.second) } ?: 0f
            var top = 0f
            if (block) {
                top = s.height * .18f
                out.fill(Bounds(0f, 0f, s.width, top), s.color(dateFill).withOpacity(v[dateOpacity]), v[radius], Corners.TOP)
            }
            val number = today.dayOfMonth.toString()
            val look = date.look(s).let { if (block) it.copy(color = tones.ink) else it }
            val big = if (v[dateOn]) s.fit(number, look.copy(sizeSp = 44f), area.width, (s.height - top - nameHeight - 6) / DIGITS) else null
            val lineHeight = big?.let { s.measure.lineHeight(it) } ?: 0f
            val y = top + (s.height - top - lineHeight * DIGITS - nameHeight) / 2
            if (big != null) {
                val spare = lineHeight * (1 - DIGITS) / 2
                out.label(Bounds(area.left, y - spare, area.right, y + lineHeight * DIGITS + spare), number, big, Align.CENTER, shadow)
                val bounds = Bounds(0f, 0f, s.width, y + lineHeight * DIGITS)
                out.zone(Elements.DATE, bounds)
                out.tapPart(WidgetPart.DATE, bounds)
            }
            if (name != null) {
                // The chip has no room here, so its text takes the plain ink.
                val nameLook = if (v[nameForm] == NameForm.CHIP) name.second.copy(color = tones.ink) else name.second
                val bounds = Bounds(area.left, y + lineHeight * DIGITS, area.right, y + lineHeight * DIGITS + nameHeight)
                out.label(bounds, name.first, nameLook, Align.CENTER, shadow)
                out.zone(Elements.NAME_DAY, bounds)
                tapName(bounds)
            }
            return out.build()
        }

        private fun tapName(bounds: Bounds) { nameDays?.today?.takeIf { it.title.isNotBlank() }?.let { out.tap(it, bounds) } }

        private inner class Piece(val element: String, val text: String, val look: TextLook, val chip: Boolean = false) {
            val height = s.measure.lineHeight(look) + if (chip) 6 else 0
            val width = s.measure.width(text, look) + 2 + if (chip) 24 else 0
            fun draw(x: Float, y: Float, right: Float, rowHeight: Float) {
                val top = y + (rowHeight - height) / 2
                val bounds = Bounds(x, top, min(x + width, right), top + height)
                if (chip) out.fill(bounds, s.color(nameFill).withOpacity(v[nameOpacity]), 36)
                out.label(if (chip) Bounds(bounds.left + 12, bounds.top, bounds.right - 11, bounds.bottom) else bounds, text, look,
                    shadow = shadow && !chip)
                out.zone(element, bounds)
                if (element == Elements.NAME_DAY) tapName(bounds) else out.tapPart(WidgetPart.DATE, bounds)
            }
        }

        /** Heading lines; the pieces of one line stand next to each other, or at its two ends when [spread]. */
        private inner class Heading(val lines: List<List<Piece>>, val spread: Boolean) {
            val height = lines.sumOf { line -> line.maxOf { it.height }.toDouble() }.toFloat() + 3 * max(0, lines.size - 1)
            val width = lines.maxOfOrNull { line -> line.sumOf { it.width.toDouble() }.toFloat() + 8 * (line.size - 1) } ?: 0f
            fun draw(area: Bounds, top: Float) {
                var y = top
                lines.forEach { line ->
                    val rowHeight = line.maxOf { it.height }
                    var x = area.left
                    line.forEachIndexed { index, piece ->
                        if (spread && index > 0) x = max(x, area.right - piece.width)
                        if (x < area.right - 8) piece.draw(x, y, area.right, rowHeight)
                        x += piece.width + 8
                    }
                    y += rowHeight + 3
                }
            }
        }

        private fun heading(width: Float): Heading {
            val narrow = slim || s.width < 220
            val nameSize = if (narrow) min(v[name.size], 19) else v[name.size]
            val namePiece = names?.let { Piece(Elements.NAME_DAY, it, name.look(s).copy(sizeSp = nameSize.toFloat()), v[nameForm] == NameForm.CHIP) }
            if (block || !v[dateOn]) return Heading(listOfNotNull(namePiece?.let(::listOf)), false)
            fun affixed(text: String) = v[datePrefix] + text + v[dateSuffix]
            val pattern = v[SharedOptions.datePattern]
            fun written(shape: DateShape) =
                affixed(if (pattern.isEmpty()) s.texts.date(today, shape) else s.texts.pattern(today, pattern))
            val base = date.look(s)
            if (v[dateForm] == DateForm.LINE) {
                val look = if (narrow) base.copy(sizeSp = min(base.sizeSp, 20f)) else base
                val full = Piece(Elements.DATE, written(DateShape.FULL), look)
                val short = Piece(Elements.DATE, written(DateShape.SHORT_FULL), look)
                if (namePiece == null) return Heading(listOf(listOf(if (full.width <= width) full else short)), false)
                if (!slim) listOf(full, short).firstOrNull { it.width + namePiece.width + 8 <= width }?.let {
                    return Heading(listOf(listOf(it, namePiece)), true)
                }
                return Heading(listOf(listOf(if (!slim && full.width <= width) full else short), listOf(namePiece)), false)
            }
            val title = s.texts.weekdayTitle(today)
            val look = s.fit(title, base, width, if (slim) (s.height - 16) * .55f else s.height * .4f)
            val under = base.copy(sizeSp = if (narrow) 15f else 19f, bold = false)
            val piece = listOf(DateShape.LONG, DateShape.SHORT).map { Piece(Elements.DATE, written(it), under) }
                .let { (long, short) -> if (!slim && long.width + (namePiece?.width ?: 0f) + 8 <= width) long else short }
            val second = if (namePiece == null || piece.width + namePiece.width + 8 <= width || slim)
                listOf(listOfNotNull(piece, namePiece)) else listOf(listOf(piece), listOf(namePiece))
            return Heading(listOf(listOf(Piece(Elements.DATE, title, look))) + second, false)
        }

        private fun headSpace(head: Heading) = if (head.lines.isEmpty()) 0f else head.height + gap + 2
        private fun ruled(head: Heading) = v[rule] && head.lines.isNotEmpty() && !content.empty

        /** The number of rows below the heading, which keeps its place even in widgets too low for any row. */
        private fun capacity(body: Bounds, head: Heading): Int {
            val room = body.height - headSpace(head) - weatherSpace(body, head) - if (ruled(head)) gap + 3 else 0f
            return if (body.width < 90) 0 else content.capacity(room)
        }

        /** The weather stands between the heading and the lists, if it fits there. */
        private fun weatherSpace(body: Bounds, head: Heading): Float {
            val reserve = if (content.next() == null) 0f else content.rowHeight + (if (ruled(head)) gap + 3 else 0f) + gap
            val height = forecast.height(body.width, body.height - headSpace(head), reserve)
            return if (height > 0 && !sharesHeading(body, head, height + reserve)) height + gap else 0f
        }

        /** In small widgets the weather moves next to the heading, if it would take the place of what comes next. */
        private fun sharesHeading(body: Bounds, head: Heading, needed: Float): Boolean {
            val last = head.lines.lastOrNull() ?: return false
            val room = body.height - headSpace(head)
            return forecast.ready != null && !head.spread && needed > room && content.next() != null && content.rowHeight <= room &&
                last.maxOf { it.height } + 2 >= forecast.rowHeight && last.sumOf { it.width + 8.0 } + forecast.briefWidth <= body.width
        }

        private fun column(body: Bounds) {
            val head = heading(body.width)
            val ruled = ruled(head)
            val rows = content.arrange(body.width, capacity(body, head))
            val weatherSpace = weatherSpace(body, head)
            val used = when {
                rows.count > 0 -> headSpace(head) + weatherSpace + (if (ruled) gap + 3 else 0f) + rows.height
                weatherSpace > 0 -> headSpace(head) + weatherSpace - gap
                else -> head.height
            }
            var y = body.top + max(0f, (body.height - used) / 2)
            head.draw(body, y)
            if (weatherSpace == 0f && forecast.shown && sharesHeading(body, head, Float.MAX_VALUE)) {
                val bottom = y + head.height
                forecast.drawBrief(Bounds(body.left, bottom - head.lines.last().maxOf { it.height }, body.right, bottom))
            }
            y += headSpace(head)
            if (weatherSpace > 0) forecast.draw(Bounds(body.left, y, body.right, y + weatherSpace - gap))
            y += weatherSpace
            if (rows.count == 0) return
            if (ruled) {
                out.fill(Bounds(body.left, y, body.right, y + 1), tones.ink.withOpacity(if (bare(v)) 55 else 18))
                y += gap + 3
            }
            rows.draw(body.left, y)
        }

        /** One cell high: the heading at the left and the next thing to come at the right, or below when that is too narrow. */
        private fun strip(whole: Bounds) {
            val room = whole.right - forecast.compactWidth
            val body = if (whole.width >= 180 && forecast.drawCompact(whole.copy(left = room))) whole.copy(right = room - 10) else whole
            val head = heading(body.width)
            val next = content.next()
            val headWidth = min(head.width, if (next == null) body.width else body.width * .55f)
            val space = if (head.lines.isEmpty()) 0f else 16f
            val free = body.width - headWidth - space
            val showNext = next != null && free >= 90
            val rowHeight = content.rowHeight
            if (next != null && !showNext && body.width >= 90 && head.height + 2 + rowHeight <= body.height) {
                val top = body.top + (body.height - head.height - 2 - rowHeight) / 2
                head.draw(body, top)
                content.drawRow(next, Bounds(body.left, top + head.height + 2, body.right, top + head.height + 2 + rowHeight))
                return
            }
            head.draw(if (showNext) body.copy(right = body.left + headWidth) else body, body.top + (body.height - head.height) / 2)
            if (showNext && next != null) content.drawCard(next, body.copy(left = body.right - free))
        }
    }

    companion object {
        val CALENDAR_SHEET = ModularStyle("sheet", R.string.style_sheet,
            ModularPreset(Palettes.RED, DateForm.BLOCK, NameForm.BIG, ListForm.SEPARATE, 0, 100, true))
        val AGENDA = ModularStyle("agenda", R.string.style_agenda,
            ModularPreset(Palettes.SKY, DateForm.LINE, NameForm.CHIP, ListForm.BY_DAY, 100, 100, false))
        val FLOATING = ModularStyle("floating", R.string.style_floating,
            ModularPreset(Palettes.WHITE_TEXT, DateForm.BIG, NameForm.INLINE, ListForm.COLUMNS, 0, 0, true))
    }
}
