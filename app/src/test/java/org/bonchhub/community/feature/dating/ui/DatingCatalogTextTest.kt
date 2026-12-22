package org.bonchhub.community.feature.dating.ui

import org.bonchhub.community.R
import org.bonchhub.community.feature.dating.domain.DatingCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DatingCatalogTextTest {
    @Test
    fun `every question this build knows has its own words, retired ones included`() {
        (DatingCatalog.promptIds + DatingCatalog.retiredPromptIds).forEach { id ->
            assertNotEquals(id, R.string.dating_prompt_unknown, DatingCatalogText.prompt(id))
        }
    }

    @Test
    fun `a question from a newer server is captioned neutrally`() {
        assertEquals(R.string.dating_prompt_unknown, DatingCatalogText.prompt("not_yet_invented"))
    }

    @Test
    fun `no two questions share their words`() {
        val ids = DatingCatalog.promptIds + DatingCatalog.retiredPromptIds
        assertEquals(ids.size, ids.map(DatingCatalogText::prompt).toSet().size)
    }
}
