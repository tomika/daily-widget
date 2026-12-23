package com.tomika.dailywidget.style

import androidx.annotation.StringRes
import com.tomika.dailywidget.DatePatterns
import com.tomika.dailywidget.R

/** Everything a style needs to lay itself out. It has no Android types, so layouts run in JVM tests. */
class Scene(
    val data: WidgetData,
    val values: Values,
    val dark: Boolean,
    val width: Float,
    val height: Float,
    val texts: WidgetTexts,
    val measure: TextMeasurer
) {
    fun color(option: ColorOption) = values.color(option, dark)
}

/**
 * A widget design. To add one, implement this interface and list it in [WidgetStyles.all]:
 * the preview, the configuration controls, storage and rendering all work from what it declares here.
 */
interface WidgetStyle {
    /** Prefix of the saved settings; never change it after a release. */
    val id: String
    @get:StringRes val label: Int
    /** Supplies the colors that the user has not chosen individually. */
    val palette: PaletteOption
    val elements: List<ElementSpec>
    /** Only these sources are queried, so a style never needs permissions for data it does not show. */
    fun sources(values: Values): List<WidgetDataSource<*>>
    fun layout(scene: Scene): WidgetPlan
}

object WidgetStyles {
    val all: List<WidgetStyle> = listOf(ModularStyle.CALENDAR_SHEET, ModularStyle.AGENDA, ModularStyle.FLOATING, ClassicStyle)
    val default: WidgetStyle = ModularStyle.CALENDAR_SHEET
    fun byId(id: String) = all.firstOrNull { it.id == id } ?: default
}

enum class WidgetTheme(@StringRes val label: Int) {
    AUTO(R.string.mode_auto), LIGHT(R.string.mode_light), DARK(R.string.mode_dark)
}

enum class BirthdayDateStyle(@StringRes val label: Int) {
    RELATIVE(R.string.birthday_date_style_relative), DATE(R.string.birthday_date_style_date)
}

/** Settings with the same meaning in every style. */
object SharedOptions {
    private val shared = Traits(shared = true)
    val theme = ChoiceOption("theme", R.string.theme, WidgetTheme.entries.map { Choice(it, it.label) }, { it.name },
        Traits(shared = true, advanced = true)) { WidgetTheme.AUTO }
    val birthdayDays = NumberOption("birthdays.days", R.string.lookahead, 1, 30, NumberUnit.DAYS, traits = shared) { 7 }
    val eventDays = NumberOption("events.days", R.string.lookahead, 1, 30, NumberUnit.DAYS, traits = shared) { 7 }
    val datePattern = TextOption("date.pattern", R.string.date_format, 40, DatePatterns::valid,
        R.string.invalid_date_format, R.string.date_format_hint, Traits(shared = true, advanced = true))
}
