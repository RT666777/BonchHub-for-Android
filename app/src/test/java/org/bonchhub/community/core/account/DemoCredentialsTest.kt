package org.bonchhub.community.core.account

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoCredentialsTest {
    @Test
    fun `the credentials the other client uses open this one`() {
        assertTrue(isDemoCredentials(DEMO_LOGIN, DEMO_PASSWORD))
    }

    @Test
    fun `a keyboard's capital and its trailing space are not a wrong password`() {
        assertTrue(isDemoCredentials(" Test ", "test "))
    }

    @Test
    fun `anything else is refused, so the form's error line is still reachable`() {
        assertFalse(isDemoCredentials(DEMO_LOGIN, "hunter2"))
        assertFalse(isDemoCredentials("student", DEMO_PASSWORD))
    }

    @Test
    fun `the password is case sensitive even though the login is not`() {
        assertFalse(isDemoCredentials(DEMO_LOGIN, "TEST"))
    }
}
