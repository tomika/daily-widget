package com.tomika.dailywidget.style

import androidx.annotation.StringRes
import com.tomika.dailywidget.DatePatterns
import com.tomika.dailywidget.R
import com.tomika.dailywidget.WebAddress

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

/** What tapping a part of the widget does. OPEN shows the item itself, CALENDAR its day. */
enum class TapMode { OPEN, CALENDAR, APP, WEB, SETTINGS, NOTHING }

/** What one part does, the app that it starts in the APP mode and the website that it opens in the WEB mode. [open] names what OPEN shows, where it is possible. */
class TapOptions(id: String, label: Int, default: TapMode, open: Int? = null, calendar: Boolean = true, web: Boolean = false, traits: Traits) {
    val mode = ChoiceOption(id, label, listOfNotNull(open?.let { Choice(TapMode.OPEN, it) },
        Choice(TapMode.CALENDAR, R.string.calendar).takeIf { calendar }, Choice(TapMode.APP, R.string.tap_app),
        Choice(TapMode.WEB, R.string.tap_web).takeIf { web },
        Choice(TapMode.SETTINGS, R.string.tap_settings), Choice(TapMode.NOTHING, R.string.tap_nothing)), { it.name }, traits) { default }
    val app = AppOption("$id.app", R.string.app_to_start, Traits(shared = true, visible = { it[mode] == TapMode.APP }))
    val web = TextOption("$id.web", R.string.website, 500, WebAddress::valid, R.string.website_invalid, R.string.website_hint,
        Traits(shared = true, visible = { it[mode] == TapMode.WEB }), address = true)
    val settings = listOfNotNull(mode, app, this.web.takeIf { web })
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
    // Items that can be dismissed are dismissed instead.
    val tapEvent = TapOptions("tap.event", R.string.section_events, TapMode.OPEN, R.string.tap_event, traits = shared)
    val tapBirthday = TapOptions("tap.birthday", R.string.section_birthdays, TapMode.OPEN, R.string.tap_contact, traits = shared)
    val tapNameDay = TapOptions("tap.name", R.string.section_nameday, TapMode.NOTHING, traits = shared)
    val tapDate = TapOptions("tap.date", R.string.section_date, TapMode.CALENDAR, traits = shared)
    val tapWeather = TapOptions("tap.weather", R.string.section_weather, TapMode.NOTHING, calendar = false, web = true, traits = shared)
    val tapBackground = TapOptions("tap.background", R.string.element_background, TapMode.NOTHING, traits = shared)
    fun tap(kind: UpcomingKind) = when (kind) {
        UpcomingKind.EVENT -> tapEvent
        UpcomingKind.BIRTHDAY -> tapBirthday
        UpcomingKind.NAME_DAY -> tapNameDay
    }
    // Behavior belongs to no part of the drawing, so it is only on the list of all settings.
    val tapping = ElementSpec(Elements.TAP, R.string.tap_title, R.string.tap_title,
        listOf(tapEvent, tapBirthday, tapNameDay, tapDate, tapWeather, tapBackground).flatMap { it.settings })
    /** Off by default, because it needs the location of the device. */
    val weatherAuto = ToggleOption("weather.auto", R.string.place_auto, shared) { false }
    val weatherPlace = PlaceOption("weather.place", R.string.place, shared)
    val weatherUnit = choice("weather.unit", R.string.unit, TemperatureUnit.entries,
        listOf(R.string.unit_celsius, R.string.unit_fahrenheit), Traits(shared = true)) { TemperatureUnit.CELSIUS }
    val dismissal = ElementSpec(Elements.DISMISS, R.string.dismiss_on_tap, R.string.dismiss_on_tap, listOf(dismissPast, dismissUpcoming))
    private fun dismiss(id: String, label: Int, default: DismissMode) =
        ChoiceOption(id, label, DismissMode.entries.map { Choice(it, it.label) }, { it.name }, shared) { default }
    val datePattern = TextOption("date.pattern", R.string.date_format, 40, DatePatterns::valid,
        R.string.invalid_date_format, R.string.date_format_hint, Traits(shared = true, advanced = true))
}
