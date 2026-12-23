package com.tomika.dailywidget.style

import java.time.LocalDate
import java.time.LocalTime

/** Every character is .55 em wide. */
object FakeMeasurer : TextMeasurer {
    override fun width(text: String, look: TextLook) = text.length * look.sizeSp * .55f
    override fun lineHeight(look: TextLook) = look.sizeSp * 1.17f
}

object FakeTexts : WidgetTexts {
    override fun month(date: LocalDate) = "december"
    override fun weekday(date: LocalDate) = "szerda"
    override fun weekdayShort(date: LocalDate) = "Sze"
    override fun weekdayTitle(date: LocalDate) = "Szerda"
    override fun date(date: LocalDate, shape: DateShape) = when (shape) {
        DateShape.FULL -> "Szerda, december 23."
        DateShape.LONG -> "december 23."
        DateShape.SHORT_FULL -> "Sze, dec. 23."
        DateShape.SHORT -> "dec. 23."
    }
    override fun pattern(date: LocalDate, pattern: String) = pattern.ifEmpty { date.toString() }
    override fun near(today: LocalDate, date: LocalDate) = when (date) {
        today.minusDays(1) -> "tegnap"
        today -> "ma"
        today.plusDays(1) -> "holnap"
        else -> "+${today.until(date).days}"
    }
    override fun dayTitle(today: LocalDate, date: LocalDate) = near(today, date)
    override fun numeric(date: LocalDate) = "%02d.%02d".format(date.monthValue, date.dayOfMonth)
    override fun relative(today: LocalDate, date: LocalDate) = near(today, date)
    override fun time(time: LocalTime) = time.toString()
    override fun birthday(name: String) = "$name születésnapja"
    override fun nameDay(name: String) = "$name névnapja"
    override fun message(message: Message) = message.name
    override fun sky(sky: Sky, night: Boolean) = sky.name
}

object Samples {
    val today: LocalDate = LocalDate.of(2026, 12, 23)
    /** Gives every item an identity, which makes it react to touch. */
    fun List<Upcoming>.tappable() = map { it.copy(id = it.title) }
    val pastBirthday = Upcoming(UpcomingKind.BIRTHDAY, today.minusDays(1), "Zsófi", past = true)
    val pastEvent = Upcoming(UpcomingKind.EVENT, today, "Reggeli edzés", LocalTime.of(7, 0), past = true)
    val birthdays = listOf(Upcoming(UpcomingKind.BIRTHDAY, today.plusDays(1), "Anna"), Upcoming(UpcomingKind.BIRTHDAY, today.plusDays(6), "Péter"))
    val events = listOf(Upcoming(UpcomingKind.EVENT, today, "Karácsonyi vásár", LocalTime.of(17, 30)),
        Upcoming(UpcomingKind.EVENT, today.plusDays(1), "Családi vacsora", LocalTime.of(18, 0)),
        Upcoming(UpcomingKind.EVENT, today.plusDays(5), "Fogorvos", LocalTime.of(9, 0)))
    fun data(birthdayFeed: Feed = Feed.Ready(birthdays), eventFeed: Feed = Feed.Ready(events), name: String = "Viktória",
             pastNames: List<Upcoming> = emptyList(), weather: WeatherState = WeatherSource.sample(today)) =
        WidgetData(today, mapOf(NameDaySource.key to NameDays(Upcoming(UpcomingKind.NAME_DAY, today, name, id = "name"), pastNames), BirthdaySource.key to birthdayFeed, EventSource.key to eventFeed, WeatherSource.key to weather))
}

fun WidgetSettings.plan(width: Int, height: Int, data: WidgetData = Samples.data(), dark: Boolean = false) =
    style.layout(Scene(data, resolve(), dark, width.toFloat(), height.toFloat(), FakeTexts, FakeMeasurer))
val WidgetPlan.labels get() = items.filterIsInstance<Label>()
val WidgetPlan.dates get() = parts.filter { it.part == WidgetPart.DATE }.map { it.bounds }
val WidgetPlan.texts get() = labels.map { it.text }
