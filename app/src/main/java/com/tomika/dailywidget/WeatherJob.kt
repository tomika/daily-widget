package com.tomika.dailywidget

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.PersistableBundle
import com.tomika.dailywidget.style.Place
import com.tomika.dailywidget.style.SharedOptions
import com.tomika.dailywidget.style.WeatherSource
import com.tomika.dailywidget.style.WidgetSettings
import com.tomika.dailywidget.style.WidgetSettingsStore
import java.time.ZoneId
import kotlin.concurrent.thread

/** Downloads the forecast as soon as there is a connection. It only runs while a widget shows the weather. */
class WeatherJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        thread {
            val done = runCatching {
                val place = place(WidgetSettingsStore.load(this))
                if (place != null) {
                    val zone = ZoneId.systemDefault()
                    val json = WeatherService.download(place, zone)
                    // Fails here rather than replacing a good forecast with something else.
                    WeatherService.parse(json)
                    WeatherStore.save(this, place, zone, json)
                    WidgetUpdater.refreshAll(this)
                }
            }.isSuccess
            jobFinished(params, !done)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = true

    companion object {
        private const val ID = 1
        private const val PLACE = "place"

        /** The place to ask for, or null when the weather is not shown. */
        private fun place(settings: WidgetSettings): Place? {
            val values = settings.resolve()
            return values[SharedOptions.weatherPlace].takeIf { it != Place.NONE && WeatherSource in settings.style.sources(values) }
        }

        /** Called after every refresh, at least twice an hour. */
        fun update(context: Context, settings: WidgetSettings) {
            val place = place(settings) ?: return
            if (WeatherStore.fresh(context, place, ZoneId.systemDefault())) return
            val scheduler = context.getSystemService(JobScheduler::class.java)
            val key = SharedOptions.weatherPlace.encode(place)
            // A failed download is repeated later and later; scheduling it again would start that over.
            if (scheduler.getPendingJob(ID)?.extras?.getString(PLACE) == key) return
            scheduler.schedule(JobInfo.Builder(ID, ComponentName(context, WeatherJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setExtras(PersistableBundle().apply { putString(PLACE, key) }).build())
        }

        fun cancel(context: Context) = context.getSystemService(JobScheduler::class.java).cancel(ID)
    }
}
