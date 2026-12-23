package com.tomika.dailywidget.style

import android.app.PendingIntent
import android.content.Context
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.widget.RemoteViews
import com.tomika.dailywidget.R
import kotlin.math.roundToInt

private fun TextLook.typefaceStyle() = (if (bold) Typeface.BOLD else 0) or (if (italic) Typeface.ITALIC else 0)

class PaintMeasurer(context: Context) : TextMeasurer {
    private val screenDensity = context.resources.displayMetrics.density
    private val fontScale = context.resources.configuration.fontScale
    private val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG)
    private fun prepare(look: TextLook) = paint.apply {
        typeface = Typeface.create(look.font.family, look.typefaceStyle())
        // Spans take whole pixels. Measured at ten times the size, because glyph advances may be rounded too.
        textSize = (look.sizeSp * fontScale * screenDensity).roundToInt() * 10f
    }
    override fun width(text: String, look: TextLook) = prepare(look).measureText(text) / 10 / screenDensity
    override fun lineHeight(look: TextLook) = prepare(look).fontMetrics.let { it.descent - it.ascent } / 10 / screenDensity
}

/** What happens when an item is tapped, and how screen readers call it. */
class TapAction(val intent: PendingIntent?, val label: String) {
    companion object {
        /** Takes the touch without doing anything. */
        val NONE = TapAction(null, "")
    }
}

/**
 * Draws a [WidgetPlan] with views that every launcher supports. Each item is a full-size view whose
 * padding puts its content in place, which works without the size setters added in Android 12.
 */
class PlanRenderer(private val context: Context) {
    private val density = context.resources.displayMetrics.density
    private val fontScale = context.resources.configuration.fontScale

    private fun px(dp: Float) = (dp * density).roundToInt().coerceAtLeast(0)

    fun into(parent: RemoteViews, container: Int, plan: WidgetPlan, part: (WidgetPart) -> TapAction? = { null }, action: (Upcoming) -> TapAction? = { null }) {
        parent.removeAllViews(container)
        plan.items.forEach { parent.addView(container, view(it, plan)) }
        val taps = plan.parts.map { part(it.part) to it.bounds } + plan.taps.map { (item, bounds) -> action(item) to bounds }
        taps.forEach { (tapped, bounds) ->
            if (tapped == null) return@forEach
            if (tapped.intent == null) parent.addView(container, RemoteViews(context.packageName, R.layout.widget_untappable).apply {
                place(R.id.widget_tap, bounds, plan)
            }) else parent.addView(container, RemoteViews(context.packageName, R.layout.widget_tap).apply {
                place(R.id.widget_tap, bounds, plan)
                setOnClickPendingIntent(R.id.widget_tap_target, tapped.intent)
                setContentDescription(R.id.widget_tap_target, tapped.label)
            })
        }
    }

    private fun RemoteViews.place(id: Int, bounds: Bounds, plan: WidgetPlan) =
        setViewPadding(id, px(bounds.left), px(bounds.top), px(plan.width - bounds.right), px(plan.height - bounds.bottom))

    private fun view(item: PlanItem, plan: WidgetPlan): RemoteViews {
        val (layout, id) = when (item) {
            is Fill -> R.layout.widget_fill to R.id.widget_fill
            is Icon -> R.layout.widget_icon to R.id.widget_icon
            is Picture -> if (item.touchLabel == 0) R.layout.widget_icon to R.id.widget_icon else R.layout.widget_picture to R.id.widget_picture
            is Label -> when {
                item.top -> R.layout.widget_paragraph
                item.shadow -> when (item.align) {
                    Align.START -> R.layout.widget_text_start_shadow
                    Align.CENTER -> R.layout.widget_text_center_shadow
                    Align.END -> R.layout.widget_text_end_shadow
                }
                else -> when (item.align) {
                    Align.START -> R.layout.widget_text_start
                    Align.CENTER -> R.layout.widget_text_center
                    Align.END -> R.layout.widget_text_end
                }
            } to R.id.widget_text
        }
        return RemoteViews(context.packageName, layout).apply {
            place(id, item.bounds, plan)
            when (item) {
                is Fill -> {
                    setImageViewResource(id, shape(item))
                    tint(id, item.color)
                }
                is Icon -> {
                    setImageViewResource(id, item.drawable)
                    tint(id, item.color)
                }
                is Picture -> if (item.touchLabel == 0) setImageViewResource(id, item.drawable) else {
                    setImageViewResource(R.id.widget_picture_image, item.drawable)
                    setContentDescription(R.id.widget_picture_image, context.getString(item.touchLabel))
                }
                is Label -> {
                    setTextViewText(id, spans(item.runs))
                    setInt(id, "setMaxLines", item.maxLines)
                }
            }
        }
    }

    /** Launchers before Android 12 cannot round corners freely, so there is a shape for every 4 dp. */
    private fun shape(fill: Fill): Int {
        val step = (fill.radius / 4f).roundToInt().coerceIn(0, 9)
        return if (step == 0) R.drawable.fill_0 else SHAPES.getValue(fill.corners)[step - 1]
    }

    private fun RemoteViews.tint(id: Int, color: Int) {
        setInt(id, "setColorFilter", color or (0xFF shl 24))
        setInt(id, "setImageAlpha", color ushr 24)
    }

    private fun spans(runs: List<TextRun>) = SpannableStringBuilder().apply {
        // A line break belongs to the text before it: alone in its spans, Android 11 gives it the height of a taller fallback font.
        fun breaksBefore(index: Int) = index > 0 && runs.getOrNull(index)?.text?.startsWith("\n") == true
        runs.forEach { append(it.text) }
        var end = 0
        runs.forEachIndexed { index, (text, look) ->
            val from = if (breaksBefore(index)) end + 1 else end
            end += text.length
            val to = if (breaksBefore(index + 1)) end + 1 else end
            if (from < to) listOf(TypefaceSpan(look.font.family), StyleSpan(look.typefaceStyle()),
                AbsoluteSizeSpan((look.sizeSp * fontScale * density).roundToInt()), ForegroundColorSpan(look.color)).forEach {
                setSpan(it, from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    private companion object {
        val SHAPES = mapOf(
            Corners.ALL to intArrayOf(R.drawable.fill_4, R.drawable.fill_8, R.drawable.fill_12, R.drawable.fill_16, R.drawable.fill_20,
                R.drawable.fill_24, R.drawable.fill_28, R.drawable.fill_32, R.drawable.fill_36),
            Corners.LEFT to intArrayOf(R.drawable.fill_left_4, R.drawable.fill_left_8, R.drawable.fill_left_12, R.drawable.fill_left_16, R.drawable.fill_left_20,
                R.drawable.fill_left_24, R.drawable.fill_left_28, R.drawable.fill_left_32, R.drawable.fill_left_36),
            Corners.TOP to intArrayOf(R.drawable.fill_top_4, R.drawable.fill_top_8, R.drawable.fill_top_12, R.drawable.fill_top_16, R.drawable.fill_top_20,
                R.drawable.fill_top_24, R.drawable.fill_top_28, R.drawable.fill_top_32, R.drawable.fill_top_36)
        )
    }
}
