package org.bonchhub.community.core.video.domain

import androidx.compose.runtime.Immutable

@Immutable
sealed interface VideoStream {
    data class Direct(val uri: String) : VideoStream

    class OnDemand(val key: String, private val resolver: suspend () -> String?) : VideoStream {
        suspend fun resolve(): String? = resolver()

        override fun equals(other: Any?): Boolean = other is OnDemand && other.key == key

        override fun hashCode(): Int = key.hashCode()

        override fun toString(): String = "OnDemand($key)"
    }
}

suspend fun VideoStream.resolveUri(): String? = when (this) {
    is VideoStream.Direct -> uri
    is VideoStream.OnDemand -> resolve()
}

val VideoStream.knownUri: String? get() = (this as? VideoStream.Direct)?.uri
