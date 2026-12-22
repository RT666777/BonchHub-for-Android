package org.bonchhub.community.core.mock

import java.time.LocalDate

enum class MockPresence {
    ATTENDED,

    ABSENT,

    UNSEEN,
}

fun mockPresence(date: LocalDate, pair: MockPair): MockPresence {
    val roll = seededRandom("presence", date.toEpochDay(), pair.slot.number).nextInt(100)
    return when {
        roll < ABSENT_PERCENT -> MockPresence.ABSENT
        roll < ABSENT_PERCENT + UNSEEN_PERCENT -> MockPresence.UNSEEN
        else -> MockPresence.ATTENDED
    }
}

private const val ABSENT_PERCENT = 9
private const val UNSEEN_PERCENT = 7
