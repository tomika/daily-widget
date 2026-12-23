package com.tomika.dailywidget

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.location.LocationManagerCompat
import com.tomika.dailywidget.style.Place
import com.tomika.dailywidget.style.SharedOptions
import com.tomika.dailywidget.style.Values
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** Where the device is, as roughly as the weather needs it. Used only when the user has switched it on and allowed it. */
object DevicePlace {
    const val PERMISSION = Manifest.permission.ACCESS_COARSE_LOCATION
    /** Only asked for from Android 10 on. */
    @SuppressLint("InlinedApi")
    const val BACKGROUND_PERMISSION = Manifest.permission.ACCESS_BACKGROUND_LOCATION
    private const val PREFS = "device_place"
    private const val PLACE = "place"
    private const val WAIT_SECONDS = 20L
    private val RECENT = TimeUnit.MINUTES.toNanos(15)
    private val USABLE = TimeUnit.HOURS.toNanos(2)

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun permitted(context: Context) = granted(context, PERMISSION)

    /** Before Android 10 there is no separate permission for it. */
    fun permittedInBackground(context: Context) =
        Build.VERSION.SDK_INT < 29 || granted(context, BACKGROUND_PERMISSION)

    /** Without the permission the place picked by hand counts. */
    fun active(context: Context, values: Values) = values[SharedOptions.weatherAuto] && permitted(context)

    /** The place whose weather is shown. */
    fun current(context: Context, values: Values): Place = if (active(context, values)) last(context) else values[SharedOptions.weatherPlace]

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun last(context: Context): Place = prefs(context).getString(PLACE, null)?.let(SharedOptions.weatherPlace::decode) ?: Place.NONE
    fun save(context: Context, place: Place) = prefs(context).edit { putString(PLACE, SharedOptions.weatherPlace.encode(place)) }
    fun forget(context: Context) = prefs(context).edit { clear() }

    /** Takes up to a minute, so never call it on the main thread. Null when the device does not tell where it is. */
    fun find(context: Context): Place? {
        val location = locate(context) ?: return null
        // Two decimals are about a kilometer, which is finer than any forecast.
        fun rounded(value: Double) = Math.round(value * 100) / 100.0
        val latitude = rounded(location.latitude)
        val longitude = rounded(location.longitude)
        val last = last(context)
        // Keeps the forecast that belongs to the place, although the measured position always varies a little.
        if (last.name.isNotEmpty() && abs(last.latitude - latitude) < .03 && abs(last.longitude - longitude) < .03) return last
        return Place(name(context, latitude, longitude), latitude, longitude)
    }

    /** Blank when the device has no service for it or it is offline; the forecast only needs the coordinates. */
    private fun name(context: Context, latitude: Double, longitude: Double): String = try {
        @Suppress("DEPRECATION") // Its replacement needs API 33.
        Geocoder(context, context.resources.configuration.locales[0]).getFromLocation(latitude, longitude, 1)?.firstOrNull()
            ?.let { it.locality ?: it.subAdminArea ?: it.adminArea }.orEmpty()
    } catch (_: Exception) { "" }

    @SuppressLint("MissingPermission")
    private fun locate(context: Context): Location? {
        if (!permitted(context)) return null
        val manager = context.getSystemService(LocationManager::class.java)
        val providers = listOfNotNull(LocationManager.FUSED_PROVIDER.takeIf { Build.VERSION.SDK_INT >= 31 }, LocationManager.NETWORK_PROVIDER)
            .filter { it in manager.allProviders && manager.isProviderEnabled(it) }
        return try {
            val known = providers.mapNotNull(manager::getLastKnownLocation).maxByOrNull { it.elapsedRealtimeNanos }
            fun young(limit: Long) = known?.takeIf { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < limit }
            young(RECENT) ?: providers.firstNotNullOfOrNull { measure(manager, it) } ?: young(USABLE)
        } catch (_: SecurityException) { null }
    }

    @SuppressLint("MissingPermission")
    private fun measure(manager: LocationManager, provider: String): Location? {
        val done = CountDownLatch(1)
        val cancel = CancellationSignal()
        var result: Location? = null
        LocationManagerCompat.getCurrentLocation(manager, provider, cancel, Runnable::run) { result = it; done.countDown() }
        if (!done.await(WAIT_SECONDS, TimeUnit.SECONDS)) cancel.cancel()
        return result
    }
}
