package com.tomika.dailywidget

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tomika.dailywidget.style.DismissMode
import com.tomika.dailywidget.style.ResourceTexts
import com.tomika.dailywidget.style.SharedOptions
import com.tomika.dailywidget.style.TapAction
import com.tomika.dailywidget.style.Upcoming
import com.tomika.dailywidget.style.UpcomingKind
import com.tomika.dailywidget.style.Values
import java.time.LocalDate

/** Decides what tapping an item of the widget does. */
object Dismissal {
    private const val SCHEME = "dismiss"
    private const val EXTRA_MESSAGE = "message"

    /** Null when the item may not be dismissed; tapping it then opens the settings, like the rest of the widget. */
    fun action(context: Context, values: Values, today: LocalDate, item: Upcoming): TapAction? {
        val mode = values[SharedOptions.dismissMode(item)]
        if (mode == DismissMode.NEVER) return null
        val texts = ResourceTexts(context)
        val title = when (item.kind) {
            UpcomingKind.BIRTHDAY -> texts.birthday(item.title)
            UpcomingKind.NAME_DAY -> texts.nameDay(item.title)
            UpcomingKind.EVENT -> item.title
        }
        // The data keeps the pending intents of the items apart.
        val data = Uri.fromParts(SCHEME, item.id, null)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val intent = if (mode == DismissMode.DIRECT) {
            PendingIntent.getBroadcast(context, 0, Intent(context, DismissReceiver::class.java).setData(data), flags)
        } else {
            val whenText = listOfNotNull(texts.near(today, item.date), item.time?.let(texts::time)).joinToString(" ")
            PendingIntent.getActivity(context, 0, Intent(context, DismissActivity::class.java).setData(data)
                .putExtra(EXTRA_MESSAGE, context.getString(R.string.dismiss_message, title, whenText))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK), flags)
        }
        return TapAction(intent, context.getString(R.string.dismiss_description, title))
    }

    fun id(intent: Intent): String? = intent.data?.takeIf { it.scheme == SCHEME }?.schemeSpecificPart
    fun message(intent: Intent): String? = intent.getStringExtra(EXTRA_MESSAGE)
}

/** Asks before an item disappears from the widget. */
class DismissActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val data = intent.data
        if (data == null || Dismissal.id(intent) == null) return finish()
        MaterialAlertDialogBuilder(this).setTitle(R.string.dismiss_title).setMessage(Dismissal.message(intent))
            .setPositiveButton(R.string.dismiss_action) { _, _ ->
                sendBroadcast(Intent(this, DismissReceiver::class.java).setData(data))
            }
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(R.string.dismiss_settings) { _, _ ->
                startActivity(Intent(this, WidgetConfigActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            .setOnDismissListener { if (!isChangingConfigurations) finish() }.show()
    }
}

class DismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        DismissedItems.add(context, Dismissal.id(intent) ?: return)
        refreshInBackground(context)
    }
}

/** Reading the contacts and the calendar takes too long for the main thread. */
internal fun BroadcastReceiver.refreshInBackground(context: Context) {
    val pending = goAsync()
    Thread {
        try { WidgetUpdater.refreshAll(context) } finally { pending.finish() }
    }.start()
}
