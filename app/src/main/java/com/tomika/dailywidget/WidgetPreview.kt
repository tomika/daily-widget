package com.tomika.dailywidget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.tomika.dailywidget.style.Picture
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
    private val themed = settings.with(SharedOptions.theme, if (dark) WidgetTheme.DARK else WidgetTheme.LIGHT)
    private val plan by lazy { WidgetUpdater.plan(context, themed, data, widthDp.toFloat(), heightDp.toFloat(), dark) }

    init {
        // The inflater of an AppCompat activity would create views that do not accept RemoteViews calls.
        addView(WidgetUpdater.createViews(context, themed, data, widthDp.toFloat(), heightDp.toFloat()).apply(context.applicationContext, this).apply {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        })
        if (select != null) {
            addView(Selector(context, plan, selected, select))
        }
    }

    /** Shows how the pictures of an element react to touch on the home screen. */
    fun play(element: String) {
        val pictures = plan.items.filterIsInstance<Picture>().filter { it.touchLabel != 0 }
        pictures.zip(pictureViews(this)).forEach { (picture, view) ->
            if (plan.zones.any { it.element == element && picture.bounds.contains(it.bounds) }) view.post {
                view.isPressed = true
                view.post { view.isPressed = false }
            }
        }
    }

    private fun pictureViews(view: View): List<View> = when {
        view.id == R.id.widget_picture_image -> listOf(view)
        view is ViewGroup -> (0 until view.childCount).flatMap { pictureViews(view.getChildAt(it)) }
        else -> emptyList()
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
