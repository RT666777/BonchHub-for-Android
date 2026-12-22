package org.bonchhub.community.feature.spotlight.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

data class Spotlight(
    val id: Int,
    val trigger: String,
    val eyebrow: String?,
    val title: String,
    val body: String,
    val imageUrl: String?,
    val action: SpotlightAction?,
    val form: SpotlightForm? = null,
)

data class SpotlightAction(val title: String, val link: String)

sealed interface SpotlightTrigger {
    val key: String

    data object Launch : SpotlightTrigger {
        override val key: String = "launch"
    }

    data class Tab(val slug: String) : SpotlightTrigger {
        override val key: String = "tab:$slug"
    }
}

@Serializable
enum class SpotlightEvent {
    @SerialName("shown")
    SHOWN,

    @SerialName("dismissed")
    DISMISSED,

    @SerialName("action")
    ACTION,
}

@Serializable
data class QueuedSpotlightEvent(val id: Int, val event: SpotlightEvent)

interface SpotlightArtwork

data class SpotlightPresentation(
    val spotlight: Spotlight,
    val artwork: SpotlightArtwork?,
    val isSample: Boolean = false,
)

interface SpotlightRemoteDataSource {
    suspend fun pending(): List<Spotlight>

    suspend fun report(spotlightId: Int, event: SpotlightEvent)

    suspend fun submit(spotlightId: Int, answers: Map<String, SpotlightAnswer>)
}

interface SpotlightEventStore {
    suspend fun read(): List<QueuedSpotlightEvent>

    suspend fun write(events: List<QueuedSpotlightEvent>)
}

fun interface SpotlightArtworkLoader {
    suspend fun load(url: String): SpotlightArtwork?
}
