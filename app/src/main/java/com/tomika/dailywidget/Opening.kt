package com.tomika.dailywidget

import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.ContactsContract
import com.tomika.dailywidget.style.Origin
import com.tomika.dailywidget.style.SharedOptions
import com.tomika.dailywidget.style.TapAction
import com.tomika.dailywidget.style.TapMode
import com.tomika.dailywidget.style.Upcoming
import com.tomika.dailywidget.style.Values
import java.time.LocalDate
import java.time.ZoneId

/** Opens the content of the widget in the calendar and the contacts app of the user. */
object Opening {
    /** Null for name days, which only exist in this app. */
    fun intent(item: Upcoming): Intent? = when (val origin = item.origin) {
        is Origin.Event -> view(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, origin.id))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, origin.begin).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, origin.end)
        is Origin.Contact -> view(Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, origin.lookupKey))
        null -> null
    }

    fun action(context: Context, values: Values, item: Upcoming): TapAction? = when (values[SharedOptions.tap(item.kind)]) {
        // Occurrences of one event differ only in their extras, which do not keep pending intents apart.
        TapMode.OPEN -> intent(item)?.let { TapAction(pending(context, item.id.hashCode(), it), context.getString(R.string.open_description, item.title)) }
        TapMode.CALENDAR -> calendar(context, item.date)
        TapMode.SETTINGS -> settings(context)
        TapMode.NOTHING -> nothing(values)
    }

    fun date(context: Context, values: Values, today: LocalDate): TapAction? = when (values[SharedOptions.tapDate]) {
        TapMode.OPEN, TapMode.CALENDAR -> calendar(context, today)
        TapMode.SETTINGS -> settings(context)
        TapMode.NOTHING -> nothing(values)
    }

    /** Everything that no other part covers. */
    fun background(context: Context, values: Values, today: LocalDate): TapAction? = when (values[SharedOptions.tapBackground]) {
        TapMode.OPEN, TapMode.CALENDAR -> calendar(context, today)
        TapMode.SETTINGS -> settings(context)
        TapMode.NOTHING -> null
    }

    /** A part that does nothing has to keep the touch from the background, if that does something. */
    private fun nothing(values: Values) = TapAction.NONE.takeIf { values[SharedOptions.tapBackground] != TapMode.NOTHING }

    private fun calendar(context: Context, date: LocalDate): TapAction {
        val noon = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val uri = ContentUris.appendId(CalendarContract.CONTENT_URI.buildUpon().appendPath("time"), noon).build()
        return TapAction(pending(context, 0, view(uri)), context.getString(R.string.open_calendar))
    }

    private fun settings(context: Context) = TapAction(pending(context, 0, Intent(context, WidgetConfigActivity::class.java)),
        context.getString(R.string.open_settings))

    private fun view(uri: Uri) = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    private fun pending(context: Context, code: Int, intent: Intent) =
        PendingIntent.getActivity(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}
