package com.tomika.dailywidget.style

import androidx.annotation.StringRes
import com.tomika.dailywidget.R

/**
 * Describes when and where a setting applies.
 * [shared] settings are common to every style; [advanced] ones appear only on the full settings list.
 * Changing the setting clears the saved values of [resets], so those fall back to their (derived) defaults.
 */
class Traits(
    val advanced: Boolean = false,
    val shared: Boolean = false,
    val visible: (Values) -> Boolean = { true },
    val resets: List<String> = emptyList()
)

/** One adjustable property. The configuration screen builds its controls from these descriptors. */
sealed class Setting(val id: String, @StringRes val label: Int, val traits: Traits)

/** A setting whose default may depend on other values, e.g. the text size on the chosen date form. */
sealed class Option<T : Any>(id: String, label: Int, traits: Traits, val default: (Values) -> T) :
    Setting(id, label, traits) {
    abstract fun encode(value: T): String
    /** Null for unreadable data; the default is used instead. */
    abstract fun decode(raw: String): T?
}

class ToggleOption(id: String, label: Int, traits: Traits = Traits(), default: (Values) -> Boolean) :
    Option<Boolean>(id, label, traits, default) {
    override fun encode(value: Boolean) = value.toString()
    override fun decode(raw: String) = raw.toBooleanStrictOrNull()
}

/** HOURS are worded as days where they make whole ones. */
enum class NumberUnit { SP, DP, PERCENT, HOURS, DAYS, COUNT }

class NumberOption(
    id: String, label: Int, val min: Int, val max: Int, val unit: NumberUnit, val step: Int = 1,
    /** Shown on the same row, such as bold and italic next to the size. */
    val companions: List<ToggleOption> = emptyList(),
    /** The only values on offer, for ranges that are not worth stepping through one by one. */
    val stops: List<Int> = emptyList(),
    traits: Traits = Traits(), default: (Values) -> Int
) : Option<Int>(id, label, traits, default) {
    val slider = unit == NumberUnit.PERCENT || unit == NumberUnit.DP
    override fun encode(value: Int) = value.coerceIn(min, max).toString()
    override fun decode(raw: String) = raw.toIntOrNull()?.coerceIn(min, max)
}

class Choice<T : Any>(val value: T, @StringRes val label: Int)

/** [code] gives the stored name of a value; it must stay stable between releases. */
class ChoiceOption<T : Any>(
    id: String, label: Int, val choices: List<Choice<T>>, private val code: (T) -> String,
    traits: Traits = Traits(), default: (Values) -> T
) : Option<T>(id, label, traits, default) {
    override fun encode(value: T) = code(value)
    override fun decode(raw: String) = choices.firstOrNull { code(it.value) == raw }?.value
}

class FontOption(id: String, label: Int, traits: Traits = Traits(), default: (Values) -> WidgetFont) :
    Option<WidgetFont>(id, label, traits, default) {
    override fun encode(value: WidgetFont) = value.family
    override fun decode(raw: String) = WidgetFont.entries.firstOrNull { it.family == raw }
}

class PaletteOption(id: String, label: Int, val palettes: List<Palette>, traits: Traits = Traits(),
                    default: (Values) -> Palette) : Option<Palette>(id, label, traits, default) {
    override fun encode(value: Palette) = value.id
    override fun decode(raw: String) = palettes.firstOrNull { it.id == raw }
}

class TextOption(id: String, label: Int, val maxLength: Int = 60, val valid: (String) -> Boolean = { true },
                 @StringRes val error: Int = 0, @StringRes val hint: Int = 0,
                 traits: Traits = Traits(),
                 /** Brings up the keyboard for web addresses. */
                 val address: Boolean = false, default: (Values) -> String = { "" }) :
    Option<String>(id, label, traits, default) {
    override fun encode(value: String) = value
    override fun decode(raw: String) = raw.takeIf(valid)
}

/** An ordering of fixed items, stored as their comma separated codes. */
class OrderOption(id: String, label: Int, val items: List<Choice<String>>, traits: Traits = Traits()) :
    Option<List<String>>(id, label, traits, { items.map { item -> item.value } }) {
    override fun encode(value: List<String>) = value.joinToString(",")
    override fun decode(raw: String): List<String> {
        val known = items.map { it.value }
        val saved = raw.split(",").filter { it in known }.distinct()
        return saved + (known - saved.toSet())
    }
}

/** A place for the weather, picked from a search. */
class PlaceOption(id: String, label: Int, traits: Traits = Traits()) : Option<Place>(id, label, traits, { Place.NONE }) {
    override fun encode(value: Place) = "${value.latitude};${value.longitude};${value.name}"
    override fun decode(raw: String): Place? {
        val parts = raw.split(";", limit = 3)
        return if (parts.size < 3) null else Place(parts[2], parts[0].toDoubleOrNull() ?: return null, parts[1].toDoubleOrNull() ?: return null)
    }
}

/** An installed app, stored as the flattened name of its launcher activity; blank until one is picked. */
class AppOption(id: String, label: Int, traits: Traits = Traits()) : Option<String>(id, label, traits, { "" }) {
    override fun encode(value: String) = value
    override fun decode(raw: String) = raw
}

/** Stored separately for the light and dark mode. Until the user picks one it follows the palette. */
class ColorOption(id: String, label: Int, val surface: Boolean = false, traits: Traits = Traits(),
                  val derive: (Values, Tones) -> Int) : Setting(id, label, traits) {
    fun key(dark: Boolean) = id + if (dark) DARK else LIGHT
    companion object {
        const val LIGHT = ".light"
        const val DARK = ".dark"
    }
}

enum class WidgetFont(val family: String, @StringRes val label: Int) {
    MODERN("sans-serif", R.string.font_modern),
    SERIF("serif", R.string.font_serif),
    CONDENSED("sans-serif-condensed", R.string.font_condensed),
    MONO("monospace", R.string.font_mono)
}

/** A part of the widget that can be selected on the live canvas; it groups the settings of that part. */
class ElementSpec(val id: String, @StringRes val label: Int, @StringRes val tab: Int, val settings: List<Setting>,
                  /** The switch that shows or hides the element; null when it is always present. */
                  val toggle: ToggleOption? = null,
                  /** Where the content comes from, when it needs a permission. */
                  val source: WidgetDataSource<*>? = null)

object Elements {
    const val STYLE = "style"
    const val DATE = "date"
    const val NAME_DAY = "name"
    const val BIRTHDAYS = "birthdays"
    const val EVENTS = "events"
    const val WEATHER = "weather"
    const val BACKGROUND = "background"
    const val TAP = "tap"
    const val DISMISS = "dismiss"
}
