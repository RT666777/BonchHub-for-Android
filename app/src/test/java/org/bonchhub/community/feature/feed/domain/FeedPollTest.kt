package org.bonchhub.community.feature.feed.domain

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedPollTest {
    private val now = Instant.parse("2026-10-30T12:00:00Z")

    private fun votes(poll: FeedPoll?) = poll?.options?.map { it.votes }

    @Test
    fun `a poll is closed from the moment the server says so or its time comes`() {
        assertFalse(feedPoll(closesAt = now.plusSeconds(1)).isClosed(now))
        assertTrue(feedPoll(closesAt = now).isClosed(now))
        assertTrue(feedPoll(closesAt = now.plusSeconds(3_600), closed = true).isClosed(now))
        assertFalse(feedPoll(closesAt = null).isClosed(now))
    }

    @Test
    fun `a day is rounded to the nearest`() {
        assertEquals(FeedPollDeadline.Days(1), pollDeadline(feedPoll(closesAt = now.plusSeconds(24 * 3_600L)), now))
        assertEquals(FeedPollDeadline.Days(1), pollDeadline(feedPoll(closesAt = now.plusSeconds(35 * 3_600L)), now))
        assertEquals(FeedPollDeadline.Days(2), pollDeadline(feedPoll(closesAt = now.plusSeconds(36 * 3_600L)), now))
    }

    @Test
    fun `under a day it is hours, floored, and under an hour it says so`() {
        assertEquals(FeedPollDeadline.Hours(5), pollDeadline(feedPoll(closesAt = now.plusSeconds(5 * 3_600L + 1_800)), now))
        assertEquals(FeedPollDeadline.Hours(23), pollDeadline(feedPoll(closesAt = now.plusSeconds(24 * 3_600L - 1)), now))
        assertEquals(FeedPollDeadline.LessThanHour, pollDeadline(feedPoll(closesAt = now.plusSeconds(59 * 60L)), now))
    }

    @Test
    fun `a poll past its time is closed`() {
        assertEquals(FeedPollDeadline.Closed, pollDeadline(feedPoll(closesAt = now.minusSeconds(1)), now))
    }

    @Test
    fun `a poll with no end is none, unless the server closed it`() {
        assertEquals(FeedPollDeadline.None, pollDeadline(feedPoll(closesAt = null), now))
        assertEquals(FeedPollDeadline.Closed, pollDeadline(feedPoll(closesAt = null, closed = true), now))
    }

    @Test
    fun `a share is part of all votes and zero while there are none`() {
        val poll = feedPoll(votes = listOf(3, 1))
        assertEquals(0.75f, poll.share(poll.options[0]), 0.0001f)
        val empty = feedPoll(votes = listOf(0, 0))
        assertEquals(0f, empty.share(empty.options[0]), 0f)
    }

    @Test
    fun `a first vote adds one`() {
        val voted = votingFor(feedPoll(votes = listOf(2, 1)), 2)
        assertEquals(listOf(2, 2), votes(voted))
        assertEquals(2L, voted.myVote)
    }

    @Test
    fun `a move takes a vote off one option and puts it on the other`() {
        val voted = votingFor(feedPoll(votes = listOf(3, 1), myVote = 1), 2)
        assertEquals(listOf(2, 2), votes(voted))
        assertEquals(2L, voted.myVote)
    }

    @Test
    fun `a retraction takes the vote off`() {
        val retracted = votingFor(feedPoll(votes = listOf(3, 1), myVote = 1), null)
        assertEquals(listOf(2, 1), votes(retracted))
        assertNull(retracted.myVote)
    }

    @Test
    fun `the same choice changes nothing, an unknown option id changes no count`() {
        val poll = feedPoll(votes = listOf(3, 1), myVote = 1)
        assertEquals(poll, votingFor(poll, 1))
        val unknown = votingFor(feedPoll(votes = listOf(3, 1)), 99)
        assertEquals(listOf(3, 1), votes(unknown))
        assertEquals(99L, unknown.myVote)
    }

    @Test
    fun `a frame keeps the own vote`() {
        val current = feedPoll(votes = listOf(3, 1), myVote = 1)
        val merged = mergedPoll(feedPoll(votes = listOf(4, 1), myVote = null), current)
        assertEquals(listOf(4, 1), votes(merged))
        assertEquals(1L, merged.myVote)
    }

    @Test
    fun `a closed poll stays closed after a frame that says it is open`() {
        val merged = mergedPoll(feedPoll(closed = false), feedPoll(closed = true))
        assertTrue(merged.isClosedOnServer)
    }

    @Test
    fun `nothing is known about a post that was never applied`() {
        assertNull(PollIntentBook().poll(1))
    }

    @Test
    fun `a vote is drawn at once over what the server last said`() {
        val book = PollIntentBook()
        book.apply(feedPoll(votes = listOf(2, 1)), 1, fromFrame = false)
        book.begin(1, 2)
        assertEquals(listOf(2, 2), votes(book.poll(1)))
        assertEquals(PollIntentBook.Desired(2), book.desired(1))
    }

    @Test
    fun `a frame during the flight is held and the answer counts once`() {
        val book = PollIntentBook()
        book.apply(feedPoll(votes = listOf(2, 1)), 1, fromFrame = false)
        book.begin(1, 1)
        book.apply(feedPoll(votes = listOf(3, 1)), 1, fromFrame = true)
        assertEquals(listOf(3, 1), votes(book.poll(1)))

        val settled = book.applyResponse(feedPoll(votes = listOf(3, 1), myVote = 1), 1)

        assertTrue(settled)
        assertEquals(listOf(3, 1), votes(book.poll(1)))
        assertEquals(1L, book.poll(1)?.myVote)
        assertNull(book.desired(1))
    }

    @Test
    fun `a refusal because the poll closed draws it closed with the votes the server had`() {
        val book = PollIntentBook()
        book.apply(feedPoll(votes = listOf(2, 1)), 1, fromFrame = false)
        book.begin(1, 1)
        book.abandon(1, closed = true)
        val drawn = book.poll(1)
        assertNotNull(drawn)
        assertTrue(drawn!!.isClosedOnServer)
        assertEquals(listOf(2, 1), votes(drawn))
        assertNull(drawn.myVote)
        assertNull(book.desired(1))
    }

    @Test
    fun `a frame held through a failed vote is merged in`() {
        val book = PollIntentBook()
        book.apply(feedPoll(votes = listOf(2, 1)), 1, fromFrame = false)
        book.begin(1, 1)
        book.apply(feedPoll(votes = listOf(2, 4)), 1, fromFrame = true)
        book.abandon(1, closed = false)
        assertEquals(listOf(2, 4), votes(book.poll(1)))
        assertNull(book.poll(1)?.myVote)
    }

    @Test
    fun `a second tap during the flight asks once more with the last choice`() {
        val book = PollIntentBook()
        book.apply(feedPoll(votes = listOf(2, 1)), 1, fromFrame = false)
        book.begin(1, 1)
        book.begin(1, 2)

        val settledFirst = book.applyResponse(feedPoll(votes = listOf(3, 1), myVote = 1), 1)
        assertFalse(settledFirst)
        assertEquals(PollIntentBook.Desired(2), book.desired(1))
        assertEquals(listOf(2, 2), votes(book.poll(1)))

        val settledSecond = book.applyResponse(feedPoll(votes = listOf(2, 2), myVote = 2), 1)
        assertTrue(settledSecond)
        assertNull(book.desired(1))
        assertEquals(listOf(2, 2), votes(book.poll(1)))
    }

    @Test
    fun `a read replaces what is stored but never reopens a closed poll`() {
        val book = PollIntentBook()
        book.apply(feedPoll(votes = listOf(2, 1), closed = true), 1, fromFrame = false)
        book.apply(feedPoll(votes = listOf(5, 1), closed = false, myVote = 1), 1, fromFrame = false)
        val drawn = book.poll(1)!!
        assertEquals(listOf(5, 1), votes(drawn))
        assertEquals(1L, drawn.myVote)
        assertTrue(drawn.isClosedOnServer)
    }

    @Test
    fun `a frame outside any vote keeps the own vote`() {
        val book = PollIntentBook()
        book.apply(feedPoll(votes = listOf(2, 1), myVote = 1), 1, fromFrame = false)
        book.apply(feedPoll(votes = listOf(2, 2)), 1, fromFrame = true)
        assertEquals(1L, book.poll(1)?.myVote)
        assertEquals(listOf(2, 2), votes(book.poll(1)))
    }

    @Test
    fun `a forgotten post has no poll`() {
        val book = PollIntentBook()
        book.apply(feedPoll(), 1, fromFrame = false)
        book.begin(1, 1)
        book.forget(1)
        assertNull(book.poll(1))
        assertNull(book.desired(1))
    }
}
