package org.bonchhub.community.core.notifications

import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime

class NotificationPreferencesWireTest {
    private val preferences =
        wirePayload(NotificationPreferencesDto.serializer(), "me_notifications.json").toDomain()

    @Test
    fun `the modelled keys are read and the rest of the document is dropped`() {
        assertTrue(preferences.allEnabled)
        assertFalse(preferences.cabinetMessages)
        assertTrue(preferences.newGrades)
        assertFalse(preferences.showMessageText)
        assertTrue(preferences.autoAttendance)
        assertFalse(preferences.suggestionStatus)
    }

    @Test
    fun `times and the weekday are read in the shapes the server writes`() {
        assertEquals(LocalTime.of(8, 30), preferences.daySummaryTime)
        assertEquals(LocalTime.of(23, 0), preferences.quietStart)
        assertEquals(LocalTime.of(7, 30), preferences.quietEnd)
        assertEquals(DayOfWeek.SATURDAY, preferences.weekSummaryDay)
    }

    @Test
    fun `a reminder offset this build does not offer becomes the nearest one it does`() {
        assertEquals(5, preferences.lessonReminderMinutes)
    }

    @Test
    fun `an absent key falls back to the server's own default`() {
        val absent = wireJson
            .decodeFromString(NotificationPreferencesDto.serializer(), "{}")
            .toDomain()

        assertTrue(absent.allEnabled)
        assertTrue(absent.lessonReminder)
        assertEquals(15, absent.lessonReminderMinutes)
        assertTrue(absent.scheduleChanges)
        assertTrue(absent.cabinetMessages)
        assertTrue(absent.showMessageText)
        assertTrue(absent.autoAttendance)
        assertTrue(absent.suggestionStatus)
        assertTrue(absent.dating)
        assertFalse(absent.daySummary)
        assertFalse(absent.weekSummary)
        assertFalse(absent.quietHours)
    }

    @Test
    fun `the dating switch is read from its own key`() {
        val off = wireJson.decodeFromString(NotificationPreferencesDto.serializer(), """{"dating":false}""")
        assertEquals(NotificationPreferenceKeys.DATING, "dating")
        assertFalse(off.toDomain().dating)
        assertTrue(off.toDomain().wallPosts)
    }

    @Test
    fun `a malformed time falls back rather than failing the page`() {
        val broken = wireJson.decodeFromString(
            NotificationPreferencesDto.serializer(),
            """{"day_summary_time":"25:99","week_summary_day":0}""",
        ).toDomain()

        assertEquals(LocalTime.of(8, 0), broken.daySummaryTime)
        assertEquals(DayOfWeek.SATURDAY, broken.weekSummaryDay)
    }

    @Test
    fun `quiet hours wrap past midnight and an equal pair means the whole day`() {
        val overnight = NotificationPreferences(
            quietHours = true,
            quietStart = LocalTime.of(22, 0),
            quietEnd = LocalTime.of(8, 0),
        )

        assertTrue(overnight.isQuietAt(LocalTime.of(23, 30)))
        assertTrue(overnight.isQuietAt(LocalTime.of(3, 0)))
        assertFalse(overnight.isQuietAt(LocalTime.of(12, 0)))
        assertTrue(overnight.isQuietAt(LocalTime.of(22, 0)))
        assertFalse(overnight.isQuietAt(LocalTime.of(8, 0)))

        val daytime = overnight.copy(quietStart = LocalTime.of(9, 0), quietEnd = LocalTime.of(17, 0))
        assertTrue(daytime.isQuietAt(LocalTime.of(12, 0)))
        assertFalse(daytime.isQuietAt(LocalTime.of(3, 0)))

        val always = overnight.copy(quietStart = LocalTime.of(22, 0), quietEnd = LocalTime.of(22, 0))
        assertTrue(always.isQuietAt(LocalTime.of(4, 0)))
        assertTrue(always.isQuietAt(LocalTime.of(16, 0)))

        assertFalse(overnight.copy(quietHours = false).isQuietAt(LocalTime.of(23, 30)))
    }

    @Test
    fun `an unknown push type is still shown, and the master switch stops everything`() {
        assertEquals(PushType.OTHER, PushType.of("something_added_later"))
        assertEquals(PushType.OTHER, PushType.of(null))
        assertTrue(PushType.OTHER.isAllowedBy(NotificationPreferences()))

        val off = NotificationPreferences(allEnabled = false)
        assertFalse(PushType.OTHER.isAllowedBy(off))
        assertFalse(PushType.NEW_GRADE.isAllowedBy(off))

        assertFalse(PushType.NEW_GRADE.isAllowedBy(NotificationPreferences(newGrades = false)))
        assertTrue(PushType.ATTESTATION.isAllowedBy(NotificationPreferences(newGrades = false)))
    }

    @Test
    fun `a data message with no body is not a notification`() {
        assertEquals(null, PushMessage.from(mapOf("type" to "lk_zachetka"), collapseKey = null))
        assertEquals(null, PushMessage.from(mapOf("body" to "   "), collapseKey = null))

        val message = PushMessage.from(
            mapOf("type" to "messenger_message", "title" to "Иван", "body" to "Привет"),
            collapseKey = "chat-11",
        )
        assertEquals(PushType.MESSENGER_MESSAGE, message?.type)
        assertEquals("chat-11", message?.collapseKey)
    }
}
