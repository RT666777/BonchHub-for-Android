package org.bonchhub.community.core.notifications

import org.bonchhub.community.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class PushLinksTest {
    @Test
    fun `the server's link comes first and the type's follows it`() {
        val message = PushMessage.from(
            mapOf(
                "type" to "lk_zachetka",
                "link" to "bonchhub://menu/semester-progress",
                "body" to "Новая оценка",
            ),
            collapseKey = null,
        )

        assertEquals(
            listOf("bonchhub://menu/semester-progress", PushLinks.MENU_RECORD_BOOK),
            message?.links,
        )
    }

    @Test
    fun `a link that says what the type says is carried once`() {
        val message = PushMessage.from(
            mapOf("type" to "schedule_change", "link" to "bonchhub://schedule/changes", "body" to "…"),
            collapseKey = null,
        )

        assertEquals(listOf(PushLinks.SCHEDULE_CHANGES), message?.links)
    }

    @Test
    fun `a push sent before links existed still leads where its type is about`() {
        assertEquals(PushLinks.MESSAGES_TEACHERS, PushLinks.fallback("lk_message", emptyMap()))
        assertEquals(PushLinks.MESSAGES_GROUP_FILES, PushLinks.fallback("lk_group_files", emptyMap()))
        assertEquals(PushLinks.SCHEDULE, PushLinks.fallback("auto_mark", emptyMap()))
        assertEquals(PushLinks.MENU_ATTESTATION, PushLinks.fallback("lk_attestation", emptyMap()))
        assertEquals(PushLinks.MENU_ELECTIVES, PushLinks.fallback("lk_electives", emptyMap()))
        assertEquals(PushLinks.MENU_TEACHER_SURVEY, PushLinks.fallback("lk_teacher_survey", emptyMap()))
        assertEquals(PushLinks.PROFILE_MY_SUGGESTIONS, PushLinks.fallback("suggestion_status", emptyMap()))
    }

    @Test
    fun `addressed pushes are addressed from the numbers FCM writes out as strings`() {
        assertEquals(
            "bonchhub://messages/chat/11?peer=user-7",
            PushLinks.fallback("messenger_message", mapOf("chatId" to "11", "senderUserId" to "user-7")),
        )
        assertEquals(
            "bonchhub://review/7?teacher=13",
            PushLinks.fallback("review_comment", mapOf("review_id" to "7", "teacher_id" to "13")),
        )
        assertEquals(
            "bonchhub://messages/chat/11",
            PushLinks.fallback("messenger_message", mapOf("chatId" to " 11 ")),
        )
    }

    @Test
    fun `an addressed push missing its address falls back to the list it belongs to`() {
        assertEquals(PushLinks.MESSAGES_USERS, PushLinks.fallback("messenger_message", emptyMap()))
        assertEquals(
            PushLinks.MENU_TEACHERS,
            PushLinks.fallback("review_comment", mapOf("review_id" to "7")),
        )
        assertEquals(PushLinks.MESSAGES_USERS, PushLinks.fallback("messenger_message", mapOf("chatId" to "0")))
    }

    @Test
    fun `a wall push without a link leads to its post, or to the profile without an id`() {
        assertEquals("bonchhub://wall/post/5", PushLinks.fallback("wall_comment", mapOf("post_id" to "5")))
        assertEquals("bonchhub://wall/post/9", PushLinks.fallback("wall_post", mapOf("post_id" to "9")))
        assertEquals(PushLinks.PROFILE, PushLinks.fallback("wall_post", emptyMap()))
    }

    @Test
    fun `a feed reply without a link leads to its post and focuses the reply field`() {
        assertEquals("bonchhub://feed/post/5?reply=1", PushLinks.fallback("feed_reply", mapOf("post_id" to "5")))
        assertEquals("bonchhub://menu/feed", PushLinks.fallback("feed_reply", emptyMap()))
    }

    @Test
    fun `the peer is escaped the way the server escapes it`() {
        assertEquals("bonchhub://messages/chat/42?peer=a%26b%3Dc%20d", PushLinks.chat(42, "a&b=c d"))
    }

    @Test
    fun `an announcement with nothing to point at opens the app as it is`() {
        assertNull(PushLinks.fallback("broadcast", emptyMap()))
        assertNull(PushLinks.fallback(null, emptyMap()))

        val message = PushMessage.from(mapOf("title" to "Объявление", "body" to "Текст"), collapseKey = null)
        assertEquals(emptyList<String>(), message?.links)
    }

    @Test
    fun `a push of the group leads to its post, else to the section`() {
        assertEquals("bonchhub://group/post/7", PushLinks.fallback("group_announcement", mapOf("postId" to "7")))
        assertEquals(PushLinks.MENU_GROUP, PushLinks.fallback("group_homework", emptyMap()))
        assertEquals(PushLinks.MENU_GROUP, PushLinks.fallback("group_proposal", mapOf("postId" to "7")))
        assertEquals(PushLinks.MENU_TASKS, PushLinks.fallback("group_homework_digest", emptyMap()))
    }

    @Test
    fun `the group's pushes have a channel and a switch of their own`() {
        listOf("group_announcement", "group_homework", "group_homework_digest", "group_proposal", "group_proposal_resolved").forEach {
            val type = PushType.of(it)
            assertEquals(BonchNotificationChannel.GROUP, type.channel)
            assertTrue(type.pref != null)
        }
        assertFalse(PushType.GROUP_ANNOUNCEMENT.isAllowedBy(NotificationPreferences(groupAnnouncements = false)))
    }

    @Test
    fun `a like and a mutual like lead to the section, whatever else they carry`() {
        assertEquals("bonchhub://menu/dating", PushLinks.MENU_DATING)
        assertEquals(PushLinks.MENU_DATING, PushLinks.fallback("dating_like", emptyMap()))
        assertEquals(PushLinks.MENU_DATING, PushLinks.fallback("dating_match", mapOf("peerUserId" to "u-7")))
    }

    @Test
    fun `a request leads to the requests, an answer to the friends, and one switch stops both`() {
        assertEquals(PushLinks.PROFILE_FRIEND_REQUESTS, PushLinks.fallback("social_request", mapOf("user_id" to "u2")))
        assertEquals(PushLinks.PROFILE_FRIENDS, PushLinks.fallback("social_friend", emptyMap()))

        assertEquals(PushType.SOCIAL_REQUEST, PushType.of("social_request"))
        assertEquals(PushType.SOCIAL_FRIEND, PushType.of("social_friend"))
        listOf(PushType.SOCIAL_REQUEST, PushType.SOCIAL_FRIEND).forEach {
            assertEquals(BonchNotificationChannel.FRIENDS, it.channel)
            assertTrue(it.isAllowedBy(NotificationPreferences()))
            assertFalse(it.isAllowedBy(NotificationPreferences(socialFollows = false)))
            assertTrue(it.isAllowedBy(NotificationPreferences(wallPosts = false, wallComments = false)))
        }
    }

    @Test
    fun `the dating pushes have a channel and a switch of their own`() {
        assertEquals(PushType.DATING_LIKE, PushType.of("dating_like"))
        assertEquals(PushType.DATING_MATCH, PushType.of("dating_match"))
        listOf(PushType.DATING_LIKE, PushType.DATING_MATCH).forEach {
            assertEquals(BonchNotificationChannel.DATING, it.channel)
            assertEquals(BuildConfig.DATING_ENABLED, it.isAllowedBy(NotificationPreferences()))
            assertFalse(it.isAllowedBy(NotificationPreferences(dating = false)))
        }
        assertEquals(
            BuildConfig.DATING_ENABLED,
            PushType.DATING_LIKE.isAllowedBy(NotificationPreferences(wallPosts = false, wallComments = false)),
        )
    }

    @Test
    fun `while «Знакомства» are hidden their pushes are dropped and their channel is not created`() {
        assertEquals(BuildConfig.DATING_ENABLED, BonchNotificationChannel.DATING.isAvailable)
        BonchNotificationChannel.entries.filter { it != BonchNotificationChannel.DATING }
            .forEach { assertTrue(it.name, it.isAvailable) }
    }
}
