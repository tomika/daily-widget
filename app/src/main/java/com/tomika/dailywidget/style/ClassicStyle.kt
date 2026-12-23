package com.tomika.dailywidget.style

import com.tomika.dailywidget.R
import kotlin.math.ceil
import kotlin.math.max

enum class LayoutMode { AUTO, VERTICAL, HORIZONTAL, GRID }

/** The widget's original look: plain text panels in rows and columns. Settings of earlier versions migrate here. */
object ClassicStyle : WidgetStyle {
    override val id = "classic"
    override val label = R.string.style_classic

    class Section(val id: String, label: Int, tab: Int, size: Int, bold: Boolean, italic: Boolean, extra: List<Setting> = emptyList(),
                  source: WidgetDataSource<*>? = null) {
        val on = ToggleOption("$id.on", R.string.show) { true }
        val type = type(id, 10, 40, { size }, { bold }, { italic }, { WidgetFont.MODERN }) { _, tones -> tones.ink }
        val prefix = affix("$id.prefix", R.string.prefix)
        val suffix = affix("$id.suffix", R.string.suffix)
        val element = ElementSpec(id, label, tab, type.settings + extra + listOf(prefix, suffix), on, source)
    }

    val birthdayDates = ChoiceOption("birthdays.dates", R.string.birthday_date_style,
        BirthdayDateStyle.entries.map { Choice(it, it.label) }, { it.name }) { BirthdayDateStyle.DATE }
    val date = Section(Elements.DATE, R.string.section_date, R.string.section_date, 16, bold = true, italic = false,
        extra = listOf(SharedOptions.datePattern))
    val name = Section(Elements.NAME_DAY, R.string.section_nameday, R.string.section_nameday, 16, bold = false, italic = true,
        extra = listOf(SharedOptions.nameDayKeep))
    val birthdays = Section(Elements.BIRTHDAYS, R.string.section_birthdays, R.string.tab_birthdays, 16, bold = false, italic = false,
        extra = listOf(birthdayDates, SharedOptions.birthdayDays, SharedOptions.birthdayKeep), source = BirthdaySource)
    val events = Section(Elements.EVENTS, R.string.section_events, R.string.tab_events, 14, bold = false, italic = false,
        extra = listOf(SharedOptions.eventDays, SharedOptions.eventKeep), source = EventSource)
    val sections = listOf(date, name, birthdays, events)
    val weather = WeatherOptions()

    override val palette = PaletteOption("palette", R.string.colors, listOf(Palettes.PLAIN) + Palettes.all,
        Traits(resets = sections.map { "${it.id}.color" } + "background.color" + WeatherOptions.COLOR)) { Palettes.PLAIN }
    val mode = choice("layout", R.string.layout_mode, LayoutMode.entries,
        listOf(R.string.mode_auto, R.string.layout_vertical, R.string.layout_horizontal, R.string.layout_grid)) { LayoutMode.AUTO }
    val columns = NumberOption("columns", R.string.columns, 1, 4, NumberUnit.COUNT,
        traits = Traits(visible = { it[mode] == LayoutMode.GRID })) { 2 }
    val minPanelWidth = NumberOption("panel.width", R.string.min_panel_width, 40, 240, NumberUnit.DP,
        traits = Traits(visible = { it[mode] == LayoutMode.AUTO }, advanced = true)) { 80 }
    val gap = NumberOption("gap", R.string.spacing, 0, 32, NumberUnit.DP) { 4 }
    val order = OrderOption("order", R.string.section_order,
        sections.map { Choice(it.id, it.element.label) }, Traits(advanced = true))
    val marginTop = margin("top", R.string.margin_top)
    val marginRight = margin("right", R.string.margin_right)
    val marginBottom = margin("bottom", R.string.margin_bottom)
    val marginLeft = margin("left", R.string.margin_left)
    val background = ColorOption("background.color", R.string.color, true) { _, tones -> tones.background }
    val opacityLight = opacity("background.opacity") { 0 }
    /** Earlier versions stored the two backgrounds with separate alpha values. */
    val opacityDark = NumberOption("background.opacity.night", R.string.opacity_dark, 0, 100, NumberUnit.PERCENT,
        traits = Traits(advanced = true)) { it[opacityLight] }
    val radius = NumberOption("background.radius", R.string.corner_radius, 0, 36, NumberUnit.DP, 4) { 0 }

    override val elements = listOf(ElementSpec(Elements.STYLE, R.string.element_style, R.string.element_style,
        listOf(palette, mode, columns, gap, minPanelWidth, order, marginTop, marginRight, marginBottom, marginLeft, SharedOptions.theme))) +
        sections.map { it.element } + weather.element +
        ElementSpec(Elements.BACKGROUND, R.string.element_background, R.string.element_background,
            listOf(background, opacityLight, opacityDark, radius))

