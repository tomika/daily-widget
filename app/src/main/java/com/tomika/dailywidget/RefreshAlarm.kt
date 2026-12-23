package com.tomika.dailywidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.Instant

/** Refreshes the widget when its content goes out of date: when an event ends or a new day begins. */
object RefreshAlarm {
    const val ACTION = "com.tomika.dailywidget.REFRESH"
    /** The shortest window that Android 12+ allows without the exact alarm permission. */
    private const val WINDOW = 10 * 60_000L

    private fun intent(context: Context) = PendingIntent.getBroadcast(context, 0,
        Intent(context, DailyWidgetProvider::class.java).setAction(ACTION), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Does not wake the device: a sleeping screen shows no widget, and a late alarm fires as soon as it wakes up. */
    fun schedule(context: Context, at: Instant) =
        context.getSystemService(AlarmManager::class.java).setWindow(AlarmManager.RTC, at.toEpochMilli(), WINDOW, intent(context))
    fun cancel(context: Context) = context.getSystemService(AlarmManager::class.java).cancel(intent(context))
}
