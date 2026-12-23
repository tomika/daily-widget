package com.tomika.dailywidget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AnimatedStateListDrawable
import android.graphics.drawable.AnimatedVectorDrawable
import android.os.Parcel
import android.provider.CalendarContract
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.TypefaceSpan
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import com.tomika.dailywidget.style.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

class WidgetRenderingTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun context(language: String, dark: Boolean = false, fontScale: Float = 1f): Context =
        instrumentation.targetContext.createConfigurationContext(
            Configuration(instrumentation.targetContext.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(language))
                this.fontScale = fontScale
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            })

    private fun size(views: RemoteViews): Int = parcel(views) { it.dataSize() }
    private fun parceled(views: RemoteViews): RemoteViews = parcel(views) {
        it.setDataPosition(0)
        RemoteViews.CREATOR.createFromParcel(it)
    }
    private fun <T> parcel(views: RemoteViews, use: (Parcel) -> T): T {
        val parcel = Parcel.obtain()
        try {
            views.writeToParcel(parcel, 0)
            return use(parcel)
        } finally { parcel.recycle() }
    }
    private fun texts(view: View): List<TextView> = when (view) {
        is TextView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }
    private fun sample(context: Context, settings: WidgetSettings = WidgetSettings("sheet")) =
        WidgetDataLoader.sample(context, settings, NameDayProvider.defaultNames)

    /** Lays the parceled widget out the way a launcher does and returns its root. */
    private fun host(context: Context, settings: WidgetSettings, width: Int, height: Int): View {
        val density = context.resources.displayMetrics.density
        val views = parceled(WidgetUpdater.createViews(context, settings, sample(context), width.toFloat(), height.toFloat()))
        val root = views.apply(context, FrameLayout(context))
        root.measure(View.MeasureSpec.makeMeasureSpec((width * density).roundToInt(), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec((height * density).roundToInt(), View.MeasureSpec.EXACTLY))
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)
        return root
    }

    @Test fun everyStyleFitsItsTextsAtEverySize() {
        val sizes = listOf(340 to 168, 340 to 258, 340 to 78, 164 to 168, 76 to 78)
        instrumentation.runOnMainSync {
            for (language in listOf("hu", "en")) for (dark in listOf(false, true)) for (fontScale in listOf(1f, 1.3f)) {
                val context = context(language, dark, fontScale)
                val density = context.resources.displayMetrics.density
                val gap = (12 * density).roundToInt()
                val sheet = Bitmap.createBitmap(((sizes.sumOf { it.first } + 72) * density).toInt(),
                    ((258 * WidgetStyles.all.size + 60) * density).toInt(), Bitmap.Config.ARGB_8888)
                val canvas = Canvas(sheet).apply { drawColor(0xFF6A4577.toInt()) }
                WidgetStyles.all.forEachIndexed { row, style ->
                    var x = gap
                    sizes.forEach { (width, height) ->
                        val root = host(context, WidgetSettings(style.id), width, height)
                        texts(root).filter { it.isShown || it.visibility == View.VISIBLE }.filter { it.layout != null && it.width > 0 }.forEach {
                            val space = it.height - it.paddingTop - it.paddingBottom
                            val needed = it.layout.getLineTop(minOf(it.lineCount, it.maxLines))
                            // The line box of the large digits may overhang; its edges are empty.
                            if (it.text.toString().toIntOrNull() == null) assertTrue("$language ${style.id} $width×$height “${it.text}” needs $needed of $space",
                                needed <= space + 2 * density)
                        }
                        // Texts chosen because they fit must not be cut by a rounding difference.
                        if (style.id == "agenda" && width == 340) texts(root).filter { it.layout != null }.take(1).forEach {
                            assertEquals("$language “${it.text}”", 0, it.layout.getEllipsisCount(0))
                        }
                        canvas.save()
                        canvas.translate(x.toFloat(), (gap + row * (258 * density + gap)))
                        root.draw(canvas)
                        canvas.restore()
                        x += root.width + gap
                    }
                }
                val name = "widgets-$language${if (dark) "-dark" else ""}${if (fontScale > 1) "-large" else ""}.png"
                File(requireNotNull(instrumentation.targetContext.getExternalFilesDir(null)), name).outputStream().use {
                    sheet.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                sheet.recycle()
            }
        }
    }

    @Test fun automaticPaletteFollowsTheHostAndForcedOnesDoNot() {
        val style = ModularStyle.CALENDAR_SHEET
        val auto = WidgetSettings(style.id)
        instrumentation.runOnMainSync {
            for (dark in listOf(false, true)) {
                val views = parceled(WidgetUpdater.createViews(context("en", !dark), auto, sample(context("en")), 340f, 168f))
                val root = views.apply(context("en", dark), null)
                assertEquals(if (dark) View.GONE else View.VISIBLE, root.findViewById<View>(R.id.widget_light).visibility)
                assertEquals(if (dark) View.VISIBLE else View.GONE, root.findViewById<View>(R.id.widget_dark).visibility)

                val theme = if (dark) WidgetTheme.DARK else WidgetTheme.LIGHT
                val fixed = parceled(WidgetUpdater.createViews(context("en", !dark), auto.with(SharedOptions.theme, theme),
                    sample(context("en")), 340f, 168f)).apply(context("en", !dark), null)
                val name = texts(fixed).last().text as Spanned
                assertEquals(auto.resolve().color(style.lists.events.color, dark),
                    name.getSpans(0, 1, ForegroundColorSpan::class.java).single().foregroundColor)
            }
        }
    }

    @Test fun typographySurvivesParceling() {
        val style = ClassicStyle
        val settings = WidgetSettings(style.id).with(style.name.type.font, WidgetFont.SERIF).with(style.name.type.size, 28)
            .withColor(style.name.type.color, false, 0xFF0000FF.toInt()).with(style.birthdays.on, false).with(style.events.on, false)
            .with(SharedOptions.theme, WidgetTheme.LIGHT)
        instrumentation.runOnMainSync {
            val context = context("hu")
            val pair = texts(host(context, settings, 340, 200)).single().text as Spanned
            fun <T> last(type: Class<T>) = pair.getSpans(pair.length - 1, pair.length, type).single()
            assertEquals("serif", last(TypefaceSpan::class.java).family)
            assertEquals(0xFF0000FF.toInt(), last(ForegroundColorSpan::class.java).foregroundColor)
            assertEquals((28 * context.resources.displayMetrics.density).roundToInt(), last(AbsoluteSizeSpan::class.java).size)
        }
    }

    private fun targets(view: View): List<View> = when {
        view.id == R.id.widget_tap_target -> listOf(view)
        view is ViewGroup -> (0 until view.childCount).flatMap { targets(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun clickable(view: View): List<View> = listOf(view).filter { it.isClickable } +
        if (view is ViewGroup) (0 until view.childCount).flatMap { clickable(view.getChildAt(it)) } else emptyList()

    /** The place of each line is calculated, because a RemoteViews layout cannot be asked for it. */
    @Test fun classicTouchAreasMatchTheRealLines() {
        val style = ClassicStyle
        val items = listOf("Nagyon hosszú című esemény, amely biztosan több sorba törik", "Rövid", "Karácsonyi vásár a főtéren", "Vége")
            .mapIndexed { index, title -> Upcoming(UpcomingKind.EVENT, LocalDate.now().plusDays(index.toLong()), title, id = "$index") }
        val data = WidgetData(LocalDate.now(), mapOf(EventSource.key to Feed.Ready(items)))
        val settings = listOf(style.date, style.name, style.birthdays).fold(WidgetSettings(style.id)) { all, it -> all.with(it.on, false) }
            .with(SharedOptions.theme, WidgetTheme.LIGHT).with(SharedOptions.dismissUpcoming, DismissMode.ASK)
        instrumentation.runOnMainSync {
            for (width in listOf(90, 130, 180, 260, 400)) for (scale in listOf(1f, 1.3f)) {
                val context = context("hu", fontScale = scale)
                val density = context.resources.displayMetrics.density
                val root = parceled(WidgetUpdater.createViews(context, settings, data, width.toFloat(), 500f)).apply(context, FrameLayout(context))
                root.measure(View.MeasureSpec.makeMeasureSpec((width * density).roundToInt(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec((500 * density).roundToInt(), View.MeasureSpec.EXACTLY))
                root.layout(0, 0, root.measuredWidth, root.measuredHeight)
                val text = texts(root).single()
                val taps = targets(root)
                assertEquals(items.size, taps.size)
                items.zip(taps).forEach { (item, tap) ->
                    val middle = (tap.parent as View).paddingTop + tap.height / 2 - text.paddingTop
                    val layout = text.layout
                    val at = layout.getLineStart(layout.getLineForVertical(middle))
                    val start = text.text.indexOf(item.title)
                    assertTrue("$width “${item.title}”", at in start - 12..start + item.title.length)
                    assertEquals(context.getString(R.string.dismiss_description, item.title), tap.contentDescription)
                }
            }
        }
    }

    @Test fun theSettingsDecideWhichItemsReactToTouch() {
        val today = LocalDate.now()
        val data = WidgetData(today, mapOf(BirthdaySource.key to Feed.Ready(listOf(
            Upcoming(UpcomingKind.BIRTHDAY, today.minusDays(1), "Past", past = true, id = "a"),
            Upcoming(UpcomingKind.BIRTHDAY, today.plusDays(1), "Next", id = "b", origin = Origin.Contact("key"))))))
        val context = context("en")
        val base = WidgetSettings("agenda").with(SharedOptions.theme, WidgetTheme.LIGHT)
        fun reacting(settings: WidgetSettings) = targets(parceled(WidgetUpdater.createViews(context, settings, data, 340f, 260f))
            .apply(context, null)).map { it.contentDescription.toString() }
        instrumentation.runOnMainSync {
            val calendar = "Open the calendar"
            assertEquals(listOf(calendar, "Dismiss: Past’s birthday", "Open: Next"), reacting(base))
            assertEquals(listOf(calendar, "Open: Next"), reacting(base.with(SharedOptions.dismissPast, DismissMode.NEVER)))
            assertEquals(listOf(calendar, "Dismiss: Past’s birthday", "Dismiss: Next’s birthday"),
                reacting(base.with(SharedOptions.dismissUpcoming, DismissMode.DIRECT)))
            assertEquals(listOf("Open the settings", "Dismiss: Past’s birthday", calendar), reacting(
                base.with(SharedOptions.tapDate.mode, TapMode.SETTINGS).with(SharedOptions.tapBirthday.mode, TapMode.CALENDAR)))
            val silent = base.with(SharedOptions.tapDate.mode, TapMode.NOTHING).with(SharedOptions.tapBirthday.mode, TapMode.NOTHING)
            assertEquals(listOf("Dismiss: Past’s birthday"), reacting(silent))
            // Parts without an action may not pass their touch on to the background.
            fun blocked(settings: WidgetSettings) = clickable(parceled(WidgetUpdater.createViews(context, settings, data, 340f, 260f))
                .apply(context, null)).count { it.id == View.NO_ID }
            assertEquals(0, blocked(silent))
            assertEquals(2, blocked(silent.with(SharedOptions.tapBackground.mode, TapMode.SETTINGS)))
        }
        val values = base.with(SharedOptions.dismissUpcoming, DismissMode.DIRECT).resolve()
        fun intent(id: String, past: Boolean) = requireNotNull(Dismissal.action(context, values, today,
            Upcoming(UpcomingKind.EVENT, today, "X", past = past, id = id))?.intent)
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            assertTrue(intent("event:1@2", true).isActivity)
            assertTrue(intent("event:1@2", false).isBroadcast)
        }
        assertNotEquals(intent("event:1@2", false), intent("event:1@3", false))
    }

    @Test fun contentOpensInTheCalendarAndTheContacts() {
        val context = context("en")
        val today = LocalDate.now()
        val open = WidgetSettings("sheet").resolve()
        fun event(begin: Long) = Upcoming(UpcomingKind.EVENT, today, "X", id = "event:7@$begin", origin = Origin.Event(7, begin, begin + 5))
        val intent = requireNotNull(Opening.intent(event(10)))
        assertEquals("content://com.android.calendar/events/7", intent.dataString)
        assertEquals(10L, intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0))
        assertEquals("content://com.android.contacts/contacts/lookup/key",
            Opening.intent(Upcoming(UpcomingKind.BIRTHDAY, today, "X", origin = Origin.Contact("key")))?.dataString)
        assertNull(Opening.intent(Upcoming(UpcomingKind.NAME_DAY, today, "X", id = "name")))
        // Two occurrences of a repeated event must not share their pending intent.
        assertNotEquals(Opening.action(context, open, event(10))?.intent, Opening.action(context, open, event(20))?.intent)
        WidgetPart.entries.forEach { assertEquals(it == WidgetPart.DATE, Opening.part(context, open, today, it) != null) }
        assertNull(Opening.background(context, open, today))
        listOf(TapMode.CALENDAR, TapMode.SETTINGS).forEach {
            assertNotNull(Opening.background(context, WidgetSettings("sheet").with(SharedOptions.tapBackground.mode, it).resolve(), today)?.intent)
        }
    }

    @Test fun anyInstalledAppCanBeStarted() {
        val context = context("en")
        val app = InstalledApps.all(context).first()
        val tap = SharedOptions.tapWeather
        val chosen = WidgetSettings("sheet").with(tap.mode, TapMode.APP)
        fun action(name: String) = Opening.part(context, chosen.with(tap.app, name).resolve(), LocalDate.now(), WidgetPart.WEATHER)
        assertEquals("Open: ${app.label}", action(app.component.flattenToString())?.label)
        // Nothing was picked yet, or the app is gone.
        assertNull(action(""))
        assertNull(action("no.such.app/.Main"))
    }

    @Test fun theWeatherOpensAWebsite() {
        val context = context("en")
        val tap = SharedOptions.tapWeather
        fun action(address: String) = Opening.part(context, WidgetSettings("sheet").with(tap.mode, TapMode.WEB).with(tap.web, address).resolve(),
            LocalDate.now(), WidgetPart.WEATHER)
        assertEquals("Open: idokep.hu", action("www.idokep.hu/idojaras/Szeged")?.label)
        assertNull(action(""))
    }

    @Test fun everyStyleDrawsTheWeather() {
        val sizes = listOf(340 to 168, 340 to 258, 340 to 78, 164 to 168)
        instrumentation.runOnMainSync {
            for (form in listOf(WeatherForm.TODAY, WeatherForm.DAYS)) {
                val context = context("hu", form == WeatherForm.DAYS)
                val density = context.resources.displayMetrics.density
                val sheet = Bitmap.createBitmap(((sizes.sumOf { it.first } + 60) * density).toInt(),
                    ((270 * WidgetStyles.all.size + 12) * density).toInt(), Bitmap.Config.ARGB_8888)
                val canvas = Canvas(sheet).apply { drawColor(0xFF6A4577.toInt()) }
                WidgetStyles.all.forEachIndexed { row, style ->
                    val element = style.elements.first { it.id == Elements.WEATHER }
                    @Suppress("UNCHECKED_CAST")
                    val option = element.settings.first { it.id == "weather.form" } as ChoiceOption<WeatherForm>
                    val settings = WidgetSettings(style.id).with(requireNotNull(element.toggle), true).with(option, form)
                    var x = 12
                    sizes.forEach { (width, height) ->
                        canvas.save()
                        canvas.translate(x * density, (12 + row * 270) * density)
                        host(context, settings, width, height).draw(canvas)
                        canvas.restore()
                        x += width + 12
                    }
                }
                File(requireNotNull(instrumentation.targetContext.getExternalFilesDir(null)), "weather-$form.png").outputStream().use {
                    sheet.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                sheet.recycle()
            }
        }
    }

    /** The launcher runs the animation, so nothing but the drawable may be needed for it. */
    @Test fun theBranchAnimatesWhenItIsReleased() {
        instrumentation.runOnMainSync {
            BranchLook.entries.forEach { look ->
                val settings = WidgetSettings(NatureStyle.id).with(NatureStyle.branchLook, look).with(SharedOptions.theme, WidgetTheme.LIGHT)
                val view = host(context("en"), settings, 340, 168).findViewById<ImageView>(R.id.widget_picture_image)
                assertTrue(view.isClickable)
                assertFalse(view.contentDescription.isNullOrBlank())
                val states = view.drawable as AnimatedStateListDrawable
                view.isPressed = true
                assertFalse(states.current is AnimatedVectorDrawable)
                view.isPressed = false
                assertTrue(look.name, states.current is AnimatedVectorDrawable)
            }
        }
    }

    /** Android 12+ receives up to six sizes in one update, which shares a binder buffer of 1 MB. */
    @Test fun updatesStayFarBelowTheBinderLimit() {
        val context = context("hu")
        WidgetStyles.all.forEach { style ->
            val today = LocalDate.now()
            val items = List(30) { Upcoming(UpcomingKind.EVENT, today.plusDays(it.toLong()), "Karácsonyi vásár a főtéren $it", id = "event:$it@1") }
            val settings = WidgetSettings(style.id).with(SharedOptions.dismissUpcoming, DismissMode.ASK)
            val bytes = size(WidgetUpdater.createViews(context, settings, WidgetData(today, mapOf(EventSource.key to Feed.Ready(items))), 400f, 400f))
            assertTrue("${style.id}: $bytes bytes", bytes * 6 < 400_000)
        }
    }
}
