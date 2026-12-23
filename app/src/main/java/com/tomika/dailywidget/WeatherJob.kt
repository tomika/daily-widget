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
import java.io.IOException
import java.time.ZoneId
import kotlin.concurrent.thread

/** Downloads the forecast as soon as there is a connection. It only runs while a widget shows the weather. */
class WeatherJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        thread {
            val done = runCatching {
                val settings = WidgetSettingsStore.load(this)
                val values = settings.resolve()
                val auto = DevicePlace.active(this, values)
                // Without a place to ask for, repeating the job would not help either.
                if (shown(settings) && (auto || DevicePlace.current(this, values) != Place.NONE)) {
                    // The last known place is better than no weather at all.
                    val place = (if (auto) DevicePlace.find(this) else null) ?: DevicePlace.current(this, values)
                    if (place == Place.NONE) throw IOException("No location")
                    val zone = ZoneId.systemDefault()
                    val json = WeatherService.download(place, zone)
                    // Fails here rather than replacing a good forecast with something else.
                    WeatherService.parse(json)
                    if (auto) DevicePlace.save(this, place)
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
        private const val BACKOFF = 60_000L
        private const val PLACE = "place"
        private const val AUTO = "auto"

        private fun shown(settings: WidgetSettings) = WeatherSource in settings.style.sources(settings.resolve())

        /** Called after every refresh, at least twice an hour. [now] also replaces a fresh forecast, for example after a journey. */
        fun update(context: Context, settings: WidgetSettings, now: Boolean = false) {
            if (!shown(settings)) return
            val values = settings.resolve()
            val auto = DevicePlace.active(context, values)
            val place = DevicePlace.current(context, values)
            if (place == Place.NONE && !auto) return
            if (!now && place != Place.NONE && WeatherStore.fresh(context, place, ZoneId.systemDefault())) return
            val scheduler = context.getSystemService(JobScheduler::class.java)
            val key = if (auto) AUTO else SharedOptions.weatherPlace.encode(place)
            // A failed download is repeated later and later; scheduling it again would start that over.
            if (!now && scheduler.getPendingJob(ID)?.extras?.getString(PLACE) == key) return
            scheduler.schedule(JobInfo.Builder(ID, ComponentName(context, WeatherJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                // Doubling the delay, as by default, would add hours to a long outage.
                .setBackoffCriteria(BACKOFF, JobInfo.BACKOFF_POLICY_LINEAR)
                .setExtras(PersistableBundle().apply { putString(PLACE, key) }).build())
        }

        fun cancel(context: Context) = context.getSystemService(JobScheduler::class.java).cancel(ID)
    }
}
