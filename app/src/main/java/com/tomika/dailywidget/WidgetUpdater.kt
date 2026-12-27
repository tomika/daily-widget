package com.tomika.dailywidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.util.SizeF
import android.widget.RemoteViews
import com.tomika.dailywidget.style.PaintMeasurer
import com.tomika.dailywidget.style.Place
import com.tomika.dailywidget.style.PlanRenderer
import com.tomika.dailywidget.style.ResourceTexts
import com.tomika.dailywidget.style.Scene
import com.tomika.dailywidget.style.SharedOptions
import com.tomika.dailywidget.style.Upcoming
import com.tomika.dailywidget.style.WidgetData
import com.tomika.dailywidget.style.WidgetDataLoader
import com.tomika.dailywidget.style.WidgetPart
import com.tomika.dailywidget.style.WidgetPlan
import com.tomika.dailywidget.style.WidgetSettings
import com.tomika.dailywidget.style.WidgetSettingsStore
import com.tomika.dailywidget.style.WidgetTheme

object WidgetUpdater {
    /** Every size is sent in full, so the number of sizes is limited to stay within one binder transaction. */
    private const val MAX_SIZES = 6

    fun plan(context: Context, settings: WidgetSettings, data: WidgetData, widthDp: Float, heightDp: Float, dark: Boolean): WidgetPlan =
        settings.style.layout(Scene(data, settings.resolve(), dark, widthDp, heightDp, ResourceTexts(context), PaintMeasurer(context)))

    fun createViews(context: Context, settings: WidgetSettings, data: WidgetData, widthDp: Float, heightDp: Float): RemoteViews {
        val values = settings.resolve()
        val theme = values[SharedOptions.theme]
        fun action(item: Upcoming) = Dismissal.action(context, values, data.today, item) ?: Opening.action(context, values, item)
        fun part(part: WidgetPart) = Opening.part(context, values, data.today, part)
        val renderer = PlanRenderer(context)
        // Both palettes are parceled in automatic mode. Night-qualified XML selects the visible one when
        // the launcher reinflates after a system theme change, including on Android 8–11.
        return RemoteViews(context.packageName, if (theme == WidgetTheme.AUTO) R.layout.widget_daily else R.layout.widget_fixed).apply {
            renderer.into(this, R.id.widget_light, plan(context, settings, data, widthDp, heightDp, theme == WidgetTheme.DARK), ::part, ::action)
            if (theme == WidgetTheme.AUTO) {
                renderer.into(this, R.id.widget_dark, plan(context, settings, data, widthDp, heightDp, true), ::part, ::action)
            }
            // Null clears the touch of an earlier setting.
            setOnClickPendingIntent(android.R.id.background, Opening.background(context, values, data.today)?.intent)
        }
    }

    // Refreshes come from several threads; one after the other, the last one drawn is also the newest.
    @Synchronized
    fun refreshWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
        val settings = WidgetSettingsStore.load(context)
        val data = WidgetDataLoader.load(context, settings)
        refresh(context, manager, appWidgetId, settings, data)
        data.nextChange?.let { RefreshAlarm.schedule(context, it) }
        WeatherJob.update(context, settings)
    }

    private fun refresh(context: Context, manager: AppWidgetManager, appWidgetId: Int, settings: WidgetSettings, data: WidgetData) {
        val options = manager.getAppWidgetOptions(appWidgetId)
        val sizes = if (Build.VERSION.SDK_INT >= 31) {
            @Suppress("DEPRECATION")
            options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                ?.filter { it.width > 0 && it.height > 0 }?.distinct()?.take(MAX_SIZES)
        } else null
        val views = if (Build.VERSION.SDK_INT >= 31 && !sizes.isNullOrEmpty()) {
            RemoteViews(sizes.associateWith { createViews(context, settings, data, it.width, it.height) })
        } else {
            fun size(key: String, fallback: Int) = options.getInt(key).let { if (it > 0) it else fallback }
            val minWidth = size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180)
            val maxWidth = size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minWidth)
            val minHeight = size(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 80)
            val maxHeight = size(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minHeight)
            RemoteViews(createViews(context, settings, data, maxWidth.toFloat(), minHeight.toFloat()),
                createViews(context, settings, data, minWidth.toFloat(), maxHeight.toFloat()))
        }
        manager.updateAppWidget(appWidgetId, views)
    }

    private fun ids(context: Context, manager: AppWidgetManager) =
        manager.getAppWidgetIds(ComponentName(context, DailyWidgetProvider::class.java))

    /** Looks where the device is and moves the widgets there, if they are saved to follow it. Takes long, see [DevicePlace.find]. */
    fun followDevice(context: Context): Place? {
        val place = DevicePlace.find(context) ?: return null
        // Asked only now, because the settings may have been saved in the meantime.
        if (DevicePlace.active(context, WidgetSettingsStore.load(context).resolve()) && place != DevicePlace.last(context)) {
            DevicePlace.save(context, place)
            refreshAll(context)
        }
        return place
    }

    @Synchronized
    fun refreshAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = ids(context, manager)
        if (ids.isEmpty()) return
        val settings = WidgetSettingsStore.load(context)
        val data = WidgetDataLoader.load(context, settings)
        ids.forEach { refresh(context, manager, it, settings, data) }
        data.nextChange?.let { RefreshAlarm.schedule(context, it) }
        WeatherJob.update(context, settings)
    }
}
