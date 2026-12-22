package org.bonchhub.community.feature.teacherchats.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.bonchhub.community.core.coroutines.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AttachmentReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun read(uris: List<Uri>): List<TeacherAttachment> = withContext(ioDispatcher) {
        uris.map { uri -> read(uri) }
    }

    private fun read(uri: Uri): TeacherAttachment {
        val name = displayName(uri) ?: throw IOException("The selected file has no display name")
        val bytes = context.contentResolver.openInputStream(uri)?.use { readAttachmentBytes(it) }
            ?: throw IOException("The selected file could not be opened")

        return TeacherAttachment(
            fileName = name,
            mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream",
            bytes = bytes,
        )
    }

    private fun displayName(uri: Uri): String? = context.contentResolver
        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
        }
}

internal fun readAttachmentBytes(input: InputStream): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    val limit = MAX_ATTACHMENT_BYTES.toInt() + 1
    while (output.size() < limit) {
        val read = input.read(buffer, 0, minOf(buffer.size, limit - output.size()))
        if (read < 0) break
        output.write(buffer, 0, read)
    }
    return output.toByteArray()
}
