package com.tomika.dailywidget.style

import com.tomika.dailywidget.R
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

enum class ListForm { SEPARATE, BY_DAY, COLUMNS }

/** The settings of the birthday and event lists, for any style that shows them with [UpcomingLists]. */
class ListOptions(defaultForm: ListForm, rowOpacity: Int) {
    val form = choice("list", R.string.upcoming, ListForm.entries,
        listOf(R.string.list_separate, R.string.list_by_day, R.string.list_columns)) { defaultForm }
    val first = choice("first", R.string.first_list, listOf(UpcomingKind.BIRTHDAY, UpcomingKind.EVENT),
        listOf(R.string.section_birthdays, R.string.section_events), Traits(advanced = true)) { UpcomingKind.BIRTHDAY }

    val birthdaysOn = ToggleOption("birthdays.on", R.string.show) { true }
    val birthdays = listType("birthdays")
    val birthdayFill = rowFill("birthdays.fill")
    val birthdayOpacity = opacity("birthdays.opacity") { rowOpacity }
    val birthdayDates = ChoiceOption("birthdays.dates", R.string.birthday_date_style,
        BirthdayDateStyle.entries.map { Choice(it, it.label) }, { it.name },
        Traits(visible = { it[form] != ListForm.BY_DAY })) { BirthdayDateStyle.RELATIVE }

    val eventsOn = ToggleOption("events.on", R.string.show) { true }
    val events = listType("events")
    val eventFill = rowFill("events.fill")
    val eventOpacity = opacity("events.opacity") { rowOpacity }

    val birthdayElement = ElementSpec(Elements.BIRTHDAYS, R.string.section_birthdays, R.string.tab_birthdays, birthdays.settings +
        listOf(birthdayFill, birthdayOpacity, birthdayDates, SharedOptions.birthdayDays, SharedOptions.birthdayKeep), birthdaysOn, BirthdaySource)
    val eventElement = ElementSpec(Elements.EVENTS, R.string.section_events, R.string.tab_events, events.settings +
        listOf(eventFill, eventOpacity, SharedOptions.eventDays, SharedOptions.eventKeep), eventsOn, EventSource)

    fun sources(values: Values) = listOfNotNull(BirthdaySource.takeIf { values[birthdaysOn] }, EventSource.takeIf { values[eventsOn] })

    private fun rowFill(id: String) = ColorOption(id, R.string.row_fill, true) { _, tones -> tones.row }
    private fun listType(id: String) = type(id, 10, 30, { 14 }, { false }, { false }, { WidgetFont.MODERN }) { _, tones -> tones.ink }

    companion object {
        /** Colors that a palette option has to reset, so that a newly picked palette shows everywhere. */
        val COLORS = listOf("birthdays.color", "birthdays.fill", "events.color", "events.fill")
    }
}

