package com.tomika.dailywidget

import android.graphics.Color
import android.os.Parcel
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.TypefaceSpan
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetRenderingTest {
    @Test fun remoteViewsRetainSectionOrderAndIndividualStylesAfterParceling() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val config = WidgetConfig(
            visibility = SectionType.entries.associateWith { it != SectionType.EVENTS },
            sectionOrder = listOf(SectionType.NAME_DAY, SectionType.BIRTHDAYS, SectionType.DATE, SectionType.EVENTS),
            fontSizeSp = 16, fontStyle = 0, textColor = Color.BLACK,
            backgroundColor = Color.WHITE, birthdayDaysAhead = 7, eventDaysAhead = 7, layoutMode = LayoutMode.VERTICAL,
            appearances = mapOf(SectionType.NAME_DAY to SectionAppearance("serif", 28, 1, Color.BLUE),
                SectionType.DATE to SectionAppearance("monospace", 12, 2, Color.RED))
        )
        val views = WidgetUpdater.createViews(context, config, SectionType.entries.associateWith { it.name })
        val parcel = Parcel.obtain()
        views.writeToParcel(parcel, 0)
        parcel.setDataPosition(0)
        val restored = RemoteViews.CREATOR.createFromParcel(parcel)
        parcel.recycle()
        instrumentation.runOnMainSync {
            val root = restored.apply(context, null).findViewById<LinearLayout>(R.id.widget_light)
            assertEquals(2, root.childCount)
            val pair = root.getChildAt(0).findViewById<TextView>(R.id.widget_text).text as Spanned
            val first = pair.subSequence(0, 8) as Spanned
            val last = pair.subSequence(pair.length - 4, pair.length) as Spanned
            assertEquals("BIRTHDAYS", root.getChildAt(1).findViewById<TextView>(R.id.widget_text).text.toString())
            assertEquals("NAME_DAY", first.toString())
            assertEquals("DATE", last.toString())
            assertEquals(kotlin.math.round(28 * context.resources.configuration.fontScale).toInt(),
                first.getSpans(0, first.length, AbsoluteSizeSpan::class.java).single().size)
            assertEquals(Color.BLUE, first.getSpans(0, first.length, ForegroundColorSpan::class.java).single().foregroundColor)
            assertEquals("monospace", last.getSpans(0, last.length, TypefaceSpan::class.java).single().family)
            assertEquals(kotlin.math.round(12 * context.resources.configuration.fontScale).toInt(),
                last.getSpans(0, last.length, AbsoluteSizeSpan::class.java).single().size)
        }
    }

    @Test fun oldGlobalAppearanceMigratesAndSectionSettingsPersistIndependently() {
        // Use the test APK's preferences, never the user's application data.
        val context = InstrumentationRegistry.getInstrumentation().context
        val prefs = context.getSharedPreferences("daily_widget_config", 0)
        prefs.edit().clear().putInt("font_size", 22).putInt("font_style", 1)
            .putInt("text_color", Color.GREEN).commit()
        val migrated = WidgetConfigStore.load(context)
        SectionType.entries.forEach {
            assertEquals(SectionAppearance(sizeSp = 22, style = 1, color = Color.GREEN), migrated.appearance(it))
        }
        val modified = migrated.copy(appearances = migrated.appearances +
            (SectionType.DATE to SectionAppearance("serif", 30, 2, Color.BLUE)),
            sectionOrder = migrated.sectionOrder.reversed(),
            darkBackgroundColor = Color.DKGRAY, theme = WidgetTheme.DARK, layoutMode = LayoutMode.GRID,
            columns = 3, minPanelWidthDp = 123, marginLeftDp = 3, marginTopDp = 5,
            marginRightDp = 7, marginBottomDp = 9, sectionGapDp = 11,
            sectionTexts = mapOf(SectionType.DATE to SectionText("", "!"),
                SectionType.NAME_DAY to SectionText(null, "?"),
                SectionType.EVENTS to SectionText("[ ", " ]")), datePattern = "yyyy-MM-dd")
        WidgetConfigStore.save(context, modified)
        assertEquals(modified, WidgetConfigStore.load(context))
        NameDayStore.save(context, emptyMap())
        assertEquals(emptyMap<String, String>(), NameDayStore.load(context))
    }
}
