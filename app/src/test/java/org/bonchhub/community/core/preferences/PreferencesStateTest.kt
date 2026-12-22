package org.bonchhub.community.core.preferences

import androidx.datastore.preferences.core.*
import kotlinx.serialization.json.*
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class PreferencesStateTest {
    @Test fun `outbox survives disk and response preserves newer local edit`() {
        var state = PreferencesState().capture(emptyMap(), mapOf("haptics" to JsonPrimitive(false)))
        val sent = state.pending.values.toList()
        state = preferenceJson.decodeFromString<PreferencesState>(preferenceJson.encodeToString(PreferencesState.serializer(), state))
        assertEquals(sent, state.pending.values.toList())
        state = state.capture(state.values(), mapOf("haptics" to JsonPrimitive(true)))
        state = state.receive(PreferencesSnapshot("alice", mapOf("haptics" to PreferenceEntry(JsonPrimitive(false), 1, sent[0].id))), sent)
        assertEquals(JsonPrimitive(true), state.values()["haptics"])
        assertEquals(1L, state.pending.getValue("haptics").baseVersion)
        assertNotEquals(sent[0].id, state.pending.getValue("haptics").id)
    }
    @Test fun `get does not acknowledge and stale write adopts server`() {
        var state = PreferencesState().capture(emptyMap(), mapOf("haptics" to JsonPrimitive(false)))
        val sent = state.pending.values.toList()
        val server = PreferencesSnapshot("alice", mapOf("haptics" to PreferenceEntry(JsonPrimitive(true), 3, "remote")))
        state = state.receive(server)
        assertEquals(1, state.pending.size)
        state = state.receive(server, sent)
        assertTrue(state.pending.isEmpty())
        assertEquals(JsonPrimitive(true), state.values()["haptics"])
    }
    @Test fun `adapter interoperates with iOS group and navigator wire and preserves order`() {
        val values = mapOf(
            "selectedGroup" to buildJsonObject { put("id", "42"); put("name", "ИКПИ-31") },
            "favoriteGroups/42" to buildJsonObject { put("id", "42"); put("name", "ИКПИ-31") },
            "favoriteGroups/7" to buildJsonObject { put("id", "7"); put("name", "ИКПИ-32") },
            "favoriteGroupsOrder" to JsonArray(listOf(JsonPrimitive("42"), JsonPrimitive("7"))),
            "navigator.mode" to JsonPrimitive("elevator"),
            "scheduleLayout" to JsonPrimitive("week"),
            "favoritePlaces/k1-401" to JsonPrimitive(true),
            "tasks.grouping" to JsonPrimitive("bySubject"),
        )
        val p = mutablePreferencesOf()
        PreferencesAdapter.write(values, p)
        val restored = PreferencesAdapter.read(p)
        values.forEach { (k, v) -> assertEquals(k, v, restored[k]) }
        assertEquals("WEEK", p[stringPreferencesKey("schedule_layout")])
        assertEquals("BY_SUBJECT", p[stringPreferencesKey("tasks_grouping")])
    }
    @Test fun `logout removes account projection and does not remove tokens or other account state`() {
        val p = mutablePreferencesOf(stringPreferencesKey("device_token") to "private")
        p.saveState("alice", PreferencesState().capture(emptyMap(), mapOf("haptics" to JsonPrimitive(false))))
        PreferencesAdapter.write(p.syncState("alice").values(), p)
        PreferencesAdapter.write(emptyMap(), p)
        assertNull(p[booleanPreferencesKey("app_haptics_enabled")])
        assertEquals("private", p[stringPreferencesKey("device_token")])
        assertEquals(1, p.syncState("alice").pending.size)
        assertTrue(p.syncState("bob").pending.isEmpty())
    }
    @Test fun `unfavorite persists explicit null`() {
        val state = PreferencesState().capture(mapOf("favoritePlaces/a" to JsonPrimitive(true)), emptyMap())
        val raw = preferenceJson.encodeToString(PreferencesState.serializer(), state)
        assertTrue(raw.contains("\"value\":null"))
        assertEquals(JsonNull, state.pending.getValue("favoritePlaces/a").value)
    }

    @Test fun `preference and outbox survive process scope restart together`() = runBlocking {
        val directory = Files.createTempDirectory("account-preferences-check").toFile()
        val file = directory.resolve("preferences.preferences_pb")
        val firstScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val first = PreferenceDataStoreFactory.create(scope = firstScope, produceFile = { file })
        first.edit { it.switchPreferenceOwner("alice") }
        first.editAccountPreferences { it[booleanPreferencesKey("app_haptics_enabled")] = false }
        val id = first.data.first().syncState("alice").pending.getValue("haptics").id
        firstScope.coroutineContext.job.cancelAndJoin()
        val secondScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val second = PreferenceDataStoreFactory.create(scope = secondScope, produceFile = { file })
            val disk = second.data.first()
            assertEquals(false, disk[booleanPreferencesKey("app_haptics_enabled")])
            assertEquals(id, disk.syncState("alice").pending.getValue("haptics").id)
            second.edit { it.switchPreferenceOwner("bob") }
            val bob = second.data.first()
            assertNull(bob[booleanPreferencesKey("app_haptics_enabled")])
            assertTrue(bob.syncState("bob").pending.isEmpty())
            second.edit { it.switchPreferenceOwner("alice") }
            assertEquals(false, second.data.first()[booleanPreferencesKey("app_haptics_enabled")])
            assertEquals(id, second.data.first().syncState("alice").pending.getValue("haptics").id)
        } finally {
            secondScope.coroutineContext.job.cancelAndJoin()
            directory.deleteRecursively()
        }
    }
    @Test fun `unknown legacy guest data does not migrate to next login`() {
        val p = mutablePreferencesOf(booleanPreferencesKey("app_haptics_enabled") to false)
        p.switchPreferenceOwner(null)
        p.switchPreferenceOwner("bob")
        assertTrue(p.syncState("bob").pending.isEmpty())
        assertNull(p[booleanPreferencesKey("app_haptics_enabled")])
    }

    @Test fun `lost reply and superseded operation survive restart without losing newer choice`() {
        var state = PreferencesState().capture(emptyMap(), mapOf("haptics" to JsonPrimitive(false)))
        val predecessor = state.pending.getValue("haptics")
        state = state.capture(state.values(), mapOf("haptics" to JsonPrimitive(true)))
        val staleRetry = state.pending.values.toList()
        state = preferenceJson.decodeFromString<PreferencesState>(preferenceJson.encodeToString(PreferencesState.serializer(), state))
        state = state.receive(PreferencesSnapshot("alice", mapOf("haptics" to PreferenceEntry(JsonPrimitive(false), 1, predecessor.id))), staleRetry)
        assertEquals(JsonPrimitive(true), state.pending.getValue("haptics").value)
        assertEquals(1L, state.pending.getValue("haptics").baseVersion)
    }
}
