package com.tomika.dailywidget

import kotlin.math.ceil

/** Dimensions are launcher content bounds in dp, after Android's own widget padding. */
object WidgetLayout {
    fun panels(config: WidgetConfig): List<List<SectionType>> {
        val sections = config.sectionOrder.filter { config.visibility[it] == true }
        val dateGroup = sections.filter { it == SectionType.DATE || it == SectionType.NAME_DAY }
        return sections.mapNotNull { section ->
            when {
                section !in dateGroup -> listOf(section)
                section == dateGroup.first() -> dateGroup
                else -> null
            }
        }
    }

    fun rows(config: WidgetConfig, widthDp: Int, heightDp: Int): List<List<List<SectionType>>> {
        val panels = panels(config)
        if (panels.isEmpty()) return emptyList()
        val width = (widthDp - config.marginLeftDp - config.marginRightDp).coerceAtLeast(1)
        val height = (heightDp - config.marginTopDp - config.marginBottomDp).coerceAtLeast(1)
        val columns = when (config.layoutMode) {
            LayoutMode.VERTICAL -> 1
            LayoutMode.HORIZONTAL -> panels.size
            LayoutMode.GRID -> config.columns
            LayoutMode.AUTO -> {
                val fittingColumns = ((width + config.sectionGapDp) /
                    (config.minPanelWidthDp + config.sectionGapDp)).coerceAtLeast(1)
                val rowHeight = panels.flatten().maxOf { config.appearance(it).sizeSp } * 3 + config.sectionGapDp
                val fittingRows = (height / rowHeight).coerceAtLeast(1)
                ceil(panels.size.toDouble() / fittingRows).toInt().coerceAtMost(fittingColumns)
            }
        }.coerceIn(1, panels.size)
        return panels.chunked(columns)
    }
}
