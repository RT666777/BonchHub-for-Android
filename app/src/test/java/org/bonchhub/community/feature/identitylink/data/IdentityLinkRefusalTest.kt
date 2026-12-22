package org.bonchhub.community.feature.identitylink.data

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.feature.identitylink.domain.IdentityLinkFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class IdentityLinkRefusalTest {
    @Test
    fun `an account with no cabinet is told what is missing, not that something went wrong`() {
        val refusal = refusal(409, "lk_not_linked", "Сначала привяжите личный кабинет.")

        assertEquals(IdentityLinkFailure.CABINET_NOT_LINKED, refusal.failure)
        assertEquals("Сначала привяжите личный кабинет.", refusal.serverMessage)
        assertFalse(refusal.failure.isWorthRetrying)
    }

    @Test
    fun `an unknown code and a spent one are the same thing to a person`() {
        assertEquals(IdentityLinkFailure.REQUEST_EXPIRED, refusal(404, "request_not_found").failure)
        assertEquals(IdentityLinkFailure.REQUEST_EXPIRED, refusal(409, "request_used").failure)
    }

    @Test
    fun `both directions of an occupied link read as occupied`() {
        assertEquals(IdentityLinkFailure.ALREADY_LINKED, refusal(409, "account_already_linked").failure)
        assertEquals(IdentityLinkFailure.ALREADY_LINKED, refusal(409, "subject_already_linked").failure)
    }

    @Test
    fun `a 401 is a missing session and never a throttle`() {
        val refusal = refusal(401)

        assertEquals(IdentityLinkFailure.SIGNED_OUT, refusal.failure)
        assertFalse(refusal.failure.isWorthRetrying)
    }

    @Test
    fun `a sentence with no code behind it is not shown`() {
        val refusal = refusal(401, code = null, message = "Authentication required")

        assertNull(refusal.serverMessage)
    }

    @Test
    fun `a throttle and a server fault are the one failure that offers to try again`() {
        assertTrue(refusal(429).failure.isWorthRetrying)
        assertEquals(IdentityLinkFailure.UNAVAILABLE, refusal(429).failure)
        assertEquals(IdentityLinkFailure.UNAVAILABLE, refusal(503).failure)
    }

    @Test
    fun `a refusal this build does not know is still a refusal`() {
        val refusal = refusal(422, "some_new_rule", "Так нельзя.")

        assertEquals(IdentityLinkFailure.REFUSED, refusal.failure)
        assertEquals("Так нельзя.", refusal.serverMessage)
        assertFalse(refusal.failure.isWorthRetrying)
    }

    @Test
    fun `a failure that never reached the server has nothing to quote`() {
        val refusal = IOException("no route to host").toIdentityLinkRefusal()

        assertEquals(IdentityLinkFailure.UNAVAILABLE, refusal.failure)
        assertNull(refusal.serverMessage)
    }

    private fun refusal(status: Int, code: String? = null, message: String? = null) =
        ApiException(statusCode = status, code = code, serverMessage = message)
            .toIdentityLinkRefusal()
}
