package org.bonchhub.community.feature.teacherchats.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class TeacherMessagingRouteTest {
    private fun thread(name: String, teacherId: Int? = null) = TeacherThread(
        counterparty = TeacherCounterparty(
            id = "thread:$name",
            displayName = name,
            recipientId = null,
            teacherId = teacherId,
            avatarUrl = null,
            keys = emptySet(),
        ),
        letters = emptyList(),
    )

    private val ivanov = TeacherRecipient(id = "101", name = "Иванов Илья Игоревич")
    private val petrov = TeacherRecipient(id = "102", name = "Петров П.П.")

    @Test
    fun `an existing correspondence wins, found by the directory's id first`() {
        assertEquals(
            TeacherMessagingRoute.Thread("thread:Сидоров С.С."),
            teacherMessagingRoute(7, "Иванов Илья Игоревич", listOf(thread("Сидоров С.С.", teacherId = 7)), listOf(ivanov)),
        )
    }

    @Test
    fun `then by the one thread whose name is the same person`() {
        assertEquals(
            TeacherMessagingRoute.Thread("thread:Иванов И.И."),
            teacherMessagingRoute(7, "Иванов Илья Игоревич", listOf(thread("Иванов И.И.")), listOf(ivanov)),
        )
    }

    @Test
    fun `with no correspondence, a letter to the one permitted addressee who is them`() {
        assertEquals(
            TeacherMessagingRoute.Compose(ivanov),
            teacherMessagingRoute(7, "Иванов И.И.", emptyList(), listOf(petrov, ivanov)),
        )
    }

    @Test
    fun `two candidates are a namesake, and a namesake is never written to`() {
        val namesake = TeacherRecipient(id = "103", name = "Иванов И.")
        assertEquals(
            TeacherMessagingRoute.Unavailable,
            teacherMessagingRoute(7, "Иванов Илья Игоревич", emptyList(), listOf(ivanov, namesake)),
        )
    }

    @Test
    fun `not among the permitted addressees is a definite no`() {
        assertEquals(
            TeacherMessagingRoute.Unavailable,
            teacherMessagingRoute(7, "Иванов Илья Игоревич", emptyList(), listOf(petrov)),
        )
    }

    @Test
    fun `an addressee list not read, or read as empty, is not knowing rather than a no`() {
        assertEquals(TeacherMessagingRoute.Unknown, teacherMessagingRoute(7, "Иванов И.И.", emptyList(), null))
        assertEquals(TeacherMessagingRoute.Unknown, teacherMessagingRoute(7, "Иванов И.И.", emptyList(), emptyList()))
    }
}
