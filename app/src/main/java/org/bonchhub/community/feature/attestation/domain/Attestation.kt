package org.bonchhub.community.feature.attestation.domain

import androidx.compose.runtime.Immutable
import java.time.LocalDate

@Immutable
data class Attestation(
    val terms: List<AttestationTerm>,
    val sections: List<AttestationSection>,
    val selectedTerm: String,
)

@Immutable
data class AttestationTerm(
    val value: String,
    val label: String,
)

@Immutable
data class AttestationSection(
    val title: String,
    val entries: List<AttestationEntry>,
)

@Immutable
data class AttestationEntry(
    val index: String,
    val discipline: String,
    val grade: String,
    val reason: String,
    val teacher: String,
) {
    val id: String get() = "${index}_${discipline}_$grade"

    val outcome: AttestationOutcome
        get() {
            val normalised = grade.lowercase().replace('ё', 'е').trim()
            return when {
                normalised.isEmpty() -> AttestationOutcome.UNKNOWN
                normalised.startsWith("не") || normalised.contains("задолж") ->
                    AttestationOutcome.FAILED

                normalised.contains("аттест") || normalised.contains("зач") ->
                    AttestationOutcome.PASSED

                else -> AttestationOutcome.UNKNOWN
            }
        }
}

enum class AttestationOutcome { PASSED, FAILED, UNKNOWN }

fun defaultAttestationTerm(today: LocalDate): String {
    val startYear = if (today.monthValue >= 9) today.year else today.year - 1
    val attestationIndex = if (today.monthValue in 2..6) 0 else 1
    return "$startYear/${startYear + 1}_$attestationIndex"
}
