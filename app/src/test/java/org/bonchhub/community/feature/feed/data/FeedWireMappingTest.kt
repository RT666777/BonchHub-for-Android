package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.feature.feed.domain.FeedAudience
import org.bonchhub.community.feature.feed.domain.FeedPostEvent
import org.bonchhub.community.feature.feed.domain.FeedReplyPolicy
import org.bonchhub.community.feature.feed.domain.FeedReplyPreviewReason
import org.bonchhub.community.feature.feed.domain.FeedReplySort
import org.bonchhub.community.feature.feed.domain.FeedScope
import org.bonchhub.community.feature.wall.domain.PostMediaKind
import org.bonchhub.community.feature.wall.domain.PostMediaRef
import org.bonchhub.community.feature.wall.domain.ReactionCatalog
import org.bonchhub.community.testing.wireFixture
import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.time.Instant

class FeedWireMappingTest {
    private val receivedAt = Instant.parse("2026-10-30T12:00:00Z")

    private fun page(name: String, scope: FeedScope = FeedScope.FOR_YOU, readAt: Long = 7) =
        wirePayload(FeedPageDto.serializer(), name).toDomain(scope, receivedAt, readAt)

    private fun post(json: String, viewerSpecific: Boolean = true) =
        wireJson.decodeFromString(FeedPostDto.serializer(), json).toDomain(viewerSpecific, receivedAt, readAt = 1)

    private val forYou = page("feed_page_for_you.json")
    private val fullPost = wirePayload(FeedPostEnvelopeDto.serializer(), "feed_post.json").post
        .toDomain(isViewerSpecific = true, receivedAt = receivedAt, readAt = 1)

    @Test
    fun `an anonymous for-you page is a snapshot the viewer cannot act on`() {
        assertEquals(listOf(9L, 8L, 7L, 6L, 1L, 4L), forYou.items.map { it.id })
        assertEquals("9f2c41aa07be13d2", forYou.session)
        assertFalse(forYou.hasMore)
        assertNull(forYou.nextCursor)
        assertEquals(10, forYou.refreshAfterSeconds)
        val capabilities = forYou.items.first().capabilities
        assertFalse(capabilities.canReply)
        assertFalse(capabilities.canReact)
        assertEquals("sign_in", capabilities.replyDenial?.code)
        assertEquals("Войдите в профиль, чтобы отвечать.", capabilities.replyDenial?.message)
    }

    @Test
    fun `the scope is the one asked for and every post is stamped with the sequence it was read at`() {
        val following = page("feed_page_following.json", FeedScope.FOLLOWING, readAt = 42)

        assertEquals(FeedScope.FOLLOWING, following.scope)
        assertTrue(following.items.all { it.readAt == 42L })
        assertNull(following.session)
        assertEquals("c:117", following.nextCursor)
        assertTrue(following.hasMore)
        assertTrue(following.items.first().isSeen)
    }

    @Test
    fun `a poll is read with the Moscow deadline and the viewer's own vote`() {
        val poll = forYou.items.single { it.id == 1L }.poll!!

        assertEquals(listOf("Нет", "Позже"), poll.options.map { it.title })
        assertEquals(2, poll.totalVotes)
        assertNull(poll.myVote)
        assertEquals(Instant.parse("2026-11-03T18:12:32Z"), poll.closesAt)
        assertFalse(poll.isClosedOnServer)
    }

    @Test
    fun `a post with everything on it keeps all of it`() {
        assertEquals(listOf(5L), fullPost.photos.map { it.id })
        assertEquals("Математический анализ", fullPost.lesson?.subject)
        assertEquals("пн, 10:45", fullPost.lesson?.time)
        assertEquals(31L, fullPost.poll?.myVote)
        assertEquals(FeedReplyPolicy.FOLLOWERS, fullPost.replyPolicy)
        assertEquals(Instant.parse("2026-10-27T07:15:00Z"), fullPost.createdAt)
        assertEquals("followers_only", fullPost.capabilities.replyDenial?.code)
        assertEquals(7, fullPost.replyCount)
    }

    @Test
    fun `a broken photo is left out and an unknown audience is everyone`() {
        assertEquals(1, fullPost.photos.size)
        assertEquals(FeedAudience.EVERYONE, fullPost.audience)
    }

    @Test
    fun `a key this build has never heard of is ignored`() {
        assertEquals(119L, fullPost.id)
    }

