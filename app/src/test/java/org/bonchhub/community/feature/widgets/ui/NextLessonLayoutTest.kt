package org.bonchhub.community.feature.widgets.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NextLessonLayoutTest {
    @Test
    fun `a one-row card is a strip rather than a card with its subject clipped`() {
        listOf(40.dp, 56.dp).forEach { height ->
            val plan = plan(373.dp, height, text(following = 2))
            assertTrue("$height", plan.strip)
            assertEquals(0, plan.following)
        }
    }

    @Test
    fun `a two-row card is still a card, with the hour, the room and the day`() {
        val plan = plan(170.dp, 130.dp, text(following = 2))

        assertFalse(plan.strip)
        assertTrue(plan.showMeta)
        assertTrue(plan.eyebrow != null)
        assertEquals(0, plan.following)
    }

    @Test
    fun `the hour is the largest thing on a Pixel 2x2, with its end beside it`() {
        val plan = plan(179.dp, 210.dp, text())

        assertEquals(30.sp, plan.heroSize)
        assertTrue(plan.showHeroTail)
    }

    @Test
    fun `a Pixel 2x2 carries the whole pair - day, hour, both lines of the subject, room, teacher`() {
        val plan = plan(179.dp, 210.dp, text(following = 2))

        assertEquals("Завтра, чт 17 сент.", plan.eyebrow)
        assertEquals(2, plan.subjectLines)
        assertTrue(plan.showMeta)
        assertTrue(plan.showTeacher)
        assertTrue(plan.usedHeight <= plan.contentHeight)
    }

    @Test
    fun `a subject that fits one line leaves the Pixel 2x2 room for the next pair`() {
        val plan = plan(179.dp, 210.dp, text(subject = "Философия", following = 2))

        assertEquals(1, plan.subjectLines)
        assertEquals(1, plan.following)
    }

    @Test
    fun `a wide card writes the day with the pair's number`() {
        assertEquals("Завтра, чт 17 сент. · 2 пара", plan(373.dp, 208.dp, text()).eyebrow)
    }

    @Test
    fun `a two-cell width keeps the hour whole and gives up its end`() {
        val plan = plan(110.dp, 175.dp, text())

        assertFalse(plan.showHeroTail)
        assertTrue(textWidth("10:45", plan.heroSize, 1f, bold = true) <= (110 - 28).toFloat())
    }

    @Test
    fun `an hour too wide for the card steps down a size`() {
        assertTrue(plan(110.dp, 175.dp, text(hero = "0:00:00", heroTail = null)).heroSize < 30.sp)
    }

    @Test
    fun `an hour-long counter still fits the largest size on a Pixel 2x2`() {
        val plan = plan(179.dp, 210.dp, text(hero = "0:00:00", heroTail = null))

        assertEquals(30.sp, plan.heroSize)
    }

    @Test
    fun `the register's answer is kept before the teacher`() {
        val plan = plan(250.dp, 175.dp, text(subject = "Философия", attendance = true))

        assertTrue(plan.showAttendance)
        assertFalse(plan.showTeacher)
    }

    @Test
    fun `a subject whose word would be broken steps down a size instead`() {
        assertEquals(WidgetText.Subject, plan(179.dp, 210.dp, text(subject = "Управление данными")).subjectSize)
        assertEquals(WidgetText.Body, plan(124.dp, 210.dp, text(subject = "Управление данными")).subjectSize)
    }

    @Test
    fun `the type follows the room only where the whole word fits`() {
        assertTrue(plan(179.dp, 210.dp, text(type = "Лекция")).metaShowsType)
        assertFalse(plan(179.dp, 210.dp, text(type = "Лабораторная")).metaShowsType)
        assertTrue(plan(373.dp, 210.dp, text(type = "Лабораторная")).metaShowsType)
    }

    @Test
    fun `the register's word shortens with the width, down to the glyph alone`() {
        assertEquals("Можно отметиться", plan(373.dp, 210.dp, text(attendance = true)).attendanceLabel)
        assertEquals("Отметьтесь", plan(179.dp, 267.dp, text(attendance = true)).attendanceLabel)
        assertNull(plan(110.dp, 267.dp, text(attendance = true)).attendanceLabel)
    }

    @Test
    fun `the strip keeps the room only where there is width for it`() {
        assertTrue(plan(373.dp, 56.dp, text()).showMeta)
        assertFalse(plan(170.dp, 56.dp, text()).showMeta)
    }

    @Test
    fun `no plan is taller than its card`() {
        val widths = listOf(110.dp, 170.dp, 179.dp, 228.dp, 250.dp, 373.dp)
        val heights = listOf(40, 56, 70, 100, 110, 130, 150, 175, 208, 210, 267, 300, 400).map { it.dp }
        val texts = listOf(
            text(following = 2),
            text(subject = "Философия", following = 2, attendance = true),
            text(hero = "0:00:00", heroTail = null, following = 1, attendance = true),
            text(hero = "3 пара", heroTail = null, teacher = null),
            text(subject = "Проектирование и разработка инфокоммуникационных систем и сетей", following = 2),
        )
        widths.forEach { width ->
            heights.forEach { height ->
                listOf(1f, 1.3f, 2f).forEach { scale ->
                    texts.forEach { text ->
                        val plan = plan(width, height, text, scale)
                        assertTrue(
                            "$width×$height ×$scale ${text.subject}: ${plan.usedHeight} > ${plan.contentHeight}",
                            plan.usedHeight <= plan.contentHeight,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `with pairs to follow a Pixel 4x2 leaves no more than a line's height unspent`() {
        val plan = plan(373.dp, 208.dp, text(subject = "Философия", following = 3))

        assertTrue(plan.following >= 1)
        assertTrue(plan.contentHeight - plan.usedHeight < 30f)
    }

    @Test
    fun `a larger font scale gives up content rather than overflowing`() {
        val default = plan(373.dp, 208.dp, text(subject = "Философия", following = 2))
        val large = plan(373.dp, 208.dp, text(subject = "Философия", following = 2), fontScale = 1.3f)

        assertTrue(large.usedHeight <= large.contentHeight)
        assertTrue(large.following < default.following || !large.showTeacher)
    }

    @Test
    fun `an entry with no hour is still a card`() {
        val plan = plan(179.dp, 210.dp, text(hero = "3 пара", heroTail = null))

        assertFalse(plan.strip)
        assertFalse(plan.showHeroTail)
    }

    @Test
    fun `with no height for the day the line above the hour is dropped whole`() {
        val plan = plan(373.dp, 100.dp, text())

        assertFalse(plan.strip)
        assertNull(plan.eyebrow)
    }

    private fun plan(width: Dp, height: Dp, text: NextLessonText, fontScale: Float = 1f) =
        planNextLessonCard(width = width, height = height, fontScale = fontScale, text = text)

    private fun text(
        hero: String = "10:45",
        heroTail: String? = "–12:20",
        subject: String = "Теория вероятностей",
        teacher: String? = "Романова Т. А.",
        attendance: Boolean = false,
        following: Int = 0,
        type: String = "Лекция",
    ) = NextLessonText(
        eyebrows = listOf("Завтра, чт 17 сент. · 2 пара", "Завтра, чт 17 сент.", "Завтра · 2 пара", "Завтра"),
        hero = hero,
        heroTail = heroTail,
        subject = subject,
        room = "513/1",
        type = type,
        teacher = teacher,
        attendanceLabels = if (attendance) listOf("Можно отметиться", "Отметьтесь") else emptyList(),
        followingAvailable = following,
    )
}
