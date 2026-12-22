package org.bonchhub.community.feature.teacherchats.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GroupFileSavingTest {
    @Test
    fun `one link is saved once however many postings carry it`() {
        val first = file(id = "1#0", url = "https://lk.sut.ru/a.pdf")
        val repost = file(id = "7#0", url = "https://lk.sut.ru/a.pdf")
        val other = file(id = "2#0", url = "https://lk.sut.ru/b.pdf")

        assertEquals(listOf(first, other), groupFileSaveQueue(listOf(first, repost, other), saved = emptySet()))
    }

    @Test
    fun `what is already on the phone is not fetched again`() {
        val saved = file(id = "1#0", url = "https://lk.sut.ru/a.pdf")
        val fresh = file(id = "2#0", url = "https://lk.sut.ru/b.pdf")

        assertEquals(listOf(fresh), groupFileSaveQueue(listOf(saved, fresh), saved = setOf(saved.url)))
    }

    @Test
    fun `select all picks every visible row while one is missing`() {
        assertEquals(setOf("a", "b", "c"), selectionAfterSelectAll(setOf("a"), visible = listOf("a", "b", "c")))
    }

    @Test
    fun `select all over a fully chosen screen clears only what is visible`() {
        assertEquals(setOf("x"), selectionAfterSelectAll(setOf("x", "a", "b"), visible = listOf("a", "b")))
    }

    @Test
    fun `select all over an empty screen changes nothing`() {
        assertEquals(setOf("x"), selectionAfterSelectAll(setOf("x"), visible = emptyList()))
    }

    @Test
    fun `a chosen file that a refresh took away is dropped from the choice`() {
        val listed = listOf(file(id = "1#0"), file(id = "2#0"))
        assertEquals(setOf("2#0"), selectionStillListed(setOf("2#0", "9#0"), listed))
    }

    @Test
    fun `a folder on the phone is called by its path`() {
        assertEquals("Download/Учёба", groupFileFolderLabel(EXTERNAL, "primary:Download/Учёба", "Учёба"))
        assertEquals("Documents", groupFileFolderLabel(EXTERNAL, "1A2B-3C4D:Documents/", "Documents"))
    }

    @Test
    fun `a volume's root and any other provider fall back to the display name`() {
        assertEquals("Внутренняя память", groupFileFolderLabel(EXTERNAL, "primary:", "Внутренняя память"))
        assertEquals("Учёба", groupFileFolderLabel("com.google.android.apps.docs.storage", "acc=1;doc=encoded=Xy", "Учёба"))
        assertNull(groupFileFolderLabel("com.example.provider", "opaque", " "))
    }

    private fun file(id: String, url: String = "https://lk.sut.ru/$id") = GroupFileItem(
        id = id,
        entryId = id.substringBefore('#'),
        fileName = "file.pdf",
        url = url,
        kind = GroupFileKind.PDF,
        sender = "",
        subject = "",
        sentAt = null,
        rawDate = "",
    )

    private companion object {
        const val EXTERNAL = "com.android.externalstorage.documents"
    }
}
