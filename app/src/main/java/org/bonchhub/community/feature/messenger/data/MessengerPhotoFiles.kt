package org.bonchhub.community.feature.messenger.data

import android.content.Context
import android.net.Uri
import org.bonchhub.community.core.coroutines.IoDispatcher
import coil3.ImageLoader
import org.bonchhub.community.core.media.ImageDownscaler
import org.bonchhub.community.core.media.MessengerImageLoader
import org.bonchhub.community.core.video.data.VideoPreparation
import org.bonchhub.community.core.video.data.VideoPreparationException
import org.bonchhub.community.core.video.domain.VIDEO_MAX_BYTES
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class StagedPhoto(
    val file: String,
    val path: String,
    val width: Int,
    val height: Int,
    val video: StagedVideo? = null,
)

data class StagedVideo(val durationMs: Long, val hasAudio: Boolean, val sourcePath: String)

@Singleton
class MessengerPhotoFiles @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val downscaler: ImageDownscaler,
    @param:MessengerImageLoader private val imageLoader: ImageLoader,
    @param:IoDispatcher private val dispatcher: CoroutineDispatcher,
    private val videoPreparation: dagger.Lazy<VideoPreparation>,
) {
    private val root: File get() = File(context.filesDir, "messenger_outbox")

    fun directory(ownerUserId: String): File =
        File(root, ownerUserId.replace(Regex("[^A-Za-z0-9._-]"), "_").ifEmpty { "_" })

    fun file(ownerUserId: String, name: String): File = File(directory(ownerUserId), name)

    fun pathOf(ownerUserId: String, name: String): String? =
        file(ownerUserId, name).takeIf { it.isFile }?.absolutePath

    suspend fun stage(ownerUserId: String, uri: Uri): StagedPhoto {
        val jpeg = downscaler.fittedJpeg(uri, PHOTO_MAX_DIMENSION, PHOTO_QUALITY, PHOTO_MAX_BYTES)
        return withContext(dispatcher) {
            val directory = directory(ownerUserId).apply { mkdirs() }
            val name = "${UUID.randomUUID()}.jpg"
            val partial = File(directory, "$name.part")
            try {
                partial.writeBytes(jpeg.bytes)
                if (!partial.renameTo(File(directory, name))) throw IOException("cannot keep $name")
            } catch (error: IOException) {
                partial.delete()
                throw error
            }
            StagedPhoto(name, File(directory, name).absolutePath, jpeg.width, jpeg.height)
        }
    }

    suspend fun stageVideo(ownerUserId: String, uri: Uri): StagedPhoto {
        val preparation = videoPreparation.get()
        val fits = preparation.fits(uri) ?: throw VideoPreparationException(VideoPreparationException.Reason.UNREADABLE)
        if (!fits) throw VideoPreparationException(VideoPreparationException.Reason.TOO_LONG)
        val preview = preparation.preview(uri)
            ?: throw VideoPreparationException(VideoPreparationException.Reason.UNREADABLE)
        return withContext(dispatcher) {
            val directory = directory(ownerUserId).apply { mkdirs() }
            val name = "${UUID.randomUUID()}.jpg"
            val poster = File(directory, name)
            val source = File(directory, videoSourceFileName(name))
            val partial = File(directory, "${source.name}.part")
            try {
                val length = runCatching {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
                }.getOrNull() ?: -1L
                if (length > 0 && directory.usableSpace < length + VIDEO_MAX_BYTES * 2) {
                    throw VideoPreparationException(VideoPreparationException.Reason.DISK_FULL)
                }
                if (!preview.poster.renameTo(poster)) {
                    preview.poster.copyTo(poster, overwrite = true)
                    preview.poster.delete()
                }
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw VideoPreparationException(VideoPreparationException.Reason.UNREADABLE)
                input.use { stream -> partial.outputStream().use { stream.copyTo(it, COPY_BUFFER) } }
                if (!partial.renameTo(source)) throw IOException("cannot keep ${source.name}")
            } catch (error: Exception) {
                partial.delete()
                poster.delete()
                source.delete()
                preview.poster.delete()
                throw when (error) {
                    is VideoPreparationException -> error
                    is IOException -> VideoPreparationException(
                        if (directory.usableSpace < VIDEO_MAX_BYTES) {
                            VideoPreparationException.Reason.DISK_FULL
                        } else {
                            VideoPreparationException.Reason.UNREADABLE
                        },
                        error,
                    )
                    else -> error
                }
            }
            StagedPhoto(
                file = name,
                path = poster.absolutePath,
                width = preview.width,
                height = preview.height,
                video = StagedVideo(preview.durationMs, preview.hasAudio, source.absolutePath),
            )
        }
    }

    suspend fun keepPreparedVideo(ownerUserId: String, poster: String, prepared: File) = withContext(dispatcher) {
        val target = file(ownerUserId, preparedVideoFileName(poster))
        target.delete()
        if (!prepared.renameTo(target)) {
            val partial = File(target.parentFile, "${target.name}.part")
            try {
                prepared.copyTo(partial, overwrite = true)
                if (!partial.renameTo(target)) throw IOException("cannot keep ${target.name}")
            } finally {
                partial.delete()
                prepared.delete()
            }
        }
        file(ownerUserId, videoSourceFileName(poster)).delete()
        target
    }

    suspend fun read(ownerUserId: String, name: String): ByteArray? = withContext(dispatcher) {
        file(ownerUserId, name).takeIf { it.isFile }?.readBytes()
    }

    suspend fun delete(ownerUserId: String, names: Collection<String>) = withContext(dispatcher) {
        names.flatMap(::outboxFileNames).forEach { file(ownerUserId, it).delete() }
    }

    suspend fun seedCache(ownerUserId: String, name: String, url: String) = withContext(dispatcher) {
        val cache = imageLoader.diskCache ?: return@withContext
        val source = file(ownerUserId, name).takeIf { it.isFile } ?: return@withContext
        cache.openSnapshot(url)?.let { snapshot ->
            snapshot.close()
            return@withContext
        }
        val editor = cache.openEditor(url) ?: return@withContext
        try {
            cache.fileSystem.write(editor.data) { write(source.readBytes()) }
            cache.fileSystem.write(editor.metadata) {}
            editor.commit()
        } catch (error: Exception) {
            editor.abort()
        }
    }

    suspend fun prune(ownerUserId: String, keep: Set<String>) = withContext(dispatcher) {
        val kept = keep.flatMapTo(HashSet(), ::outboxFileNames)
        directory(ownerUserId).listFiles()?.forEach { file ->
            if (file.name !in kept) file.delete()
        }
    }

    private companion object {
        const val PHOTO_MAX_DIMENSION = 2560
        const val PHOTO_QUALITY = 85

        const val PHOTO_MAX_BYTES = 9 * 1024 * 1024

        const val COPY_BUFFER = 256 * 1024
    }
}

@Singleton
class MessengerUploadProgress @Inject constructor() {
    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progress: StateFlow<Map<String, Float>> = _progress.asStateFlow()

    fun set(file: String, fraction: Float) = _progress.update { it + (file to fraction) }

    fun clear(files: Collection<String>) = _progress.update { it - files.toSet() }
}