    @Test
    fun `reactions are canonical and the viewer's own is known on a page`() {
        val reactions = fullPost.reactions

        assertEquals(listOf(ReactionCatalog.canonical("🔥"), ReactionCatalog.canonical("❤️")), reactions.counts.map { it.emoji })
        assertEquals("🔥", reactions.mine)
        assertTrue(reactions.isMineKnown)
        assertEquals(4L, reactions.version)
    }

    @Test
    fun `counts the server cannot have sent below zero are zero`() {
        val negative = post("""{"id":1,"author":{"userId":"u"},"replyCount":-3,"views":-1}""")

        assertEquals(0, negative.replyCount)
        assertEquals(0, negative.views)
    }

    @Test
    fun `a nameless author reads as a student and keeps nothing blank`() {
        val author = post("""{"id":1,"author":{"userId":"u","name":"  ","username":"","avatarUrl":"","group":""}}""").author

        assertEquals("Студент", author.name)
        assertNull(author.username)
        assertNull(author.avatarUrl)
        assertNull(author.group)
        assertFalse(author.isOfficial)
    }

    @Test
    fun `a private profile keeps every other field, and a missing flag is a public one`() {
        val hidden = fullPost.author
        assertFalse(hidden.profileVisible)
        assertEquals("Катя Сидорова", hidden.name)
        assertNotNull(hidden.avatarUrl)

        assertTrue(post("""{"id":1,"author":{"userId":"u"}}""").author.profileVisible)
        assertTrue(forYou.items.first().author.profileVisible)
    }

    @Test
    fun `a preview carries its reason, a count of replies under it and no thread of its own`() {
        val preview = forYou.items.single { it.id == 7L }.topReply!!

        assertEquals(FeedReplyPreviewReason.AUTHOR, preview.reason)
        assertEquals(0, preview.childCount)
        assertTrue(preview.reply.children.isEmpty())
        assertNull(preview.reply.rootId)
        assertEquals(7L, preview.reply.postId)
    }

    @Test
    fun `an answered preview, an unknown reason and no reason are three different things`() {
        assertEquals(FeedReplyPreviewReason.ANSWERED, fullPost.topReply?.reason)
        assertEquals(2, fullPost.topReply?.childCount)

        fun reasonOf(reason: String?) = post(
            """{"id":1,"author":{"userId":"u"},"topReply":{"id":2,"author":{"userId":"v"}${reason?.let { ""","reason":"$it"""" }.orEmpty()}}}""",
        ).topReply?.reason

        assertEquals(FeedReplyPreviewReason.POPULAR, reasonOf("brand_new"))
        assertNull(reasonOf(null))
    }

    private val replies = wirePayload(FeedRepliesPageDto.serializer(), "feed_replies.json")
        .toDomain(postId = 7, sort = FeedReplySort.TOP, receivedAt = receivedAt, readAt = 3)

    @Test
    fun `a two-level thread keeps its children in the order the server sent`() {
        assertEquals(listOf(60L, 55L, 61L), replies.threads.map { it.id })
        val branch = replies.threads.single { it.id == 55L }
        assertEquals(listOf(56L, 57L, 58L, 59L, 67L, 68L), branch.children.map { it.id })
        assertTrue(branch.children.all { it.rootId == 55L })
        assertTrue(branch.children.all { it.children.isEmpty() })
        assertEquals(10, replies.replyCount)
        assertEquals(3L, replies.readAt)
    }

    @Test
    fun `whom a reply answers is read only where the branch needs it`() {
        val branch = replies.threads.single { it.id == 55L }

        assertNull(branch.children.first().replyTo)
        val addressee = branch.children[1].replyTo!!
        assertEquals(56L, addressee.replyId)
        assertEquals("u2", addressee.userId)
        assertEquals("ivan", addressee.username)
    }

    @Test
    fun `an addressee without a username or a name is still a person`() {
        val reply = wireJson.decodeFromString(
            FeedReplyDto.serializer(),
            """{"id":5,"author":{"userId":"a","name":"Анна"},"replyTo":{"replyId":4,"userId":"b"}}""",
        ).toDomain(postId = 9, isViewerSpecific = true, receivedAt = receivedAt)

        assertEquals("Студент", reply.replyTo?.name)
        assertNull(reply.replyTo?.username)
        assertEquals(9L, reply.postId)
    }

