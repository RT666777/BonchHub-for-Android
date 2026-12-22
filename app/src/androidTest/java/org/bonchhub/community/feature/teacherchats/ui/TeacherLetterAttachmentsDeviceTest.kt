package org.bonchhub.community.feature.teacherchats.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.bonchhub.community.feature.teacherchats.data.AttachmentReader
import org.bonchhub.community.feature.teacherchats.domain.TeacherLetterAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class TeacherLetterAttachmentsDeviceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun incomingShowsAndOpensEveryFileIncludingDuplicateNames() = checkAttachments(outgoing = false)
    @Test fun outgoingShowsAndOpensEveryFileIncludingDuplicateNames() = checkAttachments(outgoing = true)

    private fun checkAttachments(outgoing: Boolean) {
        val opened = mutableListOf<String>()
        val files = listOf(
            TeacherLetterAttachment("Документ.pdf", "https://example.invalid/first"),
            TeacherLetterAttachment("Документ.pdf", "https://example.invalid/second"),
            TeacherLetterAttachment("Без ссылки.pdf", null),
        )
        compose.setContent {
            MaterialTheme {
                Surface {
                    Column(Modifier.width(320.dp).padding(12.dp)) {
                        TeacherLetterAttachments(files, outgoing) { opened += it }
                    }
                }
            }
        }
        compose.onAllNodesWithText("Документ.pdf").assertCountEquals(2)
        compose.onAllNodesWithText("Документ.pdf")[0].assertIsDisplayed().performClick()
        compose.onAllNodesWithText("Документ.pdf")[1].assertIsDisplayed().performClick()
        compose.onNodeWithText("Без ссылки.pdf").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText("Ссылка недоступна").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(listOf("https://example.invalid/first", "https://example.invalid/second"), opened)
        }
    }

    @Test fun refreshedListCanShrinkClearAndGrowWithoutStaleRowsOrWrongClickTargets() {
        val files = mutableStateOf((0..2).map { TeacherLetterAttachment("Файл $it.pdf", "https://example.invalid/$it") })
        val opened = mutableListOf<String>()
        compose.setContent {
            MaterialTheme {
                Surface {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        TeacherLetterAttachments(files.value, false) { opened += it }
                    }
                }
            }
        }
        compose.onNodeWithText("Файл 2.pdf").assertIsDisplayed()
        compose.runOnIdle { files.value = files.value.take(1) }
        compose.onNodeWithText("Файл 2.pdf").assertDoesNotExist()
        compose.onNodeWithText("Файл 0.pdf").assertIsDisplayed()
        compose.runOnIdle { files.value = emptyList() }
        compose.onNodeWithText("Файл 0.pdf").assertDoesNotExist()
        compose.runOnIdle {
            files.value = (0..7).map { TeacherLetterAttachment("Файл $it.pdf", "https://example.invalid/new/$it") }
        }
        compose.onNodeWithText("Файл 7.pdf").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("https://example.invalid/new/7"), opened) }
    }

    @Test fun providerReadsEverySelectedFileInOrderEvenWhenNamesMatch() = withFiles { directory ->
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = File(directory, "a/same.pdf").apply { parentFile!!.mkdirs(); writeText("FIRST") }
        val second = File(directory, "b/same.pdf").apply { parentFile!!.mkdirs(); writeText("SECOND") }
        val third = File(directory, "third.pdf").apply { writeText("THIRD") }
        val uris = listOf(first, second, third).map { FileProvider.getUriForFile(context, "${context.packageName}.files", it) }
        val files = runBlocking { AttachmentReader(context, Dispatchers.IO).read(uris) }
        assertEquals(listOf("same.pdf", "same.pdf", "third.pdf"), files.map { it.fileName })
        assertEquals(listOf("FIRST", "SECOND", "THIRD"), files.map { it.bytes.toString(Charsets.UTF_8) })
    }

    @Test fun unreadableFileFailsTheWholeSelectionInsteadOfSilentlyDroppingIt() = withFiles { directory ->
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = File(directory, "first.pdf").apply { writeText("FIRST") }
        val missing = File(directory, "missing.pdf")
        val uris = listOf(first, missing).map { FileProvider.getUriForFile(context, "${context.packageName}.files", it) }
        assertThrows(IOException::class.java) {
            runBlocking { AttachmentReader(context, Dispatchers.IO).read(uris) }
        }
    }

    private fun withFiles(check: (File) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "group_files/attachment-check-${System.nanoTime()}").apply { mkdirs() }
        try { check(directory) } finally { directory.deleteRecursively() }
    }
}
