package com.tomika.dailywidget

import android.annotation.SuppressLint
import android.content.Context
import android.view.ViewGroup
import kotlin.math.min
import kotlin.math.roundToInt

/** Measures the widget at its sample size, then scales only when it would overflow the preview panel. */
@SuppressLint("ViewConstructor") // Constructed only from WidgetConfigActivity; its dimensions are required.
class ScaledPreviewLayout(
    context: Context,
    private val sampleWidthDp: Int,
    private val sampleHeightDp: Int,
    private val maxDisplayedHeightDp: Int
) : ViewGroup(context) {
    private var contentScale = 1f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val density = resources.displayMetrics.density
        val sampleWidth = (sampleWidthDp * density).roundToInt().coerceAtLeast(1)
        val sampleHeight = (sampleHeightDp * density).roundToInt().coerceAtLeast(1)
        val maxDisplayedHeight = (maxDisplayedHeightDp * density).roundToInt().coerceAtLeast(1)
        val availableWidth = when (MeasureSpec.getMode(widthMeasureSpec)) {
            MeasureSpec.UNSPECIFIED -> sampleWidth
            else -> MeasureSpec.getSize(widthMeasureSpec)
        }.coerceAtLeast(1)
        contentScale = min(1f, min(availableWidth.toFloat() / sampleWidth,
            maxDisplayedHeight.toFloat() / sampleHeight))
        val displayedWidth = (sampleWidth * contentScale).roundToInt()
        val displayedHeight = (sampleHeight * contentScale).roundToInt()
        getChildAt(0)?.apply {
            measure(MeasureSpec.makeMeasureSpec(sampleWidth, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(sampleHeight, MeasureSpec.EXACTLY))
            pivotX = 0f
            pivotY = 0f
            scaleX = contentScale
            scaleY = contentScale
        }
        setMeasuredDimension(resolveSize(displayedWidth, widthMeasureSpec),
            resolveSize(displayedHeight, heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        getChildAt(0)?.let { child -> child.layout(0, 0, child.measuredWidth, child.measuredHeight) }
    }
}
