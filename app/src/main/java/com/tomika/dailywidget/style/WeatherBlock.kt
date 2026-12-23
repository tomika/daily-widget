package com.tomika.dailywidget.style

import com.tomika.dailywidget.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class WeatherForm { NOW, TODAY, DAYS }
enum class TemperatureUnit { CELSIUS, FAHRENHEIT }

/** The settings of the weather, for any style that shows it with [WeatherBlock]. */
class WeatherOptions {
    /** Off by default, because it is the only part that needs the internet. */
    val on = ToggleOption("weather.on", R.string.show) { false }
    val form = choice("weather.form", R.string.form, WeatherForm.entries,
        listOf(R.string.weather_now, R.string.weather_today, R.string.weather_days)) { WeatherForm.TODAY }
    val type = type("weather", 10, 30, { 14 }, { false }, { false }, { WidgetFont.MODERN }) { _, tones -> tones.ink }
    val element = ElementSpec(Elements.WEATHER, R.string.section_weather, R.string.section_weather,
        listOf(SharedOptions.weatherAuto, SharedOptions.weatherPlace, form) + type.settings + SharedOptions.weatherUnit, on)

    fun sources(values: Values) = listOfNotNull(WeatherSource.takeIf { values[on] })

    companion object { const val COLOR = "weather.color" }
}

/** The weather as a row or as one column per day, or next to the rest in low widgets. */
class WeatherBlock(private val s: Scene, options: WeatherOptions, private val out: PlanBuilder, private val shadow: Boolean) {
    private val v = s.values
    private val state = s.data[WeatherSource.key].takeIf { v[options.on] }
    val ready = state as? WeatherState.Ready
    private val form = v[options.form]
    private val look = options.type.look(s)
    private val small = look.copy(sizeSp = max(9f, look.sizeSp - 2))
    private val line = s.measure.lineHeight(look)
    private val icon = max(18f, line * 1.15f)

    val shown get() = state != null

    private fun degrees(celsius: Double) =
        "${(if (v[SharedOptions.weatherUnit] == TemperatureUnit.FAHRENHEIT) celsius * 1.8 + 32 else celsius).roundToInt()}°"

    private fun columns(width: Float) =
        if (form == WeatherForm.DAYS && ready != null) min(ready.days.size, (width / max(46f, look.sizeSp * 3.6f)).toInt()).coerceAtMost(6) else 0

    val rowHeight = max(line, icon) + 2
    private val daysHeight = icon + 2 * s.measure.lineHeight(small) + 2

    /** 0 if it does not fit into the [room] at all. The days become a single row if they would not leave the [reserve] to the lists. */
    fun height(width: Float, room: Float, reserve: Float = 0f) = when {
        !shown -> 0f
        columns(width) >= 2 && daysHeight + reserve <= room -> daysHeight
        rowHeight <= room -> rowHeight
        else -> 0f
    }

    fun draw(area: Bounds) {
        when {
            ready == null -> message(area)
            columns(area.width) >= 2 && area.height > daysHeight - .5f -> days(area, ready, columns(area.width))
            else -> row(area, ready)
        }
        report(area)
    }

    private fun report(area: Bounds) {
        out.zone(Elements.WEATHER, area)
        out.tapPart(WidgetPart.WEATHER, area)
    }

    private fun message(area: Bounds) = out.label(area,
        s.texts.message(when (state) {
            WeatherState.PlaceMissing -> Message.WEATHER_PLACE_MISSING
            WeatherState.Locating -> Message.WEATHER_LOCATING
            else -> Message.WEATHER_WAITING
        }), look, shadow = shadow)

    private fun picture(sky: Sky, night: Boolean, x: Float, y: Float, size: Float = icon) =
        out.picture(Bounds(x, y, x + size, y + size), drawable(sky, night))

