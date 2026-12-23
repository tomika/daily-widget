package com.tomika.dailywidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.SizeF
import android.widget.RemoteViews

object WidgetUpdater {
    fun createViews(context: Context, config: WidgetConfig, content: Map<SectionType, String>,
                    widthDp: Int = 180, heightDp: Int = 240): RemoteViews {
        val automatic = config.theme == WidgetTheme.AUTO
        val rows = WidgetLayout.rows(config, widthDp, heightDp)
        val columnCount = when (config.layoutMode) {
            LayoutMode.GRID -> config.columns.coerceAtLeast(1)
            else -> rows.firstOrNull()?.size ?: 0
        }
        val density = context.resources.displayMetrics.density
        fun px(dp: Int) = kotlin.math.round(dp * density).toInt()
        return RemoteViews(context.packageName, if (automatic) R.layout.widget_daily else R.layout.widget_fixed).apply {
            // Both palettes are parceled. Night-qualified XML selects the visible palette when
            // the launcher reinflates after a system theme change, including on Android 8–11.
            listOf(R.id.widget_light to (config.theme == WidgetTheme.DARK),
                R.id.widget_dark to true).forEach { (container, dark) ->
                removeAllViews(container)
                setInt(container, "setBackgroundColor", config.background(dark))
                setViewPadding(container, px(config.marginLeftDp), px(config.marginTopDp),
                    px(config.marginRightDp), px(config.marginBottomDp))
                val rowHeight = ((heightDp - config.marginTopDp - config.marginBottomDp -
                    config.sectionGapDp * (rows.size - 1).coerceAtLeast(0)) / rows.size.coerceAtLeast(1)).coerceAtLeast(1)
                rows.forEachIndexed { rowIndex, sections ->
                    val row = RemoteViews(context.packageName, R.layout.widget_row)
                    row.setViewPadding(R.id.widget_row, 0, 0, 0,
                        if (rowIndex < rows.lastIndex) px(config.sectionGapDp) else 0)
                    sections.forEachIndexed { columnIndex, panel ->
                        val sizeSp = panel.maxOf { config.appearance(it).sizeSp }
                        val child = RemoteViews(context.packageName, R.layout.widget_section)
                        val gap = if (columnIndex < columnCount - 1) px(config.sectionGapDp) else 0
                        val cellWidth = (px(widthDp - config.marginLeftDp - config.marginRightDp) / columnCount - gap).coerceAtLeast(1)
                        child.setTextViewText(R.id.widget_text, WidgetText.panel(panel, content, config, dark,
                            cellWidth, density, context.resources.configuration.fontScale))
                        val lineHeight = sizeSp * context.resources.configuration.fontScale * 1.2f
                        child.setInt(R.id.widget_text, "setMaxLines", (rowHeight / lineHeight).toInt().coerceAtLeast(1))
                        child.setViewPadding(R.id.widget_text, 0, 0,
                            if (columnIndex < columnCount - 1) px(config.sectionGapDp) else 0, 0)
                        row.addView(R.id.widget_row, child)
                    }
                    repeat(columnCount - sections.size) {
                        row.addView(R.id.widget_row, RemoteViews(context.packageName, R.layout.widget_spacer))
                    }
                    addView(container, row)
                }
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
        val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
        val sizes = if (Build.VERSION.SDK_INT >= 31) {
            @Suppress("DEPRECATION")
            options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                ?.filter { it.width > 0 && it.height > 0 }?.distinct()?.take(16)
        } else null
        val views = if (Build.VERSION.SDK_INT >= 31 && !sizes.isNullOrEmpty()) {
            RemoteViews(sizes.associateWith { createViews(context, config, content, it.width.toInt(), it.height.toInt()) })
        } else {
            val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180).coerceAtLeast(1)
            val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minWidth).coerceAtLeast(1)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 80).coerceAtLeast(1)
            val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minHeight).coerceAtLeast(1)
            RemoteViews(createViews(context, config, content, maxWidth, minHeight),
                createViews(context, config, content, minWidth, maxHeight))
        }
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    fun refreshAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        manager.getAppWidgetIds(ComponentName(context, DailyWidgetProvider::class.java)).forEach {
            refreshWidget(context, manager, it)
        }
    }
}