/** Birthdays, earlier name days and events, drawn into whatever area a style leaves for them. */
class UpcomingLists(private val s: Scene, private val options: ListOptions, private val out: PlanBuilder, private val tones: Tones,
                    private val nameDays: NameDays?, private val gap: Float, private val shadow: Boolean, tight: Boolean = false) {
    private val v = s.values
    private val today = s.data.today
    private val icon = 16f

    inner class Line internal constructor(val item: Upcoming?, val element: String, val title: String, val shortTitle: String,
                            val time: String, val day: String = "", private val shortTime: String = time) {
        fun brief() = Line(item, element, title, shortTitle, shortTime, day)
        // Name days of earlier days look like birthdays.
        val event = element == Elements.EVENTS
        val past = item?.past == true
        val type = if (event) options.events else options.birthdays
        val opacity = v[if (event) options.eventOpacity else options.birthdayOpacity]
        val fill get() = s.color(if (event) options.eventFill else options.birthdayFill).withOpacity(opacity)
        val look = type.look(s).dimmedIf(past)
        val side = look.copy(sizeSp = max(10f, look.sizeSp - 1))
        /** The palette tints the icons until the text gets a color of its own. */
        val iconColor get() = look.copy(color = if (s.color(type.color) == tones.ink) tones.icon else s.color(type.color)).dimmedIf(past).color
        val symbol get() = when (element) {
            Elements.EVENTS -> R.drawable.ic_event
            Elements.NAME_DAY -> R.drawable.ic_person
            else -> R.drawable.ic_cake
        }
    }

    private fun line(item: Upcoming, byDay: Boolean, compact: Boolean = false): Line {
        val near = if (item.kind != UpcomingKind.EVENT && v[options.birthdayDates] == BirthdayDateStyle.DATE) s.texts.numeric(item.date)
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
        return Line(item, element, full, item.title, whenText,
            if (byDay) s.texts.dayTitle(today, item.date) else "", brief)
    }

    private fun feed(source: WidgetDataSource<Feed>, on: Boolean) =
        if (on) (s.data[source.key] as? Feed.Ready)?.items.orEmpty() else emptyList()
    /** Birthdays, and name days that are over. */
    private val birthdayItems = (nameDays?.past.orEmpty() + feed(BirthdaySource, v[options.birthdaysOn])).sortedBy { it.date }
    private val eventItems = feed(EventSource, v[options.eventsOn])
    private val merged = (birthdayItems + eventItems).sortedWith(compareBy({ it.date }, { it.time }))

    val rowHeight: Float = run {
        val types = listOfNotNull(options.birthdays.takeIf { v[options.birthdaysOn] || birthdayItems.isNotEmpty() }, options.events.takeIf { v[options.eventsOn] })
        val text = types.maxOfOrNull { s.measure.lineHeight(it.look(s)) } ?: 0f
        val filled = v[options.birthdaysOn] && v[options.birthdayOpacity] > 0 || v[options.eventsOn] && v[options.eventOpacity] > 0
        max(text, icon) + when {
            filled -> if (tight) 8 else 12
            else -> if (tight) 3 else 5
        }
    }

    val hasItems get() = merged.isNotEmpty()
    /** Without anything to say, not even that a permission is missing. */
    val empty get() = merged.isEmpty() && notes().isEmpty()

    /** The number of rows that fit a height. */
    fun capacity(room: Float) = ((room + gap) / (rowHeight + gap)).toInt().coerceAtLeast(0)

    /** Chooses at most [capacity] rows for an area of this [width]. */
    fun arrange(width: Float, capacity: Int) = Arrangement(width, capacity)

    /** A single row, for areas too low for a list. */
    fun next(): Line? = notes().firstOrNull() ?: merged.fitting(1).firstOrNull()?.let { line(it, false) }

    inner class Arrangement internal constructor(private val width: Float, capacity: Int) {
        private val byDay = v[options.form] == ListForm.BY_DAY && width >= 170
        private val sides: List<List<Line>>
        private val rows: List<Line>
        init {
            val columns = v[options.form] == ListForm.COLUMNS && width >= 220 && birthdayItems.isNotEmpty() && eventItems.isNotEmpty()
            val noted = notes().take(capacity)
            val left = capacity - noted.size
            sides = if (columns) listOf(birthdayItems, eventItems).let { if (birthdaysFirst()) it else it.reversed() }
                .map { side -> side.fitting(left).map { line(it, false, true) } } else emptyList()
            rows = brief(noted + when {
                columns -> emptyList()
                v[options.form] == ListForm.BY_DAY -> merged.fitting(left).map { line(it, byDay) }
                else -> separate(left).map { line(it, false) }
            }, width)
        }
        val count = rows.size + (sides.maxOfOrNull { it.size } ?: 0)
        val height = if (count == 0) 0f else count * rowHeight + (count - 1) * gap

        fun draw(x: Float, top: Float) {
            var y = top
            val icons = icons(rows, width)
            val dayWidth = if (byDay) rows.filter { it.day.isNotEmpty() }.maxOfOrNull { s.measure.width(it.day, dayLook(it)) + 10 } ?: 0f else 0f
            var previous = ""
            rows.forEach { row ->
                draw(row, Bounds(x, y, x + width, y + rowHeight), icons, dayWidth, row.day != previous)
                previous = row.day
                y += rowHeight + gap
            }
            val half = (width - 16) / 2
            sides.forEachIndexed { index, side ->
                val left = x + index * (half + 16)
                side.forEachIndexed { line, row ->
                    val rowTop = y + line * (rowHeight + gap)
                    draw(row, Bounds(left, rowTop, left + half, rowTop + rowHeight), icons = false, leading = true)
                }
            }
        }
    }

    fun drawRow(next: Line, bounds: Bounds) = draw(brief(listOf(next), bounds.width).single(), bounds, false)

    /** The title above the time, centered vertically in the [area]. */
    fun drawCard(next: Line, area: Bounds) {
        val room = area.height - if (next.opacity > 0) 14 else 0
        val title = s.fit(next.title, next.look, Float.MAX_VALUE, room)
        val timed = next.time.isNotEmpty() && s.measure.lineHeight(title) + s.measure.lineHeight(next.side) <= room
        val lines = listOf(next.title to title) + if (timed) listOf(next.time to next.side) else emptyList()
        val heights = lines.map { (_, look) -> s.measure.lineHeight(look) }
        val inset = if (next.opacity > 0) 10f else 0f
        val height = min(area.height, heights.sum() + if (next.opacity > 0) 14 else 0)
        val box = Bounds(area.left, area.top + (area.height - height) / 2, area.right, area.top + (area.height + height) / 2)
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

    /** Missing permissions are always worth a row; an empty list only when there is nothing else to show. */
    private fun notes(): List<Line> {
        val missing = listOf(Triple(BirthdaySource, Elements.BIRTHDAYS, Message.CONTACTS_MISSING),
            Triple(EventSource, Elements.EVENTS, Message.CALENDAR_MISSING))
            .filter { (source) -> s.data[source.key] == Feed.PermissionMissing }
            .map { (_, element, message) -> s.texts.message(message).let { Line(null, element, it, it, "") } }
        if (missing.isNotEmpty() || merged.isNotEmpty() || !(v[options.birthdaysOn] || v[options.eventsOn])) return missing
        val text = s.texts.message(when {
            !v[options.eventsOn] -> Message.NO_BIRTHDAYS
            !v[options.birthdaysOn] -> Message.NO_EVENTS
            else -> Message.NOTHING_UPCOMING
        })
        return listOf(Line(null, if (v[options.eventsOn]) Elements.EVENTS else Elements.BIRTHDAYS, text, text, ""))
    }

    private fun birthdaysFirst() = v[options.first] == UpcomingKind.BIRTHDAY
    private fun dayLook(row: Line) = row.side.copy(bold = true)

    /** Neither list may push the other one out while there is room for both. */
    private fun separate(count: Int): List<Upcoming> {
        if (count <= 1) return merged.fitting(count)
        val reserved = min(birthdayItems.size, if (count >= 4) 2 else 1)
        val shownEvents = eventItems.fitting(count - reserved)
        val shownBirthdays = birthdayItems.fitting(count - shownEvents.size)
        return if (birthdaysFirst()) shownBirthdays + shownEvents else shownEvents + shownBirthdays
    }

    /** The titles matter more than the full wording of the times. */
    private fun brief(rows: List<Line>, width: Float): List<Line> = if (rows.any { row ->
        val free = width - (if (row.opacity > 0) 18 else 0) - s.measure.width(row.time, row.side) - 8
        row.day.isEmpty() && row.item != null && free < s.measure.width(row.shortTitle, row.look)
    }) rows.map { it.brief() } else rows

    /** Icons go first when the titles would otherwise become unreadable. */
    private fun icons(rows: List<Line>, width: Float): Boolean = rows.filter { it.item != null }.all { row ->
        val label = if (row.day.isEmpty()) 0f else s.measure.width(row.day, dayLook(row)) + 10
        val free = width - label - (if (row.opacity > 0) 18 else 0) - s.measure.width(row.time, row.side) - 8 - icon - 8
        free >= min(110f, s.measure.width(row.shortTitle, row.look))
    }

    private fun draw(row: Line, bounds: Bounds, icons: Boolean, dayWidth: Float = 0f, showDay: Boolean = false, leading: Boolean = false) {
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
}
