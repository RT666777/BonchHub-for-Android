package org.bonchhub.community.feature.messenger.data

import org.bonchhub.community.core.video.data.VideoMediaDto
import org.bonchhub.community.core.video.data.VideoUploadState
import org.bonchhub.community.core.video.domain.VideoStream
import org.bonchhub.community.feature.messenger.data.local.ChatListRow
import org.bonchhub.community.feature.messenger.data.local.mergeMessage
import org.bonchhub.community.feature.messenger.domain.albumLabel
import org.bonchhub.community.testing.wirePayload
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

class MessageVideoWireTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val viewer = "u-self"

    private val page = wirePayload(MessagesPageDto.serializer(), "messaging_video_messages.json")

    @Test
    fun `a video message's words are its caption, never the stand-in`() {
        val message = page.messages[0].toEntity(viewer).toDomain(viewer)
        assertEquals("С открытой лекции", message.body)
        assertTrue(message.isAlbum)
    }

    @Test
    fun `a video is its poster with the length and the sound beside it`() {
        val video = page.messages[0].toEntity(viewer).toDomain(viewer).photos.single()
        assertEquals(7L, video.serverId)
        assertEquals(1080 to 1920, video.width to video.height)
        assertEquals("https://api.example.test/messaging/videos/7/poster", video.previewModel)
        assertEquals("https://api.example.test/messaging/videos/7/poster", video.fullModel)
        assertEquals("https://api.example.test/messaging/videos/7/thumbnail", video.thumbnailModel)
        assertNotNull(video.placeholder)
        assertEquals(42_000L, video.video?.durationMs)
        assertEquals(true, video.video?.hasAudio)
        assertNull(video.video?.localFile)
    }

    @Test
    fun `photos and videos keep one order, and a kind this build does not know is left out`() {
        val album = page.messages[1].toEntity(viewer).toDomain(viewer).photos
        assertEquals(listOf(21L, 21L, 22L), album.map { it.serverId })
        assertEquals(listOf(false, true, false), album.map { it.video != null })
        assertEquals(false, album[1].video?.hasAudio)
    }

    @Test
    fun `photo 21 and video 21 are two attachments, not one`() {
        val album = page.messages[1].toEntity(viewer).toDomain(viewer).photos
        assertNotEquals(album[0].key, album[1].key)
    }

    @Test
    fun `a video without a word about its sound is taken to have one`() {
        val stored = MessageMediaItemDto(type = "video", id = 1, posterUrl = "https://x.test/p").toStored()
        assertEquals(true, stored?.video?.hasAudio)
    }

    @Test
    fun `a deleted video message is a deleted message with nothing in it`() {
        val message = page.messages[2].toEntity(viewer).toDomain(viewer)
        assertTrue(message.isDeleted)
        assertNull(message.body)
        assertTrue(message.photos.isEmpty())
    }

    @Test
    fun `an album is named with its videos in the server's words`() {
        assertEquals("Фото", albumLabel(photos = 1, videos = 0))
        assertEquals("Альбом: 3 фото", albumLabel(photos = 3, videos = 0))
        assertEquals("Видео", albumLabel(photos = 0, videos = 1))
        assertEquals("Альбом: 2 видео", albumLabel(photos = 0, videos = 2))
        assertEquals("Альбом: 2 фото, 1 видео", albumLabel(photos = 2, videos = 1))
    }

    @Test
    fun `the chat list names a video message by its caption or by what it is`() {
        val lone = page.messages[0].toEntity(viewer).photosJson
        val mixed = page.messages[1].toEntity(viewer).photosJson
        assertEquals("Видео", listRow(lastBody = null, lastPhotosJson = lone).toDomain(viewer).preview?.text)
        assertEquals("Подпись", listRow(lastBody = "Подпись", lastPhotosJson = lone).toDomain(viewer).preview?.text)
        assertEquals("Альбом: 2 фото, 1 видео", listRow(lastBody = null, lastPhotosJson = mixed).toDomain(viewer).preview?.text)
    }

    @Test
    fun `photos alone are sent as photoIds, anything with a video as media`() {
        assertEquals(null to null, albumRequestFields(null))
        val photos = listOf(MediaRefDto("photo", 3), MediaRefDto("photo", 4))
        assertEquals(listOf(3L, 4L) to null, albumRequestFields(photos))
        val mixed = listOf(MediaRefDto("photo", 3), MediaRefDto("video", 3))
        assertEquals(null to mixed, albumRequestFields(mixed))
    }

    @Test
    fun `a send with a video carries media and no photoIds`() {
        val json = Json { encodeDefaults = false }
        val (photoIds, media) = albumRequestFields(listOf(MediaRefDto("video", 7), MediaRefDto("photo", 12)))
        assertEquals(
            """{"clientMessageId":"c","body":"","media":[{"type":"video","id":7},{"type":"photo","id":12}]}""",
            json.encodeToString(SendMessageRequest.serializer(), SendMessageRequest("c", "", photoIds, media)),
        )
    }

    @Test
    fun `a queued video keeps its server upload across a restart`() {
        val queued = listOf(
            PendingMessagePhoto(
                file = "a.jpg",
                width = 1080,
                height = 1920,
                video = PendingMessageVideo(
                    durationMs = 42_000,
                    hasAudio = true,
                    upload = VideoUploadState("u-1", 7, 31_457_280, "ab12").toStored(),
                ),
            ),
        )
        val restored = decodePendingPhotos(encodePendingPhotos(queued))
        assertEquals(queued, restored)
        assertEquals(VideoUploadState("u-1", 7, 31_457_280, "ab12"), restored?.single()?.video?.upload?.toState())
    }

    @Test
    fun `a queue written before videos reads as photos`() {
        val old = """[{"file":"a.jpg","width":10,"height":20}]"""
        assertNull(decodePendingPhotos(old)?.single()?.video)
        assertNull(decodeStoredPhotos(old)?.single()?.video)
    }

    @Test
    fun `a video's files are named after its poster`() {
        assertEquals(listOf("a.jpg", "a-source.mp4", "a-video.mp4"), outboxFileNames("a.jpg"))
    }

    @Test
    fun `this phone plays the compressed copy once it exists, the picked one until then`() {
        val stored = listOf(
            StoredMessagePhoto(width = 1080, height = 1920, file = "a.jpg", video = StoredMessageVideo(42_000, true)),
        )
        val pathOf: (String) -> String? = { File(folder.root, it).absolutePath }
        assertNull(stored.toDomain(pathOf).single().video?.localFile)

        val source = folder.newFile("a-source.mp4")
        assertEquals(source.absolutePath, stored.toDomain(pathOf).single().video?.localFile)
        assertEquals(false, stored.toDomain(pathOf).single().video?.isPrepared)

        val prepared = folder.newFile("a-video.mp4")
        assertEquals(prepared.absolutePath, stored.toDomain(pathOf).single().video?.localFile)
        assertEquals(true, stored.toDomain(pathOf).single().video?.isPrepared)
    }

    @Test
    fun `the server's copy of a sent video keeps this phone's file`() {
        val local = listOf(StoredMessagePhoto(width = 1080, height = 1920, file = "a.jpg", video = StoredMessageVideo(42_000, true)))
        val incoming = decodeStoredPhotos(page.messages[0].toEntity(viewer).photosJson)!!
        val carried = carryLocalFiles(local, incoming).single()
        assertEquals("a.jpg", carried.file)
        assertEquals(7L, carried.id)
        assertEquals(42_000L, carried.video?.durationMs)
    }

    @Test
    fun `a newer copy of a video message keeps the video and this phone's file`() {
        val sent = page.messages[0].toEntity(viewer)
        val existing = sent.copy(
            photosJson = encodeStoredPhotos(decodeStoredPhotos(sent.photosJson)!!.map { it.copy(file = "a.jpg") }),
        )
        val merged = mergeMessage(existing, sent.copy(version = 2, body = null))
        val video = decodeStoredPhotos(merged.photosJson)!!.single()
        assertEquals("a.jpg", video.file)
        assertNotNull(video.video)
    }

    @Test
    fun `a just uploaded video is stored as the bubble will draw it`() {
        val stored = VideoMediaDto(
            id = 9,
            width = 720,
            height = 1280,
            durationMs = 5_000,
            hasAudio = false,
            posterUrl = "https://api.example.test/messaging/videos/9/poster",
            thumbnailUrl = "https://api.example.test/messaging/videos/9/thumbnail",
        ).toStoredMessageVideo()
        assertEquals(9L, stored?.id)
        assertEquals("video", stored?.mediaType)
        assertEquals("https://api.example.test/messaging/videos/9/poster", stored?.previewUrl)
        assertEquals(false, stored?.video?.hasAudio)
        assertNull(VideoMediaDto(id = 9).toStoredMessageVideo())
    }

    @Test
    fun `a stream asked for on demand is the same video whatever lambda asks for it`() {
        val first = VideoStream.OnDemand("messaging-video-7") { "https://a.test/1" }
        val second = VideoStream.OnDemand("messaging-video-7") { "https://a.test/2" }
        assertEquals(first, second)
        assertNotEquals(first, VideoStream.OnDemand("messaging-video-8") { null })
    }

    private fun listRow(lastBody: String?, lastPhotosJson: String?) = ChatListRow(
        chatId = 11,
        chatType = "direct",
        title = null,
        peerUserId = "u-peer",
        peerFirstName = "Аркадий",
        peerLastName = "Белов",
        peerAvatarUrl = null,
        peerStatus = null,
        peerEmojiId = null,
        peerIsDeleted = false,
        unreadCount = 0,
        updatedAt = Instant.parse("2026-11-24T15:10:00Z"),
        lastMessageId = 931,
        lastSenderUserId = "u-peer",
        lastBody = lastBody,
        lastSentAt = Instant.parse("2026-11-24T15:02:00Z"),
        lastIsDeleted = false,
        lastReadAt = null,
        lastDeliveredAt = null,
        lastFailure = null,
        lastServiceJson = null,
        lastPhotosJson = lastPhotosJson,
        groupPhotoId = null,
        groupPhotoThumbnailUrl = null,
        groupPhotoPreviewUrl = null,
        groupPhotoPlaceholder = null,
        memberCount = 0,
        viewerRole = null,
        isMuted = false,
    )
}
