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

    /** The largest look, up to its chosen size, that fits the space. */
    fun fit(text: String, look: TextLook, width: Float, height: Float): TextLook {
        val scale = minOf(1f, width / measure.width(text, look).coerceAtLeast(1f), height / measure.lineHeight(look))
        return if (scale >= 1f) look else look.copy(sizeSp = maxOf(8f, look.sizeSp * scale))
    }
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
    val all: List<WidgetStyle> = listOf(ModularStyle.CALENDAR_SHEET, ModularStyle.AGENDA, ModularStyle.FLOATING, NatureStyle, ClassicStyle)
    val default: WidgetStyle = ModularStyle.CALENDAR_SHEET
    fun byId(id: String) = all.firstOrNull { it.id == id } ?: default
}

enum class WidgetTheme(@StringRes val label: Int) {
    AUTO(R.string.mode_auto), LIGHT(R.string.mode_light), DARK(R.string.mode_dark)
}

enum class BirthdayDateStyle(@StringRes val label: Int) {
    RELATIVE(R.string.birthday_date_style_relative), DATE(R.string.birthday_date_style_date)
}

/** What tapping the widget does where no item can be dismissed. */
enum class TapMode(@StringRes val label: Int) {
    OPEN(R.string.tap_open), SETTINGS(R.string.tap_settings), NOTHING(R.string.tap_nothing)
}

/** Whether tapping an item removes it. */
enum class DismissMode(@StringRes val label: Int) {
    NEVER(R.string.dismiss_never), ASK(R.string.dismiss_ask), DIRECT(R.string.dismiss_direct)
}

/** Settings with the same meaning in every style. */
object SharedOptions {
    private val shared = Traits(shared = true)
    val theme = ChoiceOption("theme", R.string.theme, WidgetTheme.entries.map { Choice(it, it.label) }, { it.name },
        Traits(shared = true, advanced = true)) { WidgetTheme.AUTO }
    val birthdayDays = NumberOption("birthdays.days", R.string.lookahead, 1, 30, NumberUnit.DAYS, traits = shared) { 7 }
    val eventDays = NumberOption("events.days", R.string.lookahead, 1, 30, NumberUnit.DAYS, traits = shared) { 7 }
    /** How long items stay visible once they are over. */
    val nameDayKeep = NumberOption("name.keep", R.string.keep_after, 0, 14, NumberUnit.DAYS, traits = shared) { 0 }
    val birthdayKeep = NumberOption("birthdays.keep", R.string.keep_after, 0, 30, NumberUnit.DAYS, traits = shared) { 2 }
    val eventKeep = NumberOption("events.keep", R.string.keep_after, 0, 168, NumberUnit.HOURS,
        stops = listOf(0, 1, 2, 3, 6, 12, 24, 48, 72, 168), traits = shared) { 0 }
    val dismissPast = dismiss("dismiss.past", R.string.dismiss_past, DismissMode.ASK)
    val dismissUpcoming = dismiss("dismiss.upcoming", R.string.dismiss_upcoming, DismissMode.NEVER)
    fun dismissMode(item: Upcoming) = if (item.past) dismissPast else dismissUpcoming
    val tap = ChoiceOption("tap", R.string.tap_mode, TapMode.entries.map { Choice(it, it.label) }, { it.name }, shared) { TapMode.OPEN }
    // Behavior belongs to no part of the drawing, so it is only on the list of all settings.
    val tapping = ElementSpec(Elements.TAP, R.string.tap_title, R.string.tap_title, listOf(tap))
    val dismissal = ElementSpec(Elements.DISMISS, R.string.dismiss_on_tap, R.string.dismiss_on_tap, listOf(dismissPast, dismissUpcoming))
    private fun dismiss(id: String, label: Int, default: DismissMode) =
        ChoiceOption(id, label, DismissMode.entries.map { Choice(it, it.label) }, { it.name }, shared) { default }
    val datePattern = TextOption("date.pattern", R.string.date_format, 40, DatePatterns::valid,
        R.string.invalid_date_format, R.string.date_format_hint, Traits(shared = true, advanced = true))
}
