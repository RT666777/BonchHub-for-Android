package org.bonchhub.community.feature.attestation.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class AttestationTermTest {
    @Test
    fun `september starts a new academic year`() {
        assertEquals("2026/2027_1", defaultAttestationTerm(LocalDate.of(2026, 9, 1)))
    }

    @Test
    fun `august still belongs to the year that started last autumn`() {
        assertEquals("2025/2026_1", defaultAttestationTerm(LocalDate.of(2026, 8, 31)))
    }

    @Test
    fun `the autumn term runs from september to january`() {
        assertEquals("2026/2027_1", defaultAttestationTerm(LocalDate.of(2026, 11, 20)))
        assertEquals("2026/2027_1", defaultAttestationTerm(LocalDate.of(2027, 1, 15)))
    }

    @Test
    fun `the spring term runs from february to june`() {
        assertEquals("2025/2026_0", defaultAttestationTerm(LocalDate.of(2026, 2, 1)))
        assertEquals("2025/2026_0", defaultAttestationTerm(LocalDate.of(2026, 6, 30)))
    }

    @Test
    fun `july falls back to the autumn term of the same academic year`() {
        assertEquals("2025/2026_1", defaultAttestationTerm(LocalDate.of(2026, 7, 10)))
    }
}
