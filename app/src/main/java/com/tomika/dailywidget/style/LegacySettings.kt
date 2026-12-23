package com.tomika.dailywidget.style

/** Turns the preferences of versions without styles into settings of [ClassicStyle]. */
object LegacySettings {
    private val names = mapOf(ClassicStyle.date to "DATE", ClassicStyle.name to "NAME_DAY",
        ClassicStyle.birthdays to "BIRTHDAYS", ClassicStyle.events to "EVENTS")

    /** Null when the preferences hold no saved configuration. */
    fun migrate(prefs: Map<String, *>): WidgetSettings? {
        if (listOf("bg_color", "font_size", "text_color", "visible_DATE").none { it in prefs }) return null
        val style = ClassicStyle
        fun int(key: String) = prefs[key] as? Int
        fun text(key: String) = prefs[key] as? String
        var result = WidgetSettings(style.id)
        fun <T : Any> set(option: Option<T>, value: T?) { if (value != null) result = result.with(option, value) }
        fun raw(option: Option<out Any>, value: String?) {
            @Suppress("UNCHECKED_CAST")
            if (value != null) set(option as Option<Any>, option.decode(value))
        }

        raw(SharedOptions.theme, text("theme"))
        raw(SharedOptions.datePattern, text("date_pattern"))
        set(SharedOptions.birthdayDays, int("birthday_days"))
        set(SharedOptions.eventDays, int("event_days"))
        raw(style.birthdayDates, text("birthday_date_style"))
        raw(style.mode, text("layout_mode"))
        set(style.columns, int("columns"))
        set(style.minPanelWidth, int("min_panel_width"))
        set(style.gap, int("section_gap"))
        set(style.marginLeft, int("margin_left"))
        set(style.marginTop, int("margin_top"))
        set(style.marginRight, int("margin_right"))
        set(style.marginBottom, int("margin_bottom"))
        set(style.order, style.sections.withIndex()
            .sortedBy { (index, section) -> int("order_${names[section]}") ?: index }.map { it.value.id })
        style.sections.forEach { section ->
            val name = names.getValue(section)
            set(section.on, prefs["visible_$name"] as? Boolean)
            set(section.type.size, int("size_$name") ?: int("font_size"))
            (int("style_$name") ?: int("font_style"))?.let {
                set(section.type.bold, it and 1 != 0)
                set(section.type.italic, it and 2 != 0)
            }
            raw(section.type.font, text("family_$name"))
            (int("color_$name") ?: int("text_color"))?.let { result = result.withColor(section.type.color, false, it) }
            int("dark_color_$name")?.let { result = result.withColor(section.type.color, true, it) }
            set(section.prefix, text("prefix_$name"))
            set(section.suffix, text("suffix_$name"))
        }
        val light = int("bg_color") ?: 0x00FFFFFF
        val dark = int("dark_bg_color") ?: 0
        result = result.withColor(style.background, false, light or OPAQUE).withColor(style.background, true, dark or OPAQUE)
        set(style.opacityLight, percent(light))
        set(style.opacityDark, percent(dark))
        return result
    }

    private const val OPAQUE = 0xFF shl 24
    private fun percent(color: Int) = Math.round((color ushr 24) / 2.55f)
}
