package org.bonchhub.community.feature.attestation.data

import org.bonchhub.community.testing.unusedLkCabinet
import org.bonchhub.community.testing.serverOnlyLkAccess
import org.bonchhub.community.testing.SteppingClock
import org.bonchhub.community.feature.attestation.domain.AttestationOutcome
import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AttestationWireMappingTest {
    private val attestation =
        wirePayload(AttestationDto.serializer(), "attestations.json").toDomain()

    @Test
    fun `the selected term is read off the term list the server sent`() {
        assertEquals("2025/2026_1", attestation.selectedTerm)
    }

    @Test
    fun `a sheet with no term marked selected names none`() {
        val unmarked = wireJson.decodeFromString(
            AttestationDto.serializer(),
            """{"terms": [
                 {"value": "2025/2026_0", "label": "2 Аттестация 2025/2026", "is_selected": false},
                 {"value": "2025/2026_1", "label": "1 Аттестация 2025/2026", "is_selected": false}
               ], "attestations": []}""",
        ).toDomain()

        assertEquals("", unmarked.selectedTerm)
    }

    @Test
    fun `every term the cabinet offers is kept, in the order it offered them`() {
        assertEquals(
            listOf("2025/2026_0", "2025/2026_1"),
            attestation.terms.map { it.value },
        )
        assertEquals("2 Аттестация 2025/2026", attestation.terms.first().label)
    }

    @Test
    fun `a passed row and a failed row are told apart`() {
        val entries = attestation.sections.first().entries

        assertEquals(AttestationOutcome.PASSED, entries.first().outcome)
        assertEquals(AttestationOutcome.FAILED, entries[1].outcome)
        assertEquals("посещаемость", entries[1].reason)
    }

    @Test
    fun `a section the university has not filled in is dropped, not shown empty`() {
        assertEquals(2, attestation.sections.size)
        assertTrue(attestation.sections.none { it.entries.isEmpty() })
    }

    @Test
    fun `a row with no teacher is still a row`() {
        assertEquals("", attestation.sections.first().entries.first().teacher)
    }

    @Test
    fun `the term is sent under the name the cabinet gave it`() = runTest {
        var sent: AttestationRequest? = null
        val source = RetrofitAttestationRemoteDataSource(
            object : AttestationApi {
                override suspend fun attestations(request: AttestationRequest): AttestationDto {
                    sent = request
                    return AttestationDto()
                }
            },
            access = serverOnlyLkAccess(),
            cabinet = unusedLkCabinet(),
            clock = SteppingClock(),
        )

        source.fetchAttestation(userId = "u1", term = "2025/2026_1")

        assertEquals("u1", sent?.userId)
        assertEquals("2025/2026_1", sent?.semestr)
    }

    @Test
    fun `no term means the cabinet's own default rather than an empty one`() = runTest {
        var sent: AttestationRequest? = null
        val source = RetrofitAttestationRemoteDataSource(
            object : AttestationApi {
                override suspend fun attestations(request: AttestationRequest): AttestationDto {
                    sent = request
                    return AttestationDto()
                }
            },
            access = serverOnlyLkAccess(),
            cabinet = unusedLkCabinet(),
            clock = SteppingClock(),
        )

        source.fetchAttestation(userId = "u1", term = "")

        assertNull(sent?.semestr)
    }
}
