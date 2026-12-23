package com.tomika.dailywidget

import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

internal class NameDayCalendar(
    private val ui: ConfigUi,
    initialMonth: Int,
    private val names: () -> Map<String, String>,
    private val changed: (Map<String, String>) -> Unit,
    private val monthChanged: (Int) -> Unit
) {
    var month = initialMonth
    val view = ui.column()
    private val grid = ui.column()
    private val title = ui.button("") { chooseMonth() }
    private val results = ui.column()
    private val search = ui.field(ui.context.getString(R.string.search_names))
    private val months = (1..12).map {
        java.time.Month.of(it).getDisplayName(java.time.format.TextStyle.FULL, ui.context.resources.configuration.locales[0])
            .replaceFirstChar(Char::titlecase)
    }
    init {
        view.addView(ui.text(ui.context.getString(R.string.calendar_title), 24f, true))
        view.addView(ui.text(ui.context.getString(R.string.calendar_hint)))
        view.addView(search)
        search.doAfterTextChanged { renderResults() }
        val navigation = ui.row()
        navigation.addView(ui.button("‹") { changeMonth(-1) }.apply { contentDescription = ui.context.getString(R.string.previous_month) })
        ui.addWeighted(navigation, title)
        navigation.addView(ui.button("›") { changeMonth(1) }.apply { contentDescription = ui.context.getString(R.string.next_month) })
        view.addView(navigation)
        view.addView(ui.button(ui.context.getString(R.string.jump_today)) {
            month = LocalDate.now().monthValue
            monthChanged(month)
            render()
            editDay(MonthDay.from(LocalDate.now()).toString().removePrefix("--"))
        })
        view.addView(grid)
        view.addView(results)
        render()
    }
    private fun changeMonth(delta: Int) {
        month = (month - 1 + delta + 12) % 12 + 1
        monthChanged(month)
        render()
    }
    private fun chooseMonth() {
        MaterialAlertDialogBuilder(ui.context).setTitle(ui.context.getString(R.string.choose_month))
            .setSingleChoiceItems(months.toTypedArray(), month - 1) { dialog, which ->
                month = which + 1
                monthChanged(month)
                render()
                dialog.dismiss()
            }.show()
    }
    fun render() {
        title.text = "${months[month - 1]} · ${LocalDate.now().year}"
        grid.removeAllViews()
        val header = ui.row()
        java.time.DayOfWeek.entries.map {
            it.getDisplayName(java.time.format.TextStyle.SHORT, ui.context.resources.configuration.locales[0])
        }.forEach {
            ui.addWeighted(header, ui.text(it, 12f, true).apply { gravity = Gravity.CENTER })
        }
        grid.addView(header)
        val yearMonth = YearMonth.of(LocalDate.now().year, month)
        val offset = yearMonth.atDay(1).dayOfWeek.value - 1
        val cells = ((offset + yearMonth.lengthOfMonth() + 6) / 7) * 7
        for (week in 0 until cells / 7) {
            val row = ui.row()
            for (weekday in 0..6) {
                val day = week * 7 + weekday - offset + 1
                val cell = if (day in 1..yearMonth.lengthOfMonth()) {
                    val key = String.format(Locale.ROOT, "%02d-%02d", month, day)
                    val name = names()[key].orEmpty()
                    ui.text("$day\n${name.ifBlank { "—" }}", 11f).apply {
                        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                        setPadding(ui.dp(2), ui.dp(8), ui.dp(2), ui.dp(4))
                        maxLines = 3
                        ellipsize = TextUtils.TruncateAt.END
                        background = ui.rounded(if (yearMonth.atDay(day) == LocalDate.now()) ui.accent else ui.surface, 8)
                        if (yearMonth.atDay(day) == LocalDate.now()) setTextColor(ui.color(com.google.android.material.R.attr.colorOnPrimary))
                        contentDescription = ui.context.getString(R.string.edit_day_description,
                            months[month - 1], day, name.ifBlank { ui.context.getString(R.string.no_data) })
                        isFocusable = true
                        setOnClickListener { editDay(key) }
                    }
                } else View(ui.context)
                row.addView(cell, LinearLayout.LayoutParams(0, ui.dp(76), 1f).apply {
                    setMargins(ui.dp(1), ui.dp(2), ui.dp(1), ui.dp(2))
                })
            }
            grid.addView(row)
        }
        if (month == 2 && !yearMonth.isLeapYear) {
            grid.addView(ui.button(ui.context.getString(R.string.leap_day)) { editDay("02-29") })
        }
        renderResults()
    }
    private fun renderResults() {
        val query = search.text.toString().trim()
        results.removeAllViews()
        grid.visibility = if (query.isEmpty()) View.VISIBLE else View.GONE
        if (query.isEmpty()) return
        val matches = names().toSortedMap().filter { (date, value) ->
            value.contains(query, ignoreCase = true) || date.contains(query)
        }
        results.addView(ui.text(ui.context.resources.getQuantityString(R.plurals.result_count, matches.size, matches.size)))
        matches.forEach { (key, value) ->
            results.addView(ui.button("$key · $value") { editDay(key) })
        }
    }
    private fun editDay(key: String) {
        val body = ui.column().apply { setPadding(ui.dp(24), 0, ui.dp(24), 0) }
        body.addView(ui.text(ui.context.getString(R.string.edit_names_hint)))
        val field = ui.field(ui.context.getString(R.string.tab_name_days), names()[key].orEmpty()).apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            maxLines = 5
        }
        body.addView(field)
        val title = MonthDay.parse("--$key").atYear(2000)
            .format(DateTimeFormatter.ofPattern(ui.context.getString(R.string.month_day_pattern),
                ui.context.resources.configuration.locales[0]))
        val dialog = MaterialAlertDialogBuilder(ui.context).setTitle(title).setView(body)
            .setNegativeButton(ui.context.getString(R.string.cancel), null)
            .setNeutralButton(ui.context.getString(R.string.default_value), null)
            .setPositiveButton(ui.context.getString(R.string.apply), null).create()
        dialog.setOnShowListener {
            dialog.getButton(-3).setOnClickListener {
                field.setText(NameDayProvider.defaultNames[key].orEmpty())
            }
            dialog.getButton(-1).setOnClickListener {
                val raw = field.text.toString()
                val normalized = raw.split(",", "\n").map(String::trim).filter(String::isNotEmpty)
                    .distinct().joinToString(", ")
                if (normalized.length > 500 || normalized.contains("=")) {
                    field.error = ui.context.getString(R.string.name_validation)
                } else {
                    val updated = names().toMutableMap()
                    if (normalized.isEmpty()) updated.remove(key) else updated[key] = normalized
                    changed(updated)
                    render()
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
    }
}
