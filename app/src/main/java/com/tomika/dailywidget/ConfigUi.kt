package com.tomika.dailywidget

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder

internal class ConfigUi(val context: Context) {
    fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
    fun color(attr: Int): Int = TypedValue().let {
        context.theme.resolveAttribute(attr, it, true)
        it.data
    }
    val foreground get() = color(android.R.attr.textColorPrimary)
    val accent get() = color(com.google.android.material.R.attr.colorPrimary)
    val surface get() = color(com.google.android.material.R.attr.colorSurface)
    fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    fun row() = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
    fun text(value: String, size: Float = 14f, bold: Boolean = false) = TextView(context).apply {
        text = value
        textSize = size
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(5), 0, dp(5))
    }
    fun button(value: String, action: () -> Unit) = MaterialButton(context, null,
        com.google.android.material.R.attr.borderlessButtonStyle).apply {
        text = value
        isAllCaps = false
        minHeight = dp(48)
        setOnClickListener { action() }
    }
    fun field(label: String, value: String = "") = EditText(context).apply {
        hint = label
        contentDescription = label
        setText(value)
        inputType = InputType.TYPE_CLASS_TEXT
        maxLines = 1
        minHeight = dp(48)
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
    }
    fun rounded(fill: Int, radius: Int = 16) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
    }
    fun card(): LinearLayout = column().apply {
        setPadding(dp(16), dp(12), dp(16), dp(12))
        background = rounded(surface)
        elevation = dp(1).toFloat()
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
    }
    fun addWeighted(row: LinearLayout, view: View, weight: Float = 1f) {
        row.addView(view, LinearLayout.LayoutParams(0, -2, weight))
    }
    fun slider(parent: LinearLayout, label: String, value: Int, min: Int, max: Int, change: (Int) -> Unit) {
        val title = text(context.getString(R.string.value_label, label, value))
        parent.addView(title)
        parent.addView(SeekBar(context).apply {
            this.max = max - min
            progress = value.coerceIn(min, max) - min
            contentDescription = label
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                    title.text = context.getString(R.string.value_label, label, progress + min)
                    if (fromUser) change(progress + min)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                override fun onStopTrackingTouch(bar: SeekBar?) = Unit
            })
        })
    }
    fun choice(parent: LinearLayout, label: String, values: List<String>, selected: Int, change: (Int) -> Unit) {
        parent.addView(text(label, bold = true))
        parent.addView(Spinner(context).apply {
            minimumHeight = dp(48)
            contentDescription = label
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, values)
            setSelection(selected)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, position: Int, id: Long) { change(position) }
                override fun onNothingSelected(p: AdapterView<*>?) = Unit
            }
        })
    }
    fun scroll(content: View) = ScrollView(context).apply {
        isFillViewport = true
        addView(content, ViewGroup.LayoutParams(-1, -2))
    }

    fun pickColor(title: String, initial: Int, allowAlpha: Boolean = false, selected: (Int) -> Unit) {
        val body = column().apply { setPadding(dp(24), dp(8), dp(24), 0) }
        var current = initial
        val sample = text(context.getString(R.string.color_sample), 20f, true).apply {
            gravity = Gravity.CENTER
            setTextColor(if (Color.luminance(initial or Color.BLACK) > 0.5) Color.BLACK else Color.WHITE)
            background = rounded(initial)
        }
        body.addView(sample, LinearLayout.LayoutParams(-1, dp(64)))
        val input = field(context.getString(R.string.color_hex_hint), String.format("#%08X", initial))
        body.addView(input)
        val colors = listOf("#111827", "#FFFFFF", "#475569", "#2563EB", "#7C3AED", "#DB2777", "#DC2626", "#D97706", "#15803D", "#0D9488")
        colors.chunked(5).forEach { palette ->
            val row = row()
            palette.forEach { hex ->
                val swatch = button("●") { input.setText(hex) }
                swatch.setTextColor(Color.parseColor(hex))
                swatch.contentDescription = context.getString(R.string.color_description, hex)
                swatch.backgroundTintList = ColorStateList.valueOf(Color.LTGRAY)
                addWeighted(row, swatch)
            }
            body.addView(row)
        }
        if (allowAlpha) slider(body, context.getString(R.string.opacity), Color.alpha(initial) * 100 / 255, 0, 100) {
            input.setText(String.format("#%08X", (current and 0x00FFFFFF) or ((it * 255 / 100) shl 24)))
        }
        val dialog = MaterialAlertDialogBuilder(context).setTitle(title).setView(body)
            .setNegativeButton(context.getString(R.string.cancel), null).setPositiveButton(context.getString(R.string.apply), null).create()
        input.doAfterTextChanged {
            val raw = it.toString().trim()
            val valid = raw.matches(Regex("#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})"))
            input.error = if (valid) null else context.getString(R.string.color_example)
            dialog.getButton(-1)?.isEnabled = valid
            if (valid) {
                current = Color.parseColor(raw)
                sample.background = rounded(current)
                sample.setTextColor(if (Color.luminance(current or Color.BLACK) > 0.5) Color.BLACK else Color.WHITE)
            }
        }
        dialog.setOnShowListener { dialog.getButton(-1).setOnClickListener { selected(current); dialog.dismiss() } }
        dialog.show()
    }
}
