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

    fun action(context: Context, values: Values, item: Upcoming): TapAction? {
        if (values[SharedOptions.tap] != TapMode.OPEN) return null
        // Occurrences of one event differ only in their extras, which do not keep pending intents apart.
        return intent(item)?.let { TapAction(pending(context, item.id.hashCode(), it), context.getString(R.string.open_description, item.title)) }
    }

    fun date(context: Context, values: Values, today: LocalDate): TapAction? {
        if (values[SharedOptions.tap] != TapMode.OPEN) return null
        val noon = today.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val uri = ContentUris.appendId(CalendarContract.CONTENT_URI.buildUpon().appendPath("time"), noon).build()
        return TapAction(pending(context, 0, view(uri)), context.getString(R.string.open_calendar))
    }

    /** Null clears the touch of an earlier setting. */
    fun settings(context: Context, values: Values): PendingIntent? =
        if (values[SharedOptions.tap] == TapMode.SETTINGS) pending(context, 0, Intent(context, WidgetConfigActivity::class.java)) else null

    private fun view(uri: Uri) = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    private fun pending(context: Context, code: Int, intent: Intent) =
        PendingIntent.getActivity(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}
