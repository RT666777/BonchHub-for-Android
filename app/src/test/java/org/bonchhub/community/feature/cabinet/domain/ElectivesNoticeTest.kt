package org.bonchhub.community.feature.cabinet.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class ElectivesNoticeTest {
    private val evening = LocalDateTime.of(2026, 12, 15, 20, 0)

    private fun statusOf(notice: String, hasActiveFields: Boolean = false) =
        ElectivesNotice.parse(notice).statusAt(evening, hasActiveFields)

    @Test
    fun `a choice that will be closed later is open now`() {
        val notice = ElectivesNotice.parse("Выбор будет закрыт 25.12.2026")

        assertEquals(LocalDateTime.of(2026, 12, 25, 23, 59), notice.endsAt)
        assertEquals(ElectivesStatus.OPEN, notice.statusAt(evening, hasActiveFields = true))
        assertEquals(ElectivesStatus.CLOSED, notice.statusAt(LocalDateTime.of(2026, 12, 26, 0, 0), hasActiveFields = true))
    }

    @Test
    fun `the date of the results is not a period of choice`() {
        listOf(
            "Результаты выбора до 20.12",
            "Результаты выбора до 20.12.2026",
            "Результаты выбора будут опубликованы 20.12.2026",
        ).forEach { text ->
            val notice = ElectivesNotice.parse(text)
            assertNull(text, notice.startsAt)
            assertNull(text, notice.endsAt)
            assertEquals(text, ElectivesStatus.UNKNOWN, notice.statusAt(evening, hasActiveFields = false))
            assertEquals(text, ElectivesStatus.OPEN, notice.statusAt(evening, hasActiveFields = true))
        }
        val both = ElectivesNotice.parse("Выбор дисциплин до 20.12.2026 г. Результаты до 25.12.2026 г.")
        assertEquals(LocalDateTime.of(2026, 12, 20, 23, 59), both.endsAt)
    }

    @Test
    fun `a past period is closed even while its fields are active`() {
        assertEquals(ElectivesStatus.CLOSED, statusOf("Период выбора дисциплин закончился 10.12.2026 23:59."))
        assertEquals(ElectivesStatus.CLOSED, statusOf("Выбор дисциплин с 01.12.2026 до 10.12.2026", hasActiveFields = true))
    }

    @Test
    fun `a period ahead is upcoming even while its fields are active`() {
        assertEquals(ElectivesStatus.UPCOMING, statusOf("Период выбора дисциплин начнётся 20.12.2026 00:00."))
        assertEquals(ElectivesStatus.UPCOMING, statusOf("Выбор дисциплин с 18.12.2026 до 25.12.2026", hasActiveFields = true))
        assertEquals(ElectivesStatus.UPCOMING, statusOf("Начало выбора 18.12.2026, окончание 25.12.2026"))
    }

    @Test
    fun `a choice closed until a date opens on it and is not finished`() {
        val notice = ElectivesNotice.parse("Выбор закрыт до 20.12.2026")
        val later = LocalDateTime.of(2026, 12, 21, 12, 0)

        assertEquals(LocalDateTime.of(2026, 12, 20, 0, 0), notice.startsAt)
        assertNull(notice.endsAt)
        assertEquals(ElectivesStatus.UPCOMING, notice.statusAt(evening, hasActiveFields = true))
        assertEquals(ElectivesStatus.UNKNOWN, notice.statusAt(later, hasActiveFields = false))
        assertEquals(ElectivesStatus.OPEN, notice.statusAt(later, hasActiveFields = true))
    }

    @Test
    fun `a period under way is open without a field`() {
        listOf(
            "Период выбора дисциплин до 20.12.2026 23:59.",
            "Выбор завершится, успейте до 20.12.2026",
            "Выбор дисциплин с 10.12.2026 до 20.12.2026",
            "Период выбора: 10.12.2026 - 20.12.2026",
            "Выбор дисциплин на 27/28 уч.г. до 20.12.2026",
            "Завершение выбора 20.12.2026",
            "Выбор дисциплин с 10 декабря по 20 декабря 2026 года",
            "Дисциплины по выбору\nПериод выбора до 20.12.2026, 18:00",
        ).forEach { assertEquals(it, ElectivesStatus.OPEN, statusOf(it)) }
    }

    @Test
    fun `an end told in the past tense closes the choice unless a field is active`() {
        listOf("Выбор дисциплин закончился.", "Выбор завершён", "Выбор закрыт", "Период выбора истёк").forEach {
            assertEquals(it, ElectivesStatus.CLOSED, statusOf(it))
            assertEquals(it, ElectivesStatus.OPEN, statusOf(it, hasActiveFields = true))
        }
        assertEquals(ElectivesStatus.UNKNOWN, statusOf("Выбор ещё не завершён"))
        assertEquals(ElectivesStatus.CLOSED, statusOf("Выбор закончился. Подать заявление можно до 20.12.2026"))
    }

    @Test
    fun `a notice without a period promises nothing`() {
        listOf("", "Обратитесь в деканат.", "Обратитесь в деканат до 20.12.2026", "Выбор дисциплин до 99.99.2026").forEach {
            assertEquals(it, ElectivesStatus.UNKNOWN, statusOf(it))
        }
    }

    @Test
    fun `a start without its year takes the year of the end`() {
        val notice = ElectivesNotice.parse("Выбор дисциплин с 10.12 по 20.01.2027")
        assertEquals(LocalDateTime.of(2026, 12, 10, 0, 0), notice.startsAt)
        assertEquals(LocalDateTime.of(2027, 1, 20, 23, 59), notice.endsAt)
    }

    @Test
    fun `dates written in words and a time after a comma are read`() {
        assertEquals(LocalDateTime.of(2026, 12, 20, 23, 59), ElectivesNotice.parse("Выбор дисциплин до 20 декабря 2026").endsAt)
        assertEquals(LocalDateTime.of(2026, 12, 20, 18, 0), ElectivesNotice.parse("Выбор дисциплин до 20.12.2026, 18:00").endsAt)
    }

    @Test
    fun `a saved answer does not outlive its dates`() {
        val saved = Electives(
            group = "",
            terms = emptyList(),
            notice = "",
            status = ElectivesStatus.UPCOMING,
            startsAt = LocalDateTime.of(2026, 12, 18, 0, 0),
            endsAt = LocalDateTime.of(2026, 12, 25, 23, 59),
            blocks = emptyList(),
        )

        assertEquals(ElectivesStatus.UPCOMING, saved.statusAt(evening))
        assertEquals(ElectivesStatus.OPEN, saved.statusAt(evening.plusDays(5)))
        assertEquals(ElectivesStatus.CLOSED, saved.statusAt(evening.plusDays(20)))
        assertEquals(ElectivesStatus.UNKNOWN, saved.copy(endsAt = null).statusAt(evening.plusDays(5)))
        assertEquals(ElectivesStatus.CLOSED, saved.copy(status = ElectivesStatus.OPEN).statusAt(evening.plusDays(20)))
    }
}
