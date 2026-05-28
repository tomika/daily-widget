package com.tomika.dailywidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews

object WidgetUpdater {
    fun refreshWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
        val config = WidgetConfigStore.load(context)
        val text = WidgetDataProvider.buildLines(context, config).joinToString("\n")
        val views = RemoteViews(context.packageName, R.layout.widget_daily).apply {
            setTextViewText(R.id.widget_text, text)
            setTextColor(R.id.widget_text, config.textColor)
            setTextViewTextSize(R.id.widget_text, android.util.TypedValue.COMPLEX_UNIT_SP, config.fontSizeSp.toFloat())
            setInt(R.id.widget_text, "setTextAppearance", textStyle(config.fontStyle))
            setInt(R.id.widget_container, "setBackgroundColor", config.backgroundColor)
        }
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    fun refreshAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, DailyWidgetProvider::class.java))
        ids.forEach { id -> refreshWidget(context, manager, id) }
    }

    private fun textStyle(style: Int): Int = when (style) {
        1 -> R.style.WidgetText_Bold
        2 -> R.style.WidgetText_Italic
        3 -> R.style.WidgetText_BoldItalic
        else -> R.style.WidgetText_Normal
    }
}
