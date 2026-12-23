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
    val name = Section(Elements.NAME_DAY, R.string.section_nameday, R.string.section_nameday, 16, bold = false, italic = true)
    val birthdays = Section(Elements.BIRTHDAYS, R.string.section_birthdays, R.string.tab_birthdays, 16, bold = false, italic = false,
        extra = listOf(birthdayDates, SharedOptions.birthdayDays), source = BirthdaySource)
    val events = Section(Elements.EVENTS, R.string.section_events, R.string.tab_events, 14, bold = false, italic = false,
        extra = listOf(SharedOptions.eventDays), source = EventSource)
    val sections = listOf(date, name, birthdays, events)

    override val palette = PaletteOption("palette", R.string.colors, listOf(Palettes.PLAIN) + Palettes.all,
        Traits(resets = sections.map { "${it.id}.color" } + "background.color")) { Palettes.PLAIN }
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
        sections.map { it.element } +
        ElementSpec(Elements.BACKGROUND, R.string.element_background, R.string.element_background,
            listOf(background, opacityLight, opacityDark, radius))

    override fun sources(values: Values) = listOfNotNull(NameDaySource.takeIf { values[name.on] },
        BirthdaySource.takeIf { values[birthdays.on] }, EventSource.takeIf { values[events.on] })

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

    private fun content(s: Scene, section: Section): String {
        val v = s.values
        val today = s.data.today
        fun lines(source: WidgetDataSource<Feed>, missing: Message, empty: Message, line: (Upcoming) -> String): String =
            when (val feed = s.data[source.key]) {
                Feed.PermissionMissing -> s.texts.message(missing)
                is Feed.Ready -> if (feed.items.isEmpty()) s.texts.message(empty) else feed.items.joinToString("\n", transform = line)
                null -> ""
            }
        val text = when (section) {
            date -> s.texts.pattern(today, v[SharedOptions.datePattern])
            name -> s.data[NameDaySource.key].orEmpty().ifBlank { s.texts.message(Message.NO_NAME_DAY) }
            birthdays -> lines(BirthdaySource, Message.CONTACTS_MISSING, Message.NO_BIRTHDAYS) {
                val day = if (v[birthdayDates] == BirthdayDateStyle.DATE) s.texts.numeric(it.date) else s.texts.relative(today, it.date)
                "$day · ${it.title}"
            }
            else -> lines(EventSource, Message.CALENDAR_MISSING, Message.NO_EVENTS) { "${s.texts.numeric(it.date)} - ${it.title}" }
        }
        return v[section.prefix] + text + v[section.suffix]
    }

    override fun layout(scene: Scene): WidgetPlan {
        val v = scene.values
        val out = PlanBuilder(scene.width, scene.height)
        val whole = Bounds(0f, 0f, scene.width, scene.height)
        out.fill(whole, scene.color(background).withOpacity(v[if (scene.dark) opacityDark else opacityLight]), v[radius])
        out.zone(Elements.BACKGROUND, whole)
        val rows = rows(v, scene.width, scene.height)
        val count = if (v[mode] == LayoutMode.GRID) v[columns] else rows.firstOrNull()?.size ?: return out.build()
        val gap = v[gap].toFloat()
        val left = v[marginLeft].toFloat()
        val top = v[marginTop].toFloat()
        val cellWidth = (scene.width - left - v[marginRight] - gap * (count - 1)) / count
        val rowHeight = (scene.height - top - v[marginBottom] - gap * (rows.size - 1)) / max(1, rows.size)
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

    private fun panel(s: Scene, out: PlanBuilder, panel: List<Section>, bounds: Bounds) {
        val parts = panel.map { it to TextRun(content(s, it), fit(s, it.type.look(s), bounds.height)) }.filter { it.second.text.isNotEmpty() }
        if (parts.isEmpty()) return
        val widths = parts.map { (_, run) -> run.text.split("\n").maxOf { s.measure.width(it, run.look) } }
        val space = s.measure.width("  ", parts.first().second.look)
        val inline = parts.none { '\n' in it.second.text } && widths.sum() + space * (parts.size - 1) <= bounds.width
        val runs = parts.flatMapIndexed { index, (_, run) ->
            if (index == 0) listOf(run) else listOf(TextRun(if (inline) "  " else "\n", parts[index - 1].second.look), run)
        }
        val lineHeight = parts.maxOf { s.measure.lineHeight(it.second.look) }
        out.paragraph(bounds, runs, (bounds.height / lineHeight).toInt().coerceAtLeast(1))
        out.zone(parts.last().first.id, bounds)
        if (parts.size == 2) out.zone(parts.first().first.id,
            if (inline) bounds.copy(right = bounds.left + widths[0] + space / 2)
            else bounds.copy(bottom = bounds.top + parts[0].second.text.split("\n").size * s.measure.lineHeight(parts[0].second.look)))
    }
}
