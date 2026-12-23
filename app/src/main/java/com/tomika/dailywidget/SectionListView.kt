package com.tomika.dailywidget

import android.content.Context
import android.view.View.MeasureSpec
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/** The enclosing ScrollView owns scrolling; always measure all four editor cards. */
internal class SectionListView(context: Context) : RecyclerView(context) {
    init {
        layoutManager = object : LinearLayoutManager(context) {
            override fun canScrollVertically() = false
        }
        isNestedScrollingEnabled = false
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
    }
}
