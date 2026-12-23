package com.tomika.dailywidget

import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Layout
import android.text.TextPaint
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan

/** Parcelable spans keep the preview and launcher rendering consistent. */
object WidgetText {
    /** Keep both section styles, choosing a line break only when the pair cannot fit. */
    fun panel(sections: List<SectionType>, content: Map<SectionType, String>, config: WidgetConfig,
              dark: Boolean, widthPx: Int, density: Float, fontScale: Float): CharSequence {
        val parts = sections.mapNotNull { section ->
            content[section]?.takeIf { it.isNotEmpty() }?.let { styled(it, config.appearance(section, dark), fontScale) }
        }
        if (parts.isEmpty()) return ""
        val inline = SpannableStringBuilder()
        parts.forEachIndexed { index, part ->
            if (index > 0) inline.append("  ")
            inline.append(part)
        }
        val paint = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.density = density
            textSize = 16 * density * fontScale
        }
        if (parts.size == 1 || (!inline.contains('\n') && Layout.getDesiredWidth(inline, paint) <= widthPx)) return inline
        return SpannableStringBuilder().apply {
            parts.forEachIndexed { index, part ->
                if (index > 0) append('\n')
                append(part)
            }
        }
    }

    fun styled(text: String, appearance: SectionAppearance, fontScale: Float = 1f): CharSequence = SpannableString(text).apply {
        val flags = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        setSpan(TypefaceSpan(appearance.family), 0, length, flags)
        setSpan(StyleSpan(appearance.style), 0, length, flags)
        setSpan(AbsoluteSizeSpan(kotlin.math.round(appearance.sizeSp * fontScale).toInt(), true), 0, length, flags)
        setSpan(ForegroundColorSpan(appearance.color), 0, length, flags)
    }
}
