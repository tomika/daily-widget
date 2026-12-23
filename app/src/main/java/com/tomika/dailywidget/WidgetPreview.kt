package com.tomika.dailywidget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import com.tomika.dailywidget.style.SharedOptions
import com.tomika.dailywidget.style.WidgetData
import com.tomika.dailywidget.style.WidgetPlan
import com.tomika.dailywidget.style.WidgetSettings
import com.tomika.dailywidget.style.WidgetTheme

/** The real widget views at launcher size. With [select] its elements can be picked by touch. */
@SuppressLint("ViewConstructor")
internal class WidgetPreview(
    context: Context, settings: WidgetSettings, data: WidgetData, widthDp: Int, heightDp: Int, dark: Boolean,
    selected: String? = null, select: ((String) -> Unit)? = null
) : FrameLayout(context) {
    private val selectable = select != null

    init {
        val themed = settings.with(SharedOptions.theme, if (dark) WidgetTheme.DARK else WidgetTheme.LIGHT)
        // The inflater of an AppCompat activity would create views that do not accept RemoteViews calls.
        addView(WidgetUpdater.createViews(context, themed, data, widthDp.toFloat(), heightDp.toFloat()).apply(context.applicationContext, this).apply {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        })
        if (select != null) {
            val plan = WidgetUpdater.plan(context, themed, data, widthDp.toFloat(), heightDp.toFloat(), dark)
            addView(Selector(context, plan, selected, select))
        }
    }

    // The widget opens the settings when tapped, which makes no sense inside them: leave the touch to the parent.
    override fun onInterceptTouchEvent(event: MotionEvent) = !selectable

    @SuppressLint("ClickableViewAccessibility") // The tabs below the preview offer the same choices.
    private class Selector(context: Context, private val plan: WidgetPlan, private val selected: String?,
                           private val select: (String) -> Unit) : View(context) {
        private val density = resources.displayMetrics.density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        init { contentDescription = context.getString(R.string.preview_description) }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_UP) {
                plan.elementAt(event.x / density, event.y / density)?.let(select)
            }
            return true
        }

        override fun onDraw(canvas: Canvas) {
            plan.zones.filter { it.element == selected }.forEach { (_, zone) ->
                val area = RectF(zone.left * density, zone.top * density, zone.right * density, zone.bottom * density)
                area.inset(-3 * density, -2 * density)
                // Keep the outline visible for elements that touch the edge of the widget.
                val edge = 2 * density
                area.intersect(edge, edge, width - edge, height - edge)
                listOf(5f to Color.WHITE, 2.5f to 0xFF2446C8.toInt()).forEach { (stroke, color) ->
                    paint.strokeWidth = stroke * density
                    paint.color = color
                    canvas.drawRoundRect(area, 9 * density, 9 * density, paint)
                }
            }
        }
    }
}
