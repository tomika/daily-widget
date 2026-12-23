package com.tomika.dailywidget

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import com.tomika.dailywidget.style.AppOption
import com.tomika.dailywidget.style.Choice
import com.tomika.dailywidget.style.ChoiceOption
import com.tomika.dailywidget.style.ColorOption
import com.tomika.dailywidget.style.ElementSpec
import com.tomika.dailywidget.style.FontOption
import com.tomika.dailywidget.style.NumberOption
import com.tomika.dailywidget.style.NumberUnit
import com.tomika.dailywidget.style.Option
import com.tomika.dailywidget.style.OrderOption
import com.tomika.dailywidget.style.PaletteOption
import com.tomika.dailywidget.style.PlaceOption
import com.tomika.dailywidget.style.Setting
import com.tomika.dailywidget.style.SharedOptions
import com.tomika.dailywidget.style.TextOption
import com.tomika.dailywidget.style.ToggleOption
import com.tomika.dailywidget.style.Values
import com.tomika.dailywidget.style.WidgetFont
import com.tomika.dailywidget.style.WidgetSettings

/** Builds the controls of any style from its setting descriptors. New styles need no code here. */
internal class SettingControls(
    private val ui: ConfigUi,
    private val settings: () -> WidgetSettings,
    private val dark: () -> Boolean,
    /** Stands in for the place picker while the place follows the device. */
    private val devicePlace: () -> View?,
    /** [structural] changes may alter other controls, so they have to be rebuilt. */
    private val change: (settings: WidgetSettings, structural: Boolean) -> Unit
) {
    private val values: Values get() = settings().resolve()

    fun add(parent: LinearLayout, element: ElementSpec, advanced: Boolean) {
        val current = values
        element.settings.filter { (advanced || !it.traits.advanced) && it.traits.visible(current) }
            .forEach { parent.addView(control(it), MATCH_PARENT, WRAP_CONTENT) }
    }

    fun toggle(element: ElementSpec): View? = element.toggle?.let { option ->
        ui.switch(ui.string(R.string.show_section, ui.string(element.label)), values[option]) { set(option, it, true) }
    }

    /** The two most telling values of an element, for the list of all settings. */
    fun summary(element: ElementSpec): String {
        val current = values
        if (element == SharedOptions.tapping) return ui.string(R.string.tap_summary)
        if (element == SharedOptions.dismissal) return element.settings.filterIsInstance<ChoiceOption<*>>()
            .joinToString("\n") { "${ui.string(it.label)}: ${label(it, current).lowercase()}" }
        if (element.toggle?.let { current[it] } == false) return ui.string(R.string.hidden)
        val all = element.settings.filter { !it.traits.advanced && it.traits.visible(current) }.mapNotNull { setting ->
            when (setting) {
                is PaletteOption -> ui.string(current[setting].label)
                is ChoiceOption<*> -> label(setting, current)
                is NumberOption -> number(setting.unit, current[setting])
                else -> null
            }?.let { it to ((setting as? NumberOption)?.unit == NumberUnit.PERCENT) }
        }
        // A percentage alone says little, so it is only used when nothing better is left.
        return all.sortedBy { (_, percent) -> percent && all.size > 2 }.take(2).joinToString(", ") { it.first }
    }

    private fun <T : Any> label(option: ChoiceOption<T>, values: Values) =
        values[option].let { value -> ui.string(option.choices.first { it.value == value }.label) }

    private fun <T : Any> set(option: Option<T>, value: T, structural: Boolean = false) =
        change(settings().with(option, value), structural)

    private fun number(unit: NumberUnit, value: Int): String = when (unit) {
        NumberUnit.SP -> ui.string(R.string.unit_sp, value)
        NumberUnit.DP -> ui.string(R.string.unit_dp, value)
        NumberUnit.PERCENT -> ui.string(R.string.unit_percent, value)
        NumberUnit.HOURS -> if (value > 0 && value % 24 == 0) number(NumberUnit.DAYS, value / 24)
            else ui.context.resources.getQuantityString(R.plurals.unit_hours, value, value)
        NumberUnit.DAYS -> ui.context.resources.getQuantityString(R.plurals.unit_days, value, value)
        NumberUnit.COUNT -> ui.string(R.string.unit_count, value)
    }

    private fun control(setting: Setting): View = when (setting) {
        is ToggleOption -> ui.string(setting.label).let { label ->
            ui.labelled(label, ui.switch(label, values[setting]) { set(setting, it, true) })
        }
        is NumberOption -> if (setting.slider) slider(setting) else stepper(setting)
        is ChoiceOption<*> -> choices(setting)
        is FontOption -> {
            val fonts = WidgetFont.entries
            ui.segments(ui.string(setting.label), fonts.map { ui.string(it.label) }, fonts.indexOf(values[setting]),
                fonts.map { Typeface.create(it.family, Typeface.NORMAL) }) { set(setting, fonts[it], true) }
        }
        is PaletteOption -> palettes(setting)
        is ColorOption -> colors(setting)
        is TextOption -> field(setting)
        is OrderOption -> order(setting)
        is PlaceOption -> devicePlace() ?: picked(setting, values[setting].name) { pickers.place { set(setting, it, true) } }
        is AppOption -> picked(setting, InstalledApps.find(ui.context, values[setting])?.label.orEmpty()) { pickers.app { set(setting, it, true) } }
    }

    private val pickers = Pickers(ui)

    /** A setting that is chosen in a dialog; the button shows the current choice. */
    private fun picked(setting: Setting, value: String, pick: () -> Unit): View {
        val label = ui.string(setting.label)
        return ui.labelled(label, ui.button(value.ifEmpty { ui.string(R.string.pick) }) { pick() }.apply {
            contentDescription = "$label: $text"
        })
    }

    private fun titled(label: Int, view: View) = ui.column(6).apply {
        addView(ui.caption(ui.string(label)))
        addView(view, MATCH_PARENT, WRAP_CONTENT)
    }

    private fun <T : Any> choices(option: ChoiceOption<T>): View {
        val list: List<Choice<T>> = option.choices
        val current = values[option]
        return titled(option.label, ui.segments(ui.string(option.label), list.map { ui.string(it.label) },
            list.indexOfFirst { it.value == current }) { set(option, list[it].value, true) })
    }

    private fun slider(option: NumberOption) = ui.slider(ui.string(option.label), values[option], option.min, option.max, option.step,
        { number(option.unit, it) }) { set(option, it) }

    private fun stepper(option: NumberOption): View = ui.row(6).apply {
        val label = ui.string(option.label)
        minimumHeight = ui.dp(48)
        addView(ui.caption(label), ui.weighted())
        option.companions.forEach { addView(letter(it)) }
        val shown = ui.text(number(option.unit, values[option]), 15f, true).apply {
            gravity = Gravity.CENTER
            minWidth = ui.dp(58)
        }
        fun step(direction: Int) {
            val current = values[option]
            // Large sizes move faster, otherwise they would take dozens of taps.
            val next = when {
                option.stops.isEmpty() -> (current + direction * if (option.unit == NumberUnit.SP && current >= 30) 2 else option.step)
                    .coerceIn(option.min, option.max)
                direction > 0 -> option.stops.firstOrNull { it > current } ?: current
                else -> option.stops.lastOrNull { it < current } ?: current
            }
            if (next == current) return
            set(option, next)
            shown.text = number(option.unit, next)
        }
        addView(repeating(ui.iconButton(R.drawable.ic_remove, ui.string(R.string.decrease, label)) { step(-1) }))
        addView(shown)
        addView(repeating(ui.iconButton(R.drawable.ic_add, ui.string(R.string.increase, label)) { step(1) }))
    }

    /** Keeps stepping while the button is held down. */
    @SuppressLint("ClickableViewAccessibility")
    private fun repeating(button: View) = button.apply {
        val again = object : Runnable {
            override fun run() { if (isPressed && isAttachedToWindow) { performClick(); postDelayed(this, 70) } }
        }
        setOnLongClickListener { post(again); true }
        setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) removeCallbacks(again)
            false
        }
    }

    private fun letter(option: ToggleOption): View {
        val on = values[option]
        val label = ui.string(option.label)
        return ui.button(label.take(1), if (on) R.color.ui_selected else R.color.ui_soft,
            if (on) R.color.ui_on_selected else R.color.ui_ink) { set(option, !on, true) }.apply {
            typeface = Typeface.create(Typeface.DEFAULT, if (option.id.endsWith("italic")) Typeface.ITALIC else Typeface.BOLD)
            contentDescription = label
            isSelected = on
            setPadding(0, 0, 0, 0)
            minWidth = 0
            minimumWidth = 0
            layoutParams = LinearLayout.LayoutParams(ui.dp(48), ui.dp(48))
        }
    }

    private fun palettes(option: PaletteOption): View {
        val current = values[option]
        val row = ui.row()
        option.palettes.forEach { palette ->
            val tones = palette.tones(dark())
            row.addView(ui.swatch(ui.string(R.string.named_color, ui.string(option.label), ui.string(palette.label)),
                tones.accent, tones.background, palette == current) { set(option, palette, true) },
                LinearLayout.LayoutParams(ui.dp(50), ui.dp(50)))
        }
        return titled(option.label, ui.sideways(row))
    }

    private fun colors(option: ColorOption): View {
        val label = ui.string(option.label)
        val current = values.color(option, dark())
        val tones = values[settings().style.palette].tones(dark())
        val offered = (if (option.surface) listOf(tones.accent, tones.row, tones.background, Color.WHITE, 0xFF1B1530.toInt(),
            0xFF2446C8.toInt(), 0xFF1F6B4A.toInt())
        else listOf(tones.ink, tones.icon, tones.onAccent, Color.WHITE, 0xFF1D1B1A.toInt(), 0xFFC4161C.toInt(),
            0xFF0B57D0.toInt())).distinct().take(4)
        fun pick(color: Int) = change(settings().withColor(option, dark(), color), true)
        val row = ui.row()
        (if (current in offered) offered else offered.take(3) + current).forEach { color ->
            row.addView(ui.swatch(ui.string(R.string.named_color, label, String.format("#%06X", color and 0xFFFFFF)), color,
                selected = color == current) { pick(color) }, LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)))
        }
        row.addView(ui.iconButton(R.drawable.ic_add, ui.string(R.string.custom_color, label)) { ui.pickColor(label, current, ::pick) })
        return ui.labelled(label, row)
    }

    private fun field(option: TextOption): View {
        val label = ui.string(option.label)
        val field = ui.field(label, values[option], if (option.hint != 0) ui.string(option.hint) else label)
        if (option.address) field.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        field.filters = arrayOf(android.text.InputFilter.LengthFilter(option.maxLength))
        field.doAfterTextChanged {
            val text = it.toString()
            if (option.valid(text)) {
                field.error = null
                set(option, text)
            } else field.error = ui.string(option.error)
        }
        return titled(option.label, field)
    }

    private fun order(option: OrderOption): View {
        val current = values[option]
        val list = ui.column()
        current.forEachIndexed { index, id ->
            val name = ui.string(option.items.first { it.value == id }.label)
            fun move(by: Int) = set(option, current.toMutableList().apply { add(index + by, removeAt(index)) }, true)
            list.addView(ui.row(6).apply {
                addView(ui.text(name), ui.weighted())
                addView(ui.iconButton(R.drawable.ic_up, "$name: ${ui.string(R.string.move_up)}") { move(-1) }.enabled(index > 0))
                addView(ui.iconButton(R.drawable.ic_expand, "$name: ${ui.string(R.string.move_down)}") { move(1) }
                    .enabled(index < current.lastIndex))
                setPadding(0, ui.dp(3), 0, ui.dp(3))
            })
        }
        return titled(option.label, list)
    }

    private fun View.enabled(value: Boolean) = apply { isEnabled = value; alpha = if (value) 1f else .35f }
}
