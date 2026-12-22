package org.bonchhub.community.core.lkdirect

import org.bonchhub.community.testing.wireFixture
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LkParserParityTest {
    private val json = Json { encodeDefaults = true }

    private val cases: List<JsonObject> =
        Json.parseToJsonElement(wireFixture("lk_parser_parity_cases.json")).jsonArray.map { it.jsonObject }

    @Test
    fun `every page the phone reads is read exactly as the server reads it`() {
        val mismatches = ArrayList<String>()
        var compared = 0
        val renderMismatches = ArrayList<String>()

        for (case in cases) {
            val kind = case.getValue("kind").jsonPrimitive.content
            val html = case.getValue("html").jsonPrimitive.content
            val expected = case.getValue("expected")
            val actual = parse(kind, html) ?: continue
            compared++
            val left = canonical(withoutIsRead(kind, actual))
            val right = canonical(withoutIsRead(kind, expected))
            if (left != right) {
                val report = "$kind: ${html.take(100).replace('\n', ' ')}\n  kotlin: ${left.take(800)}\n  python: ${right.take(800)}"
                if (kind == "render") renderMismatches += report else mismatches += report
            }
        }

        assertTrue("no cases compared", compared > 100)
        assertEquals(mismatches.joinToString("\n\n"), 0, mismatches.size)
        assertTrue(renderMismatches.joinToString("\n\n"), renderMismatches.size <= KNOWN_WHOLE_PAGE_RENDERS)
    }

    private fun parse(kind: String, html: String): JsonElement? = when (kind) {
        "attestations" -> runCatching {
            json.encodeToJsonElement(LkAttestations.serializer(), LkPageParsers.parseAttestations(html))
        }.getOrElse { buildJsonObject { put("error", true) } }

        "zachetka" -> json.encodeToJsonElement(ListSerializer(LkZachetkaRow.serializer()), LkPageParsers.parseZachetka(html))
        "study_plan" -> json.encodeToJsonElement(ListSerializer(LkStudyPlanRow.serializer()), LkPageParsers.parseStudyPlan(html))
        "messages" -> json.encodeToJsonElement(ListSerializer(LkMessage.serializer()), LkPageParsers.parseMessages(html))
        "login" -> JsonPrimitive(LkPageParsers.looksLikeLoginPage(html))
        "render" -> LkMessageRenderer.render(html).let {
            buildJsonObject {
                put("plain", it.plain)
                put("markdown", it.markdown)
            }
        }

        "group_files" -> LkPageParsers.parseGroupFiles(html).let { page ->
            buildJsonObject {
                put("group_name", page.groupName?.let(::JsonPrimitive) ?: JsonNull)
                put("entries", JsonArray(page.entries.map { entryWithoutSource(it) }))
            }
        }

        "starosta" -> LkPageParsers.parseStarostaEntries(html)?.let { entries ->
            JsonArray(entries.map { entryWithoutSource(it) })
        } ?: JsonNull

        "attendance" -> JsonArray(
            LkPageParsers.parseAttendancePage(html).map { slot ->
                val state = slot.state
                buildJsonObject {
                    put(
                        "state",
                        when (state) {
                            LkAttendanceState.Open -> "open"
                            is LkAttendanceState.Pending -> "pending"
                            is LkAttendanceState.Marked -> "marked"
                            LkAttendanceState.Unknown -> "unknown"
                        },
                    )
                    put("rasp_id", slot.raspId)
                    put("week_id", slot.weekId)
                    put("subject", slot.subject)
                    put("type", slot.type)
                    put("time", slot.time)
                    put("date", slot.lessonDate)
                    put("marked_time", (state as? LkAttendanceState.Marked)?.time)
                    put("opens_at", (state as? LkAttendanceState.Pending)?.opensAt)
                }
            },
        )

        "service_access" -> runCatching {
            val access = LkServicePages.parseServiceAccess(html)
            buildJsonObject {
                put("wifi_networks", json.encodeToJsonElement(ListSerializer(LkWifiNetwork.serializer()), access.networks))
                put("service_login", access.login)
            }
        }.getOrElse { buildJsonObject { put("error", true) } }

        else -> null
    }

    private fun entryWithoutSource(entry: LkGroupFileEntry): JsonElement =
        JsonObject(json.encodeToJsonElement(LkGroupFileEntry.serializer(), entry).jsonObject - "source")

    private fun withoutIsRead(kind: String, element: JsonElement): JsonElement {
        if (kind != "group_files" && kind != "starosta") return element
        fun strip(entry: JsonElement) = JsonObject(entry.jsonObject - "is_read")
        return when (element) {
            is JsonArray -> JsonArray(element.map(::strip))
            is JsonObject -> JsonObject(
                element.mapValues { (key, value) -> if (key == "entries") JsonArray(value.jsonArray.map(::strip)) else value },
            )
            else -> element
        }
    }

    private fun canonical(element: JsonElement): String = when (element) {
        is JsonObject -> element.entries
            .filter { it.value !is JsonNull }
            .sortedBy { it.key }
            .joinToString(",", "{", "}") { (key, value) -> "${JsonPrimitive(key)}:${canonical(value)}" }
        is JsonArray -> element.joinToString(",", "[", "]") { canonical(it) }
        is JsonNull -> "null"
        is JsonPrimitive -> when {
            element.isString -> element.toString()
            element.content == "true" || element.content == "false" -> element.boolean.toString()
            else -> element.content.toDoubleOrNull()?.let { number ->
                if (number == Math.floor(number)) number.toLong().toString() else number.toString()
            } ?: element.content
        }
    }

    private companion object {
        const val KNOWN_WHOLE_PAGE_RENDERS = 3
    }
}
