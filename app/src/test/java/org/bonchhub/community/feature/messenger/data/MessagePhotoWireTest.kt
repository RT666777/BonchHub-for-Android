package org.bonchhub.community.feature.messenger.data

import org.bonchhub.community.feature.messenger.data.local.ChatListRow
import org.bonchhub.community.feature.messenger.data.local.mergeMessage
import org.bonchhub.community.feature.messenger.domain.albumLabel
import org.bonchhub.community.feature.messenger.domain.albumSummary
import org.bonchhub.community.testing.wirePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class MessagePhotoWireTest {
    private val viewer = "u-self"

    private val page = wirePayload(MessagesPageDto.serializer(), "messaging_photo_messages.json")

    @Test
    fun `an album's words are its caption, never the stand-in`() {
        val message = page.messages[0].toEntity(viewer).toDomain(viewer)
        assertEquals("На паре", message.body)
        assertEquals(2, message.photos.size)
        assertTrue(message.isAlbum)
    }

    @Test
    fun `an album without a caption has no words at all`() {
        val message = page.messages[1].toEntity(viewer).toDomain(viewer)
        assertNull(message.body)
        assertEquals(1, message.photos.size)
    }

    @Test
    fun `the photos keep their order, sizes and the three addresses`() {
        val photos = page.messages[0].toEntity(viewer).toDomain(viewer).photos
        assertEquals(listOf(12L, 13L), photos.map { it.serverId })
        assertEquals(2560 to 1920, photos[0].width to photos[0].height)
        assertEquals("https://api.example.test/messaging/photos/12/preview", photos[0].previewModel)
        assertEquals("https://api.example.test/messaging/photos/12/full", photos[0].fullModel)
        assertEquals("https://api.example.test/messaging/photos/12/thumbnail", photos[0].thumbnailModel)
        assertNotNull(photos[0].placeholder)
        assertNull(photos[1].placeholder)
    }

    @Test
    fun `a deleted album is a deleted message with nothing in it`() {
        val message = page.messages[2].toEntity(viewer).toDomain(viewer)
        assertTrue(message.isDeleted)
        assertNull(message.body)
        assertTrue(message.photos.isEmpty())
    }

    @Test
    fun `an album with a video is read from media, not drawn as its stand-in`() {
        val message = page.messages[3].toEntity(viewer).toDomain(viewer)
        assertNull(message.body)
        assertTrue(message.isAlbum)
        assertEquals(4200L, message.photos.single().video?.durationMs)
    }

    @Test
    fun `this phone's file is drawn rather than the address while it has one`() {
        val entity = page.messages[1].toEntity(viewer).copy(
            photosJson = encodeStoredPhotos(
                decodeStoredPhotos(page.messages[1].toEntity(viewer).photosJson)!!.map { it.copy(file = "a.jpg") },
            ),
        )
        val photo = entity.toDomain(viewer) { "/files/messenger_outbox/u-self/$it" }.photos.single()
        assertEquals("file:///files/messenger_outbox/u-self/a.jpg", photo.previewModel)
        assertEquals("file:///files/messenger_outbox/u-self/a.jpg", photo.fullModel)
        assertEquals("outbox-a.jpg", photo.key)
    }

    @Test
    fun `the chat list names an album by its caption or by what it is`() {
        assertEquals("Фото", albumLabel(1))
        assertEquals("Альбом: 3 фото", albumLabel(3))
        assertEquals("На паре", albumSummary("  На паре ", 2))
        assertEquals("Альбом: 2 фото", albumSummary("", 2))

        val album = page.messages[1].toEntity(viewer)
        val preview = listRow(lastBody = album.body, lastPhotosJson = album.photosJson).toDomain(viewer).preview!!
        assertEquals("Фото", preview.text)
        assertEquals(11L, preview.photo?.serverId)
    }

    @Test
    fun `a deleted album in the list has no picture`() {
        val album = page.messages[1].toEntity(viewer)
        val preview = listRow(lastBody = null, lastPhotosJson = album.photosJson, lastIsDeleted = true).toDomain(viewer).preview!!
        assertNull(preview.photo)
    }

    @Test
    fun `the server's copy keeps this phone's files by position`() {
        val local = page.messages[0].toEntity(viewer).let { sent ->
            sent.copy(
                messageId = null,
                photosJson = encodeStoredPhotos(
                    listOf(
                        StoredMessagePhoto(width = 2560, height = 1920, file = "one.jpg"),
                        StoredMessagePhoto(width = 1920, height = 2560, file = "two.jpg"),
                    ),
                ),
            )
        }
        val merged = mergeMessage(local, page.messages[0].toEntity(viewer))
        val photos = decodeStoredPhotos(merged.photosJson)!!
        assertEquals(listOf(12L, 13L), photos.map { it.id })
        assertEquals(listOf("one.jpg", "two.jpg"), photos.map { it.file })
    }

    @Test
    fun `a caption taken away by an edit stays away`() {
        val captioned = page.messages[0].toEntity(viewer)
        val edited = captioned.copy(body = null, version = 2, editedAt = Instant.parse("2026-09-28T17:00:00Z"))
        assertNull(mergeMessage(captioned, edited).body)
    }

    @Test
    fun `an older copy does not put a removed caption back`() {
        val captioned = page.messages[0].toEntity(viewer)
        val edited = captioned.copy(body = null, version = 2)
        assertNull(mergeMessage(edited, captioned).body)
    }

    @Test
    fun `a deletion takes the photos with it`() {
        val album = page.messages[0].toEntity(viewer)
        val deleted = album.copy(isDeleted = true, body = null, photosJson = null, version = 2)
        assertNull(mergeMessage(album, deleted).photosJson)
    }

    @Test
    fun `an upload is used for 23 hours and sent again after`() {
        val uploadedAt = Instant.parse("2026-09-28T10:00:00Z")
        val photo = PendingMessagePhoto(
            file = "a.jpg",
            width = 1,
            height = 1,
            uploaded = StoredMessagePhoto(id = 7),
            uploadedAtMillis = uploadedAt.toEpochMilli(),
        )
        assertEquals(7L, photo.usableUpload(uploadedAt.plus(Duration.ofHours(22)))?.id)
        assertNull(photo.usableUpload(uploadedAt.plus(Duration.ofHours(23))))
        assertNull(photo.copy(uploaded = null).usableUpload(uploadedAt))
    }

    @Test
    fun `a photo with no address is dropped rather than drawn as a hole`() {
        assertNull(PhotoDto(id = 1).toStored())
        assertNotNull(PhotoDto(id = 1, url = "https://api.example.test/messaging/photos/1/full").toStored())
    }

    @Test
    fun `an album is sent with its ids and words with none`() {
        val json = kotlinx.serialization.json.Json { encodeDefaults = false }
        assertEquals(
            """{"clientMessageId":"c","body":""}""",
            json.encodeToString(SendMessageRequest.serializer(), SendMessageRequest("c", "")),
        )
        assertEquals(
            """{"clientMessageId":"c","body":"","photoIds":[3,4]}""",
            json.encodeToString(SendMessageRequest.serializer(), SendMessageRequest("c", "", listOf(3, 4))),
        )
    }

    private fun listRow(lastBody: String?, lastPhotosJson: String?, lastIsDeleted: Boolean = false) = ChatListRow(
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
        updatedAt = Instant.parse("2026-09-28T16:40:00Z"),
        lastMessageId = 919,
        lastSenderUserId = "u-self",
        lastBody = lastBody,
        lastSentAt = Instant.parse("2026-09-28T16:38:00Z"),
        lastIsDeleted = lastIsDeleted,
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
