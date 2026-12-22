package org.bonchhub.community.feature.widgets.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetMessageLayoutTest {
    @Test
    fun `no plan is taller than its space, and the title is never cut`() {
        listOf(96, 110, 142, 151, 345).forEach { width ->
            listOf(20, 28, 40, 60, 90, 102, 147, 182, 280).forEach { height ->
                listOf(1f, 1.3f).forEach { scale ->
                    Messages.forEach { (title, hint) ->
                        val plan = plan(width.dp, height.dp, title, hint, scale)
                        val label = "$width×$height ×$scale $title"
                        assertTrue("$label: ${plan.usedHeight} > ${plan.contentHeight}", plan.usedHeight <= plan.contentHeight || plan.titleLines == 1)
                        val needs = wrappedLines(title, plan.titleSize, scale, width.toFloat(), maxLines = 4, bold = true)
                        if (needs > plan.titleLines) {
                            val smallest = wrappedLines(title, WidgetText.Body, scale, width.toFloat(), maxLines = 4, bold = true)
                            assertTrue(
                                "$label: cut to ${plan.titleLines} of $needs lines with room for it",
                                smallest > 3 || textHeight(WidgetText.Body, scale, smallest) > plan.contentHeight,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `a long title steps down a size rather than being cut on a Pixel 2x2`() {
        val plan = plan(151.dp, 182.dp, "Расписание ещё не загружено", "Откройте приложение, чтобы обновить")

        assertTrue(plan.titleSize.value < 20f)
        assertTrue(plan.eyebrow != null)
        assertTrue(plan.hintLines > 0)
    }

    @Test
    fun `a hint is drawn whole or not at all`() {
        listOf(96, 110, 142).forEach { width ->
            listOf(147, 182, 280).forEach { height ->
                Messages.forEach { (title, hint) ->
                    val plan = plan(width.dp, height.dp, title, hint)
                    if (plan.hintLines > 0) {
                        assertEquals(wrappedLines(hint, WidgetText.Meta, 1f, width.toFloat(), maxLines = 5), plan.hintLines)
                    }
                }
            }
        }
    }

    @Test
    fun `the day is kept before the hint`() {
        val plan = plan(142.dp, 62.dp, "Пар нет", "Можно выдохнуть")

        assertTrue(plan.eyebrow != null)
        assertEquals(0, plan.hintLines)
    }

    @Test
    fun `a narrow card writes the day without its date rather than cutting it`() {
        assertEquals("Сегодня", plan(96.dp, 147.dp, "Пар нет", "Можно выдохнуть").eyebrow)
        assertEquals("Сегодня, ср 16 сент.", plan(151.dp, 147.dp, "Пар нет", "Можно выдохнуть").eyebrow)
    }

    @Test
    fun `a one-row card centres its one line`() {
        val plan = plan(345.dp, 28.dp, "Пар нет", "Можно выдохнуть")

        assertTrue(plan.centred)
        assertEquals(null, plan.eyebrow)
    }

    private fun plan(width: Dp, height: Dp, title: String, hint: String, fontScale: Float = 1f) =
        planMessage(width, height, fontScale, title, hint, eyebrows = listOf("Сегодня, ср 16 сент.", "Сегодня"))

    private companion object {
        val Messages = listOf(
            "Пар нет" to "Можно выдохнуть",
            "Расписание ещё не загружено" to "Откройте приложение, чтобы обновить",
            "Группа не выбрана" to "Откройте приложение и выберите группу",
        )
    }
}
