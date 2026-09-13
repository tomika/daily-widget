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
    private val search = ui.field("Név vagy dátum keresése (pl. Anna, 07-26)")
    private val months = (1..12).map {
        java.time.Month.of(it).getDisplayName(java.time.format.TextStyle.FULL, Locale("hu"))
            .replaceFirstChar(Char::titlecase)
    }
    init {
        view.addView(ui.text("Névnapnaptár", 24f, true))
        view.addView(ui.text("Koppints egy napra a nevek szerkesztéséhez. A módosítások minden évben érvényesek."))
        view.addView(search)
        search.doAfterTextChanged { renderResults() }
        val navigation = ui.row()
        navigation.addView(ui.button("‹") { changeMonth(-1) }.apply { contentDescription = "Előző hónap" })
        ui.addWeighted(navigation, title)
        navigation.addView(ui.button("›") { changeMonth(1) }.apply { contentDescription = "Következő hónap" })
        view.addView(navigation)
        view.addView(ui.button("Ugrás a mai naphoz") {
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
        MaterialAlertDialogBuilder(ui.context).setTitle("Hónap kiválasztása")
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
        listOf("H", "K", "Sze", "Cs", "P", "Szo", "V").forEach {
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
                        contentDescription = "${months[month - 1]} $day: ${name.ifBlank { "nincs adat" }}. Szerkesztés"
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
            grid.addView(ui.button("Február 29. · szökőévi bejegyzés") { editDay("02-29") })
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
        results.addView(ui.text("${matches.size} találat"))
        matches.forEach { (key, value) ->
            results.addView(ui.button("$key · $value") { editDay(key) })
        }
    }
    private fun editDay(key: String) {
        val body = ui.column().apply { setPadding(ui.dp(24), 0, ui.dp(24), 0) }
        body.addView(ui.text("Nevek vesszővel elválasztva. Az üres mező törli a nap bejegyzését."))
        val field = ui.field("Névnapok", names()[key].orEmpty()).apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            maxLines = 5
        }
        body.addView(field)
        val title = MonthDay.parse("--$key").atYear(2000)
            .format(DateTimeFormatter.ofPattern("MMMM d.", Locale("hu")))
        val dialog = MaterialAlertDialogBuilder(ui.context).setTitle(title).setView(body)
            .setNegativeButton("Mégse", null)
            .setNeutralButton("Alapérték", null)
            .setPositiveButton("Alkalmaz", null).create()
        dialog.setOnShowListener {
            dialog.getButton(-3).setOnClickListener {
                field.setText(NameDayProvider.defaultNames[key].orEmpty())
            }
            dialog.getButton(-1).setOnClickListener {
                val raw = field.text.toString()
                val normalized = raw.split(",", "\n").map(String::trim).filter(String::isNotEmpty)
                    .distinct().joinToString(", ")
                if (normalized.length > 500 || normalized.contains("=")) {
                    field.error = "Legfeljebb 500 karakter, egyenlőségjel nélkül."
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
