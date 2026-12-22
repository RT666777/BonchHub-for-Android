package org.bonchhub.community.feature.widgets.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DayListLayoutTest {
    @Test
    fun `no plan is taller than its card, and every pair still ahead is drawn or counted`() {
        sweep { label, plan, lessons, ended ->
            assertTrue("$label: ${plan.usedHeight} > ${plan.contentHeight}", plan.usedHeight <= plan.contentHeight)
            assertEquals(label, lessons - ended, plan.rows.size + plan.hiddenCount)
            assertTrue(label, plan.rows.isNotEmpty())
        }
    }

    @Test
    fun `two-line rows run from the top and one-line rows follow, never the other way round`() {
        sweep { label, plan, _, _ ->
            val shape = plan.rows.map { it.detailed }
            assertEquals(label, shape.sortedDescending(), shape)
        }
    }

    @Test
    fun `a 4x3 with a four-pair day spends its height on second lines rather than leaving it empty`() {
        val plan = plan(373.dp, 310.dp, lessons = 4)

        assertTrue(plan.rows.count { it.detailed } >= 2)
        assertTrue(plan.contentHeight - plan.usedHeight < 45f)
    }

    @Test
    fun `a Pixel 4x2 holds a four-pair morning without hiding a pair`() {
        val plan = plan(373.dp, 208.dp, lessons = 4)

        assertTrue(plan.showHeader)
        assertEquals(4, plan.rows.size)
        assertEquals(0, plan.hiddenCount)
    }

    @Test
    fun `pairs the height does not hold are counted in a last line`() {
        val plan = plan(373.dp, 208.dp, lessons = 6)

        assertTrue(plan.hiddenCount > 0)
        assertTrue(plan.rows.size >= 3)
    }

    @Test
    fun `the pair being counted down is the first to get its second line`() {
        val plan = plan(373.dp, 225.dp, lessons = 4)

        assertTrue(plan.rows.first().detailed)
        assertFalse(plan.rows.drop(1).any { it.detailed })
    }

    @Test
    fun `a tall card gives every pair its second line`() {
        assertTrue(plan(373.dp, 440.dp, lessons = 4).rows.all { it.detailed })
    }

    @Test
    fun `compact rows never draw a second line, whatever the height`() {
        assertTrue(plan(373.dp, 520.dp, lessons = 3, compactRows = true).rows.none { it.detailed })
    }

    @Test
    fun `what is over folds to one line before it takes a line each`() {
        assertEquals(EndedFold.SUMMARY, plan(373.dp, 200.dp, lessons = 4, ended = 2).ended)
        assertEquals(EndedFold.LINES, plan(373.dp, 400.dp, lessons = 4, ended = 2).ended)
    }

    @Test
    fun `a single pair that is over is its own line rather than a summary of one`() {
        assertEquals(EndedFold.LINES, plan(373.dp, 260.dp, lessons = 4, ended = 1).ended)
    }

    @Test
    fun `switched off, what is over is not drawn at any height`() {
        assertEquals(EndedFold.NONE, plan(373.dp, 520.dp, lessons = 4, ended = 2, showEnded = false).ended)
    }

    @Test
    fun `a card too short for the header still shows the next pair and counts the rest`() {
        val plan = plan(250.dp, 110.dp, lessons = 5, fontScale = 1.3f)

        assertFalse(plan.showHeader)
        assertEquals(1, plan.rows.size)
        assertEquals(4, plan.hiddenCount)
    }

    @Test
    fun `a taller card never holds fewer pairs than a shorter one`() {
        var previous = 0
        (110..420).forEach { height ->
            val shown = plan(373.dp, height.dp, lessons = 8).rows.size
            assertTrue("$height dp: $shown < $previous", shown >= previous)
            previous = shown
        }
    }

    @Test
    fun `the rows never outnumber what a Glance column can hold`() {
        val plan = plan(373.dp, 1200.dp, lessons = 12)

        assertEquals(MAX_PENDING_ROWS, plan.rows.size)
        assertEquals(12 - MAX_PENDING_ROWS, plan.hiddenCount)
    }

    @Test
    fun `the teacher and the room on a line wait for the width`() {
        assertFalse(plan(180.dp, 300.dp, lessons = 3).showTeacher)
        assertFalse(plan(180.dp, 300.dp, lessons = 3).roomOnLine)
        assertTrue(plan(373.dp, 300.dp, lessons = 3).showTeacher)
    }

    @Test
    fun `at a larger font scale a 3x2 gives the subject the room column's width`() {
        assertTrue(plan(250.dp, 208.dp, lessons = 3).roomOnLine)
        assertFalse(plan(250.dp, 208.dp, lessons = 3, fontScale = 1.3f).roomOnLine)
    }

    @Test
    fun `the header gives up the group before the date`() {
        val header = DayHeaderText(title = "Сегодня", date = "ср, 16 сент.", group = "ИКТ-11")

        assertEquals(DayHeaderPlan(showDate = true, showGroup = true), planDayHeader(222f, 1f, header))
        assertEquals(DayHeaderPlan(showDate = true, showGroup = false), planDayHeader(150f, 1f, header))
        assertEquals(DayHeaderPlan(showDate = false, showGroup = false), planDayHeader(80f, 1f, header))
    }

    private fun sweep(check: (label: String, plan: DayListPlan, lessons: Int, ended: Int) -> Unit) {
        listOf(180.dp, 250.dp, 373.dp).forEach { width ->
            listOf(110.dp, 130.dp, 175.dp, 208.dp, 260.dp, 310.dp, 400.dp, 520.dp).forEach { height ->
                listOf(1f, 1.3f).forEach { scale ->
                    (1..8).forEach { lessons ->
                        (0 until lessons).forEach { ended ->
                            listOf(true, false).forEach { showEnded ->
                                listOf(true, false).forEach { compact ->
                                    val plan = plan(width, height, lessons, ended, showEnded, compact, scale)
                                    val label = "$width×$height ×$scale $lessons/$ended ended=$showEnded compact=$compact"
                                    check(label, plan, lessons, ended)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun plan(
        width: Dp,
        height: Dp,
        lessons: Int,
        ended: Int = 0,
        showEnded: Boolean = true,
        compactRows: Boolean = false,
        fontScale: Float = 1f,
    ) = planDayList(
        width = width,
        height = height,
        fontScale = fontScale,
        lessonCount = lessons,
        endedCount = ended,
        showEnded = showEnded,
        compactRows = compactRows,
        showTeacher = true,
        headerText = DayHeaderText(title = "Сегодня", date = "ср, 16 сент.", group = "ИКТ-11"),
    )
}