    /** The parts follow each other in the order of their importance, as long as there is room. */
    private fun row(area: Bounds, weather: WeatherState.Ready) {
        val middle = (area.top + area.bottom) / 2
        var x = area.left
        fun text(value: String, look: TextLook, before: Float = 8f): Boolean {
            val width = s.measure.width(value, look) + 2
            if (x + before + width > area.right) return false
            out.label(Bounds(x + before, area.top, x + before + width, area.bottom), value, look, shadow = shadow)
            x += before + width
            return true
        }
        if (area.width < icon) return
        picture(weather.now.sky, weather.now.night, x, middle - icon / 2)
        x += icon
        if (!text(degrees(weather.now.celsius), look.copy(bold = true), 6f)) return
        val today = weather.days.firstOrNull()
        if (form == WeatherForm.NOW || today == null) {
            text(s.texts.sky(weather.now.sky, weather.now.night), look)
            return
        }
        if (!text("${degrees(today.max)} / ${degrees(today.min)}", look)) return
        val rain = today.rain ?: return
        val drop = line * .7f
        val label = "$rain%"
        if (x + 10 + drop + 3 + s.measure.width(label, look) + 2 > area.right) return
        out.picture(Bounds(x + 10, middle - drop / 2, x + 10 + drop, middle + drop / 2), R.drawable.weather_drop)
        x += 10 + drop
        if (text(label, look, 3f)) text(s.texts.sky(weather.now.sky, weather.now.night), look, 10f)
    }

    private fun days(area: Bounds, weather: WeatherState.Ready, count: Int) {
        val width = area.width / count
        val label = s.measure.lineHeight(small)
        weather.days.take(count).forEachIndexed { index, day ->
            val x = area.left + index * width
            fun text(value: String, look: TextLook, top: Float) =
                out.label(Bounds(x + 1, top, x + width - 1, top + label), value, s.fit(value, look, width - 4, label), Align.CENTER, shadow)
            text(if (index == 0) s.texts.dayTitle(s.data.today, day.date) else s.texts.weekdayShort(day.date), small.copy(bold = index == 0), area.top)
            // The first column shows the present, not the whole day.
            picture(if (index == 0) weather.now.sky else day.sky, index == 0 && weather.now.night, x + (width - icon) / 2, area.top + label + 1)
            text(if (index == 0) degrees(weather.now.celsius) else "${degrees(day.max)} ${degrees(day.min)}", small.copy(bold = index == 0),
                area.top + label + icon + 2)
        }
    }

    val briefWidth get() = icon + 4 + s.measure.width(temperature, look.copy(bold = true)) + 2

    /** Only the icon and the temperature, at the right end of the [area]. Returns the left edge, or null if there is no forecast. */
    fun drawBrief(area: Bounds): Float? {
        if (ready == null) return null
        val left = area.right - briefWidth
        picture(ready.now.sky, ready.now.night, left, (area.top + area.bottom - icon) / 2)
        out.label(Bounds(left + icon + 4, area.top, area.right, area.bottom), temperature, look.copy(bold = true), shadow = shadow)
        report(area.copy(left = left))
        return left
    }

    // One cell high: the icon above the temperature.
    private val temperature = ready?.let { degrees(it.now.celsius) }.orEmpty()
    val compactWidth get() = max(icon, s.measure.width(temperature, look) + 4)

    /** False when there is nothing worth showing in so little space. */
    fun drawCompact(area: Bounds): Boolean {
        val height = icon + line
        if (ready == null || area.height < height) return false
        val top = (area.top + area.bottom - height) / 2
        picture(ready.now.sky, ready.now.night, (area.left + area.right - icon) / 2, top)
        out.label(Bounds(area.left, top + icon, area.right, top + height), temperature, look.copy(bold = true), Align.CENTER, shadow)
        report(Bounds(area.left, top, area.right, top + height))
        return true
    }

    private companion object {
        fun drawable(sky: Sky, night: Boolean) = when (sky) {
            Sky.CLEAR -> if (night) R.drawable.weather_clear_night else R.drawable.weather_clear
            Sky.PARTLY -> if (night) R.drawable.weather_partly_night else R.drawable.weather_partly
            Sky.CLOUDY -> R.drawable.weather_cloudy
            Sky.FOG -> R.drawable.weather_fog
            Sky.RAIN -> R.drawable.weather_rain
            Sky.SNOW -> R.drawable.weather_snow
            Sky.THUNDER -> R.drawable.weather_thunder
        }
    }
}
