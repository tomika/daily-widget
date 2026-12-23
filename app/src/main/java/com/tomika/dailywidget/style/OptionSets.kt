package com.tomika.dailywidget.style

import com.tomika.dailywidget.R

// Building blocks shared by the styles' setting lists.

/** The font, size, emphasis and color of one element. */
class TypeOptions(val size: NumberOption, val bold: ToggleOption, val italic: ToggleOption,
                  val font: FontOption, val color: ColorOption) {
    val settings: List<Setting> = listOf(size, font, color)
    fun look(s: Scene) = TextLook(s.values[font], s.values[size].toFloat(), s.values[bold], s.values[italic], s.color(color))
}

internal fun typeIds(id: String) = listOf("$id.size", "$id.bold", "$id.italic", "$id.font")

internal fun type(id: String, min: Int, max: Int, size: (Values) -> Int, bold: (Values) -> Boolean, italic: (Values) -> Boolean,
                  font: (Values) -> WidgetFont, color: (Values, Tones) -> Int): TypeOptions {
    val boldOption = ToggleOption("$id.bold", R.string.style_bold, default = bold)
    val italicOption = ToggleOption("$id.italic", R.string.style_italic, default = italic)
    return TypeOptions(NumberOption("$id.size", R.string.size, min, max, NumberUnit.SP,
        companions = listOf(boldOption, italicOption), default = size),
        boldOption, italicOption, FontOption("$id.font", R.string.font_family, default = font),
        ColorOption("$id.color", R.string.text_color, derive = color))
}

internal fun <E : Enum<E>> choice(id: String, label: Int, values: List<E>, labels: List<Int>, traits: Traits = Traits(),
                                  default: (Values) -> E) =
    ChoiceOption(id, label, values.zip(labels) { value, text -> Choice(value, text) }, { it.name }, traits, default)

internal fun opacity(id: String, traits: Traits = Traits(), default: (Values) -> Int) =
    NumberOption(id, R.string.opacity, 0, 100, NumberUnit.PERCENT, traits = traits, default = default)

internal fun affix(id: String, label: Int, visible: (Values) -> Boolean = { true }) =
    TextOption(id, label, traits = Traits(advanced = true, visible = visible))
