package com.tomika.dailywidget.style

import com.tomika.dailywidget.R
import kotlin.math.max
import kotlin.math.min

enum class DateForm { BLOCK, LINE, BIG }
enum class NameForm { BIG, CHIP, INLINE }
enum class ListForm { SEPARATE, BY_DAY, COLUMNS }
enum class Spacing(val gap: Float, val padding: Int) { COMPACT(2f, 8), NORMAL(5f, 12), AIRY(8f, 16) }

/** What sets one modular style apart from another; everything here is only a default the user can change. */
class ModularPreset(
    val palette: Palette, val date: DateForm, val name: NameForm, val list: ListForm,
    val rowOpacity: Int, val backgroundOpacity: Int, val rule: Boolean
)

/** Styles assembled from interchangeable building blocks: a date, a name day, lists and a background. */
class ModularStyle private constructor(override val id: String, override val label: Int, preset: ModularPreset) : WidgetStyle {
    override val palette = PaletteOption("palette", R.string.colors, Palettes.all,
        Traits(resets = listOf("date.color", "date.fill", "name.color", "name.fill", "birthdays.color",
            "birthdays.fill", "events.color", "events.fill", "background.color"))) { preset.palette }

    // Style
    val list = choice("list", R.string.upcoming, ListForm.entries,
        listOf(R.string.list_separate, R.string.list_by_day, R.string.list_columns)) { preset.list }
    val spacing = choice("spacing", R.string.spacing, Spacing.entries,
        listOf(R.string.spacing_compact, R.string.spacing_normal, R.string.spacing_airy)) { Spacing.NORMAL }
    val firstList = choice("first", R.string.first_list, listOf(UpcomingKind.BIRTHDAY, UpcomingKind.EVENT),
        listOf(R.string.section_birthdays, R.string.section_events), Traits(advanced = true)) { UpcomingKind.BIRTHDAY }
    private val sideMargin: (Values) -> Int = { if (bare(it)) 0 else 14 }
    private val edgeMargin: (Values) -> Int = { if (bare(it)) 4 else it[spacing].padding }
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

    // Lists
    val birthdaysOn = ToggleOption("birthdays.on", R.string.show) { true }
    val birthdays = listType("birthdays")
    val birthdayFill = rowFill("birthdays.fill")
    val birthdayOpacity = opacity("birthdays.opacity") { preset.rowOpacity }
    val birthdayDates = ChoiceOption("birthdays.dates", R.string.birthday_date_style,
        BirthdayDateStyle.entries.map { Choice(it, it.label) }, { it.name },
        Traits(visible = { it[list] != ListForm.BY_DAY })) { BirthdayDateStyle.RELATIVE }
    val eventsOn = ToggleOption("events.on", R.string.show) { true }
    val events = listType("events")
    val eventFill = rowFill("events.fill")
    val eventOpacity = opacity("events.opacity") { preset.rowOpacity }

    // Background
    val background = ColorOption("background.color", R.string.color, true) { _, tones -> tones.background }
    val backgroundOpacity: NumberOption = opacity("background.opacity") { preset.backgroundOpacity }
    val radius = NumberOption("background.radius", R.string.corner_radius, 0, 36, NumberUnit.DP, 4) { 24 }
    val rule = ToggleOption("background.rule", R.string.divider) { preset.rule }

