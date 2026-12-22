package org.bonchhub.community.core.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusEmojiTest {
    @Test
    fun `a glyph is drawn as text`() {
        assertEquals(StatusEmoji.Unicode("🎓"), statusEmojiOf("🎓"))
    }

    @Test
    fun `an uploaded file is fetched`() {
        val emoji = statusEmojiOf("a3f0.png")

        assertTrue(emoji is StatusEmoji.Custom)
        assertTrue((emoji as StatusEmoji.Custom).url.endsWith("media/statuses/a3f0.png"))
    }

    @Test
    fun `a long emoji sequence is still an emoji`() {
        assertEquals(StatusEmoji.Unicode("🏴󠁧󠁢󠁳󠁣󠁴󠁿"), statusEmojiOf("🏴󠁧󠁢󠁳󠁣󠁴󠁿"))
        assertEquals(StatusEmoji.Unicode("👩‍👩‍👧‍👦"), statusEmojiOf("👩‍👩‍👧‍👦"))
    }

    @Test
    fun `nothing to draw is null rather than an empty badge`() {
        assertNull(statusEmojiOf(null))
        assertNull(statusEmojiOf(""))
        assertNull(statusEmojiOf("   "))
    }
}
