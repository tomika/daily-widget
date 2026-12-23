package com.tomika.dailywidget.style

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class ModularStyleTest {
    private val sheet = WidgetSettings(ModularStyle.CALENDAR_SHEET.id)
    private val agenda = WidgetSettings(ModularStyle.AGENDA.id)
    private val floating = WidgetSettings(ModularStyle.FLOATING.id)

    @Test fun calendarSheetShowsTheDateBlockTheNameAndBothLists() {
        assertEquals(listOf("december", "23", "szerda", "Viktória", "holnap", "Anna születésnapja", "ma 17:30", "Karácsonyi vásár",
            "holnap 18:00", "Családi vacsora"), sheet.plan(420, 150).texts)
    }

    @Test fun agendaMergesBothSourcesByDayAndNamesEachDayOnce() {
        val texts = agenda.plan(358, 262).texts
        assertEquals("Szerda, december 23.", texts.first())
        val rows = texts.filter { it in listOf("Karácsonyi vásár", "Anna születésnapja", "Családi vacsora", "Fogorvos", "Péter születésnapja") }
        assertEquals(listOf("Karácsonyi vásár", "Anna születésnapja", "Családi vacsora", "Fogorvos", "Péter születésnapja"), rows)
        assertEquals(1, texts.count { it == "holnap" })
    }

    @Test fun floatingStyleHasNoBackgroundAndUsesTwoColumns() {
        val plan = floating.plan(358, 170)
        assertTrue(plan.items.filterIsInstance<Fill>().none { it.bounds.height > 2 })
        val anna = plan.labels.single { it.text == "Anna" }.bounds
        val market = plan.labels.single { it.text == "Karácsonyi vásár" }.bounds
        assertEquals(anna.top, market.top, .01f)
        assertTrue(market.left > anna.right)
    }

    @Test fun aPartOfOneStyleCanBeMovedIntoAnother() {
        val style = ModularStyle.CALENDAR_SHEET
        val mixed = sheet.with(style.list, ListForm.BY_DAY).with(style.nameForm, NameForm.CHIP).with(style.eventOpacity, 100)
        val plan = mixed.plan(358, 200)
        assertTrue("23" in plan.texts)
        assertTrue("Anna születésnapja" in plan.texts || "Anna" in plan.texts)
        val name = plan.zones.single { it.element == Elements.NAME_DAY }.bounds
        assertTrue(plan.items.filterIsInstance<Fill>().any { it.bounds == name && it.color == Palettes.RED.tones(false).accent })
    }

    @Test fun everyElementCanBeSelectedWhereItIsDrawn() {
        listOf(sheet, agenda, floating).forEach { settings ->
            val plan = settings.plan(358, 170)
            assertEquals(setOf(Elements.BACKGROUND, Elements.DATE, Elements.NAME_DAY, Elements.BIRTHDAYS, Elements.EVENTS),
                plan.zones.map { it.element }.toSet())
            plan.zones.drop(1).forEach {
                val b = it.bounds
                assertEquals(it.element, plan.elementAt((b.left + b.right) / 2, (b.top + b.bottom) / 2))
            }
        }
    }

    @Test fun missingPermissionsAndEmptyListsAreExplained() {
        val none = Feed.Ready(emptyList())
        assertTrue(Message.CONTACTS_MISSING.name in sheet.plan(358, 170, Samples.data(birthdayFeed = Feed.PermissionMissing)).texts)
        assertTrue(Message.NOTHING_UPCOMING.name in sheet.plan(358, 170, Samples.data(none, none)).texts)
        // One empty list is no news while the other has something to say.
        val texts = sheet.plan(358, 170, Samples.data(birthdayFeed = none)).texts
        assertTrue("Karácsonyi vásár" in texts && texts.none { it == Message.NO_BIRTHDAYS.name })
        assertTrue(Message.NO_NAME_DAY.name in sheet.plan(358, 170, Samples.data(name = "")).texts)
    }

    @Test fun timesAreAbbreviatedBeforeTitlesAreCut() {
        assertTrue("ma 17:30" in sheet.plan(420, 170).texts)
        val narrow = sheet.plan(340, 170).texts
        assertTrue("17:30" in narrow && "Sze 18:00" in narrow)
    }

    @Test fun lowWidgetsAlwaysShowTheNextThingToCome() {
        listOf(sheet, agenda, floating).forEach { settings -> for (height in 72..150) for (width in listOf(300, 358)) {
            val texts = settings.plan(width, height).texts
            assertTrue("${settings.styleId} $width×$height $texts", texts.any { it.startsWith("Karácsonyi") || it.startsWith("Anna") })
        } }
    }

    @Test fun hiddenElementsLeaveNoTraceAndAreNotQueried() {
        val style = ModularStyle.CALENDAR_SHEET
        val settings = sheet.with(style.dateOn, false).with(style.birthdaysOn, false)
        val plan = settings.plan(358, 170)
        assertFalse("23" in plan.texts)
        assertFalse("Anna" in plan.texts)
        assertEquals(listOf(NameDaySource, EventSource), style.sources(settings.resolve()))
    }

    /** Any combination of settings must stay inside any widget size, without overlapping texts. */
    @Test fun randomCombinationsNeverOverlapOrLeaveTheWidget() {
        val random = Random(42)
        val long = Samples.data(Feed.Ready(Samples.birthdays.map { it.copy(title = "Nagyon Hosszú Nevű Ismerős Kázmér") }),
            Feed.Ready(Samples.events.map { it.copy(title = "Rendkívül hosszú című esemény a naptárban") }), "Ádám, Éva, Nikolasz, Kristóf")
        repeat(20_000) { round ->
            var settings = WidgetSettings(listOf(sheet, agenda, floating)[round % 3].styleId)
            val style = settings.style
            repeat(random.nextInt(8)) { settings = randomize(settings, style.elements.flatMap { it.settings + listOfNotNull(it.toggle) }.random(random), random) }
            // Large margins are the user's own choice and may push everything out.
            val width = random.nextInt(40, 420)
            val height = random.nextInt(40, 420)
            val plan = settings.plan(width, height, if (round % 2 == 0) long else Samples.data())
            plan.items.forEach {
                val b = it.bounds
                assertTrue("$settings $width×$height $it", b.left >= 0 && b.top >= 0 && b.right <= width && b.bottom <= height)
            }
            val labels = plan.labels
            for (i in labels.indices) for (j in i + 1 until labels.size) {
                val a = labels[i].bounds
                val b = labels[j].bounds
                val x = minOf(a.right, b.right) - maxOf(a.left, b.left)
                val y = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
                // The line box of large digits reaches into the unused space of its neighbours.
                val slack = if (labels[i].text == "23" || labels[j].text == "23") maxOf(a.height, b.height) * .1f + 1 else 1f
                assertFalse("$settings $width×$height\n${labels[i]}\n${labels[j]}", x > 1 && y > slack)
            }
        }
    }

    private fun randomize(settings: WidgetSettings, setting: Setting, random: Random): WidgetSettings = when (setting) {
        is ToggleOption -> settings.with(setting, random.nextBoolean())
        is NumberOption -> settings.with(setting, random.nextInt(setting.min, minOf(setting.max, if (setting.unit == NumberUnit.DP) 24 else 200) + 1))
        is ChoiceOption<*> -> choose(settings, setting, random)
        is FontOption -> settings.with(setting, WidgetFont.entries.random(random))
        is PaletteOption -> settings.with(setting, setting.palettes.random(random))
        is TextOption -> if (setting.id == "date.pattern") settings else settings.with(setting, "»")
        is ColorOption, is OrderOption -> settings
    }
    private fun <T : Any> choose(settings: WidgetSettings, option: ChoiceOption<T>, random: Random) =
        settings.with(option, option.choices.random(random).value)
}
