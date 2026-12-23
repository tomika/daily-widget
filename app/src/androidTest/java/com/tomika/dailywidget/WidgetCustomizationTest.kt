package com.tomika.dailywidget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Parcel
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class WidgetCustomizationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun context(language: String, dark: Boolean): Context =
        instrumentation.targetContext.createConfigurationContext(
            Configuration(instrumentation.targetContext.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(language))
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            })
    private fun config() = WidgetConfig(SectionType.entries.associateWith { true }, SectionType.entries,
        16, 0, Color.BLUE, Color.WHITE, 7, 7, darkBackgroundColor = Color.BLACK,
        appearances = SectionType.entries.associateWith { SectionAppearance(color = Color.BLUE, darkColor = Color.YELLOW) })

    private fun parcel(views: RemoteViews): RemoteViews {
        val parcel = Parcel.obtain()
        try {
            views.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            return RemoteViews.CREATOR.createFromParcel(parcel)
        } finally { parcel.recycle() }
    }

    @Test fun autoPaletteFollowsHostConfigurationAfterParceling() {
        val config = config()
        val views = parcel(WidgetUpdater.createViews(context("en", false), config,
            SectionType.entries.associateWith { it.name }, 480, 80))
        instrumentation.runOnMainSync {
            listOf(false, true).forEach { dark ->
                val host = context("en", dark)
                val root = views.apply(host, null)
                val active = root.findViewById<LinearLayout>(if (dark) R.id.widget_dark else R.id.widget_light)
                val inactive = root.findViewById<LinearLayout>(if (dark) R.id.widget_light else R.id.widget_dark)
                assertEquals(View.VISIBLE, active.visibility)
                assertEquals(View.GONE, inactive.visibility)
                assertEquals(if (dark) Color.BLACK else Color.WHITE, (active.background as ColorDrawable).color)
                val row = active.getChildAt(0) as LinearLayout
                assertEquals(3, row.childCount)
                val text = (row.getChildAt(0) as TextView).text as Spanned
                assertEquals(if (dark) Color.YELLOW else Color.BLUE,
                    text.getSpans(0, 4, ForegroundColorSpan::class.java).single().foregroundColor)
            }
        }
    }

    @Test fun forcedPaletteIgnoresHostThemeAndMarginsSurviveParceling() {
        instrumentation.runOnMainSync {
            listOf(WidgetTheme.LIGHT, WidgetTheme.DARK).forEach { theme ->
                val config = config().copy(theme = theme, marginLeftDp = 3, marginTopDp = 7,
                    marginRightDp = 11, marginBottomDp = 13, layoutMode = LayoutMode.GRID, columns = 2)
                val host = context("en", theme == WidgetTheme.LIGHT)
                val root = parcel(WidgetUpdater.createViews(host, config,
                    SectionType.entries.associateWith { it.name }, 240, 160)).apply(host, null)
                val active = root.findViewById<LinearLayout>(R.id.widget_light)
                assertEquals(View.VISIBLE, active.visibility)
                assertEquals(if (theme == WidgetTheme.DARK) Color.BLACK else Color.WHITE,
                    (active.background as ColorDrawable).color)
                fun px(dp: Int) = kotlin.math.round(dp * host.resources.displayMetrics.density).toInt()
                assertEquals(px(3), active.paddingLeft)
                assertEquals(px(7), active.paddingTop)
                assertEquals(px(11), active.paddingRight)
                assertEquals(px(13), active.paddingBottom)
                assertEquals(2, active.childCount)
                assertEquals(2, (active.getChildAt(0) as LinearLayout).childCount)
            }
        }
    }

    @Test fun gridKeepsRequestedEmptyColumnsVisible() {
        val host = context("en", false)
        val config = config().copy(layoutMode = LayoutMode.GRID, columns = 4,
            visibility = SectionType.entries.associateWith { it != SectionType.NAME_DAY })
        instrumentation.runOnMainSync {
            val root = parcel(WidgetUpdater.createViews(host, config,
                SectionType.entries.associateWith { it.name }, 480, 160)).apply(host, null)
            val row = root.findViewById<LinearLayout>(R.id.widget_light).getChildAt(0) as LinearLayout
            assertEquals(4, row.childCount)
        }
    }

    @Test fun dateAndNameDayShareALineWhenTheyFitAndStayCloseWhenTheyWrap() {
        val host = context("en", false)
        val config = config().copy(appearances = emptyMap(), sectionGapDp = 32,
            visibility = SectionType.entries.associateWith { it == SectionType.DATE || it == SectionType.NAME_DAY })
        val content = mapOf(SectionType.DATE to "2026-09-13", SectionType.NAME_DAY to "Kornél")
        instrumentation.runOnMainSync {
            for (width in listOf(480, 110)) {
                val root = parcel(WidgetUpdater.createViews(host, config, content, width, 240)).apply(host, null)
                val density = host.resources.displayMetrics.density
                root.measure(View.MeasureSpec.makeMeasureSpec((width * density).toInt(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec((240 * density).toInt(), View.MeasureSpec.EXACTLY))
                root.layout(0, 0, root.measuredWidth, root.measuredHeight)
                val text = root.findViewById<LinearLayout>(R.id.widget_light).getChildAt(0).findViewById<TextView>(R.id.widget_text)
                val spans = text.text as Spanned
                assertEquals(if (width == 480) "2026-09-13  Kornél" else "2026-09-13\nKornél", spans.toString())
                assertEquals(1, spans.getSpans(0, 10, android.text.style.StyleSpan::class.java).single().style)
                assertEquals(2, spans.getSpans(spans.length - 6, spans.length, android.text.style.StyleSpan::class.java).single().style)
                if (width == 110) {
                    val nameLine = text.layout.getLineForOffset(spans.length - 6)
                    val distance = text.layout.getLineBaseline(nameLine) - text.layout.getLineBaseline(nameLine - 1)
                    assertTrue(distance < 16 * density * host.resources.configuration.fontScale * 1.6f)
                }
            }
        }
    }

    @Test fun freshPreferencesUseNewDefaultsAndExplicitStylesStillRoundTrip() {
        val context = instrumentation.context
        context.getSharedPreferences("daily_widget_config", 0).edit().clear().commit()
        val fresh = WidgetConfigStore.load(context)
        SectionType.entries.forEach { assertEquals(it.defaultAppearance(), fresh.appearance(it)) }
        assertTrue(fresh.sectionTexts.isEmpty())
        val custom = fresh.copy(appearances = fresh.appearances + (SectionType.DATE to SectionAppearance(style = 0)),
            birthdayDateStyle = BirthdayDateStyle.RELATIVE,
            sectionTexts = mapOf(SectionType.DATE to SectionText("Custom: ", "!")))
        WidgetConfigStore.save(context, custom)
        assertEquals(custom, WidgetConfigStore.load(context))
    }

    @Test fun prefixesDatesAndImportErrorsUseSelectedLanguage() {
        val date = LocalDate.of(2024, 2, 29)
        val config = config()
        val en = context("en", false)
        val hu = context("hu", false)
        assertEquals("February 29, 2024", WidgetDataProvider.sectionLines(en, config, SectionType.DATE, date).single())
        assertEquals("2024. február 29.", WidgetDataProvider.sectionLines(hu, config, SectionType.DATE, date).single())
        SectionType.entries.forEach { section ->
            assertEquals("sample", WidgetFormatting.decorate(en, config, section, "sample"))
            assertEquals("sample", WidgetFormatting.decorate(hu, config, section, "sample"))
        }
        val custom = config.copy(datePattern = "yyyy-MM-dd",
            sectionTexts = mapOf(SectionType.DATE to SectionText("", " !")))
        assertEquals("2024-02-29 !", WidgetDataProvider.sectionLines(hu, custom, SectionType.DATE, date).single())
        assertEquals("2024-02-29 !", WidgetDataProvider.sectionLines(en, custom, SectionType.DATE, date).single())
        val decorated = config.copy(sectionTexts = mapOf(SectionType.EVENTS to SectionText("[ ", " ]")))
        assertEquals("[ A\nB ]", WidgetFormatting.decorate(en, decorated, SectionType.EVENTS, "A\nB"))
        val error = runCatching { NameDayStore.importFile("wrong") }.exceptionOrNull() as NameDayImportException
        assertEquals("Invalid line 1. Expected: MM-DD=Name1, Name2", error.displayMessage(en))
        assertEquals("Hibás 1. sor. Várt formátum: MM-DD=Név1, Név2", error.displayMessage(hu))
    }

    @Test fun birthdayDatesCanUseLocalizedRelativeLabels() {
        val now = LocalDate.of(2026, 9, 15)
        val en = context("en", false)
        val hu = context("hu", false)
        assertEquals("Sep 16", WidgetDataProvider.birthdayDateLabel(en, now, now.plusDays(1),
            BirthdayDateStyle.DATE))
        assertEquals("tomorrow", WidgetDataProvider.birthdayDateLabel(en, now, now.plusDays(1),
            BirthdayDateStyle.RELATIVE))
        assertEquals("holnapután", WidgetDataProvider.birthdayDateLabel(hu, now, now.plusDays(2),
            BirthdayDateStyle.RELATIVE))
        assertEquals("next Tuesday", WidgetDataProvider.birthdayDateLabel(en, now, now.plusWeeks(1),
            BirthdayDateStyle.RELATIVE))
        assertEquals("jövő hét kedden", WidgetDataProvider.birthdayDateLabel(hu, now, now.plusWeeks(1),
            BirthdayDateStyle.RELATIVE))
    }
}
