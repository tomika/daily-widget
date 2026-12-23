package com.tomika.dailywidget

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.switchmaterial.SwitchMaterial
import java.util.Locale
import kotlin.math.roundToInt

/** The visual vocabulary of the configuration screens. */
internal class ConfigUi(val context: Context) {
    fun dp(value: Int) = (value * context.resources.displayMetrics.density).roundToInt()
    fun color(@ColorRes id: Int) = ContextCompat.getColor(context, id)
    fun string(id: Int, vararg args: Any): String = context.getString(id, *args)

    fun column(gap: Int = 0) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        spaced(gap)
    }
    /** Content of a page; galleries in it may extend over its margins. */
    fun page(gap: Int = 0) = column(gap).apply {
        clipChildren = false
        clipToPadding = false
    }
    fun row(gap: Int = 0) = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; spaced(gap) }
    private fun LinearLayout.spaced(gap: Int) {
        if (gap == 0) return
        dividerDrawable = GradientDrawable().apply { setSize(dp(gap), dp(gap)); setColor(Color.TRANSPARENT) }
        showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
    }
    fun weighted(height: Int = WRAP_CONTENT) = LinearLayout.LayoutParams(0, height, 1f)

    fun rounded(fill: Int, radius: Int) = GradientDrawable().apply { setColor(fill); cornerRadius = dp(radius).toFloat() }
    private fun ripple(content: Drawable?, radius: Int) = RippleDrawable(
        ColorStateList.valueOf((color(R.color.ui_ink) and 0x00FFFFFF) or 0x24000000), content, rounded(Color.WHITE, radius))
    fun pressable(view: View, radius: Int = 12) { view.background = ripple(null, radius) }

    fun text(value: CharSequence, size: Float = 16f, bold: Boolean = false, @ColorRes tint: Int = R.color.ui_ink) =
        TextView(context).apply {
            text = value
            textSize = size
            setTextColor(color(tint))
            if (bold) typeface = Typeface.create(typeface, Typeface.BOLD)
        }
    fun heading(value: String, size: Float = 22f) = text(value, size, true).apply { ViewCompat.setAccessibilityHeading(this, true) }
    fun caption(value: String) = text(value, 14f, tint = R.color.ui_sub)

    fun button(value: String, @ColorRes fill: Int = R.color.ui_soft, @ColorRes tint: Int = R.color.ui_ink, action: () -> Unit) =
        AppCompatButton(context, null, 0).apply {
            text = value
            textSize = 15f
            gravity = Gravity.CENTER
            isAllCaps = false
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(color(tint))
            background = ripple(rounded(color(fill), 24), 24)
            minHeight = dp(48)
            setPadding(dp(18), dp(8), dp(18), dp(8))
            setOnClickListener { action() }
        }
    fun primary(value: String, action: () -> Unit) = button(value, R.color.ui_accent, R.color.ui_on_accent, action)

    fun iconButton(@DrawableRes icon: Int, label: String, fill: Int? = color(R.color.ui_soft), tint: Int = color(R.color.ui_ink),
                   action: () -> Unit) = ImageButton(context).apply {
        setImageResource(icon)
        setColorFilter(tint)
        contentDescription = label
        background = ripple(fill?.let { rounded(it, 24) }, 24)
        setPadding(dp(12), dp(12), dp(12), dp(12))
        scaleType = ImageView.ScaleType.FIT_CENTER
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
        setOnClickListener { action() }
    }
    fun icon(@DrawableRes icon: Int, size: Int = 22) = ImageView(context).apply {
        setImageResource(icon)
        setColorFilter(color(R.color.ui_sub))
        layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
    }

    /** One of several choices; the selected one is filled and announced as selected. */
    fun segments(name: String, labels: List<String>, selected: Int, fonts: List<Typeface>? = null, change: (Int) -> Unit) = row().apply {
        background = rounded(color(R.color.ui_soft), 14)
        setPadding(dp(4), dp(4), dp(4), dp(4))
        contentDescription = name
        labels.forEachIndexed { index, label ->
            addView(AppCompatButton(context, null, 0).apply {
                text = label
                textSize = 14f
                isAllCaps = false
                gravity = Gravity.CENTER
                maxLines = 2
                minHeight = dp(44)
                setPadding(dp(6), 0, dp(6), 0)
                typeface = fonts?.get(index) ?: Typeface.DEFAULT
                val chosen = index == selected
                isSelected = chosen
                contentDescription = "$name: $label"
                setTextColor(color(if (chosen) R.color.ui_on_selected else R.color.ui_ink))
                background = ripple(if (chosen) rounded(color(R.color.ui_selected), 11) else null, 11)
                setOnClickListener { if (!chosen) change(index) }
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, 1f))
        }
    }

    fun switch(name: String, checked: Boolean, change: (Boolean) -> Unit) = SwitchMaterial(context).apply {
        contentDescription = name
        isChecked = checked
        minHeight = dp(48)
        setOnCheckedChangeListener { _, value -> change(value) }
    }

    fun labelled(label: String, control: View) = row(12).apply {
        minimumHeight = dp(48)
        addView(caption(label), weighted())
        addView(control)
    }

    fun slider(label: String, value: Int, min: Int, max: Int, step: Int, format: (Int) -> String, change: (Int) -> Unit) = row(8).apply {
        minimumHeight = dp(48)
        addView(caption(label), LinearLayout.LayoutParams(dp(96), WRAP_CONTENT))
        val number = text(format(value), 15f, true).apply { gravity = Gravity.END }
        addView(SeekBar(context).apply {
            this.max = (max - min) / step
            progress = (value - min) / step
            contentDescription = label
            minimumHeight = dp(48)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    number.text = format(min + progress * step)
                    if (fromUser) change(min + progress * step)
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        }, weighted())
        addView(number, LinearLayout.LayoutParams(dp(56), WRAP_CONTENT))
    }

    fun field(label: String, value: String = "", hint: String = label) = EditText(context).apply {
        this.hint = hint
        contentDescription = label
        setText(value)
        inputType = InputType.TYPE_CLASS_TEXT
        maxLines = 1
        textSize = 16f
        setTextColor(color(R.color.ui_ink))
        setHintTextColor(color(R.color.ui_sub))
        background = rounded(color(R.color.ui_soft), 14)
        setPadding(dp(14), dp(12), dp(14), dp(12))
        minHeight = dp(48)
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
    }

    fun scroll(content: View) = ScrollView(context).apply {
        isFillViewport = true
        addView(content, MATCH_PARENT, WRAP_CONTENT)
    }
    fun sideways(content: View) = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        addView(content)
    }

    fun swatch(name: String, first: Int, second: Int = first, selected: Boolean, action: () -> Unit) = ImageButton(context).apply {
        setImageDrawable(SwatchDrawable(first, second, selected, color(R.color.ui_accent), color(R.color.ui_sub),
            context.resources.displayMetrics.density))
        scaleType = ImageView.ScaleType.FIT_XY
        setPadding(0, 0, 0, 0)
        contentDescription = name
        isSelected = selected
        background = ripple(null, 24)
        setOnClickListener { action() }
    }

    fun pickColor(title: String, initial: Int, selected: (Int) -> Unit) {
        val body = column(12).apply { setPadding(dp(24), dp(8), dp(24), 0) }
        fun hex(color: Int) = String.format(Locale.ROOT, "#%06X", color and 0xFFFFFF)
        var current = initial or (0xFF shl 24)
        val sample = text(string(R.string.color_sample), 20f, true).apply { gravity = Gravity.CENTER }
        fun show() {
            sample.background = rounded(current, 14)
            sample.setTextColor(if (Color.luminance(current) > 0.4) Color.BLACK else Color.WHITE)
        }
        show()
        body.addView(sample, LinearLayout.LayoutParams(MATCH_PARENT, dp(56)))
        val input = field(string(R.string.color_hex_hint), hex(current))
        val hsv = FloatArray(3).also { Color.colorToHSV(current, it) }
        val bars = listOf(360, 100, 100).mapIndexed { index, max ->
            SeekBar(context).apply {
                this.max = max
                progress = if (index == 0) hsv[0].roundToInt() else (hsv[index] * 100).roundToInt()
                contentDescription = string(listOf(R.string.hue, R.string.saturation, R.string.brightness)[index])
                minimumHeight = dp(44)
            }
        }
        var typing = true
        bars.forEachIndexed { index, bar ->
            bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(view: SeekBar, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    hsv[index] = if (index == 0) progress.toFloat() else progress / 100f
                    current = Color.HSVToColor(hsv)
                    typing = false
                    input.setText(hex(current))
                    typing = true
                    show()
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
            body.addView(caption(bar.contentDescription.toString()))
            body.addView(bar)
        }
        body.addView(input)
        val dialog = MaterialAlertDialogBuilder(context).setTitle(title).setView(scroll(body))
            .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.apply) { _, _ -> selected(current) }.create()
        input.doAfterTextChanged {
            val raw = it.toString().trim()
            val valid = raw.matches(Regex("#[0-9a-fA-F]{6}"))
            input.error = if (valid) null else string(R.string.color_example)
            dialog.getButton(-1)?.isEnabled = valid
            if (valid && typing) {
                current = Color.parseColor(raw)
                Color.colorToHSV(current, hsv)
                bars.forEachIndexed { index, bar -> bar.progress = if (index == 0) hsv[0].roundToInt() else (hsv[index] * 100).roundToInt() }
                show()
            }
        }
        dialog.show()
    }
}
