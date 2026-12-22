package org.bonchhub.community.feature.profile.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileDraftTest {
    private val saved = ProfileDraft(
        firstName = "Саша",
        lastName = "Невский",
        status = "на паре",
        about = "Пишу это приложение",
    )

    @Test
    fun `a name of spaces is a name that is missing`() {
        val problem = profileProblem(saved.copy(firstName = "   "))

        assertEquals(ProfileProblem.NAME_MISSING, problem)
    }

    @Test
    fun `the missing field is named before the overfilled one`() {
        val problem = profileProblem(
            saved.copy(lastName = "", about = "я".repeat(ProfileLimits.MAX_ABOUT_LENGTH + 1)),
        )

        assertEquals(ProfileProblem.SURNAME_MISSING, problem)
    }

    @Test
    fun `a field exactly at its limit is allowed`() {
        val atTheLimit = ProfileDraft(
            firstName = "и".repeat(ProfileLimits.MAX_NAME_LENGTH),
            lastName = "с".repeat(ProfileLimits.MAX_NAME_LENGTH),
            status = "с".repeat(ProfileLimits.MAX_STATUS_LENGTH),
            about = "о".repeat(ProfileLimits.MAX_ABOUT_LENGTH),
        )

        assertNull(profileProblem(atTheLimit))
    }

    @Test
    fun `a status and an about are optional in a way a name is not`() {
        assertNull(profileProblem(saved.copy(status = "", about = "")))
    }

    @Test
    fun `only the field that moved is written`() {
        val changes = saved.copy(status = "готовлюсь к сессии").changesFrom(saved)

        assertEquals("готовлюсь к сессии", changes.status)
        assertNull(changes.firstName)
        assertNull(changes.lastName)
        assertNull(changes.about)
    }

    @Test
    fun `a cleared field travels as empty rather than as absent`() {
        val changes = saved.copy(about = "").changesFrom(saved)

        assertEquals("", changes.about)
        assertFalse(changes.isEmpty)
    }

    @Test
    fun `trailing space is not a change`() {
        val changes = saved.copy(firstName = "  Саша ").changesFrom(saved)

        assertTrue(changes.isEmpty)
    }
}
