package org.bonchhub.community.feature.messenger.data

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import coil3.ImageLoader
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.media.MessengerImageLoader
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.video.data.VideoPlayback
import org.bonchhub.community.feature.messenger.domain.MessagePhoto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MessengerPhotoSaver @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:MessengerImageLoader private val imageLoader: ImageLoader,
    @param:SessionClient private val client: OkHttpClient,
    @param:IoDispatcher private val dispatcher: CoroutineDispatcher,
    private val videoLinks: MessengerVideoLinks,
    private val videoPlayback: dagger.Lazy<VideoPlayback>,
) {
    suspend fun save(photo: MessagePhoto) {
        if (photo.video != null) saveVideo(photo) else savePicture(photo)
    }

    private suspend fun saveVideo(photo: MessagePhoto) {
        val local = photo.video?.localFile?.let(::File)?.takeIf { it.isFile }
        val uri = local?.let { "file://${it.absolutePath}" }
            ?: photo.serverId?.let { videoLinks.url(it) }
            ?: throw IOException("Видео недоступно")
        withContext(dispatcher) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "bonchhub_${photo.serverId ?: System.currentTimeMillis()}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$PICTURES_SUBFOLDER")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val target = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Галерея не приняла видео")
            try {
                resolver.openOutputStream(target)?.use { output -> videoPlayback.get().copy(uri, output) }
                    ?: throw IOException("Галерея не приняла видео")
                resolver.update(target, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            } catch (error: Exception) {
                resolver.delete(target, null, null)
                throw error as? IOException ?: IOException(error)
            }
        }
    }

    private suspend fun savePicture(photo: MessagePhoto) = withContext(dispatcher) {
        val bytes = bytesOf(photo) ?: throw IOException("Фото не загрузилось")
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "bonchhub_${photo.serverId ?: System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$PICTURES_SUBFOLDER")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Галерея не приняла фото")
        try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: throw IOException("Галерея не приняла фото")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            throw error as? IOException ?: IOException(error)
        }
    }

    private fun bytesOf(photo: MessagePhoto): ByteArray? {
        photo.localFile?.let(::File)?.takeIf { it.isFile }?.let { return it.readBytes() }
        val url = photo.fullUrl ?: photo.previewUrl ?: return null
        imageLoader.diskCache?.let { cache ->
            cache.openSnapshot(url)?.use { snapshot ->
                return cache.fileSystem.read(snapshot.data) { readByteArray() }
            }
        }
        if (url.startsWith("file:")) return runCatching { File(java.net.URI(url)).readBytes() }.getOrNull()
        if (!url.startsWith("http")) return null
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body.bytes()
        }
    }

    private companion object {
        const val PICTURES_SUBFOLDER = "Bonch Hub"
    }
}