    override val elements = listOf(
        ElementSpec(Elements.STYLE, R.string.element_style, R.string.element_style, listOf(palette, list, spacing, firstList,
            marginTop, marginRight, marginBottom, marginLeft, SharedOptions.theme)),
        ElementSpec(Elements.DATE, R.string.section_date, R.string.section_date, listOf(dateForm) + date.settings +
            listOf(dateFill, dateOpacity, SharedOptions.datePattern, datePrefix, dateSuffix), dateOn),
        ElementSpec(Elements.NAME_DAY, R.string.section_nameday, R.string.section_nameday, listOf(nameForm) + name.settings +
            listOf(nameFill, nameOpacity, SharedOptions.nameDayKeep, namePrefix, nameSuffix), nameOn),
        ElementSpec(Elements.BIRTHDAYS, R.string.section_birthdays, R.string.tab_birthdays, birthdays.settings +
            listOf(birthdayFill, birthdayOpacity, birthdayDates, SharedOptions.birthdayDays, SharedOptions.birthdayKeep), birthdaysOn, BirthdaySource),
        ElementSpec(Elements.EVENTS, R.string.section_events, R.string.tab_events, events.settings +
            listOf(eventFill, eventOpacity, SharedOptions.eventDays, SharedOptions.eventKeep), eventsOn, EventSource),
        ElementSpec(Elements.BACKGROUND, R.string.element_background, R.string.element_background,
            listOf(background, backgroundOpacity, radius, rule))
    )

    override fun sources(values: Values) = listOfNotNull(
        NameDaySource.takeIf { values[nameOn] }, BirthdaySource.takeIf { values[birthdaysOn] },
        EventSource.takeIf { values[eventsOn] })

    private fun bare(v: Values) = v[backgroundOpacity] == 0 && !(v[dateOn] && v[dateForm] == DateForm.BLOCK)
    private fun margin(side: String, label: Int, default: (Values) -> Int) =
        NumberOption("margin.$side", label, 0, 48, NumberUnit.DP, traits = Traits(advanced = true), default = default)
    private fun rowFill(id: String) = ColorOption(id, R.string.row_fill, true) { _, tones -> tones.row }
    private fun listType(id: String) = type(id, 10, 30, { 14 }, { false }, { false }, { WidgetFont.MODERN }) { _, tones -> tones.ink }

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
        private val icon = 16f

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
            if (!slim && body.width >= 220 && merged.isNotEmpty() && capacity(body, heading(body.width)) == 0) slim = true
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
            val big = fit(number, date.look(s), if (side) s.width * .36f else s.width * .5f, limit / DIGITS)
            val numberHeight = s.measure.lineHeight(big) * DIGITS
            if (!side) {
                val bounds = Bounds(0f, 0f, s.width, numberHeight + 12)
                out.fill(bounds, color, v[radius], Corners.TOP)
                val numberWidth = s.measure.width(number, big) + 2
                out.label(Bounds(14f, 0f, s.width - 20 - numberWidth, bounds.bottom), month, small, shadow = shadow)
                out.label(Bounds(s.width - 14 - numberWidth, 0f, s.width - 12, bounds.bottom), number, big, Align.END, shadow)
                out.zone(Elements.DATE, bounds)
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
            return Bounds(width, 0f, s.width, s.height)
        }

