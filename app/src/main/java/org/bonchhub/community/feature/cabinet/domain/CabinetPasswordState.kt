package org.bonchhub.community.feature.cabinet.domain

import androidx.compose.runtime.Immutable

@Immutable
data class CabinetPasswordState(
    val isNeeded: Boolean = false,
    val login: String = "",
)
