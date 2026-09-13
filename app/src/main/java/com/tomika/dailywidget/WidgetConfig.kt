package com.tomika.dailywidget

import android.content.Context
import androidx.core.content.edit
import java.io.Serializable

data class SectionAppearance(
    val family: String = "sans-serif",
    val sizeSp: Int = 16,
    val style: Int = 0,
    val color: Int = 0xFF111111.toInt()
) : Serializable

data class WidgetConfig(
    val visibility: Map<SectionType, Boolean>,
    val sectionOrder: List<SectionType>,
    val fontSizeSp: Int,
    val fontStyle: Int,
    val textColor: Int,
    val backgroundColor: Int,
    val birthdayDaysAhead: Int,
    val eventDaysAhead: Int,
    val appearances: Map<SectionType, SectionAppearance> = emptyMap()
) : Serializable {
    fun appearance(section: SectionType): SectionAppearance = appearances[section]
        ?: SectionAppearance(sizeSp = fontSizeSp, style = fontStyle, color = textColor)
}

object WidgetConfigStore {
    private const val PREFS = "daily_widget_config"
    private const val KEY_FONT_SIZE = "font_size"
    private const val KEY_FONT_STYLE = "font_style"
    private const val KEY_TEXT_COLOR = "text_color"
    private const val KEY_BG_COLOR = "bg_color"
    private const val KEY_BIRTHDAY_DAYS = "birthday_days"
    private const val KEY_EVENT_DAYS = "event_days"

    fun load(context: Context): WidgetConfig {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val defaultOrder = SectionType.entries
        return WidgetConfig(
            visibility = SectionType.entries.associateWith { section ->
                prefs.getBoolean("visible_${section.name}", true)
            },
            sectionOrder = SectionType.entries
                .sortedBy { section -> prefs.getInt("order_${section.name}", defaultOrder.indexOf(section)) },
            fontSizeSp = prefs.getInt(KEY_FONT_SIZE, 16),
            fontStyle = prefs.getInt(KEY_FONT_STYLE, 0),
            textColor = prefs.getInt(KEY_TEXT_COLOR, 0xFF111111.toInt()),
            backgroundColor = prefs.getInt(KEY_BG_COLOR, 0x00FFFFFF),
            birthdayDaysAhead = prefs.getInt(KEY_BIRTHDAY_DAYS, 7),
            eventDaysAhead = prefs.getInt(KEY_EVENT_DAYS, 7),
            appearances = SectionType.entries.associateWith { section ->
                SectionAppearance(
                    family = prefs.getString("family_${section.name}", "sans-serif") ?: "sans-serif",
                    sizeSp = prefs.getInt("size_${section.name}", prefs.getInt(KEY_FONT_SIZE, 16)).coerceIn(10, 40),
                    style = prefs.getInt("style_${section.name}", prefs.getInt(KEY_FONT_STYLE, 0)).coerceIn(0, 3),
                    color = prefs.getInt("color_${section.name}", prefs.getInt(KEY_TEXT_COLOR, 0xFF111111.toInt()))
                )
            }
        )
    }

    fun save(context: Context, config: WidgetConfig) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit {
            putInt(KEY_FONT_SIZE, config.fontSizeSp)
            putInt(KEY_FONT_STYLE, config.fontStyle)
            putInt(KEY_TEXT_COLOR, config.textColor)
            putInt(KEY_BG_COLOR, config.backgroundColor)
            putInt(KEY_BIRTHDAY_DAYS, config.birthdayDaysAhead)
            putInt(KEY_EVENT_DAYS, config.eventDaysAhead)
            config.visibility.forEach { (section, visible) ->
                putBoolean("visible_${section.name}", visible)
            }
            config.sectionOrder.forEachIndexed { index, section ->
                putInt("order_${section.name}", index)
            }
            SectionType.entries.forEach { section ->
                val appearance = config.appearance(section)
                putString("family_${section.name}", appearance.family)
                putInt("size_${section.name}", appearance.sizeSp)
                putInt("style_${section.name}", appearance.style)
                putInt("color_${section.name}", appearance.color)
            }
        }
    }
}
