package org.bonchhub.community.feature.dating.data

import org.bonchhub.community.core.network.ApiErrorInterceptor
import org.bonchhub.community.core.ratelimit.AppVisibility
import org.bonchhub.community.core.ratelimit.RateLimitAlerts
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.dating.domain.DatingAcademic
import org.bonchhub.community.feature.dating.domain.DatingAudience
import org.bonchhub.community.feature.dating.domain.DatingFilters
import org.bonchhub.community.feature.dating.domain.DatingGender
import org.bonchhub.community.feature.dating.domain.DatingLikeResult
import org.bonchhub.community.feature.dating.domain.DatingLikeTarget
import org.bonchhub.community.feature.dating.domain.DatingMode
import org.bonchhub.community.feature.dating.domain.DatingPhoto
import org.bonchhub.community.feature.dating.domain.DatingProfileDraft
import org.bonchhub.community.feature.dating.domain.DatingProfileStatus
import org.bonchhub.community.feature.dating.domain.DatingPromptAnswer
import org.bonchhub.community.feature.dating.domain.DatingRules
import org.bonchhub.community.testing.wireFixture
import org.bonchhub.community.testing.wireJson
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.time.Instant
import java.time.LocalDate

class DatingWireTest {
    private val now = Instant.parse("2026-11-15T12:00:00Z")
    private val clock = object : AppClock {
        override fun instant(): Instant = now
    }
    private val alerts = RateLimitAlerts(object : AppVisibility {
        override val isForeground = true
    })
    private val server = MockWebServer().apply { start() }
    private val source = RetrofitDatingRemoteDataSource(
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient.Builder().addInterceptor(ApiErrorInterceptor(wireJson, alerts, clock)).build())
            .addConverterFactory(wireJson.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(DatingApi::class.java),
        clock = clock,
    )

    @After
    fun stop() = server.close()

    private fun answer(fixture: String, status: Int = 200) = answerBody(wireFixture(fixture), status)

    private fun answerBody(body: String, status: Int = 200) = server.enqueue(
        MockResponse.Builder().code(status).addHeader("Content-Type", "application/json").body(body).build(),
    )

    private fun request(): RecordedRequest = server.takeRequest()

    private fun RecordedRequest.json(): JsonObject = wireJson.parseToJsonElement(body!!.utf8()).jsonObject

    private suspend inline fun <reified T : Throwable> failure(crossinline block: suspend () -> Unit): T {
        try {
            block()
        } catch (error: Throwable) {
            if (error is T) return error
            throw AssertionError("expected ${T::class.simpleName}, got $error", error)
        }
        fail("expected ${T::class.simpleName}")
        error("unreachable")
    }

    @Test
    fun `one's own profile is read whole, an unknown mode skipped and a missing full picture the preview`() = runTest {
        answer("dating_me.json")

        val own = source.me()!!

        assertEquals("GET", request().method)
        assertEquals("u-anna", own.userId)
        assertEquals("Анна", own.firstName)
        assertEquals(listOf(DatingMode.RELATIONSHIP, DatingMode.STUDY), own.content.modes)
        assertEquals(LocalDate.of(2005, 3, 10), own.content.birthDate)
        assertEquals(DatingGender.FEMALE, own.content.gender)
        assertEquals(DatingAudience.MEN, own.content.audience)
        assertEquals(
            listOf(
                DatingPhoto("17", "https://api.example/dating/photos/17/preview", "https://api.example/dating/photos/17/full"),
                DatingPhoto("18", "https://api.example/dating/photos/18/preview", "https://api.example/dating/photos/18/preview"),
            ),
            own.content.photos,
        )
        assertEquals(listOf(DatingPromptAnswer("spb_place", "Новая Голландия")), own.content.answers)
        assertEquals(listOf("coffee", "books"), own.content.interestIds)
        assertTrue(own.content.showsAcademic)
        assertFalse(own.content.hidesFromClassmates)
        assertEquals(DatingAcademic("ИКСС", 2), own.academic)
        assertTrue(own.isVerifiedStudent)
        assertEquals(Instant.parse("2026-11-15T09:00:00Z"), own.createdAt)
    }

