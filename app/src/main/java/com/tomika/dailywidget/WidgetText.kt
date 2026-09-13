package com.tomika.dailywidget

import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan

/** Parcelable spans keep the preview and launcher rendering consistent. */
object WidgetText {
    fun styled(text: String, appearance: SectionAppearance, fontScale: Float = 1f): CharSequence = SpannableString(text).apply {
        val flags = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        setSpan(TypefaceSpan(appearance.family), 0, length, flags)
        setSpan(StyleSpan(appearance.style), 0, length, flags)
        setSpan(AbsoluteSizeSpan(kotlin.math.round(appearance.sizeSp * fontScale).toInt(), true), 0, length, flags)
        setSpan(ForegroundColorSpan(appearance.color), 0, length, flags)
    }
}