    override fun sources(values: Values) = listOfNotNull(NameDaySource.takeIf { values[name.on] },
        BirthdaySource.takeIf { values[birthdays.on] }, EventSource.takeIf { values[events.on] }) + weather.sources(values)

    private fun margin(side: String, label: Int) =
        NumberOption("margin.$side", label, 0, 48, NumberUnit.DP, traits = Traits(advanced = true)) { 8 }

    /** Visible sections in order; the date and the name day share the panel of whichever comes first. */
    fun panels(v: Values): List<List<Section>> {
        val visible = v[order].mapNotNull { id -> sections.firstOrNull { it.id == id && v[it.on] } }
        val pair = visible.filter { it == date || it == name }
        return visible.mapNotNull { section ->
            when {
                section !in pair -> listOf(section)
                section == pair.first() -> pair
                else -> null
            }
        }
    }

    fun rows(v: Values, widthDp: Float, heightDp: Float): List<List<List<Section>>> {
        val panels = panels(v)
        if (panels.isEmpty()) return emptyList()
        val width = (widthDp - v[marginLeft] - v[marginRight]).coerceAtLeast(1f)
        val height = (heightDp - v[marginTop] - v[marginBottom]).coerceAtLeast(1f)
        val count = when (v[mode]) {
            LayoutMode.VERTICAL -> 1
            LayoutMode.HORIZONTAL -> panels.size
            LayoutMode.GRID -> v[columns]
            LayoutMode.AUTO -> {
                val fittingColumns = ((width + v[gap]) / (v[minPanelWidth] + v[gap])).toInt().coerceAtLeast(1)
                val rowHeight = panels.flatten().maxOf { v[it.type.size] } * 3 + v[gap]
                val fittingRows = (height / rowHeight).toInt().coerceAtLeast(1)
                ceil(panels.size.toDouble() / fittingRows).toInt().coerceAtMost(fittingColumns)
            }
        }.coerceIn(1, panels.size)
        return panels.chunked(count)
    }

    private class Line(val text: String, val item: Upcoming? = null)

    /** One line for each item. [capacity] lines fit, if none of them is wrapped. */
    private fun content(s: Scene, section: Section, capacity: Int): List<Line> {
        val v = s.values
        val today = s.data.today
        fun day(item: Upcoming) = if (v[birthdayDates] == BirthdayDateStyle.DATE) s.texts.numeric(item.date) else s.texts.relative(today, item.date)
        fun lines(source: WidgetDataSource<Feed>, missing: Message, empty: Message, text: (Upcoming) -> String): List<Line> =
            when (val feed = s.data[source.key]) {
                Feed.PermissionMissing -> listOf(Line(s.texts.message(missing)))
                is Feed.Ready -> if (feed.items.isEmpty()) listOf(Line(s.texts.message(empty))) else {
                    // Everything that is still to come is passed on, so that the ellipsis shows when there is more.
                    val shown = feed.items.fitting(capacity).filter { it.past }
                    feed.items.filter { !it.past || it in shown }.map { Line(text(it), it) }
                }
                null -> emptyList()
            }
        val lines = when (section) {
            date -> listOf(Line(s.texts.pattern(today, v[SharedOptions.datePattern])))
            name -> s.data[NameDaySource.key]?.let { days ->
                listOfNotNull(days.today?.let {
                    if (it.title.isBlank()) Line(s.texts.message(Message.NO_NAME_DAY)) else Line(it.title, it)
                }) + days.past.reversed().map { Line("${day(it)} · ${it.title}", it) }
            }.orEmpty()
            birthdays -> lines(BirthdaySource, Message.CONTACTS_MISSING, Message.NO_BIRTHDAYS) { "${day(it)} · ${it.title}" }
            else -> lines(EventSource, Message.CALENDAR_MISSING, Message.NO_EVENTS) { "${s.texts.numeric(it.date)} - ${it.title}" }
        }
        return lines.mapIndexed { index, line ->
            Line((if (index == 0) v[section.prefix] else "") + line.text + if (index == lines.lastIndex) v[section.suffix] else "", line.item)
        }
    }

