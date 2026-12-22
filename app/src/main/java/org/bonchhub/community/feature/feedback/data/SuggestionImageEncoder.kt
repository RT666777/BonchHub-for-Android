package org.bonchhub.community.feature.feedback.data

import android.net.Uri
import android.util.Base64
import org.bonchhub.community.core.media.ImageDownscaler
import org.bonchhub.community.feature.feedback.domain.SuggestionLimits
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SuggestionImageEncoder @Inject constructor(
    private val downscaler: ImageDownscaler,
) {
    suspend fun encode(uri: Uri): String {
        val jpeg = downscaler.jpegBytes(
            uri = uri,
            maxDimension = MAX_DIMENSION,
            maxBytes = SuggestionLimits.MAX_IMAGE_BYTES,
        )
        return "data:${ImageDownscaler.MIME_TYPE};base64," + Base64.encodeToString(jpeg, Base64.NO_WRAP)
    }

    private companion object {
        const val MAX_DIMENSION = 1_600
    }
}