    @Test
    fun `a hidden profile carries the moderator's reason, a paused one is paused`() = runTest {
        answer("dating_me.json")
        assertEquals(
            DatingProfileStatus.HiddenByModeration("На анкету пожаловались несколько человек."),
            source.me()!!.status,
        )

        answerBody(wireFixture("dating_me.json").replace("\"hidden\"", "\"paused\""))
        assertEquals(DatingProfileStatus.Paused, source.me()!!.status)

        answerBody(wireFixture("dating_me.json").replace("\"hidden\"", "\"frozen\""))
        assertEquals(DatingProfileStatus.Active, source.me()!!.status)
    }

    @Test
    fun `no profile yet is null, not a failure`() = runTest {
        answer("dating_me_none.json")
        assertNull(source.me())
    }

    @Test
    fun `a birth date that is not a calendar day reads as not given`() = runTest {
        answerBody(wireFixture("dating_me.json").replace("2005-03-10", "2005-02-30"))
        assertNull(source.me()!!.content.birthDate)
    }

    @Test
    fun `saving sends photo ids in order and leaves the sex out without the relationship mode`() = runTest {
        answer("dating_me.json")
        val draft = DatingRules.normalized(
            DatingProfileDraft(
                modes = listOf(DatingMode.STUDY, DatingMode.FRIENDSHIP),
                birthDate = LocalDate.of(2005, 3, 10),
                gender = DatingGender.FEMALE,
                audience = DatingAudience.MEN,
                photos = listOf(DatingPhoto("18", "x"), DatingPhoto("17", "y")),
                answers = listOf(DatingPromptAnswer("spb_place", "Новая Голландия")),
                interestIds = listOf("coffee"),
                about = " Привет ",
                showsAcademic = false,
                hidesFromClassmates = true,
            ),
        )

        source.save(draft)

        val sent = request()
        assertEquals("PUT", sent.method)
        assertEquals("/dating/me", sent.url.encodedPath)
        val body = sent.json()
        assertEquals(listOf("friendship", "study"), body["modes"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals("2005-03-10", body["birthDate"]!!.jsonPrimitive.content)
        assertTrue(body["gender"] == null || body["gender"] == JsonNull)
        assertTrue(body["audience"] == null || body["audience"] == JsonNull)
        assertEquals(listOf("18", "17"), body["photoIds"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertNull(body["photos"])
        val answer = body["answers"]!!.jsonArray.single().jsonObject
        assertEquals("spb_place", answer["promptId"]!!.jsonPrimitive.content)
        assertEquals("Новая Голландия", answer["answer"]!!.jsonPrimitive.content)
        assertEquals(listOf("coffee"), body["interestIds"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals("Привет", body["about"]!!.jsonPrimitive.content)
        assertFalse(body["showsAcademic"]!!.jsonPrimitive.boolean)
        assertTrue(body["hidesFromClassmates"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun `the fields a server would default are sent even when they hold the draft's defaults`() = runTest {
        answer("dating_me.json")

        source.save(DatingProfileDraft(modes = listOf(DatingMode.RELATIONSHIP), gender = DatingGender.MALE, audience = DatingAudience.EVERYONE))

        val body = request().json()
        assertEquals("male", body["gender"]!!.jsonPrimitive.content)
        assertEquals("everyone", body["audience"]!!.jsonPrimitive.content)
        assertTrue(body["showsAcademic"]!!.jsonPrimitive.boolean)
        assertFalse(body["hidesFromClassmates"]!!.jsonPrimitive.boolean)
        assertEquals("", body["about"]!!.jsonPrimitive.content)
        assertEquals(0, body["photoIds"]!!.jsonArray.size)
    }

    @Test
    fun `pausing puts the flag and reads the profile back`() = runTest {
        answerBody(wireFixture("dating_me.json").replace("\"hidden\"", "\"paused\""))

        val own = source.setPaused(true)

        val sent = request()
        assertEquals("PUT", sent.method)
        assertEquals("/dating/me/paused", sent.url.encodedPath)
        assertTrue(sent.json()["paused"]!!.jsonPrimitive.boolean)
        assertEquals(DatingProfileStatus.Paused, own.status)
    }

    @Test
    fun `a photo goes as the multipart part file and comes back with both addresses`() = runTest {
        answer("dating_photo.json", status = 201)

        val photo = source.uploadPhoto(byteArrayOf(1, 2, 3))

        val sent = request()
        assertEquals("POST", sent.method)
        assertEquals("/dating/photos", sent.url.encodedPath)
        val body = sent.body!!.utf8()
        assertTrue(body.contains("name=\"file\"; filename=\"photo.jpg\""))
        assertTrue(body.contains("Content-Type: image/jpeg"))
        assertEquals(DatingPhoto("19", "https://api.example/dating/photos/19/preview", "https://api.example/dating/photos/19/full"), photo)
    }

    @Test
    fun `a default deck asks only for the ages`() = runTest {
        answer("dating_deck.json")

        source.deck(DatingFilters(), cursor = null)

        val url = request().url
        assertEquals("/dating/deck", url.encodedPath)
        assertEquals(setOf("ageMin", "ageMax"), url.queryParameterNames)
        assertEquals("18", url.queryParameter("ageMin"))
        assertEquals("45", url.queryParameter("ageMax"))
    }

    @Test
    fun `a narrowed deck sends the mode, verified only and the courses sorted`() = runTest {
        answer("dating_deck.json")

        source.deck(
            DatingFilters(mode = DatingMode.STUDY, ageMin = 19, ageMax = 23, verifiedOnly = true, courses = setOf(3, 1, 2)),
            cursor = "abc",
        )

        val url = request().url
        assertEquals("study", url.queryParameter("mode"))
        assertEquals("19", url.queryParameter("ageMin"))
        assertEquals("23", url.queryParameter("ageMax"))
        assertEquals("true", url.queryParameter("verifiedOnly"))
        assertEquals("1,2,3", url.queryParameter("courses"))
        assertEquals("abc", url.queryParameter("cursor"))
    }

    @Test
    fun `the deck is read with its cards, cursor, allowance and skipped flag`() = runTest {
        answer("dating_deck.json")

        val page = source.deck(DatingFilters(), cursor = null)

        assertEquals(listOf("u-boris", "u-vera"), page.profiles.map { it.id })
        val boris = page.profiles[0]
        assertEquals("Борис", boris.firstName)
        assertEquals(21, boris.age)
        assertEquals(listOf(DatingMode.FRIENDSHIP, DatingMode.STUDY), boris.modes)
        assertEquals("https://api.example/dating/photos/31/full", boris.mainPhoto?.fullUrl)
        assertEquals(listOf(DatingPromptAnswer("team_role", "Пишет сервер в ночь перед дедлайном")), boris.answers)
        assertEquals(DatingAcademic("ИСиТ", 3), boris.academic)
        assertTrue(boris.isVerifiedStudent)
        assertNull(page.profiles[1].academic)
        assertEquals("eyJkIjoiMjAyNi0xMS0xNSIsImgiOjQyLCJ1IjoidS12ZXJhIn0", page.nextCursor)
        assertEquals(30, page.quota.limit)
        assertEquals(27, page.quota.remaining)
        assertEquals(Instant.parse("2026-11-15T21:00:00Z"), page.quota.resetsAt)
        assertTrue(page.hasSkipped)
    }

    @Test
    fun `an allowance with an unreadable reset is an unavailable answer, not a reset at 1970`() = runTest {
        answerBody(wireFixture("dating_deck.json").replace("2026-11-15T21:00:00Z", "завтра"))

        failure<DatingException.Unavailable> { source.deck(DatingFilters(), null) }
    }

    @Test
    fun `a like sends the target and comment, and a match is read with microseconds and an unknown mode as friendship`() = runTest {
        answer("dating_like_matched.json")

        val result = source.like("u-boris", DatingLikeTarget.Prompt("team_role"), "Возьмёшь в команду на хакатон?", DatingMode.FRIENDSHIP)

        val body = request().json()
        assertEquals("u-boris", body["userId"]!!.jsonPrimitive.content)
        assertEquals("prompt", body["target"]!!.jsonObject["kind"]!!.jsonPrimitive.content)
        assertEquals("team_role", body["target"]!!.jsonObject["id"]!!.jsonPrimitive.content)
        assertEquals("Возьмёшь в команду на хакатон?", body["comment"]!!.jsonPrimitive.content)
        assertEquals("friendship", body["mode"]!!.jsonPrimitive.content)

        val matched = result as DatingLikeResult.Matched
        assertEquals("12", matched.match.id)
        assertEquals(DatingLikeTarget.Prompt("team_role"), matched.match.target)
        assertTrue(matched.match.startedByMe)
        assertEquals(DatingMode.FRIENDSHIP, matched.match.mode)
        assertEquals("u-boris", matched.match.peerUserId)
        assertEquals(Instant.parse("2026-11-15T10:20:30.123456Z"), matched.match.createdAt)
        assertEquals(26, matched.quota.remaining)
    }

    @Test
    fun `a like with no comment and no mode leaves both out, and a sent like carries the allowance`() = runTest {
        answer("dating_like_sent.json")

        val result = source.like("u-vera", DatingLikeTarget.Photo("40"), null, null)

        val body = request().json()
        assertEquals("photo", body["target"]!!.jsonObject["kind"]!!.jsonPrimitive.content)
        assertTrue(body["comment"] == null || body["comment"] == JsonNull)
        assertTrue(body["mode"] == null || body["mode"] == JsonNull)
        assertEquals(25, (result as DatingLikeResult.Sent).quota.remaining)
    }

    @Test
    fun `skips, undo and reset reach their paths and read nothing back`() = runTest {
        repeat(3) { answerBody("""{"skipped": true}""") }

        source.skip("u-boris")
        source.undoSkip("u-boris")
        source.resetSkipped()

        val skip = request()
        assertEquals("POST", skip.method)
        assertEquals("/dating/skips", skip.url.encodedPath)
        assertEquals("u-boris", skip.json()["userId"]!!.jsonPrimitive.content)
        val undo = request()
        assertEquals("DELETE", undo.method)
        assertEquals("/dating/skips/u-boris", undo.url.encodedPath)
        val reset = request()
        assertEquals("DELETE", reset.method)
        assertEquals("/dating/skips", reset.url.encodedPath)
    }

    @Test
    fun `incoming likes are read with their target on my profile, their newness and a cursor`() = runTest {
        answer("dating_likes_incoming.json")

        val page = source.incomingLikes(cursor = null)

        assertEquals(listOf("77", "76"), page.likes.map { it.id })
        val first = page.likes[0]
        assertEquals(DatingLikeTarget.Photo("17"), first.target)
        assertEquals("Какой классный свет на фото! Это где?", first.comment)
        assertEquals(DatingMode.RELATIONSHIP, first.mode)
        assertTrue(first.isNew)
        assertEquals(DatingAcademic(null, 2), first.profile.academic)
        assertEquals(DatingLikeTarget.Prompt("spb_place"), page.likes[1].target)
        assertNull(page.likes[1].comment)
        assertFalse(page.likes[1].isNew)
        assertEquals("eyJiIjo3Nn0", page.nextCursor)
    }

    @Test
    fun `seen ids go in one body, and none sends nothing`() = runTest {
        answerBody("""{"seenIds": ["77"]}""")

        source.markLikesSeen(emptyList())
        source.markLikesSeen(listOf("77", "76"))

        val sent = request()
        assertEquals("/dating/likes/incoming/seen", sent.url.encodedPath)
        assertEquals(listOf("77", "76"), sent.json()["ids"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `matches are read newest first as the server sends them`() = runTest {
        answer("dating_matches.json")

        val match = source.matches().single()

        assertEquals("/dating/matches", request().url.encodedPath)
        assertFalse(match.startedByMe)
        assertEquals(DatingLikeTarget.Photo("17"), match.target)
        assertEquals("u-boris", match.peerUserId)
        assertEquals(Instant.parse("2026-11-15T10:20:30Z"), match.createdAt)
    }

    @Test
    fun `one's own likes are keyed by the person and withdrawn by their id`() = runTest {
        answer("dating_likes_sent.json")
        answerBody("""{"withdrawn": true}""")

        val like = source.sentLikes().single()
        source.withdrawLike(like.id)

        assertEquals("/dating/likes/sent", request().url.encodedPath)
        assertEquals("u-vera", like.id)
        assertEquals("Привет! Тоже люблю Новую Голландию.", like.comment)
        assertEquals(DatingMode.RELATIONSHIP, like.mode)
        val withdraw = request()
        assertEquals("DELETE", withdraw.method)
        assertEquals("/dating/likes/sent/u-vera", withdraw.url.encodedPath)
    }

    @Test
    fun `blocking and unblocking go by the person's id and the list is profiles`() = runTest {
        answerBody("""{"blocked": true}""")
        answerBody("""{"blocked": false}""")
        answer("dating_blocks.json")

        source.block("u-egor")
        source.unblock("u-egor")
        val blocked = source.blocked()

        val block = request()
        assertEquals("PUT", block.method)
        assertEquals("/dating/blocks/u-egor", block.url.encodedPath)
        val unblock = request()
        assertEquals("DELETE", unblock.method)
        assertEquals("/dating/blocks/u-egor", unblock.url.encodedPath)
        assertEquals("/dating/blocks", request().url.encodedPath)
        assertEquals(listOf("Егор"), blocked.map { it.firstName })
    }

    @Test
    fun `dismissing a like and deleting the profile read nothing back`() = runTest {
        answerBody("""{"dismissed": true}""")
        answerBody("""{"deleted": true}""")

        source.dismissLike("77")
        source.deleteProfile()

        assertEquals("/dating/likes/incoming/77", request().url.encodedPath)
        val delete = request()
        assertEquals("DELETE", delete.method)
        assertEquals("/dating/me", delete.url.encodedPath)
    }

    @Test
    fun `an exhausted allowance is a 409 with the moment it comes back`() = runTest {
        answer("dating_refusal_quota.json", status = 409)

        val error = failure<DatingException.QuotaExhausted> {
            source.like("u-vera", DatingLikeTarget.Photo("40"), null, null)
        }

        assertEquals(Instant.parse("2026-11-15T21:00:00Z"), error.resetsAt)
    }

    @Test
    fun `an exhausted allowance with no reset in it turns over at the Moscow midnight`() = runTest {
        answerBody("""{"detail": {"code": "quota_exhausted", "message": "Лайки на сегодня закончились."}}""", status = 409)

        val error = failure<DatingException.QuotaExhausted> {
            source.like("u-vera", DatingLikeTarget.Photo("40"), null, null)
        }

        assertEquals(Instant.parse("2026-11-15T21:00:00Z"), error.resetsAt)
    }

    @Test
    fun `a deck before there is a profile asks for one`() = runTest {
        answer("dating_refusal_profile_required.json", status = 409)

        failure<DatingException.ProfileRequired> { source.deck(DatingFilters(), null) }
    }

    @Test
    fun `a profile that is gone is not found`() = runTest {
        answer("dating_refusal_profile_not_found.json", status = 404)

        failure<DatingException.NotFound> { source.like("u-vera", DatingLikeTarget.Photo("40"), null, null) }
    }

    @Test
    fun `a refusal with a code is quoted in the server's words`() = runTest {
        answer("dating_refusal_too_young.json", status = 400)

        val error = failure<DatingException.Refused> { source.save(DatingProfileDraft()) }

        assertEquals("too_young", error.code)
        assertEquals("Знакомства доступны с 18 лет.", error.serverMessage)
    }

    @Test
    fun `a codeless 401 asks to sign in and is never quoted`() = runTest {
        answer("dating_unauthorized.json", status = 401)

        failure<DatingException.SignInRequired> { source.me() }
    }

    @Test
    fun `a photo over the limit is too large`() = runTest {
        answer("dating_refusal_photo_too_large.json", status = 413)

        failure<DatingException.PhotoTooLarge> { source.uploadPhoto(ByteArray(8)) }
    }

    @Test
    fun `another codeless 4xx is a refusal with nothing to quote, a 5xx is unavailable`() = runTest {
        answerBody("""{"detail": "Bad Request"}""", status = 400)
        answerBody("""{"detail": "Internal Server Error"}""", status = 500)

        val refused = failure<DatingException.Refused> { source.blocked() }
        failure<DatingException.Unavailable> { source.blocked() }

        assertEquals("http_400", refused.code)
        assertNull(refused.serverMessage)
    }

}