    override fun layout(scene: Scene): WidgetPlan {
        val v = scene.values
        val out = PlanBuilder(scene.width, scene.height)
        val whole = Bounds(0f, 0f, scene.width, scene.height)
        out.fill(whole, scene.color(background).withOpacity(v[if (scene.dark) opacityDark else opacityLight]), v[radius])
        out.zone(Elements.BACKGROUND, whole)
        // The weather takes the lower edge, if at least one line of text still fits above it.
        val forecast = WeatherBlock(scene, weather, out, false)
        val width = scene.width - v[marginLeft] - v[marginRight]
        val bottom = scene.height - v[marginBottom]
        val both = panels(v).isNotEmpty()
        val weatherHeight = if (width < 40) 0f else forecast.height(width, bottom - v[marginTop] - if (both) 24 else 0, 24f)
        val shown = weatherHeight > 0
        if (shown) forecast.draw(Bounds(v[marginLeft].toFloat(), bottom - weatherHeight, scene.width - v[marginRight], bottom))
        val height = if (shown) scene.height - weatherHeight - 4 else scene.height
        val rows = rows(v, scene.width, height)
        val count = if (v[mode] == LayoutMode.GRID) v[columns] else rows.firstOrNull()?.size ?: return out.build()
        val gap = v[gap].toFloat()
        val left = v[marginLeft].toFloat()
        val top = v[marginTop].toFloat()
        val cellWidth = (scene.width - left - v[marginRight] - gap * (count - 1)) / count
        val rowHeight = (height - top - v[marginBottom] - gap * (rows.size - 1)) / max(1, rows.size)
        rows.forEachIndexed { rowIndex, panels ->
            panels.forEachIndexed { column, panel ->
                val x = left + column * (cellWidth + gap)
                val y = top + rowIndex * (rowHeight + gap)
                panel(scene, out, panel, Bounds(x, y, x + cellWidth, y + rowHeight))
            }
        }
        return out.build()
    }

    /** At least one whole line has to be readable, also with a large system font in a tiny widget. */
    private fun fit(s: Scene, look: TextLook, height: Float): TextLook {
        val line = s.measure.lineHeight(look)
        return if (line <= height) look else look.copy(sizeSp = max(1f, look.sizeSp * height / line))
    }

    private class Part(val section: Section, val look: TextLook, val lines: List<Line>)

    private fun panel(s: Scene, out: PlanBuilder, panel: List<Section>, bounds: Bounds) {
        val parts = panel.map {
            val look = fit(s, it.type.look(s), bounds.height)
            Part(it, look, content(s, it, (bounds.height / s.measure.lineHeight(look)).toInt()))
        }.filter { part -> part.lines.any { it.text.isNotEmpty() } }
        if (parts.isEmpty()) return
        val widths = parts.map { part -> part.lines.maxOf { s.measure.width(it.text, part.look) } }
        val space = s.measure.width("  ", parts.first().look)
        val inline = parts.all { it.lines.size == 1 } && widths.sum() + space * (parts.size - 1) <= bounds.width
        val runs = parts.flatMapIndexed { index, part ->
            val gap = if (index == 0) emptyList() else listOf(TextRun(if (inline) "  " else "\n", parts[index - 1].look))
            gap + part.lines.flatMapIndexed { line, it ->
                listOf(TextRun((if (line == 0) "" else "\n") + it.text, part.look.dimmedIf(it.item?.past == true)))
            }
        }
        val maxLines = (bounds.height / parts.maxOf { s.measure.lineHeight(it.look) }).toInt().coerceAtLeast(1)
        out.paragraph(bounds, runs, maxLines)

        out.zone(parts.last().section.id, bounds)
        if (inline) {
            var x = bounds.left
            parts.forEachIndexed { index, part ->
                val area = bounds.copy(left = x, right = x + widths[index] + space / 2, bottom = bounds.top + s.measure.lineHeight(part.look))
                if (parts.size == 2 && index == 0) out.zone(part.section.id, area.copy(bottom = bounds.bottom))
                part.lines.single().item?.let { out.tap(it, area) }
                if (part.section == date) out.tapPart(WidgetPart.DATE, area)
                x += widths[index] + space
            }
            return
        }
        // Follows the wrapping of the text view to find the place of each item.
        var y = bounds.top
        var used = 0
        parts.forEachIndexed { index, part ->
            val top = y
            for (line in part.lines) {
                if (used >= maxLines) break
                val rows = minOf(s.measure.lines(line.text, part.look, bounds.width), maxLines - used)
                val bottom = y + rows * s.measure.lineHeight(part.look)
                line.item?.let { out.tap(it, bounds.copy(top = y, bottom = bottom)) }
                if (part.section == date) out.tapPart(WidgetPart.DATE, bounds.copy(top = y, bottom = bottom))
                used += rows
                y = bottom
            }
            if (parts.size == 2 && index == 0) out.zone(part.section.id, bounds.copy(top = top, bottom = y))
        }
    }
}
