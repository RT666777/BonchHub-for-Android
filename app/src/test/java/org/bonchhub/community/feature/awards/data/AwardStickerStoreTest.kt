package org.bonchhub.community.feature.awards.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import kotlin.time.Duration.Companion.days

class AwardStickerStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val sticker = checkNotNull(javaClass.classLoader?.getResourceAsStream("award_sticker.tgs")).readBytes()
    private val id = sha256(sticker)

    @Test
    fun `a sticker that is what its id says is kept, and read back byte for byte`() {
        val store = AwardStickerStore(folder.root)
        assertTrue(store.save(id, sticker))
        assertArrayEquals(sticker, store.read(id))
    }

    @Test
    fun `content that does not hash to its id never reaches the disk`() {
        val store = AwardStickerStore(folder.root)
        assertFalse(store.save(id, sticker.copyOf(sticker.size - 1)))
        assertNull(store.read(id))
        assertTrue(folder.root.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `an id that is not a SHA-256 is never a file name`() {
        val store = AwardStickerStore(folder.root)
        assertFalse(AwardStickerStore.isValidId("../../shared_prefs/session"))
        assertFalse(AwardStickerStore.isValidId(id.uppercase()))
        assertFalse(store.save("../$id", sticker))
        assertNull(store.read("../$id"))
    }

    @Test
    fun `eviction removes stickers not shown for two weeks and abandoned partial writes`() {
        val store = AwardStickerStore(folder.root)
        store.save(id, sticker)
        val now = System.currentTimeMillis()
        val partial = File(folder.root, ".$id.tgs.1.part").apply { writeText("x"); setLastModified(now - 2 * 3_600_000) }

        store.markUsed(id, now - 13.days.inWholeMilliseconds)
        assertEquals(1, store.evict(now))
        assertFalse(partial.exists())
        assertTrue(store.read(id) != null)

        store.markUsed(id, now - 15.days.inWholeMilliseconds)
        assertEquals(1, store.evict(now))
        assertNull(store.read(id))
    }

    @Test
    fun `a tgs inflates to Lottie JSON`() {
        val json = TgsDecoder.jsonBytes(sticker).decodeToString()
        assertTrue(json.startsWith("{"))
        assertTrue("\"layers\"" in json)
    }

    @Test
    fun `uncompressed JSON passes through untouched`() {
        val plain = """{"v":"5.5.2"}""".encodeToByteArray()
        assertArrayEquals(plain, TgsDecoder.jsonBytes(plain))
    }

    @Test(expected = IOException::class)
    fun `a truncated gzip is refused rather than handed over half read`() {
        TgsDecoder.jsonBytes(sticker.copyOf(sticker.size / 2))
    }

    @Test(expected = IOException::class)
    fun `inflation stops at the limit instead of filling memory`() {
        val bomb = ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { it.write(ByteArray(1024 * 1024)) }
        }.toByteArray()
        TgsDecoder.jsonBytes(bomb, maxBytes = 64 * 1024)
    }

    private fun sha256(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