        private fun tiny(): WidgetPlan {
            val area = Bounds(4f, 4f, s.width - 4, s.height - 4)
            val name = names?.let { it to fit(it, name.look(s).copy(sizeSp = min(v[name.size], 13).toFloat()), area.width - 4, 20f) }
            val nameHeight = name?.let { s.measure.lineHeight(it.second) } ?: 0f
            var top = 0f
            if (block) {
                top = s.height * .18f
                out.fill(Bounds(0f, 0f, s.width, top), s.color(dateFill).withOpacity(v[dateOpacity]), v[radius], Corners.TOP)
            }
            val number = today.dayOfMonth.toString()
            val look = date.look(s).let { if (block) it.copy(color = tones.ink) else it }
            val big = if (v[dateOn]) fit(number, look.copy(sizeSp = 44f), area.width, (s.height - top - nameHeight - 6) / DIGITS) else null
            val lineHeight = big?.let { s.measure.lineHeight(it) } ?: 0f
            val y = top + (s.height - top - lineHeight * DIGITS - nameHeight) / 2
            if (big != null) {
                val spare = lineHeight * (1 - DIGITS) / 2
                out.label(Bounds(area.left, y - spare, area.right, y + lineHeight * DIGITS + spare), number, big, Align.CENTER, shadow)
                out.zone(Elements.DATE, Bounds(0f, 0f, s.width, y + lineHeight * DIGITS))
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
                if (element == Elements.NAME_DAY) tapName(bounds)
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
            val look = fit(title, base, width, if (slim) (s.height - 16) * .55f else s.height * .4f)
            val under = base.copy(sizeSp = if (narrow) 15f else 19f, bold = false)
            val piece = listOf(DateShape.LONG, DateShape.SHORT).map { Piece(Elements.DATE, written(it), under) }
                .let { (long, short) -> if (!slim && long.width + (namePiece?.width ?: 0f) + 8 <= width) long else short }
            val second = if (namePiece == null || piece.width + namePiece.width + 8 <= width || slim)
                listOf(listOfNotNull(piece, namePiece)) else listOf(listOf(piece), listOf(namePiece))
            return Heading(listOf(listOf(Piece(Elements.DATE, title, look))) + second, false)
        }

        private inner class Row(val item: Upcoming?, val element: String, val title: String, val shortTitle: String,
                                val time: String, val day: String = "", private val shortTime: String = time) {
            fun brief() = Row(item, element, title, shortTitle, shortTime, day)
            // Name days of earlier days look like birthdays.
            val event = element == Elements.EVENTS
            val past = item?.past == true
            val type = if (event) events else birthdays
            val opacity = v[if (event) eventOpacity else birthdayOpacity]
            val fill get() = s.color(if (event) eventFill else birthdayFill).withOpacity(opacity)
            val look = type.look(s).dimmedIf(past)
            val side = look.copy(sizeSp = max(10f, look.sizeSp - 1))
            /** The palette tints the icons until the text gets a color of its own. */
            val iconColor get() = look.copy(color = if (s.color(type.color) == tones.ink) tones.icon else s.color(type.color)).dimmedIf(past).color
            val symbol get() = when (element) {
                Elements.EVENTS -> Symbol.EVENT
                Elements.NAME_DAY -> Symbol.PERSON
                else -> Symbol.CAKE
            }
        }

        private fun row(item: Upcoming, byDay: Boolean, compact: Boolean = false): Row {
            val near = if (item.kind != UpcomingKind.EVENT && v[birthdayDates] == BirthdayDateStyle.DATE) s.texts.numeric(item.date)
                else s.texts.near(today, item.date)
            val time = item.time?.let(s.texts::time)
            val whenText = when {
                byDay -> time.orEmpty()
                compact -> if (item.date == today && time != null) time else near
                else -> listOfNotNull(near, time).joinToString(" ")
            }
            val (element, full) = when (item.kind) {
                UpcomingKind.BIRTHDAY -> Elements.BIRTHDAYS to s.texts.birthday(item.title)
                UpcomingKind.NAME_DAY -> Elements.NAME_DAY to s.texts.nameDay(item.title)
                UpcomingKind.EVENT -> Elements.EVENTS to item.title
            }
            val brief = when {
                byDay || compact || time == null -> whenText
                item.date == today -> time
                item.date > today && item.date < today.plusDays(7) -> s.texts.weekdayShort(item.date) + " " + time
                else -> near
            }
            return Row(item, element, full, item.title, whenText,
                if (byDay) s.texts.dayTitle(today, item.date) else "", brief)
        }

        private fun feed(source: WidgetDataSource<Feed>, on: Boolean) =
            if (on) (s.data[source.key] as? Feed.Ready)?.items.orEmpty() else emptyList()
        /** Birthdays, and name days that are over. */
        private val birthdayItems = (nameDays?.past.orEmpty() + feed(BirthdaySource, v[birthdaysOn])).sortedBy { it.date }
        private val eventItems = feed(EventSource, v[eventsOn])
        private val merged = (birthdayItems + eventItems).sortedWith(compareBy({ it.date }, { it.time }))

        /** Missing permissions are always worth a row; an empty list only when there is nothing else to show. */
        private fun notes(): List<Row> {
            val missing = listOf(Triple(BirthdaySource, Elements.BIRTHDAYS, Message.CONTACTS_MISSING),
                Triple(EventSource, Elements.EVENTS, Message.CALENDAR_MISSING))
                .filter { (source) -> s.data[source.key] == Feed.PermissionMissing }
                .map { (_, element, message) -> s.texts.message(message).let { Row(null, element, it, it, "") } }
            if (missing.isNotEmpty() || merged.isNotEmpty() || !(v[birthdaysOn] || v[eventsOn])) return missing
            val text = s.texts.message(when {
                !v[eventsOn] -> Message.NO_BIRTHDAYS
                !v[birthdaysOn] -> Message.NO_EVENTS
                else -> Message.NOTHING_UPCOMING
            })
            return listOf(Row(null, if (v[eventsOn]) Elements.EVENTS else Elements.BIRTHDAYS, text, text, ""))
        }

        private fun headSpace(head: Heading) = if (head.lines.isEmpty()) 0f else head.height + gap + 2
        private fun ruled(head: Heading) = v[rule] && head.lines.isNotEmpty() && (merged.isNotEmpty() || notes().isNotEmpty())

        /** The number of rows below the heading, which keeps its place even in widgets too low for any row. */
        private fun capacity(body: Bounds, head: Heading): Int {
            val room = body.height - headSpace(head) - if (ruled(head)) gap + 3 else 0f
            return if (body.width < 90) 0 else ((room + gap) / (rowHeight() + gap)).toInt().coerceAtLeast(0)
        }

        private fun column(body: Bounds) {
            val head = heading(body.width)
            val notes = notes()
            val rowHeight = rowHeight()
            val headSpace = headSpace(head)
            val ruled = ruled(head)
            val capacity = capacity(body, head)
            val columns = v[list] == ListForm.COLUMNS && body.width >= 220 && birthdayItems.isNotEmpty() && eventItems.isNotEmpty()
            val noted = notes.take(capacity)
            val left = capacity - noted.size
            val byDay = v[list] == ListForm.BY_DAY && body.width >= 170
            val sides = if (columns) listOf(birthdayItems, eventItems).let { if (birthdaysFirst()) it else it.reversed() }
                .map { side -> side.fitting(left).map { row(it, false, true) } } else emptyList()
            val rows = brief(noted + when {
                columns -> emptyList()
                byDay -> merged.fitting(left).map { row(it, true) }
                v[list] == ListForm.BY_DAY -> merged.fitting(left).map { row(it, false) }
                else -> separate(left).map { row(it, false) }
            }, body.width)
            val count = rows.size + (sides.maxOfOrNull { it.size } ?: 0)
            val used = when {
                count == 0 -> head.height
                else -> headSpace + (if (ruled) gap + 3 else 0f) + count * rowHeight + (count - 1) * gap
            }
            var y = body.top + max(0f, (body.height - used) / 2)
            head.draw(body, y)
            y += headSpace
            if (count == 0) return
            if (ruled) {
                out.fill(Bounds(body.left, y, body.right, y + 1), tones.ink.withOpacity(if (bare(v)) 55 else 18))
                y += gap + 3
            }
            val icons = icons(rows, body.width)
            val dayWidth = if (byDay) rows.filter { it.day.isNotEmpty() }.maxOfOrNull { s.measure.width(it.day, dayLook(it)) + 10 } ?: 0f else 0f
            var previous = ""
            rows.forEach { row ->
                draw(row, Bounds(body.left, y, body.right, y + rowHeight), icons, dayWidth, row.day != previous)
                previous = row.day
                y += rowHeight + gap
            }
            val half = (body.width - 16) / 2
            sides.forEachIndexed { index, side ->
                val x = body.left + index * (half + 16)
                side.forEachIndexed { line, row ->
                    val top = y + line * (rowHeight + gap)
                    draw(row, Bounds(x, top, x + half, top + rowHeight), icons = false, leading = true)
                }
            }
        }

        private fun birthdaysFirst() = v[firstList] == UpcomingKind.BIRTHDAY
        private fun dayLook(row: Row) = row.side.copy(bold = true)

        /** Neither list may push the other one out while there is room for both. */
        private fun separate(count: Int): List<Upcoming> {
            if (count <= 1) return merged.fitting(count)
            val reserved = min(birthdayItems.size, if (count >= 4) 2 else 1)
            val shownEvents = eventItems.fitting(count - reserved)
            val shownBirthdays = birthdayItems.fitting(count - shownEvents.size)
            return if (birthdaysFirst()) shownBirthdays + shownEvents else shownEvents + shownBirthdays
        }

        private fun rowHeight(): Float {
            val types = listOfNotNull(birthdays.takeIf { v[birthdaysOn] || birthdayItems.isNotEmpty() }, events.takeIf { v[eventsOn] })
            val text = types.maxOfOrNull { s.measure.lineHeight(it.look(s)) } ?: 0f
            val filled = v[birthdaysOn] && v[birthdayOpacity] > 0 || v[eventsOn] && v[eventOpacity] > 0
            return max(text, icon) + if (filled) 12 else 5
        }

        /** The titles matter more than the full wording of the times. */
        private fun brief(rows: List<Row>, width: Float): List<Row> = if (rows.any { row ->
            val free = width - (if (row.opacity > 0) 18 else 0) - s.measure.width(row.time, row.side) - 8
            row.day.isEmpty() && row.item != null && free < s.measure.width(row.shortTitle, row.look)
        }) rows.map { it.brief() } else rows

        /** Icons go first when the titles would otherwise become unreadable. */
        private fun icons(rows: List<Row>, width: Float): Boolean = rows.filter { it.item != null }.all { row ->
            val label = if (row.day.isEmpty()) 0f else s.measure.width(row.day, dayLook(row)) + 10
            val free = width - label - (if (row.opacity > 0) 18 else 0) - s.measure.width(row.time, row.side) - 8 - icon - 8
            free >= min(110f, s.measure.width(row.shortTitle, row.look))
        }

        private fun draw(row: Row, bounds: Bounds, icons: Boolean, dayWidth: Float = 0f, showDay: Boolean = false, leading: Boolean = false) {
            val dim = row.look.color
            if (showDay && row.day.isNotEmpty()) out.label(Bounds(bounds.left, bounds.top, bounds.left + dayWidth, bounds.bottom), row.day,
                dayLook(row), shadow = shadow)
            val box = Bounds(bounds.left + if (row.item != null) dayWidth else 0f, bounds.top, bounds.right, bounds.bottom)
            out.fill(box, row.fill, 8)
            val inset = if (row.opacity > 0) 9f else 0f
            var x = box.left + inset
            var right = box.right - inset
            if (icons && row.item != null) {
                val top = (box.top + box.bottom - icon) / 2
                out.icon(Bounds(x, top, x + icon, top + icon), row.symbol, row.iconColor)
                x += icon + 8
            }
            if (row.time.isNotEmpty()) {
                val look = if (leading) row.look.copy(bold = true) else row.side
                val width = s.measure.width(row.time, look) + 2
                if (leading) {
                    out.label(Bounds(x, box.top, min(x + width, right), box.bottom), row.time, look, shadow = shadow)
                    x += width + 6
                } else {
                    out.label(Bounds(max(x, right - width), box.top, right, box.bottom), row.time, look.copy(color = dim), Align.END, shadow)
                    right -= width + 6
                }
            }
            val title = if (!leading && s.measure.width(row.title, row.look) <= right - x) row.title else row.shortTitle
            if (right - x >= 12) out.label(Bounds(x, box.top, right, box.bottom), title, row.look, shadow = shadow)
            out.zone(row.element, box)
            // The gaps between the rows belong to them, which makes them easier to hit.
            row.item?.let { out.tap(it, box.copy(top = box.top - gap / 2, bottom = box.bottom + gap / 2)) }
        }

        /** One cell high: the heading at the left and the next thing to come at the right, or below when that is too narrow. */
        private fun strip(body: Bounds) {
            val head = heading(body.width)
            val next = notes().firstOrNull() ?: merged.fitting(1).firstOrNull()?.let { row(it, false) }
            val headWidth = min(head.width, if (next == null) body.width else body.width * .55f)
            val space = if (head.lines.isEmpty()) 0f else 16f
            val free = body.width - headWidth - space
            val showNext = next != null && free >= 90
            val rowHeight = rowHeight()
            if (next != null && !showNext && body.width >= 90 && head.height + 2 + rowHeight <= body.height) {
                val top = body.top + (body.height - head.height - 2 - rowHeight) / 2
                head.draw(body, top)
                draw(brief(listOf(next), body.width).single(), Bounds(body.left, top + head.height + 2, body.right, top + head.height + 2 + rowHeight), false)
                return
            }
            head.draw(if (showNext) body.copy(right = body.left + headWidth) else body, body.top + (body.height - head.height) / 2)
            if (!showNext || next == null) return
            val room = body.height - if (next.opacity > 0) 14 else 0
            val title = fit(next.title, next.look, Float.MAX_VALUE, room)
            val timed = next.time.isNotEmpty() && s.measure.lineHeight(title) + s.measure.lineHeight(next.side) <= room
            val lines = listOf(next.title to title) + if (timed) listOf(next.time to next.side) else emptyList()
            val heights = lines.map { (_, look) -> s.measure.lineHeight(look) }
            val inset = if (next.opacity > 0) 10f else 0f
            val height = min(body.height, heights.sum() + if (next.opacity > 0) 14 else 0)
            val box = Bounds(body.right - free, body.top + (body.height - height) / 2, body.right, body.top + (body.height + height) / 2)
            out.fill(box, next.fill, 12)
            var y = (box.top + box.bottom - heights.sum()) / 2
            lines.forEachIndexed { index, (text, look) ->
                val shown = if (index == 0 && s.measure.width(text, look) > box.width - 2 * inset) next.shortTitle else text
                out.label(Bounds(box.left + inset, y, box.right - inset, y + heights[index]), shown, look, shadow = shadow)
                y += heights[index]
            }
            out.zone(next.element, box)
            next.item?.let { out.tap(it, box) }
        }

        /** The largest look, up to its chosen size, that fits the space. */
        private fun fit(text: String, look: TextLook, width: Float, height: Float): TextLook {
            val scale = minOf(1f, width / s.measure.width(text, look).coerceAtLeast(1f), height / s.measure.lineHeight(look))
            return if (scale >= 1f) look else look.copy(sizeSp = max(8f, look.sizeSp * scale))
        }
    }

    companion object {
        /** Height of a digit's line without the unused space above and below it. */
        private const val DIGITS = .82f

        val CALENDAR_SHEET = ModularStyle("sheet", R.string.style_sheet,
            ModularPreset(Palettes.RED, DateForm.BLOCK, NameForm.BIG, ListForm.SEPARATE, 0, 100, true))
        val AGENDA = ModularStyle("agenda", R.string.style_agenda,
            ModularPreset(Palettes.SKY, DateForm.LINE, NameForm.CHIP, ListForm.BY_DAY, 100, 100, false))
        val FLOATING = ModularStyle("floating", R.string.style_floating,
            ModularPreset(Palettes.WHITE_TEXT, DateForm.BIG, NameForm.INLINE, ListForm.COLUMNS, 0, 0, true))
    }
}