    @Test
    fun `a tombstone has no words, no addressee and no reactions, but keeps its version`() {
        val reply = wireJson.decodeFromString(
            FeedReplyDto.serializer(),
            """{"id":5,"author":{"userId":"a"},"body":"secret","isDeleted":true,
               "replyTo":{"replyId":4,"userId":"b"},"reactions":[{"emoji":"🔥","count":2}],"myReaction":"🔥","reactionsVersion":6}""",
        ).toDomain(postId = 9, isViewerSpecific = true, receivedAt = receivedAt)

        assertTrue(reply.isDeleted)
        assertEquals("", reply.body)
        assertNull(reply.replyTo)
        assertTrue(reply.reactions.counts.isEmpty())
        assertEquals(6L, reply.reactions.version)
    }

    @Test
    fun `a date that will not parse is the moment the answer arrived`() {
        val reply = wireJson.decodeFromString(
            FeedReplyDto.serializer(),
            """{"id":5,"author":{"userId":"a"},"createdAt":"yesterday"}""",
        ).toDomain(postId = 9, isViewerSpecific = true, receivedAt = receivedAt)

        assertEquals(receivedAt, reply.createdAt)
    }

    @Test
    fun `a reply's author never carries a group, a mark or a profile flag`() {
        val author = replies.threads.first().author

        assertNull(author.group)
        assertFalse(author.isOfficial)
        assertTrue(author.profileVisible)
    }

    @Test
    fun `a cursor on the last page of replies is no cursor`() {
        val last = wireJson.decodeFromString(
            FeedRepliesPageDto.serializer(),
            """{"postId":3,"threads":[],"replyCount":0,"nextOffset":30,"hasMore":false}""",
        ).toDomain(3, FeedReplySort.RECENT, receivedAt, 1)

        assertNull(last.nextOffset)
        assertEquals(FeedReplySort.RECENT, last.sort)

        val more = wireJson.decodeFromString(
            FeedRepliesPageDto.serializer(),
            """{"postId":3,"threads":[],"replyCount":40,"nextOffset":30,"hasMore":true}""",
        ).toDomain(3, FeedReplySort.TOP, receivedAt, 1)
        assertEquals(30, more.nextOffset)
    }

    @Test
    fun `the rights on a replies page are the viewer's and stamped with their sequence`() {
        assertFalse(replies.capabilities.canReply)
        assertEquals("sign_in", replies.capabilities.replyDenial?.code)
    }

    private val wallPage = wirePayload(FeedWallPageDto.serializer(), "feed_walls.json")

    @Test
    fun `a wall item is a post with its owner and what the viewer may do there`() {
        val (post, extras) = decodeFeedWallItem(wireJson, wallPage.items.first(), receivedAt)!!

        assertEquals(293L, post.id)
        assertEquals("u3", extras.owner.userId)
        assertEquals("Катя Сидорова", extras.owner.name)
        assertEquals("u4", post.author.userId)
        assertFalse(extras.capabilities.canPost)
        assertEquals("sign_in", extras.capabilities.postDenial?.code)
        assertEquals(post.ownerUserId, extras.owner.userId)
    }

    @Test
    fun `a wall item is the viewer's own answer, so the reaction on it is known`() {
        val withOwn = JsonObject(wallPage.items.first() + ("myReaction" to JsonPrimitive("🍌")))
        val (post, _) = decodeFeedWallItem(wireJson, withOwn, receivedAt)!!

        assertTrue(post.reactions.isMineKnown)
        assertEquals(ReactionCatalog.canonical("🍌"), post.reactions.mine)
    }

    @Test
    fun `one bad wall item is skipped and the page survives`() {
        val broken = JsonObject(wallPage.items[1].filterKeys { it != "owner" })
        val page = wallPage.copy(items = listOf(wallPage.items[0], broken, wallPage.items[2])).toDomain(wireJson, receivedAt)

        assertEquals(listOf(293L, 291L), page.items.map { it.first.id })
    }

    @Test
    fun `a wall page keeps its cursor only while there is more`() {
        val page = wallPage.toDomain(wireJson, receivedAt)

        assertEquals(20, page.items.size)
        assertTrue(page.hasMore)
        assertEquals(271L, page.nextBeforeId)

        val last = wallPage.copy(hasMore = false).toDomain(wireJson, receivedAt)
        assertNull(last.nextBeforeId)
    }

    private val frames: List<JsonObject> =
        wireJson.parseToJsonElement(wireFixture("feed_frames.json")).jsonArray.map { it.jsonObject }

