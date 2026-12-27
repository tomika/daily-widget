package com.tomika.dailywidget

import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.PatternMatcher
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.switchmaterial.SwitchMaterial
import com.tomika.dailywidget.style.WidgetStyles
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

/** Walks through the configuration without saving, and leaves a screenshot of every screen. */
class ConfigPanelTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var activity: WidgetConfigActivity

    @Before fun open() {
        activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext, WidgetConfigActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as WidgetConfigActivity
        instrumentation.waitForIdleSync()
    }
    @After fun close() { instrumentation.runOnMainSync { activity.finish() } }

    private fun views(view: View = activity.window.decorView): List<View> = listOf(view) +
        if (view is ViewGroup) (0 until view.childCount).flatMap { views(view.getChildAt(it)) } else emptyList()
    private fun string(id: Int, vararg args: Any) = activity.getString(id, *args)
    private fun find(label: String) = views().filter { it.isClickable }.firstOrNull {
        it.contentDescription?.toString() == label || (it as? TextView)?.text?.toString() == label
    }
    private fun click(label: String) {
        instrumentation.runOnMainSync { assertTrue(label, requireNotNull(find(label)) { "Missing: $label" }.performClick()) }
        instrumentation.waitForIdleSync()
    }
    private fun expand(label: String) {
        instrumentation.runOnMainSync {
            val row = views().first { it.isClickable && it is ViewGroup && views(it).any { child -> (child as? TextView)?.text?.toString() == label } }
            row.performClick()
        }
        instrumentation.waitForIdleSync()
    }
    private fun snapshot(name: String) = instrumentation.runOnMainSync {
        val root = activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        File(requireNotNull(activity.getExternalFilesDir(null)), "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
    }

    @Test fun everyElementOfEveryStyleCanBeEditedOnTheCanvas() {
        WidgetStyles.all.forEach { style ->
            click(string(R.string.element_style))
            val state = listOf(R.string.style_original, R.string.style_modified).map { "${string(style.label)}, ${string(it)}" }
            click(state.first { find(it) != null })
            style.elements.forEach { element ->
                click(string(element.label))
                snapshot("canvas-${style.id}-${element.id}")
                instrumentation.runOnMainSync {
                    assertEquals(element.toggle != null, views().any { it is SwitchMaterial && it.contentDescription ==
                        string(R.string.show_section, string(element.label)) })
                }
            }
        }
    }

    @Test fun theGearOpensAllSettingsAndBackReturns() {
        click(string(R.string.all_settings))
        snapshot("settings")
        val style = WidgetStyles.byId("sheet")
        expand(string(R.string.element_style))
        val state = listOf(R.string.style_original, R.string.style_modified).map { "${string(style.label)}, ${string(it)}" }
        click(state.first { find(it) != null })
        style.elements.drop(1).forEach {
            expand(string(it.label))
            snapshot("settings-${it.id}")
        }
        expand(string(R.string.tap_title))
        snapshot("settings-tap")
        expand(string(R.string.dismiss_on_tap))
        snapshot("settings-dismiss")
        click(string(R.string.back))
        assertNotNull(find(string(R.string.all_settings)))
    }

    @Test fun thePrivacyPolicyOpensInTheBrowser() {
        val page = IntentFilter(Intent.ACTION_VIEW).apply {
            addDataScheme("https")
            addDataAuthority("tomika.github.io", null)
            addDataPath("/daily-widget/privacy.html", PatternMatcher.PATTERN_LITERAL)
        }
        // Blocks the start of the browser.
        val monitor = instrumentation.addMonitor(page, null, true)
        click(string(R.string.all_settings))
        instrumentation.runOnMainSync {
            val label = views().first { (it as? TextView)?.text?.toString() == string(R.string.privacy_policy) }
            label.requestRectangleOnScreen(Rect(0, 0, label.width, label.height), true)
        }
        snapshot("settings-privacy")
        expand(string(R.string.privacy_policy))
        assertEquals(1, monitor.hits)
        instrumentation.removeMonitor(monitor)
    }

    @Test fun nameDaysCanBeSearched() {
        click(string(R.string.all_settings))
        expand(string(R.string.name_days))
        snapshot("names")
        instrumentation.runOnMainSync {
            activity.findViewById<EditText>(R.id.name_day_search).setText("Viktória")
            assertTrue(views().filterIsInstance<TextView>().any { it !is EditText && it.text.contains("Viktória") })
        }
        instrumentation.waitForIdleSync()
        snapshot("names-search")
    }
}
