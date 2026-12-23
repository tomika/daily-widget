package com.tomika.dailywidget

import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tomika.dailywidget.style.NameDaySource
import java.time.LocalDate
import java.time.Month
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/** A searchable list of the days of one month, with readable names and today highlighted. */
internal class NameDayCalendar(
    private val ui: ConfigUi,
    private var month: Int,
    private val names: () -> Map<String, String>,
    private val changed: (Map<String, String>) -> Unit,
    private val monthChanged: (Int) -> Unit
) {
    private val locale = ui.context.resources.configuration.locales[0]
    private val today = LocalDate.now()
    private val months = ui.row(8)
    private val monthScroll = ui.sideways(months)
    private val days = ui.column()
    private val dayScroll: ScrollView
    private val search = ui.field(ui.string(R.string.search_names)).apply { id = R.id.name_day_search }
    val view = ui.column(10)

    init {
        view.setPadding(ui.dp(16), 0, ui.dp(16), 0)
        view.addView(search, MATCH_PARENT, WRAP_CONTENT)
        view.addView(monthScroll)
        dayScroll = ui.scroll(days)
        view.addView(dayScroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        search.doAfterTextChanged { render() }
        render(jump = true)
    }

    private fun renderMonths() {
        months.removeAllViews()
        (1..12).forEach { number ->
            val chosen = number == month
            months.addView(ui.button(Month.of(number).getDisplayName(TextStyle.FULL_STANDALONE, locale),
                if (chosen) R.color.ui_selected else R.color.ui_soft, if (chosen) R.color.ui_on_selected else R.color.ui_ink) {
                month = number
                monthChanged(number)
                render(jump = true)
            }.apply { isSelected = chosen })
        }
    }

    /** [jump] brings the selected month and, in the current month, today into view. */
    fun render(jump: Boolean = false) {
        val query = search.text.toString().trim()
        monthScroll.visibility = if (query.isEmpty()) HorizontalScrollView.VISIBLE else HorizontalScrollView.GONE
        renderMonths()
        days.removeAllViews()
        if (query.isNotEmpty()) {
            val matches = names().toSortedMap().filter { (date, value) -> value.contains(query, true) || date.contains(query) }
            days.addView(ui.caption(ui.context.resources.getQuantityString(R.plurals.result_count, matches.size, matches.size)))
            matches.keys.forEach { days.addView(day(it, true)) }
            return
        }
        // February always lists the 29th, so that its names can be edited in any year.
        val keys = (1..Month.of(month).maxLength()).map { NameDaySource.key(LocalDate.of(2024, month, it)) }
        val rows = keys.map { day(it, false) }
        rows.forEach { days.addView(it, MATCH_PARENT, WRAP_CONTENT) }
        if (jump) view.post {
            months.getChildAt(month - 1)?.let { monthScroll.scrollTo(it.left - ui.dp(60), 0) }
            dayScroll.scrollTo(0, if (month == today.monthValue) rows[today.dayOfMonth - 1].top - ui.dp(120) else 0)
        }
    }

    private fun day(key: String, withMonth: Boolean): LinearLayout {
        val date = MonthDay.parse("--$key")
        val current = key == NameDaySource.key(today)
        val name = names()[key].orEmpty()
        val leapDay = key == "02-29" && !today.isLeapYear
        val weekday = if (leapDay) ui.string(R.string.leap_day)
            else date.atYear(today.year).dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, locale)
        var detail = if (withMonth) title(date) else weekday
        if (current) detail = ui.string(R.string.today_prefix, detail)
        if (name != NameDayProvider.defaultNames[key].orEmpty()) detail = ui.string(R.string.edited_suffix, detail)
        val tint = if (current) R.color.today_ink else R.color.ui_ink
        return ui.row(14).apply {
            minimumHeight = ui.dp(if (current) 76 else 60)
            setPadding(ui.dp(8), ui.dp(6), ui.dp(12), ui.dp(6))
            ui.pressable(this, 16)
            if (current) background = ui.rounded(ui.color(R.color.today_fill), 18)
            addView(ui.text(date.dayOfMonth.toString(), if (current) 36f else 26f, true, tint).apply {
                gravity = Gravity.CENTER
                typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
            }, LinearLayout.LayoutParams(ui.dp(50), WRAP_CONTENT))
            addView(ui.column().apply {
                addView(ui.text(name.ifBlank { ui.string(R.string.no_name_day) }, if (current) 20f else 17f, true, tint))
                addView(ui.text(detail, 14f, tint = if (current) tint else R.color.ui_sub))
            }, ui.weighted())
            addView(ui.icon(R.drawable.ic_edit, 20).apply { if (current) setColorFilter(ui.color(tint)) })
            contentDescription = ui.string(R.string.edit_day_description,
                Month.of(date.monthValue).getDisplayName(TextStyle.FULL_STANDALONE, locale), date.dayOfMonth, "$name, $detail")
            isFocusable = true
            setOnClickListener { edit(key) }
        }
    }

    private fun title(date: MonthDay) =
        date.atYear(2024).format(DateTimeFormatter.ofPattern(ui.string(R.string.month_day_pattern), locale))

    private fun edit(key: String) {
        val body = ui.column(10).apply { setPadding(ui.dp(24), ui.dp(8), ui.dp(24), 0) }
        body.addView(ui.caption(ui.string(R.string.edit_names_hint)))
        val field = ui.field(ui.string(R.string.name_days), names()[key].orEmpty()).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            maxLines = 5
        }
        body.addView(field)
        val dialog = MaterialAlertDialogBuilder(ui.context).setTitle(title(MonthDay.parse("--$key"))).setView(body)
            .setNegativeButton(R.string.cancel, null).setNeutralButton(R.string.default_value, null)
            .setPositiveButton(R.string.apply, null).create()
        dialog.setOnShowListener {
            dialog.getButton(-3).setOnClickListener { field.setText(NameDayProvider.defaultNames[key].orEmpty()) }
            dialog.getButton(-1).setOnClickListener {
                val normalized = field.text.toString().split(",", "\n").map(String::trim).filter(String::isNotEmpty)
                    .distinct().joinToString(", ")
                if (normalized.length > 500 || normalized.contains("=")) {
                    field.error = ui.string(R.string.name_validation)
                } else {
                    changed(if (normalized.isEmpty()) names() - key else names() + (key to normalized))
                    render()
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
    }
}
