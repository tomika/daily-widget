package com.tomika.dailywidget

import android.content.Context
import androidx.core.content.edit
import java.io.Serializable

data class SectionAppearance(
    val family: String = "sans-serif",
    val sizeSp: Int = 16,
    val style: Int = 0,
    val color: Int = 0xFF111111.toInt(),
    val darkColor: Int = 0xFFF5F5F5.toInt()
) : Serializable

fun SectionType.defaultAppearance(sizeSp: Int = 16, color: Int = 0xFF111111.toInt()) = SectionAppearance(
    sizeSp = (sizeSp - if (this == SectionType.EVENTS) 2 else 0).coerceIn(10, 40),
    style = when (this) { SectionType.DATE -> 1; SectionType.NAME_DAY -> 2; else -> 0 },
    color = color
)

enum class WidgetTheme { AUTO, LIGHT, DARK }
enum class LayoutMode { AUTO, VERTICAL, HORIZONTAL, GRID }
enum class BirthdayDateStyle { DATE, RELATIVE }

data class SectionText(val prefix: String? = null, val suffix: String = "") : Serializable

data class WidgetConfig(
    val visibility: Map<SectionType, Boolean>,
    val sectionOrder: List<SectionType>,
    val fontSizeSp: Int,
    val fontStyle: Int,
    val textColor: Int,
    val backgroundColor: Int,
    val birthdayDaysAhead: Int,
    val eventDaysAhead: Int,
    val appearances: Map<SectionType, SectionAppearance> = emptyMap(),
    val darkBackgroundColor: Int = 0x00000000,
    val theme: WidgetTheme = WidgetTheme.AUTO,
    val layoutMode: LayoutMode = LayoutMode.AUTO,
    val columns: Int = 2,
    val minPanelWidthDp: Int = 80,
    val marginLeftDp: Int = 8,
    val marginTopDp: Int = 8,
    val marginRightDp: Int = 8,
    val marginBottomDp: Int = 8,
    val sectionGapDp: Int = 4,
    val sectionTexts: Map<SectionType, SectionText> = emptyMap(),
    val datePattern: String = "",
    val birthdayDateStyle: BirthdayDateStyle = BirthdayDateStyle.DATE
) : Serializable {
    fun appearance(section: SectionType): SectionAppearance = appearances[section]
        ?: section.defaultAppearance(fontSizeSp, textColor).let {
            if (fontStyle != 0) it.copy(style = fontStyle) else it
        }

    fun appearance(section: SectionType, dark: Boolean): SectionAppearance = appearance(section).let {
        if (dark) it.copy(color = it.darkColor) else it
    }
    fun background(dark: Boolean) = if (dark) darkBackgroundColor else backgroundColor
    fun withTextColor(color: Int, dark: Boolean) = copy(appearances = SectionType.entries.associateWith {
        val old = appearance(it)
        if (dark) old.copy(darkColor = color) else old.copy(color = color)
    })

    fun withDefaultTypographyAndLabels() = copy(
        appearances = SectionType.entries.associateWith { section ->
            section.defaultAppearance().copy(color = appearance(section).color, darkColor = appearance(section).darkColor)
        },
        sectionTexts = emptyMap()
    )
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
                val defaults = section.defaultAppearance()
                SectionAppearance(
                    family = prefs.getString("family_${section.name}", "sans-serif") ?: "sans-serif",
                    sizeSp = prefs.getInt("size_${section.name}", prefs.getInt(KEY_FONT_SIZE, defaults.sizeSp)).coerceIn(10, 40),
                    style = prefs.getInt("style_${section.name}", prefs.getInt(KEY_FONT_STYLE, defaults.style)).coerceIn(0, 3),
                    color = prefs.getInt("color_${section.name}", prefs.getInt(KEY_TEXT_COLOR, 0xFF111111.toInt())),
                    darkColor = prefs.getInt("dark_color_${section.name}", 0xFFF5F5F5.toInt())
                )
            },
            darkBackgroundColor = prefs.getInt("dark_bg_color", 0x00000000),
            theme = WidgetTheme.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: WidgetTheme.AUTO,
            layoutMode = LayoutMode.entries.firstOrNull { it.name == prefs.getString("layout_mode", null) } ?: LayoutMode.AUTO,
            columns = prefs.getInt("columns", 2).coerceIn(1, 4),
            minPanelWidthDp = prefs.getInt("min_panel_width", 80).coerceIn(40, 240),
            marginLeftDp = prefs.getInt("margin_left", 8).coerceIn(0, 48),
            marginTopDp = prefs.getInt("margin_top", 8).coerceIn(0, 48),
            marginRightDp = prefs.getInt("margin_right", 8).coerceIn(0, 48),
            marginBottomDp = prefs.getInt("margin_bottom", 8).coerceIn(0, 48),
            sectionGapDp = prefs.getInt("section_gap", 4).coerceIn(0, 32),
            sectionTexts = SectionType.entries.mapNotNull { section ->
                if (prefs.contains("prefix_${section.name}") || prefs.contains("suffix_${section.name}"))
                    section to SectionText(prefs.getString("prefix_${section.name}", null),
                        prefs.getString("suffix_${section.name}", "").orEmpty())
                else null
            }.toMap(),
            datePattern = prefs.getString("date_pattern", "").orEmpty(),
            birthdayDateStyle = BirthdayDateStyle.entries.firstOrNull {
                it.name == prefs.getString("birthday_date_style", null)
            } ?: BirthdayDateStyle.DATE
        )
    }

    fun save(context: Context, config: WidgetConfig) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit {
            putInt("dark_bg_color", config.darkBackgroundColor)
            putString("theme", config.theme.name)
            putString("layout_mode", config.layoutMode.name)
            putInt("columns", config.columns)
            putInt("min_panel_width", config.minPanelWidthDp)
            putInt("margin_left", config.marginLeftDp)
            putInt("margin_top", config.marginTopDp)
            putInt("margin_right", config.marginRightDp)
            putInt("margin_bottom", config.marginBottomDp)
            putInt("section_gap", config.sectionGapDp)
            putString("date_pattern", config.datePattern)
            putString("birthday_date_style", config.birthdayDateStyle.name)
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
                putInt("dark_color_${section.name}", appearance.darkColor)
                val text = config.sectionTexts[section]
                if (text == null) {
                    remove("prefix_${section.name}")
                    remove("suffix_${section.name}")
                } else {
                    putString("prefix_${section.name}", text.prefix)
                    putString("suffix_${section.name}", text.suffix)
                }
            }
        }
    }
}
