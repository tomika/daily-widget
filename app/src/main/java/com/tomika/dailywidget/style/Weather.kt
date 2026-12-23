package com.tomika.dailywidget.style

import java.time.LocalDate
import java.time.LocalDateTime

/** A chosen place; [NONE] until the user picks one. */
data class Place(val name: String, val latitude: Double, val longitude: Double) {
    companion object { val NONE = Place("", 0.0, 0.0) }
}

enum class Sky {
    CLEAR, PARTLY, CLOUDY, FOG, RAIN, SNOW, THUNDER;

    companion object {
        /** From the WMO code that weather services use. */
        fun of(code: Int) = when (code) {
            0, 1 -> CLEAR
            2 -> PARTLY
            45, 48 -> FOG
            in 51..67, in 80..82 -> RAIN
            in 71..77, 85, 86 -> SNOW
            in 95..99 -> THUNDER
            else -> CLOUDY
        }
    }
}

data class WeatherHour(val time: LocalDateTime, val celsius: Double, val sky: Sky, val night: Boolean)
/** [rain] is the chance of precipitation in percent. */
data class WeatherDay(val date: LocalDate, val sky: Sky, val min: Double, val max: Double, val rain: Int?)

/** A downloaded forecast. It covers several days, so the widget stays right for a while without a connection. */
class Forecast(private val hours: List<WeatherHour>, private val days: List<WeatherDay>) {
    /** Null when the forecast does not reach until [now]. */
    fun at(now: LocalDateTime): WeatherState.Ready? {
        val hour = hours.lastOrNull { it.time <= now }?.takeIf { it.time.plusHours(1) > now } ?: return null
        return WeatherState.Ready(hour, days.filter { it.date >= now.toLocalDate() })
    }
}

sealed interface WeatherState {
    /** [days] begins with today. */
    data class Ready(val now: WeatherHour, val days: List<WeatherDay>) : WeatherState
    data object PlaceMissing : WeatherState
    /** The place follows the device, which has not told its location yet. */
    data object Locating : WeatherState
    /** Not downloaded yet, or too old to be true. */
    data object Waiting : WeatherState
}
