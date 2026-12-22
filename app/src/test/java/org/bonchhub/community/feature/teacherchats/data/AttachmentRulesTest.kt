package org.bonchhub.community.feature.teacherchats.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AttachmentRulesTest {
    @Test
    fun `the formats the cabinet accepts are accepted`() {
        listOf("отчёт.pdf", "таблица.XLSX", "скан.jpeg", "записка.txt").forEach { name ->
            assertNull(name, attachmentProblem(name, sizeBytes = 1_024))
        }
    }

    @Test
    fun `anything else is refused by extension, not by mime type`() {
        assertEquals(AttachmentProblem.EXTENSION, attachmentProblem("архив.zip", 1_024))
        assertEquals(AttachmentProblem.EXTENSION, attachmentProblem("безрасширения", 1_024))
    }

    @Test
    fun `five megabytes is the limit and it is inclusive`() {
        assertNull(attachmentProblem("скан.pdf", MAX_ATTACHMENT_BYTES))
        assertEquals(
            AttachmentProblem.TOO_LARGE,
            attachmentProblem("скан.pdf", MAX_ATTACHMENT_BYTES + 1),
        )
    }

    @Test
    fun `the format is answered for before the size`() {
        assertEquals(
            AttachmentProblem.EXTENSION,
            attachmentProblem("архив.zip", MAX_ATTACHMENT_BYTES * 2),
        )
    }
}
