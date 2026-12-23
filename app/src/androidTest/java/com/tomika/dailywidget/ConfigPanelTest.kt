package com.tomika.dailywidget

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.tabs.TabLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ConfigPanelTest {
    @Test fun rendersAppearanceAndCalendarPanels() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.targetContext, WidgetConfigActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as WidgetConfigActivity
        try {
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                val root = activity.window.decorView
                fun descendants(view: View): List<View> = listOf(view) +
                    if (view is ViewGroup) (0 until view.childCount).flatMap { descendants(view.getChildAt(it)) } else emptyList()
                fun snapshot(name: String) {
                    val width = activity.resources.displayMetrics.widthPixels
                    val height = activity.resources.displayMetrics.heightPixels
                    root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                    root.layout(0, 0, width, height)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    root.draw(Canvas(bitmap))
                    File(requireNotNull(activity.getExternalFilesDir(null)), name).outputStream().use {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    bitmap.recycle()
                }
                assertEquals(4, descendants(root).filterIsInstance<RecyclerView>().single().adapter!!.itemCount)
                snapshot("appearance.png")
                assertEquals((240 * activity.resources.displayMetrics.density).toInt(),
                    root.findViewById<View>(R.id.widget_container).width)
                val previewControls = descendants(root).filterIsInstance<android.widget.SeekBar>()
                    .filter { it.contentDescription == activity.getString(R.string.preview_width) ||
                        it.contentDescription == activity.getString(R.string.preview_height) }
                assertEquals(2, previewControls.size)
                val editors = descendants(root).filterIsInstance<RecyclerView>().single()
                assertEquals(4, editors.childCount)
                assertTrue(editors.height >= editors.getChildAt(3).bottom)
                for (section in SectionType.entries) {
                    val label = activity.getString(R.string.show_section, section.label(activity))
                    assertTrue(descendants(editors).any { it.contentDescription == label })
                }
                assertTrue(descendants(editors).filterIsInstance<android.widget.TextView>().any {
                    it.text.contains(activity.getString(R.string.birthday_date_style_date))
                })
                assertTrue(descendants(root).filterIsInstance<android.widget.SeekBar>()
                    .none { it.contentDescription == activity.getString(R.string.columns) })
                val layoutMode = descendants(root).filterIsInstance<android.widget.Spinner>()
                    .single { it.contentDescription == activity.getString(R.string.layout_mode) }
                layoutMode.onItemSelectedListener!!.onItemSelected(layoutMode, null, LayoutMode.GRID.ordinal,
                    LayoutMode.GRID.ordinal.toLong())
                assertTrue(descendants(root).filterIsInstance<android.widget.SeekBar>()
                    .any { it.contentDescription == activity.getString(R.string.columns) })
                snapshot("appearance-grid.png")
                // All cards remain reachable even when their widget content is hidden.
                val toggle = descendants(editors).filterIsInstance<com.google.android.material.switchmaterial.SwitchMaterial>().first()
                val checked = toggle.isChecked
                toggle.isChecked = !checked
                snapshot("appearance-toggle.png")
                assertEquals(4, editors.childCount)
                toggle.isChecked = checked
                snapshot("appearance-restored.png")
                assertTrue(descendants(root).filterIsInstance<android.widget.SeekBar>()
                    .any { it.contentDescription == activity.getString(R.string.margin_left) })
                var ancestor = editors.parent
                while (ancestor !is android.widget.ScrollView) ancestor = ancestor.parent
                val widget = root.findViewById<View>(R.id.widget_container)
                val before = IntArray(2).also(widget::getLocationOnScreen)
                (ancestor as android.widget.ScrollView).scrollTo(0, editors.bottom)
                val after = IntArray(2).also(widget::getLocationOnScreen)
                assertEquals(before[1], after[1])
                assertTrue(widget.getGlobalVisibleRect(android.graphics.Rect()))
                snapshot("appearance-sections.png")
                val tabs = descendants(root).filterIsInstance<TabLayout>().single()
                tabs.getTabAt(1)!!.select()
                assertTrue(descendants(root).any { it.contentDescription?.contains(activity.getString(R.string.edit)) == true })
                snapshot("calendar.png")
                tabs.getTabAt(2)!!.select()
                assertTrue(descendants(root).filterIsInstance<android.widget.SeekBar>()
                    .none { it.contentDescription == activity.getString(R.string.margin_left) })
                snapshot("settings.png")
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }
}
