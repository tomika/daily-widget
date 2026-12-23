package com.tomika.dailywidget

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.test.platform.app.InstrumentationRegistry
import com.tomika.dailywidget.style.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class WidgetStorageTest {
    // The test APK's preferences, never the user's application data.
    private val context = InstrumentationRegistry.getInstrumentation().context
    private val prefs = context.getSharedPreferences("daily_widget_config", 0)
    private fun localized(language: String): Context = InstrumentationRegistry.getInstrumentation().targetContext.let {
        it.createConfigurationContext(Configuration(it.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) })
    }

    @Before fun clear() { prefs.edit().clear().commit() }

    @Test fun aFreshInstallStartsWithTheDefaultStyle() {
        assertEquals(WidgetSettings(WidgetStyles.default.id), WidgetSettingsStore.load(context))
    }

    @Test fun settingsOfEveryStyleRoundTrip() {
        val sheet = ModularStyle.CALENDAR_SHEET
        val settings = WidgetSettings(sheet.id).with(sheet.radius, 8).withColor(sheet.background, true, 0xFF102030.toInt())
            .with(SharedOptions.eventDays, 21).copy(styleId = "classic").with(ClassicStyle.events.prefix, " • ")
        WidgetSettingsStore.save(context, settings)
        assertEquals(settings, WidgetSettingsStore.load(context))
        WidgetSettingsStore.save(context, WidgetSettings("agenda"))
        assertEquals(WidgetSettings("agenda"), WidgetSettingsStore.load(context))
    }

    @Test fun earlierSettingsMigrateOnceAndNameDaysAreUntouched() {
        prefs.edit().putInt("font_size", 22).putInt("bg_color", 0xFFFFFFFF.toInt()).putString("name_days", "01-01=Teszt").commit()
        val migrated = WidgetSettingsStore.load(context)
        assertEquals("classic", migrated.styleId)
        assertEquals(22, migrated.resolve()[ClassicStyle.date.type.size])
        WidgetSettingsStore.save(context, migrated)
        assertEquals(migrated, WidgetSettingsStore.load(context))
        assertEquals(mapOf("01-01" to "Teszt"), NameDayStore.load(context))
        NameDayStore.save(context, emptyMap())
        assertEquals(emptyMap<String, String>(), NameDayStore.load(context))
    }

    @Test fun dismissedItemsAreRememberedAndCanBeBroughtBack() {
        val today = LocalDate.of(2026, 12, 23)
        DismissedItems.clear(context)
        DismissedItems.add(context, "event:1@2", today.minusDays(500))
        DismissedItems.add(context, "birthday:key@2026-12-22", today)
        // The oldest ones are forgotten; they cannot be listed any more.
        assertEquals(setOf("birthday:key@2026-12-22"), DismissedItems.load(context))
        DismissedItems.clear(context)
        assertEquals(emptySet<String>(), DismissedItems.load(context))
    }

    /** Tests have the permissions of the app, so run this with and without access to the location. */
    @Test fun theFoundPlaceCountsOnlyWithPermission() {
        val picked = Place("Szeged", 46.25, 20.15)
        val found = Place("Pécs", 46.07, 18.23)
        val values = WidgetSettings("sheet").with(SharedOptions.weatherAuto, true).with(SharedOptions.weatherPlace, picked).resolve()
        DevicePlace.save(context, found)
        try {
            assertEquals(found, DevicePlace.last(context))
            val permitted = DevicePlace.permitted(context)
            assertEquals(permitted, DevicePlace.active(context, values))
            assertEquals(if (permitted) found else picked, DevicePlace.current(context, values))
            assertEquals(picked, DevicePlace.current(context, WidgetSettings("sheet").with(SharedOptions.weatherPlace, picked).resolve()))
            if (!permitted) assertNull(DevicePlace.find(context))
        } finally { DevicePlace.forget(context) }
        assertEquals(Place.NONE, DevicePlace.last(context))
    }

    /** Google Play restricts it, and a library could bring it back unnoticed. */
    @Test fun theAppCannotUseTheLocationInTheBackground() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val requested = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        assertTrue(Manifest.permission.ACCESS_COARSE_LOCATION in requested)
        assertFalse(Manifest.permission.ACCESS_BACKGROUND_LOCATION in requested)
    }

    @Test fun forecastsAreKeptForTheirPlaceOnly() {
        val json = """{"hourly":{"time":["2026-12-23T10:00","2026-12-23T11:00"],"temperature_2m":[1.5,null],"weather_code":[61,3],"is_day":[0,1]},
            "daily":{"time":["2026-12-23"],"weather_code":[95],"temperature_2m_min":[-2.4],"temperature_2m_max":[3.0],"precipitation_probability_max":[null]}}"""
        val zone = ZoneId.of("Europe/Budapest")
        val place = Place("Szeged", 46.25, 20.15)
        val now = Instant.parse("2026-12-23T09:30:00Z")
        WeatherStore.save(context, place, zone, json, now)
        val today = LocalDate.of(2026, 12, 23)
        assertEquals(WeatherState.Ready(WeatherHour(today.atTime(10, 0), 1.5, Sky.RAIN, true), listOf(WeatherDay(today, Sky.THUNDER, -2.4, 3.0, null))),
            WeatherStore.load(context, place, zone)?.at(today.atTime(10, 30)))
        // An hour without data is not made up.
        assertNull(WeatherStore.load(context, place, zone)?.at(today.atTime(11, 30)))
        assertTrue(WeatherStore.fresh(context, place, zone, now.plusSeconds(1800)))
        assertFalse(WeatherStore.fresh(context, place, zone, now.plusSeconds(3600)))
        val other = place.copy(latitude = 47.5)
        assertNull(WeatherStore.load(context, other, zone))
        assertFalse(WeatherStore.fresh(context, other, zone, now))
    }

    @Test fun textsFollowTheLanguage() {
        val en = ResourceTexts(localized("en"))
        val hu = ResourceTexts(localized("hu"))
        val today = LocalDate.of(2026, 9, 15)
        assertEquals("February 29, 2024", en.pattern(LocalDate.of(2024, 2, 29), ""))
        assertEquals("2024. február 29.", hu.pattern(LocalDate.of(2024, 2, 29), ""))
        assertEquals("Kedd, szeptember 15.", hu.date(today, DateShape.FULL))
        assertEquals("Tuesday, September 15", en.date(today, DateShape.FULL))
        assertEquals("tomorrow", en.relative(today, today.plusDays(1)))
        assertEquals("holnapután", hu.relative(today, today.plusDays(2)))
        assertEquals("next Tuesday", en.relative(today, today.plusWeeks(1)))
        assertEquals("jövő hét kedden", hu.relative(today, today.plusWeeks(1)))
        assertEquals("Sep 16", en.numeric(today.plusDays(1)))
        assertEquals("tegnap", hu.near(today, today.minusDays(1)))
        assertEquals("tegnapelőtt", hu.relative(today, today.minusDays(2)))
        assertEquals("Sep 12", en.near(today, today.minusDays(3)))
        assertEquals("csütörtökön", hu.near(today, today.plusDays(2)))
        assertEquals("Csütörtök", hu.dayTitle(today, today.plusDays(2)))
        val error = runCatching { NameDayStore.importFile("wrong") }.exceptionOrNull() as NameDayImportException
        assertEquals("Invalid line 1. Expected: MM-DD=Name1, Name2", error.displayMessage(localized("en")))
        assertEquals("Hibás 1. sor. Várt formátum: MM-DD=Név1, Név2", error.displayMessage(localized("hu")))
    }
}
