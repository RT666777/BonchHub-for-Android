package org.bonchhub.community.feature.feed.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedTextTest {
    @Test
    fun `CRLF and a lone CR become a line feed`() {
        assertEquals("a\nb\nc", cleanFeedBody("a\r\nb\rc"))
    }

    @Test
    fun `five blank lines become one`() {
        assertEquals("a\n\nb", cleanFeedBody("a\n\n\n\n\n\nb"))
    }

    @Test
    fun `one blank line is kept and lines of spaces count as blank`() {
        assertEquals("a\n\nb", cleanFeedBody("a\n\nb"))
        assertEquals("a\n\nb", cleanFeedBody("a\n \t\n  \nb"))
    }

    @Test
    fun `a text of only zero-width spaces is empty`() {
        assertEquals("", cleanFeedBody("​"))
        assertEquals("", cleanFeedBody("  ​‌‍⁠﻿\n\t"))
    }

    @Test
    fun `inner spaces and inner invisible marks are kept`() {
        assertEquals("a  b", cleanFeedBody("  a  b  "))
        assertEquals("a​b", cleanFeedBody("​a​b​"))
    }

    @Test
    fun `500 emoji count 500 though they are 1000 UTF-16 units`() {
        val text = "😀".repeat(500)
        assertEquals(1000, text.length)
        assertEquals(500, feedTextLength(text))
    }

    @Test
    fun `a ZWJ family counts its code points`() {
        val family = "👨‍👩‍👧"
        assertEquals(5, feedTextLength(family))
    }

    @Test
    fun `one line collapses every whitespace run and trims the invisible edges`() {
        assertEquals("a b c", oneLine("  a \t b\n\nc ​"))
        assertEquals("a b", oneLine("a  b"))
        assertEquals("", oneLine(" \n\t"))
    }

    @Test
    fun `poll options are one line each and the empty ones are dropped`() {
        assertEquals(listOf("a b", "c"), cleanPollOptions(listOf(" a   b ", "", "  ", "c")))
    }

    @Test
    fun `options that differ by case or surrounding spaces are duplicates`() {
        assertEquals(FeedPollProblem.DUPLICATE, pollProblem(listOf("Иду", " иду ")))
    }

    @Test
    fun `options that differ only by inner spaces are duplicates`() {
        assertEquals(FeedPollProblem.DUPLICATE, pollProblem(listOf("a  b", "a b")))
    }

    @Test
    fun `one filled option and one blank is too few`() {
        assertEquals(FeedPollProblem.TOO_FEW, pollProblem(listOf("Да", "  ")))
        assertEquals(FeedPollProblem.TOO_FEW, pollProblem(emptyList()))
    }

    @Test
    fun `five options are too many`() {
        assertEquals(FeedPollProblem.TOO_MANY, pollProblem(listOf("1", "2", "3", "4", "5")))
    }

    @Test
    fun `an option of 81 code points is too long and 80 is fine`() {
        assertEquals(FeedPollProblem.TOO_LONG, pollProblem(listOf("a".repeat(81), "b")))
        assertNull(pollProblem(listOf("a".repeat(80), "b")))
        assertNull(pollProblem(listOf("😀".repeat(80), "b")))
    }

    @Test
    fun `four valid options are no problem`() {
        assertNull(pollProblem(listOf("Да", "Нет", "Может", "Не знаю")))
    }

    @Test
    fun `an empty body is a problem only without attachments`() {
        assertEquals(FeedBodyProblem.EMPTY, feedBodyProblem("  ​ ", hasAttachments = false))
        assertNull(feedBodyProblem("  ​ ", hasAttachments = true))
    }

    @Test
    fun `the length is judged on the cleaned text`() {
        assertNull(feedBodyProblem("a".repeat(500) + "\n\n\n  ", hasAttachments = false))
        assertEquals(FeedBodyProblem.TOO_LONG, feedBodyProblem("a".repeat(501), hasAttachments = true))
    }
}
