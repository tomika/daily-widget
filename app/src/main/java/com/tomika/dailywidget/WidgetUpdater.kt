package com.tomika.dailywidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

object WidgetUpdater {
    fun createViews(context: Context, config: WidgetConfig, content: Map<SectionType, String>): RemoteViews {
        return RemoteViews(context.packageName, R.layout.widget_daily).apply {
            removeAllViews(R.id.widget_container)
            setInt(R.id.widget_container, "setBackgroundColor", config.backgroundColor)
            config.sectionOrder.filter { config.visibility[it] == true }.forEach { section ->
                val child = RemoteViews(context.packageName, R.layout.widget_section)
                child.setTextViewText(R.id.widget_text, WidgetText.styled(content[section].orEmpty(),
                    config.appearance(section), context.resources.configuration.fontScale))
                addView(R.id.widget_container, child)
            }
            val intent = Intent(context, WidgetConfigActivity::class.java)
            setOnClickPendingIntent(R.id.widget_container, PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }
    }

    fun refreshWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
        val config = WidgetConfigStore.load(context)
        val content = config.sectionOrder.filter { config.visibility[it] == true }.associateWith {
            WidgetDataProvider.sectionLines(context, config, it).joinToString("\n")
        }
        appWidgetManager.updateAppWidget(appWidgetId, createViews(context, config, content))
    }

    fun refreshAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        manager.getAppWidgetIds(ComponentName(context, DailyWidgetProvider::class.java)).forEach {
            refreshWidget(context, manager, it)
        }
    }
}
