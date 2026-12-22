package org.bonchhub.community.core.preferences

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import java.util.UUID

@Serializable
data class PreferenceEntry(val value: JsonElement = JsonNull, val version: Long, val operationId: String)
@Serializable
data class PreferenceOperation(val id: String = UUID.randomUUID().toString(), val key: String, val baseVersion: Long, val value: JsonElement = JsonNull)
@Serializable
data class PreferencesSnapshot(val ownerId: String, val entries: Map<String, PreferenceEntry> = emptyMap())
@Serializable
data class PreferencesPatch(val ownerId: String, val operations: List<PreferenceOperation>)
@Serializable
data class PreferencesState(
    val entries: Map<String, PreferenceEntry> = emptyMap(),
    val pending: Map<String, PreferenceOperation> = emptyMap(),
    val superseded: Map<String, Set<String>> = emptyMap(),
) {
    fun values(): Map<String, JsonElement> = (entries.mapValues { it.value.value } + pending.mapValues { it.value.value }).filterValues { it != JsonNull }
    fun capture(before: Map<String, JsonElement>, after: Map<String, JsonElement>): PreferencesState {
        val edits = pending.toMutableMap()
        val lineage = superseded.toMutableMap()
        (before.keys + after.keys).filter { before[it] != after[it] }.forEach { key ->
            edits[key]?.let { lineage[key] = lineage[key].orEmpty() + it.id }
            edits[key] = PreferenceOperation(key = key, baseVersion = entries[key]?.version ?: 0, value = after[key] ?: JsonNull)
        }
        return copy(pending = edits, superseded = lineage)
    }
    fun receive(snapshot: PreferencesSnapshot, sent: List<PreferenceOperation> = emptyList()): PreferencesState {
        val edits = pending.toMutableMap()
        val lineage = superseded.toMutableMap()
        edits.toMap().forEach { (key, operation) ->
            val entry = snapshot.entries[key]
            if (entry != null && entry.operationId in lineage[key].orEmpty()) edits[key] = operation.copy(baseVersion = entry.version)
        }
        sent.forEach { op ->
            val current = edits[op.key]
            if (current?.id == op.id) {
                val entry = snapshot.entries[op.key]
                if (entry != null && entry.operationId in lineage[op.key].orEmpty() && entry.version != op.baseVersion) return@forEach
                edits.remove(op.key)
                lineage.remove(op.key)
            }
            else if (current != null) edits[op.key] = current.copy(baseVersion = snapshot.entries[op.key]?.version ?: 0)
        }
        return PreferencesState(snapshot.entries, edits, lineage)
    }
}
