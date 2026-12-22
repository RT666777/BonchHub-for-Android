package org.bonchhub.community.feature.cabinet.domain

import androidx.compose.runtime.Immutable

@Immutable
data class Certificates(
    val documents: List<CertificateDocument>,
    val destinations: List<String>,
    val offices: List<CertificateOffice>,
    val notes: List<String>,
) {
    val isEmpty: Boolean
        get() = documents.isEmpty() && destinations.isEmpty() && offices.isEmpty() && notes.isEmpty()
}

@Immutable
data class CertificateDocument(val id: String, val title: String)

@Immutable
data class CertificateOffice(
    val group: String,
    val title: String,
    val address: String,
    val note: String,
)
