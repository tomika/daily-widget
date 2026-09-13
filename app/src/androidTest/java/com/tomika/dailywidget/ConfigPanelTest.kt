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
                val tabs = descendants(root).filterIsInstance<TabLayout>().single()
                tabs.getTabAt(1)!!.select()
                assertTrue(descendants(root).any { it.contentDescription?.contains("Szerkesztés") == true })
                snapshot("calendar.png")
                tabs.getTabAt(2)!!.select()
                snapshot("settings.png")
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }
}
