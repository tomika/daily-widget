package com.tomika.dailywidget

import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.ImageView
import android.widget.LinearLayout
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tomika.dailywidget.style.Place
import kotlin.concurrent.thread

/** Dialogs for settings whose choices are not known in advance: places and installed apps. */
internal class Pickers(private val ui: ConfigUi) {
    /** Runs [work] off the main thread and hands over its result, unless the [view] is gone by then. */
    private fun <T> load(view: View, work: () -> T, done: (Result<T>) -> Unit) = thread {
        val result = runCatching(work)
        view.post { if (view.isAttachedToWindow) done(result) }
    }

    private fun entry(title: String, detail: String = "", icon: ImageView? = null, action: () -> Unit) = ui.row(14).apply {
        ui.pressable(this)
        minimumHeight = ui.dp(56)
        icon?.let(::addView)
        addView(ui.column().apply {
            addView(ui.text(title))
            if (detail.isNotEmpty()) addView(ui.caption(detail))
        }, ui.weighted())
        setOnClickListener { action() }
    }

    fun place(selected: (Place) -> Unit) {
        val results = ui.column()
        val field = ui.field(ui.string(R.string.place_search))
        val body = ui.column(8).apply {
            setPadding(ui.dp(24), ui.dp(12), ui.dp(24), 0)
            addView(field, MATCH_PARENT, WRAP_CONTENT)
        }
        val dialog = MaterialAlertDialogBuilder(ui.context).setTitle(R.string.place).setView(ui.scroll(body))
            .setNegativeButton(R.string.cancel, null).create()
        var latest = 0
        fun search() {
            val name = field.text.toString().trim()
            if (name.length < 2) return
            val current = ++latest
            fun show(message: Int) { results.removeAllViews(); results.addView(ui.caption(ui.string(message))) }
            show(R.string.searching)
            val language = ui.context.resources.configuration.locales[0].language
            load(results, { WeatherService.search(name, language) }) { found ->
                if (current != latest) return@load
                val places = found.getOrNull()
                when {
                    places == null -> show(R.string.weather_unreachable)
                    places.isEmpty() -> show(R.string.place_not_found)
                    else -> {
                        results.removeAllViews()
                        places.forEach { (place, region) ->
                            results.addView(entry(place.name, region) { dialog.dismiss(); selected(place) }, MATCH_PARENT, WRAP_CONTENT)
                        }
                    }
                }
            }
        }
        field.imeOptions = EditorInfo.IME_ACTION_SEARCH
        field.setOnEditorActionListener { _, _, _ -> search(); true }
        body.addView(ui.primary(ui.string(R.string.search)) { search() }, MATCH_PARENT, WRAP_CONTENT)
        body.addView(results, MATCH_PARENT, WRAP_CONTENT)
        dialog.show()
    }

    fun app(selected: (String) -> Unit) {
        val list = ui.column().apply {
            setPadding(ui.dp(24), ui.dp(12), ui.dp(24), 0)
            addView(ui.caption(ui.string(R.string.searching)))
        }
        val dialog = MaterialAlertDialogBuilder(ui.context).setTitle(R.string.app_to_start).setView(ui.scroll(list))
            .setNegativeButton(R.string.cancel, null).create()
        dialog.show()
        load(list, { InstalledApps.all(ui.context) }) { apps ->
            list.removeAllViews()
            apps.getOrDefault(emptyList()).forEach { app ->
                val icon = ImageView(ui.context).apply {
                    setImageDrawable(app.icon)
                    layoutParams = LinearLayout.LayoutParams(ui.dp(36), ui.dp(36))
                }
                list.addView(entry(app.label, icon = icon) { dialog.dismiss(); selected(app.component.flattenToString()) }, MATCH_PARENT, WRAP_CONTENT)
            }
        }
    }
}
