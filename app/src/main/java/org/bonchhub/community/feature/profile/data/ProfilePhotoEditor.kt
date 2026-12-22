package org.bonchhub.community.feature.profile.data

import android.net.Uri
import org.bonchhub.community.core.account.AccountRepository
import kotlinx.coroutines.CancellationException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

sealed interface PhotoUploadOutcome {
    data class Uploaded(val url: String?) : PhotoUploadOutcome

    data object Unreadable : PhotoUploadOutcome

    data class Failed(val error: Exception) : PhotoUploadOutcome
}

@Singleton
class ProfilePhotoEditor @Inject constructor(
    private val accounts: AccountRepository,
    private val encoder: AvatarImageEncoder,
) {
    suspend fun upload(uri: Uri): PhotoUploadOutcome {
        val encoded = try {
            encoder.encode(uri)
        } catch (_: IOException) {
            return PhotoUploadOutcome.Unreadable
        }
        return try {
            PhotoUploadOutcome.Uploaded(
                accounts.uploadAvatar(
                    image = encoded.bytes,
                    fileName = encoded.fileName,
                    mimeType = encoded.mimeType,
                ),
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            PhotoUploadOutcome.Failed(error)
        }
    }

    suspend fun delete(): Exception? = try {
        accounts.deleteAvatar()
        null
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        error
    }
}
