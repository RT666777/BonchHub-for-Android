package org.bonchhub.community.feature.feed.domain

import org.bonchhub.community.feature.wall.domain.PostMediaKind
import org.bonchhub.community.feature.wall.domain.PostMediaRef
import org.bonchhub.community.feature.wall.domain.PostVideo
import org.bonchhub.community.feature.wall.domain.WallException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedComposerRulesTest {
    private fun content(
        text: String = "",
        photos: List<Long?> = emptyList(),
        poll: List<String>? = null,
        lesson: FeedLesson? = null,
    ) = FeedDraftContent(text, photos.size, photos.map { id -> id?.let { PostMediaRef(PostMediaKind.PHOTO, it) } }, poll, lesson)

    private fun photoRefs(vararg ids: Long) = ids.map { PostMediaRef(PostMediaKind.PHOTO, it) }

    private val lesson = FeedLesson("Физика", "Лекция", "пн, 27 окт., 10:45", "513/1")

    @Test
    fun `an empty draft is empty and cannot be published`() {
        assertTrue(isDraftEmpty(content()))
        assertFalse(canPublishNew(content()))
    }

    @Test
    fun `a text of only invisible characters is empty`() {
        assertTrue(isDraftEmpty(content("​ \n")))
        assertFalse(canPublishNew(content("​ \n")))
    }

    @Test
    fun `a whitespace-only draft with a poll is not empty`() {
        val draft = content(text = "   ", poll = listOf("Да", "Нет"))
        assertFalse(isDraftEmpty(draft))
        assertTrue(canPublishNew(draft))
    }

    @Test
    fun `a photo, a pair or an empty poll is content`() {
        assertFalse(isDraftEmpty(content(photos = listOf(1L))))
        assertFalse(isDraftEmpty(content(lesson = lesson)))
        assertFalse(isDraftEmpty(content(poll = emptyList())))
        assertFalse(canPublishNew(content(poll = emptyList())))
    }

    @Test
    fun `a photo still uploading counts as an attachment`() {
        assertTrue(canPublishNew(content(photos = listOf(null))))
    }

    @Test
    fun `one filled option and one blank disables publish`() {
        assertFalse(canPublishNew(content("вопрос", poll = listOf("Да", "  "))))
    }

    @Test
    fun `a duplicate option disables publish`() {
        assertFalse(canPublishNew(content("вопрос", poll = listOf("Да", " да "))))
    }

    @Test
    fun `a text over 500 disables publish and 500 does not`() {
        assertTrue(canPublishNew(content("a".repeat(500))))
        assertFalse(canPublishNew(content("a".repeat(501))))
        assertTrue(canPublishNew(content("a".repeat(500) + "\n\n\n\n  ")))
    }

    private val original = feedPost(1, body = "Привет", photos = listOf(photo(1), photo(2)))

    @Test
    fun `an unchanged draft has no edits`() {
        val same = content("Привет", photos = listOf(1L, 2L))
        assertFalse(hasEdits(same, original))
        assertFalse(canSaveEdit(same, original))
    }

    @Test
    fun `a change of the text or of the photos' order is an edit`() {
        assertTrue(hasEdits(content("Привет!", photos = listOf(1L, 2L)), original))
        assertTrue(hasEdits(content("Привет", photos = listOf(2L, 1L)), original))
        assertTrue(hasEdits(content("Привет", photos = listOf(1L)), original))
        assertTrue(hasEdits(content("Привет", photos = listOf(1L, 2L, null)), original))
    }

    @Test
    fun `inner whitespace the server would clean is not an edit`() {
        assertFalse(hasEdits(content("  Привет \n\n\n\n", photos = listOf(1L, 2L)), original))
    }

    @Test
    fun `an edit may clear the text only with a photo, a poll or a pair left`() {
        assertTrue(canSaveEdit(content("", photos = listOf(1L, 2L)), original))
        val textOnly = feedPost(1, body = "Привет")
        assertFalse(canSaveEdit(content(""), textOnly))
        assertTrue(canSaveEdit(content(""), textOnly.copy(poll = feedPoll())))
        assertTrue(canSaveEdit(content(""), textOnly.copy(lesson = lesson)))
    }

    @Test
    fun `an edit over 500 cannot be saved`() {
        assertFalse(canSaveEdit(content("a".repeat(501), photos = listOf(1L, 2L)), original))
        assertTrue(canSaveEdit(content("a".repeat(500), photos = listOf(1L, 2L)), original))
    }

    @Test
    fun `a replay that returned the first attempt's text needs a follow-up edit`() {
        val answered = feedPost(1, body = "первая версия")
        assertTrue(needsFollowUpEdit(isRetry = true, sentBody = "вторая версия", sentMedia = emptyList(), answered = answered))
    }

    @Test
    fun `a replay with other photos needs a follow-up edit, one with the same does not`() {
        val answered = feedPost(1, body = "текст", photos = listOf(photo(1), photo(2)))
        assertTrue(needsFollowUpEdit(true, "текст", photoRefs(2, 1), answered))
        assertFalse(needsFollowUpEdit(true, "текст", photoRefs(1, 2), answered))
    }

    @Test
    fun `a photo and a video with the same number are two attachments`() {
        val video = photo(1).copy(video = PostVideo(streamUrl = "https://api.example/v", durationMs = 42_000, hasAudio = true))
        val withVideo = feedPost(1, body = "текст", photos = listOf(video))
        assertTrue(needsFollowUpEdit(true, "текст", photoRefs(1), withVideo))
        assertFalse(needsFollowUpEdit(true, "текст", listOf(PostMediaRef(PostMediaKind.VIDEO, 1)), withVideo))
        assertTrue(hasEdits(content("текст", photos = listOf(1L)), withVideo))
    }

    @Test
    fun `a first attempt never earns a follow-up`() {
        val answered = feedPost(1, body = "другое")
        assertFalse(needsFollowUpEdit(isRetry = false, sentBody = "текст", sentMedia = emptyList(), answered = answered))
    }

    @Test
    fun `the answered text is compared cleaned`() {
        val answered = feedPost(1, body = "текст\n\n\n\n")
        assertFalse(needsFollowUpEdit(true, "текст", emptyList(), answered))
    }

    @Test
    fun `a timeout is an unknown outcome and an answer is not`() {
        assertTrue(isOutcomeUnknown(WallException.Unavailable()))
        assertFalse(isOutcomeUnknown(WallException.Refused("empty_body", "Нельзя отправить пустую запись.")))
        assertFalse(isOutcomeUnknown(FeedException.Rejected(RuntimeException("422"))))
        assertFalse(isOutcomeUnknown(FeedException.Throttled(null)))
        assertFalse(isOutcomeUnknown(WallException.NotFound()))
    }

    @Test
    fun `the counter is hidden until a character is typed`() {
        assertEquals(FeedCounterState.Hidden, counterState(""))
        assertEquals(FeedCounterState.Hidden, counterState("​"))
    }

    @Test
    fun `the counter is a ring until 20 remain`() {
        assertEquals(FeedCounterState.Ring(1f / 500), counterState("a"))
        assertEquals(FeedCounterState.Ring(479f / 500), counterState("a".repeat(479)))
    }

    @Test
    fun `the number appears at 480 and counts down to zero`() {
        assertEquals(FeedCounterState.Warning(20), counterState("a".repeat(480)))
        assertEquals(FeedCounterState.Warning(19), counterState("a".repeat(481)))
        assertEquals(FeedCounterState.Warning(0), counterState("a".repeat(500)))
    }

    @Test
    fun `past 500 the counter shows the excess`() {
        assertEquals(FeedCounterState.Over(1), counterState("a".repeat(501)))
        assertEquals(FeedCounterState.Over(10), counterState("a".repeat(510)))
    }

    @Test
    fun `the counter counts code points`() {
        assertEquals(FeedCounterState.Warning(0), counterState("😀".repeat(500)))
    }
}
