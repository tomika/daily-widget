package com.tomika.dailywidget.style

import org.junit.Assert.*
import org.junit.Test

class WeatherTest {
    private val today = Samples.today
    private fun element(style: WidgetStyle) = style.elements.first { it.id == Elements.WEATHER }
    private fun weather(style: WidgetStyle) = WidgetSettings(style.id).with(element(style).toggle!!, true)
    @Suppress("UNCHECKED_CAST")
    private fun WidgetSettings.form(form: WeatherForm) =
        with(element(style).settings.first { it.id == "weather.form" } as ChoiceOption<WeatherForm>, form)

    @Test fun theForecastFollowsTheClock() {
        fun hour(hour: Int, degrees: Double) = WeatherHour(today.atTime(hour, 0), degrees, Sky.CLEAR, false)
        fun day(offset: Long) = WeatherDay(today.plusDays(offset), Sky.RAIN, 0.0, 5.0, null)
        val forecast = Forecast(listOf(hour(10, 1.0), hour(11, 2.0)), listOf(day(-1), day(0), day(1)))
        assertEquals(1.0, forecast.at(today.atTime(10, 59))!!.now.celsius, 0.0)
        assertEquals(2.0, forecast.at(today.atTime(11, 0))!!.now.celsius, 0.0)
        assertEquals(listOf(day(0), day(1)), forecast.at(today.atTime(11, 0))!!.days)
        assertNull(forecast.at(today.atTime(9, 59)))
        assertNull(forecast.at(today.atTime(12, 0)))
    }

    @Test fun placesAreStoredWithTheirCoordinates() {
        val place = Place("Szeged; belváros", 46.25, -20.15)
        val option = SharedOptions.weatherPlace
        assertEquals(place, option.decode(option.encode(place)))
        assertEquals(Place.NONE, option.decode(option.encode(Place.NONE)))
        assertNull(option.decode("nonsense"))
    }

    @Test fun nothingIsQueriedUntilTheWeatherIsSwitchedOn() {
        WidgetStyles.all.forEach { style ->
            assertFalse(WeatherSource in style.sources(WidgetSettings(style.id).resolve()))
            assertTrue(WeatherSource in style.sources(weather(style).resolve()))
            assertTrue(WidgetSettings(style.id).plan(358, 170).zones.none { it.element == Elements.WEATHER })
        }
    }

    @Test fun everyStyleShowsTheWeatherAtEverySizeButTheSmallest() {
        for (style in WidgetStyles.all) for (form in WeatherForm.entries) for ((width, height) in listOf(420 to 260, 358 to 170, 358 to 78, 170 to 170)) {
            val plan = weather(style).form(form).plan(width, height)
            val name = "${style.id} $form $width×$height"
            assertTrue("$name ${plan.texts}", "6°" in plan.texts)
            assertEquals(name, 1, plan.parts.count { it.part == WidgetPart.WEATHER })
            assertTrue(name, plan.zones.any { it.element == Elements.WEATHER })
        }
    }

    @Test fun formsAndUnitsDecideWhatIsWritten() {
        val sheet = weather(ModularStyle.CALENDAR_SHEET)
        assertTrue(sheet.plan(420, 260).texts.containsAll(listOf("6°", "8° / -1°", "20%", "PARTLY")))
        assertFalse("8° / -1°" in sheet.form(WeatherForm.NOW).plan(420, 260).texts)
        val days = sheet.form(WeatherForm.DAYS).plan(420, 260).texts
        assertTrue("$days", days.containsAll(listOf("ma", "Sze", "7° 0°")))
        assertTrue("43°" in sheet.with(SharedOptions.weatherUnit, TemperatureUnit.FAHRENHEIT).plan(420, 260).texts)
    }

    @Test fun aMissingPlaceAndAPendingDownloadAreExplained() {
        WidgetStyles.all.forEach { style ->
            assertTrue(Message.WEATHER_PLACE_MISSING.name in weather(style).plan(420, 260, Samples.data(weather = WeatherState.PlaceMissing)).texts)
            assertTrue(Message.WEATHER_LOCATING.name in weather(style).plan(420, 260, Samples.data(weather = WeatherState.Locating)).texts)
            assertTrue(Message.WEATHER_WAITING.name in weather(style).plan(420, 260, Samples.data(weather = WeatherState.Waiting)).texts)
        }
    }

    @Test fun smallWidgetsKeepWhatComesNext() {
        (WidgetStyles.all - ClassicStyle).forEach { style -> for ((width, height) in listOf(164 to 168, 170 to 170, 180 to 200)) {
            val plan = weather(style).plan(width, height)
            assertTrue("${style.id} $width×$height ${plan.texts}", "6°" in plan.texts && plan.zones.any { it.element == Elements.EVENTS || it.element == Elements.BIRTHDAYS })
        } }
    }

    @Test fun lowWidgetsStillShowWhatComesNext() {
        (WidgetStyles.all - ClassicStyle).forEach { style -> for (height in 72..150 step 3) {
            val texts = weather(style).plan(358, height).texts
            assertTrue("${style.id} $height $texts", texts.any { it.startsWith("Karácsonyi") || it.startsWith("Anna") })
        } }
    }
}
