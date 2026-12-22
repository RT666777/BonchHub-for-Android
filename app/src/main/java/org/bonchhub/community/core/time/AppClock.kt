package org.bonchhub.community.core.time

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

interface AppClock {
    fun instant(): Instant
    fun now(): LocalDateTime = LocalDateTime.ofInstant(instant(), UniversityZone)
    fun today(): LocalDate = now().toLocalDate()
}

val NoDate: LocalDate = LocalDate.of(1970, 1, 1)

@Singleton
class SystemAppClock @Inject constructor() : AppClock {
    override fun instant(): Instant = Instant.now()
}
