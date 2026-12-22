package org.bonchhub.community.feature.presence.data

import org.bonchhub.community.testing.wireJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PresenceWireTest {
    @Test
    fun `a snapshot keeps online, seen-at and unknown apart`() {
        val response = wireJson.decodeFromString(
            PresenceQueryResponseDto.serializer(),
            """
            {"presence": {
                "u1": {"online": true, "lastSeen": null},
                "u2": {"online": false, "lastSeen": "2026-10-07T08:41:12Z"},
                "u3": {"online": false}
             }, "seq": 4182}
            """.trimIndent(),
        )

        assertEquals(4182L, response.seq)
        assertTrue(response.presence.getValue("u1").toDomain().online)
        assertEquals(Instant.parse("2026-10-07T08:41:12Z"), response.presence.getValue("u2").toDomain().lastSeen)
        assertTrue(response.presence.getValue("u3").toDomain().isUnknown)
    }

    @Test
    fun `a server that keeps no version sends none, and a moment that does not read is dropped`() {
        val response = wireJson.decodeFromString(
            PresenceQueryResponseDto.serializer(),
            """{"presence": {"u1": {"online": false, "lastSeen": "вчера"}}}""",
        )

        assertNull(response.seq)
        assertTrue(response.presence.getValue("u1").toDomain().isUnknown)
    }

    @Test
    fun `a presence frame is the snapshot's entry with its version and its topic`() {
        val frame = wireJson.decodeFromString(
            PresenceFrameDto.serializer(),
            """{"type": "presence", "userId": "001448.cea10bdd.1123", "online": false,
               "lastSeen": "2026-10-07T09:00:00Z", "seq": 4190, "topic": "presence:001448.cea10bdd.1123"}""",
        )

        assertEquals("001448.cea10bdd.1123", frame.userId)
        assertEquals(4190L, frame.seq)
        assertFalse(frame.toDomain().online)
    }

    @Test
    fun `an arrival on the shelf carries the public profile and a departure does not`() {
        val join = wireJson.decodeFromString(
            RosterFrameDto.serializer(),
            """{"type": "presence_roster", "op": "join", "userId": "u7", "seq": 12,
               "user": {"userId": "u7", "firstName": "Анна", "lastName": "Петрова", "avatar_url": null},
               "topic": "online-roster"}""",
        )
        val leave = wireJson.decodeFromString(
            RosterFrameDto.serializer(),
            """{"type": "presence_roster", "op": "leave", "userId": "u7", "seq": 13, "topic": "online-roster"}""",
        )

        assertEquals("Анна", join.user?.firstName)
        assertNull(leave.user)
        assertEquals(13L, leave.seq)
    }
}