    private fun event(index: Int, postId: Long = 118) =
        decodeFeedFrame(wireJson, frames[index])?.toEvent(postId, receivedAt, readAt = 5)

    @Test
    fun `an updated post is the anonymous projection, with nothing of the viewer in it`() {
        val updated = event(0) as FeedPostEvent.Updated

        assertEquals("Исправленный текст", updated.post.body)
        assertFalse(updated.post.reactions.isMineKnown)
        assertNull(updated.post.poll?.myVote)
        assertEquals(Instant.parse("2026-10-27T09:30:00Z"), updated.post.editedAt)
        assertEquals(5L, updated.post.readAt)
    }

    @Test
    fun `an update is matched through the post inside it, a deletion through the id beside it`() {
        assertNull(frames[0]["postId"])
        assertNotNull(event(0))
        assertTrue(event(1) is FeedPostEvent.Deleted)
    }

    @Test
    fun `a reaction frame carries counts and a version but never the viewer's own`() {
        val reactions = event(2) as FeedPostEvent.Reactions

        assertEquals(4, reactions.reactions.counts.single().count)
        assertEquals(5L, reactions.reactions.version)
        assertFalse(reactions.reactions.isMineKnown)
        assertNull(reactions.reactions.mine)
    }

    @Test
    fun `a created reply brings the true count, and one that is not sent stays unknown`() {
        val created = event(3) as FeedPostEvent.ReplyCreated
        assertEquals(510L, created.reply.id)
        assertEquals(501L, created.reply.rootId)
        assertEquals("uuid-9", created.reply.clientReplyId)
        assertEquals(8, created.replyCount)
        assertFalse(created.reply.reactions.isMineKnown)

        val deleted = event(4) as FeedPostEvent.ReplyDeleted
        assertEquals(510L, deleted.replyId)
        assertEquals(7, deleted.replyCount)

        val noCount = decodeFeedFrame(
            wireJson,
            buildJsonObject {
                put("type", JsonPrimitive("feed_reply_deleted"))
                put("postId", JsonPrimitive(118))
                put("replyId", JsonPrimitive(5))
            },
        )!!.toEvent(118, receivedAt, 1) as FeedPostEvent.ReplyDeleted
        assertNull(noCount.replyCount)
    }

    @Test
    fun `a reply reaction and a poll frame are read, and a poll frame has no vote of the viewer`() {
        val reaction = event(5) as FeedPostEvent.ReplyReactions
        assertEquals(501L, reaction.replyId)
        assertEquals(1L, reaction.reactions.version)

        val poll = event(6) as FeedPostEvent.Poll
        assertEquals(6, poll.poll.totalVotes)
        assertNull(poll.poll.myVote)
    }

    @Test
    fun `a poll frame does not carry the viewer's vote even when the key is there`() {
        val frame = frames[6].toMutableMap()
        val poll = frame.getValue("poll").jsonObject.toMutableMap()
        poll["myVote"] = JsonPrimitive(31)
        frame["poll"] = JsonObject(poll)

        val event = decodeFeedFrame(wireJson, JsonObject(frame))!!.toEvent(118, receivedAt, 1) as FeedPostEvent.Poll

        assertNull(event.poll.myVote)
    }

    @Test
    fun `a frame about another post, from the future, or missing what it needs is nothing`() {
        assertNull(event(7))
        assertNull(event(8))
        assertNull(event(9))
        assertNull(event(10))
        assertTrue(event(7, postId = 119) is FeedPostEvent.Deleted)
    }

    @Test
    fun `a reaction frame without a version is nothing, rather than version zero`() {
        val frame = JsonObject(frames[2].filterKeys { it != "reactionsVersion" })

        assertNull(decodeFeedFrame(wireJson, frame)!!.toEvent(118, receivedAt, 1))
    }

    @Test
    fun `something that is not a frame at all is nothing`() {
        assertNull(decodeFeedFrame(wireJson, JsonObject(emptyMap())))
    }

    @Test
    fun `the muted list tolerates people who have no name`() {
        val users = wirePayload(FeedMutedDto.serializer(), "feed_muted.json").users.map { it.toDomain() }

        assertEquals("Павел Морозов", users[0].name)
        assertEquals(Instant.parse("2026-10-27T09:00:00Z"), users[0].since)
        assertEquals("Студент", users[1].name)
        assertNull(users[1].since)
    }

