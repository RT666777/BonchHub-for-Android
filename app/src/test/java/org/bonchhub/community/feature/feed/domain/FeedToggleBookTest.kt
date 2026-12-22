package org.bonchhub.community.feature.feed.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedToggleBookTest {
    @Test
    fun `a hide asks for a request`() {
        val book = FeedToggleBook<String>()
        assertTrue(book.set("hide:1", true))
        assertEquals(true, book.next("hide:1"))
    }

    @Test
    fun `hide and undo before the first request sends nothing`() {
        val book = FeedToggleBook<String>()
        assertTrue(book.set("hide:1", true))
        assertFalse(book.set("hide:1", false))
        assertNull(book.next("hide:1"))
        assertFalse(book.finish("hide:1"))
    }

    @Test
    fun `an undo while the put flies sends a delete after it is confirmed`() {
        val book = FeedToggleBook<String>()
        book.set("hide:1", true)
        assertEquals(true, book.next("hide:1"))
        assertFalse(book.set("hide:1", false))
        book.confirmed("hide:1", true)
        assertEquals(false, book.next("hide:1"))
        book.confirmed("hide:1", false)
        assertNull(book.next("hide:1"))
        assertFalse(book.finish("hide:1"))
    }

    @Test
    fun `hide, undo and hide again while the put flies sends nothing more`() {
        val book = FeedToggleBook<String>()
        book.set("hide:1", true)
        book.next("hide:1")
        book.set("hide:1", false)
        book.set("hide:1", true)
        book.confirmed("hide:1", true)
        assertNull(book.next("hide:1"))
        assertTrue(book.finish("hide:1"))
    }

    @Test
    fun `a failure returns the last wish and drops the key`() {
        val book = FeedToggleBook<String>()
        book.set("hide:1", true)
        book.next("hide:1")
        book.set("hide:1", false)
        assertFalse(book.failed("hide:1"))
        assertTrue(book.set("hide:1", true))
    }

    @Test
    fun `a failed hide that was not undone rolls back`() {
        val book = FeedToggleBook<String>()
        book.set("hide:1", true)
        book.next("hide:1")
        assertTrue(book.failed("hide:1"))
    }

    @Test
    fun `a new key after a finished loop starts a new loop`() {
        val book = FeedToggleBook<String>()
        book.set("mute:u", true)
        book.next("mute:u")
        book.confirmed("mute:u", true)
        assertNull(book.next("mute:u"))
        book.finish("mute:u")
        assertTrue(book.set("mute:u", false))
        assertEquals(false, book.next("mute:u"))
    }

    @Test
    fun `keys do not meet`() {
        val book = FeedToggleBook<String>()
        assertTrue(book.set("hide:1", true))
        assertTrue(book.set("hide:2", true))
        book.set("hide:1", false)
        assertEquals(true, book.next("hide:2"))
    }

    @Test
    fun `an unmute starts from muted`() {
        val book = FeedToggleBook<String>()
        assertTrue(book.set("mute:u", false))
        assertEquals(false, book.next("mute:u"))
    }
}
