package org.bonchhub.community.feature.lesson.domain

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface AttendanceRegistry {
    fun observe(weeks: List<LocalDate>): Flow<AttendanceRegister>

    suspend fun refresh(weekStart: LocalDate, includeOpenButton: Boolean, force: Boolean = false)
}

data class AttendanceRegister(
    val available: List<AvailableAttendance>?,
    val marks: List<AttendanceMark>,
) {
    companion object {
        val SignedOut = AttendanceRegister(available = emptyList(), marks = emptyList())
    }
}
