package com.tomika.dailywidget.style

import android.content.Context
import androidx.core.content.edit
import java.io.Serializable

/**
 * The selected style and every value that differs from the defaults, keyed "styleId.settingId"
 * ("shared.settingId" for settings common to all styles). Each style keeps its own changes.
 */
data class WidgetSettings(val styleId: String, val values: Map<String, String> = emptyMap()) : Serializable {
    val style: WidgetStyle get() = WidgetStyles.byId(styleId)

    fun resolve(style: WidgetStyle = this.style) = Values(this, style)

    fun <T : Any> with(option: Option<T>, value: T, style: WidgetStyle = this.style): WidgetSettings {
        val key = key(style, option)
        val current = resolve(style)
        // Choosing the active value again must not discard the settings that depend on it.
        if (option.encode(current[option]) == option.encode(value)) return this
        val cleared = option.traits.resets.flatMapTo(HashSet()) { id ->
            listOf(id, id + ColorOption.LIGHT, id + ColorOption.DARK).map { "${style.id}.$it" }
        }
        val base = copy(values = values - key - cleared)
        val encoded = option.encode(value)
        return if (encoded == option.encode(base.resolve(style)[option])) base
        else base.copy(values = base.values + (key to encoded))
    }

    fun withColor(option: ColorOption, dark: Boolean, color: Int, style: WidgetStyle = this.style): WidgetSettings {
        val key = "${style.id}.${option.key(dark)}"
        val base = copy(values = values - key)
        return if (base.resolve(style).color(option, dark) == color) base
        else base.copy(values = base.values + (key to color.toString()))
    }

    fun modified(style: WidgetStyle) = values.keys.any { it.startsWith("${style.id}.") }
    fun reset(style: WidgetStyle) = copy(values = values.filterKeys { !it.startsWith("${style.id}.") })

    companion object {
        internal fun key(style: WidgetStyle, option: Option<*>) =
            (if (option.traits.shared) "shared" else style.id) + "." + option.id
    }
}

/** Typed, read-only view of the settings of one style. */
class Values(private val settings: WidgetSettings, val style: WidgetStyle) {
    operator fun <T : Any> get(option: Option<T>): T =
        settings.values[WidgetSettings.key(style, option)]?.let(option::decode) ?: option.default(this)

    fun color(option: ColorOption, dark: Boolean): Int =
        settings.values["${style.id}.${option.key(dark)}"]?.toIntOrNull()
            ?: option.derive(this, this[style.palette].tones(dark))
}

object WidgetSettingsStore {
    private const val PREFS = "daily_widget_config"
    private const val STYLE = "style"
    private const val PREFIX = "option."

    fun load(context: Context): WidgetSettings {
        val all = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all
        val style = all[STYLE] as? String
            ?: return LegacySettings.migrate(all) ?: WidgetSettings(WidgetStyles.default.id)
        return WidgetSettings(style, all.entries.mapNotNull { (key, value) ->
            if (key.startsWith(PREFIX) && value is String) key.removePrefix(PREFIX) to value else null
        }.toMap())
    }

    /** Keys written by earlier versions stay in place; they are ignored once a style is saved. */
    fun save(context: Context, settings: WidgetSettings) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit {
            prefs.all.keys.filter { it.startsWith(PREFIX) }.forEach(::remove)
            putString(STYLE, settings.styleId)
            settings.values.forEach { (key, value) -> putString(PREFIX + key, value) }
        }
    }
}
