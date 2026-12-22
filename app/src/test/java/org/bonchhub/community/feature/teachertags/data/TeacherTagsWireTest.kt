package org.bonchhub.community.feature.teachertags.data

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.feature.teachertags.domain.TeacherTagLimitReached
import org.bonchhub.community.feature.teachertags.domain.TeacherTagRefusal
import org.bonchhub.community.feature.teachertags.domain.TeacherTagTitle
import org.bonchhub.community.feature.teachertags.domain.TeacherTagVote
import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TeacherTagsWireTest {
    private fun document() = wirePayload(TeacherTagsDocument.serializer(), "teacher_tags_snapshot.json")

    @Test
    fun `the snapshot reads its limits, counts and the viewer's votes`() {
        val snapshot = document().toDomain()

        assertEquals(6, snapshot.limits.maxAgree)
        assertEquals(2, snapshot.limits.maxCustomTags)
        val inPerson = snapshot.entry("attendance.in_person")!!
        assertEquals(14, inPerson.agreeCount)
        assertEquals(TeacherTagVote.AGREE, inPerson.myVote)
        assertTrue(snapshot.entry("attendance.no_check")!!.isDisagreedByMe)
    }

    @Test
    fun `a pending tag is the viewer's own and cannot be reported, an approved one of somebody else's can`() {
        val snapshot = document().toDomain()

        val pending = snapshot.entry("custom.57")!!
        assertTrue(pending.tag.isPendingReview)
        assertTrue(pending.isAuthoredByMe)
        assertFalse(pending.isReportable)
        assertTrue(snapshot.entry("custom.41")!!.isReportable)
        assertFalse(snapshot.entry("attendance.in_person")!!.isReportable)
    }

    @Test
    fun `a category this build does not know is dropped from the page but its vote is kept for the next write`() {
        val document = document()

        assertEquals(null, document.toDomain().entry("punctuality.on_time"))
        assertEquals(TeacherTagVote.AGREE, document.myVotes()["punctuality.on_time"])
    }

    @Test
    fun `a vote moved from agreeing to disputing moves the viewer's count with it`() {
        val moved = document().withMyVote("attendance.in_person", TeacherTagVote.DISAGREE).toDomain()
        val entry = moved.entry("attendance.in_person")!!

        assertEquals(13, entry.agreeCount)
        assertEquals(3, entry.disagreeCount)
        assertEquals(TeacherTagVote.DISAGREE, entry.myVote)
    }

    @Test
    fun `taking a vote back never takes a count below zero`() {
        val broken = document().copy(
            tags = document().tags.map { if (it.id == "custom.57") it.copy(agreeCount = 0) else it },
        )
        assertEquals(0, broken.withMyVote("custom.57", null).toDomain().entry("custom.57")!!.agreeCount)
    }

    @Test
    fun `the votes are sent in the server's words`() {
        val request = ReplaceTeacherTagVotesRequest(
            votes = mapOf("attendance.in_person" to TeacherTagVote.AGREE).toWire(),
            newCustomTitles = listOf("Разрешает ноут"),
        )
        val sent = wireJson.encodeToString(ReplaceTeacherTagVotesRequest.serializer(), request)

        assertEquals("""{"votes":{"attendance.in_person":"agree"},"newCustomTitles":["Разрешает ноут"]}""", sent)
    }

    private fun refusal(status: Int, detail: String): ApiException {
        val json = wireJson.parseToJsonElement(detail).jsonObject
        return ApiException(
            statusCode = status,
            code = (json["code"] as? kotlinx.serialization.json.JsonPrimitive)?.content,
            serverMessage = (json["message"] as? kotlinx.serialization.json.JsonPrimitive)?.content,
            detail = json,
        )
    }

    @Test
    fun `a limit names which one and how many`() {
        val refused = refusal(409, """{"code":"agree_limit","message":"Отметить можно не больше 6 тегов у преподавателя.","limit":6}""")
        assertEquals(
            TeacherTagRefusal.LimitReached(TeacherTagLimitReached.Agree(6)),
            refused.toTeacherTagRefusal(),
        )
    }

    @Test
    fun `a wording the server refuses says which rule in this build's words`() {
        val refused = refusal(422, """{"code":"invalid_title","message":"Нужны буквы","problem":"no_letters"}""")
        assertEquals(TeacherTagRefusal.InvalidTitle(TeacherTagTitle.Problem.NO_LETTERS), refused.toTeacherTagRefusal())
    }

    @Test
    fun `a rule this build does not know is shown in the server's sentence`() {
        val message = "На сегодня своих тегов достаточно. Новые можно будет предложить завтра."
        val refused = refusal(409, """{"code":"daily_custom_limit","message":"$message","limit":10}""")
        assertEquals(TeacherTagRefusal.Refused(message), refused.toTeacherTagRefusal())
    }

    @Test
    fun `a known code missing its figure falls back to the sentence rather than inventing one`() {
        val refused = refusal(409, """{"code":"agree_limit","message":"Отметить можно не больше 6 тегов."}""")
        assertEquals(TeacherTagRefusal.Refused("Отметить можно не больше 6 тегов."), refused.toTeacherTagRefusal())
    }

    @Test
    fun `a refusal without a code is never quoted`() {
        val unauthorized = ApiException(statusCode = 401, serverMessage = "Not authenticated", detail = JsonObject(emptyMap()))
        assertEquals(TeacherTagRefusal.SignInRequired, unauthorized.toTeacherTagRefusal())
        assertEquals(TeacherTagRefusal.Unavailable, ApiException(statusCode = 422).toTeacherTagRefusal())
    }

}
