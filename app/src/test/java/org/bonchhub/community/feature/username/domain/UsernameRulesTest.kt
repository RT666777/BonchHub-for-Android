package org.bonchhub.community.feature.username.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsernameRulesTest {
    @Test
    fun `the leading at is stripped, because it belongs to how a name is shown`() {
        assertEquals("artem", Username.normalize("@artem"))
        assertEquals("artem", Username.normalize("  @artem  "))
        assertEquals("artem", Username.normalize("@ @artem"))
    }

    @Test
    fun `what cannot be in a name never reaches the field`() {
        assertEquals("artem", Username.filter("артём artem"))
        assertEquals("artem_v", Username.filter("artem_v!"))
    }

    @Test
    fun `the field holds at most the maximum, which is a ceiling and not a refusal`() {
        val long = "a".repeat(Username.MAX_LENGTH + 10)
        assertEquals(Username.MAX_LENGTH, Username.filter(long).length)
    }

    @Test
    fun `a name of latin letters, digits and underscore is allowed`() {
        assertNull(Username.validate("artem_v2"))
        assertNull(Username.validate("abc"))
        assertNull(Username.validate("a".repeat(Username.MAX_LENGTH)))
    }

    @Test
    fun `the first reason is the one reported`() {
        assertEquals(UsernameProblem.TOO_SHORT, Username.validate("ab"))
        assertEquals(UsernameProblem.TOO_LONG, Username.validate("a".repeat(33)))
        assertEquals(UsernameProblem.STARTS_WITH_UNDERSCORE, Username.validate("_artem"))
        assertEquals(UsernameProblem.STARTS_WITH_DIGIT, Username.validate("2025year"))
        assertEquals(UsernameProblem.ENDS_WITH_UNDERSCORE, Username.validate("artem_"))
        assertEquals(UsernameProblem.INVALID_CHARACTERS, Username.validate("ar.tem"))
    }

    @Test
    fun `an underscore in the middle is fine and only the ends are refused`() {
        assertNull(Username.validate("ar_tem"))
    }

    @Test
    fun `a name is shown with its at and stored without one`() {
        assertEquals("@artem", Username.display("artem"))
        assertEquals("@artem", Username.display("@artem"))
    }
}
