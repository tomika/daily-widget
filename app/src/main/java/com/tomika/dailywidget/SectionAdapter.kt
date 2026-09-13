package com.tomika.dailywidget

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.PopupMenu
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.switchmaterial.SwitchMaterial

internal class SectionAdapter(
    private val ui: ConfigUi,
    private val config: () -> WidgetConfig,
    private val update: (WidgetConfig) -> Unit,
    private val edit: (SectionType) -> Unit
) : RecyclerView.Adapter<SectionAdapter.Holder>() {
    class Holder(val card: LinearLayout) : RecyclerView.ViewHolder(card)

    val touchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
        override fun onMove(list: RecyclerView, from: RecyclerView.ViewHolder, to: RecyclerView.ViewHolder): Boolean {
            val start = from.bindingAdapterPosition
            val end = to.bindingAdapterPosition
            if (start < 0 || end < 0) return false
            move(start, end)
            return true
        }
        override fun onSwiped(holder: RecyclerView.ViewHolder, direction: Int) = Unit
        override fun isLongPressDragEnabled() = true
    })

    private fun move(start: Int, end: Int) {
        val order = config().sectionOrder.toMutableList()
        order.add(end, order.removeAt(start))
        update(config().copy(sectionOrder = order))
        notifyItemMoved(start, end)
    }
    override fun getItemCount() = config().sectionOrder.size
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        return Holder(ui.card().apply {
            layoutParams = RecyclerView.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(10) }
        })
    }
    @SuppressLint("ClickableViewAccessibility")
    override fun onBindViewHolder(holder: Holder, position: Int) {
        val section = config().sectionOrder[position]
        val appearance = config().appearance(section)
        holder.card.removeAllViews()
        val row = ui.row()
        val handle = ui.button("☰") {}
        handle.contentDescription = "${section.label} átrendezése; húzd vagy koppints"
        handle.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) touchHelper.startDrag(holder)
            false
        }
        handle.setOnClickListener {
            PopupMenu(ui.context, handle).apply {
                menu.add("Feljebb").isEnabled = holder.bindingAdapterPosition > 0
                menu.add("Lejjebb").isEnabled = holder.bindingAdapterPosition < itemCount - 1
                setOnMenuItemClickListener {
                    val start = holder.bindingAdapterPosition
                    if (start >= 0) move(start, start + if (it.title == "Feljebb") -1 else 1)
                    true
                }
            }.show()
        }
        row.addView(handle, LinearLayout.LayoutParams(ui.dp(52), ui.dp(52)))
        val title = ui.button(section.label) { edit(section) }
        title.gravity = android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL
        ui.addWeighted(row, title)
        row.addView(SwitchMaterial(ui.context).apply {
            contentDescription = "${section.label} megjelenítése"
            isChecked = config().visibility[section] == true
            setOnCheckedChangeListener { _, enabled ->
                update(config().copy(visibility = config().visibility + (section to enabled)))
            }
        })
        holder.card.addView(row)
        holder.card.addView(ui.text("${appearance.sizeSp} sp  ·  ${familyLabel(appearance.family)}  ·  Betű és szín szerkesztése", 12f).apply {
            setOnClickListener { edit(section) }
        })
    }
}

internal val fontFamilies = listOf("sans-serif", "serif", "monospace", "sans-serif-condensed")
internal val fontLabels = listOf("Modern", "Talpas", "Írógép", "Keskeny")
internal fun familyLabel(family: String) = fontLabels[fontFamilies.indexOf(family).coerceAtLeast(0)]
