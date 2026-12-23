package com.tomika.dailywidget.style

import com.tomika.dailywidget.R
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class NatureStyleTest {
    private val nature = WidgetSettings(NatureStyle.id)
    private fun WidgetPlan.pictures() = items.filterIsInstance<Picture>()

    @Test fun showsTheDateOnWoodNextToTheNameAndTheLists() {
        val texts = nature.plan(420, 180).texts
        assertTrue(texts.toString(), texts.containsAll(listOf("23", "december", "szerda", "Viktória", "Karácsonyi vásár")))
        assertTrue(R.drawable.wood_slice in nature.plan(420, 180).pictures().map { it.drawable })
    }

    @Test fun onlyTheBranchReactsToTouchAndItIsDrawnBehindTheTexts() {
        for ((width, height) in listOf(420 to 180, 358 to 260, 358 to 78, 170 to 170, 80 to 80)) {
            val plan = nature.plan(width, height)
            val branch = plan.pictures().single { it.touchLabel != 0 }
            assertEquals(R.drawable.branch_spring_touch, branch.drawable)
            assertTrue(plan.items.indexOf(branch) < plan.items.indexOfFirst { it is Label })
            assertEquals("$width×$height", NatureStyle.BRANCH, plan.elementAt(width - 3f, 3f))
            val twigs = plan.zones.single { it.element == NatureStyle.BRANCH }.bounds
            assertTrue("$width×$height", plan.dates.none { it.right > twigs.left + .1f && it.top < twigs.bottom - .1f })
        }
    }

    @Test fun textsStayClearOfTheBlossoms() {
        for (width in 112..420 step 7) for (height in 60..420 step 7) {
            val plan = nature.plan(width, height)
            val twigs = plan.zones.singleOrNull { it.element == NatureStyle.BRANCH }?.bounds
            // A branch smaller than 30 dp would be unrecognizable, so it is left out.
            if (twigs == null) { assertTrue("$width×$height", width < 130); continue }
            plan.labels.forEach {
                val x = minOf(it.bounds.right, twigs.right) - maxOf(it.bounds.left, twigs.left)
                val y = minOf(it.bounds.bottom, twigs.bottom) - maxOf(it.bounds.top, twigs.top)
                assertFalse("$width×$height $it", x > 1 && y > 1)
            }
        }
    }

    @Test fun theBranchFollowsTheCalendarWhenAsked() {
        val byDate = nature.with(NatureStyle.branchLook, BranchLook.AUTO)
        assertEquals(R.drawable.branch_winter_touch, byDate.plan(358, 170).pictures().single { it.touchLabel != 0 }.drawable)
        val seasons = (1..12).map { Season.of(LocalDate.of(2027, it, 15)) }
        assertEquals(List(2) { Season.WINTER } + List(3) { Season.SPRING } + List(3) { Season.SUMMER } +
            List(3) { Season.AUTUMN } + Season.WINTER, seasons)
    }

    @Test fun theBranchCanBeKeptStill() {
        val still = nature.with(NatureStyle.branchTouch, false).plan(358, 170)
        assertEquals(nature.plan(358, 170).pictures().size, still.pictures().size)
        assertTrue(still.pictures().all { it.touchLabel == 0 })
    }

    @Test fun hiddenPartsLeaveTheirPlaceToTheRest() {
        val plain = nature.with(NatureStyle.branchOn, false).with(NatureStyle.dateOn, false).plan(358, 170)
        assertTrue(plain.pictures().isEmpty())
        assertTrue(plain.labels.minOf { it.bounds.left } < 20)
    }
}