    @Test
    fun `a vote answer is the poll with the viewer's choice`() {
        val poll = wirePayload(FeedVoteAnswerDto.serializer(), "feed_vote.json").poll.toDomain(isViewerSpecific = true)

        assertEquals(31L, poll.myVote)
        assertEquals(6, poll.totalVotes)
    }

    @Test
    fun `the topic of a post is the name the server subscribes by`() {
        assertEquals("feed-post:118", feedPostTopic(118))
    }

    @Test
    fun `the counters are asked for as one comma-separated string`() = runTest {
        var asked: List<Any?>? = null
        val api = Proxy.newProxyInstance(FeedApi::class.java.classLoader, arrayOf(FeedApi::class.java)) { _, method, args ->
            check(method.name == "posts") { "unexpected ${method.name}" }
            asked = args.toList().dropLast(1)
            FeedPostsDto(emptyList())
        } as FeedApi

        RetrofitFeedRemoteDataSource(api).posts(listOf(1, 2, 3))

        assertEquals(listOf<Any?>("1,2,3"), asked)
    }

    private val mediaPost = wirePayload(FeedPostEnvelopeDto.serializer(), "feed_post_media.json").post
        .toDomain(isViewerSpecific = true, receivedAt = receivedAt, readAt = 1)

    @Test
    fun `media is the album in its order, and photos is only for builds without videos`() {
        assertEquals(
            listOf(PostMediaRef(PostMediaKind.VIDEO, 7), PostMediaRef(PostMediaKind.PHOTO, 7), PostMediaRef(PostMediaKind.VIDEO, 10)),
            mediaPost.photos.map { it.mediaRef },
        )
    }

    @Test
    fun `a video's poster is the tile and its stream is what plays`() {
        val video = mediaPost.photos.first()
        assertEquals("https://api.example/get_media?file_path=media/videos/7/poster.jpg", video.url)
        assertEquals("https://api.example/get_media?file_path=media/videos/7/thumb.jpg", video.previewUrl)
        assertEquals(1080 to 1920, video.width to video.height)
        assertEquals("UklGRhoAAABXRUJQVlA4TA0AAAAvAAAAEAcQERGIiP4HAA==", video.placeholder)
        val playable = checkNotNull(video.video)
        assertEquals("https://api.example/media/videos/7/stream?e=1762300800&s=ab12", playable.playableUri)
        assertEquals(41_600L, playable.durationMs)
        assertFalse(playable.hasAudio)
    }

    @Test
    fun `an unknown kind and a video with no poster are left out, not drawn empty`() {
        assertTrue(mediaPost.photos.none { it.id == 3L || it.id == 9L })
    }

    @Test
    fun `a video with no thumbnail, length or sound flag uses its poster and assumes sound`() {
        val video = mediaPost.photos.last()
        assertEquals(video.url, video.previewUrl)
        assertEquals(0L, video.video?.durationMs)
        assertTrue(video.video?.hasAudio == true)
        assertNull(video.video?.streamUrl)
    }

    @Test
    fun `an upload's answer is the same video a post carries`() {
        val dto = wireJson.decodeFromString(
            org.bonchhub.community.core.video.data.VideoUploadCompleteDto.serializer(),
            """{"video": {"type": "video", "id": 12, "width": 720, "height": 1280, "durationMs": 9000, "hasAudio": true,
               "posterUrl": "https://api.example/p.jpg", "thumbnailUrl": "https://api.example/t.jpg",
               "url": "https://api.example/media/videos/12/stream?e=1&s=d"}}""",
        )
        val photo = checkNotNull(dto.video.toPostPhoto())
        assertEquals(PostMediaRef(PostMediaKind.VIDEO, 12), photo.mediaRef)
        assertEquals("https://api.example/t.jpg", photo.previewUrl)
    }

    @Test
    fun `a post sends its album as media and its photos alone as photoIds`() {
        val request = CreateFeedPostRequest(
            body = "",
            photoIds = listOf(7),
            media = listOf(PostMediaRef(PostMediaKind.VIDEO, 7), PostMediaRef(PostMediaKind.PHOTO, 7)).map { it.toRequest() },
            poll = null,
            lesson = null,
            audience = "everyone",
            replyPolicy = "everyone",
            clientPostId = "c",
        )
        val encoded = wireJson.encodeToJsonElement(CreateFeedPostRequest.serializer(), request).jsonObject
        assertEquals("""[{"type":"video","id":7},{"type":"photo","id":7}]""", encoded["media"].toString())
        assertEquals("[7]", encoded["photoIds"].toString())
    }
}
