package com.tomika.dailywidget

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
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
    private const val EXTRA_OPEN = "open"

    /** Null when the item may not be dismissed. */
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
                .putExtra(EXTRA_OPEN, Opening.intent(item))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK), flags)
        }
        return TapAction(intent, context.getString(R.string.dismiss_description, title))
    }

    fun id(intent: Intent): String? = intent.data?.takeIf { it.scheme == SCHEME }?.schemeSpecificPart
    fun message(intent: Intent): String? = intent.getStringExtra(EXTRA_MESSAGE)
    fun open(intent: Intent): Intent? = IntentCompat.getParcelableExtra(intent, EXTRA_OPEN, Intent::class.java)
}

/** Asks before an item disappears from the widget. */
class DismissActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val data = intent.data
        if (data == null || Dismissal.id(intent) == null) return finish()
        val open = Dismissal.open(intent)
        MaterialAlertDialogBuilder(this).setTitle(R.string.dismiss_title).setMessage(Dismissal.message(intent))
            .setPositiveButton(R.string.dismiss_action) { _, _ ->
                sendBroadcast(Intent(this, DismissReceiver::class.java).setData(data))
            }
            .setNegativeButton(R.string.cancel, null)
            .apply { if (open != null) setNeutralButton(R.string.open_action) { _, _ -> open(open) } }
            .setOnDismissListener { if (!isChangingConfigurations) finish() }.show()
    }

    private fun open(target: Intent) = try {
        startActivity(target)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.open_failed, Toast.LENGTH_LONG).show()
    }
}

class DismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        DismissedItems.add(context, Dismissal.id(intent) ?: return)
        refreshInBackground(context)
    }
}

/** Reading the contacts and the calendar takes too long for the main thread. */
internal fun BroadcastReceiver.refreshInBackground(context: Context, refresh: () -> Unit = { WidgetUpdater.refreshAll(context) }) {
    val pending = goAsync()
    Thread {
        try { refresh() } finally { pending.finish() }
    }.start()
}
