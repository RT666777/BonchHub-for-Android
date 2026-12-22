package org.bonchhub.community.core.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import kotlinx.serialization.json.*

internal val preferenceOwner = stringPreferencesKey("account_preferences_owner")
internal val preferenceGuest = stringPreferencesKey("account_preferences_guest_v1")
internal val preferenceMigrated = booleanPreferencesKey("account_preferences_migrated")
internal fun stateKey(owner: String) = stringPreferencesKey("account_preferences_v1.$owner")
internal val preferenceJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
internal fun Preferences.syncState(owner: String): PreferencesState = readSyncState(stateKey(owner))
internal fun Preferences.readSyncState(key: Preferences.Key<String>): PreferencesState = this[key]?.let {
    runCatching { preferenceJson.decodeFromString<PreferencesState>(it) }.getOrNull()
} ?: PreferencesState()
internal fun MutablePreferences.saveState(owner: String, state: PreferencesState) {
    this[stateKey(owner)] = preferenceJson.encodeToString(PreferencesState.serializer(), state)
}

suspend fun DataStore<Preferences>.editAccountPreferences(transform: suspend (MutablePreferences) -> Unit): Preferences = edit { p ->
    val before = PreferencesAdapter.read(p)
    transform(p)
    val key = p[preferenceOwner]?.let(::stateKey) ?: preferenceGuest
    val state = p.readSyncState(key).capture(before, PreferencesAdapter.read(p))
    p[key] = preferenceJson.encodeToString(PreferencesState.serializer(), state)
}

internal object PreferencesAdapter {
    private const val RS = "\u001e"
    private const val US = "\u001f"
    private val booleans = mapOf("haptics" to "app_haptics_enabled", "feedTab" to "feed_tab_enabled", "semesterByDeadline" to "semester_progress_by_deadline", "navigator.avoidsOutdoor" to "navigator_avoids_outdoor", "tasks.showsCompleted" to "tasks_shows_completed", "tasks.onlyLessons" to "tasks_only_lessons", "tasks.completedExpanded" to "tasks_completed_expanded")
    private val strings = mapOf("android.theme" to "app_theme", "navigator.mode" to "navigator_route_mode", "navigator.campus" to "navigator_campus", "messaging.groupInvites" to "messaging_group_invites")
    private fun group(id: String, name: String) = buildJsonObject { put("id", id); put("name", name) }
    private fun groups(raw: String?): List<JsonElement> = raw.orEmpty().split(RS).mapNotNull {
        val parts = it.split(US)
        if (parts.size == 2 && parts[0].isNotEmpty()) group(parts[0], parts[1]) else null
    }
    private fun encodeGroups(list: List<JsonElement>) = list.mapNotNull {
        val o = it as? JsonObject ?: return@mapNotNull null
        val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
        val name = o["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
        "$id$US$name"
    }.joinToString(RS)
    fun read(p: Preferences): Map<String, JsonElement> = buildMap {
        booleans.forEach { (wire, local) -> p[booleanPreferencesKey(local)]?.let { put(wire, JsonPrimitive(it)) } }
        strings.forEach { (wire, local) -> p[stringPreferencesKey(local)]?.let { put(wire, JsonPrimitive(it)) } }
        p[stringPreferencesKey("schedule_layout")]?.let { put("scheduleLayout", JsonPrimitive(it.lowercase())) }
        p[stringPreferencesKey("app_tab_order")]?.let { put("android.tabOrder", JsonArray(it.split(",").filter(String::isNotEmpty).map(::JsonPrimitive))) }
        p[stringPreferencesKey("tasks_grouping")]?.let { put("tasks.grouping", JsonPrimitive(if (it == "BY_SUBJECT") "bySubject" else "byDue")) }
        p[stringPreferencesKey("favorite_groups")]?.let { put("favoriteGroupsOrder", JsonArray(groups(it).map { it.jsonObject.getValue("id") })) }
        p[stringPreferencesKey("navigator_favorite_places")]?.let { put("favoritePlacesOrder", JsonArray(it.split(RS).filter(String::isNotEmpty).map(::JsonPrimitive))) }
        val id = p[stringPreferencesKey("selected_group_id")]
        val name = p[stringPreferencesKey("selected_group_name")]
        if (!id.isNullOrEmpty() && !name.isNullOrEmpty()) put("selectedGroup", group(id, name))
        for ((wire, local) in mapOf("recentGroups" to "recent_groups", "comparedGroups" to "compared_groups")) {
            p[stringPreferencesKey(local)]?.let { put(wire, JsonArray(groups(it))) }
        }
        groups(p[stringPreferencesKey("favorite_groups")]).forEach { put("favoriteGroups/" + it.jsonObject.getValue("id").jsonPrimitive.content, it) }
        for ((wire, local) in mapOf("navigator.recents" to "navigator_recent_places", "hiddenComparedGroups" to "compared_groups_hidden")) {
            p[stringPreferencesKey(local)]?.let { put(wire, JsonArray(it.split(RS).filter(String::isNotEmpty).map(::JsonPrimitive))) }
        }
        p[stringPreferencesKey("navigator_favorite_places")].orEmpty().split(RS).filter(String::isNotEmpty).forEach { put("favoritePlaces/$it", JsonPrimitive(true)) }
    }
    fun write(values: Map<String, JsonElement>, p: MutablePreferences) {
        fun putString(key: String, value: String?) {
            if (value == null) p.remove(stringPreferencesKey(key)) else p[stringPreferencesKey(key)] = value
        }
        booleans.forEach { (wire, local) ->
            val v = (values[wire] as? JsonPrimitive)?.booleanOrNull
            if (v == null) p.remove(booleanPreferencesKey(local)) else p[booleanPreferencesKey(local)] = v
        }
        strings.forEach { (wire, local) -> putString(local, (values[wire] as? JsonPrimitive)?.contentOrNull) }
        putString("schedule_layout", (values["scheduleLayout"] as? JsonPrimitive)?.contentOrNull?.uppercase())
        putString("app_tab_order", (values["android.tabOrder"] as? JsonArray)?.joinToString(",") { it.jsonPrimitive.content })
        putString("tasks_grouping", (values["tasks.grouping"] as? JsonPrimitive)?.contentOrNull?.let { if (it == "bySubject") "BY_SUBJECT" else "BY_DUE" })
        fun ordered(prefix: String, order: String): List<String> {
            val keys = values.keys.filter { it.startsWith(prefix) }
            val ids = (values[order] as? JsonArray).orEmpty().map { prefix + it.jsonPrimitive.content }
            return (ids.filter { it in keys } + keys.sorted()).distinct()
        }
        val selected = values["selectedGroup"] as? JsonObject
        putString("selected_group_id", selected?.get("id")?.jsonPrimitive?.contentOrNull)
        putString("selected_group_name", selected?.get("name")?.jsonPrimitive?.contentOrNull)
        for ((wire, local) in mapOf("recentGroups" to "recent_groups", "comparedGroups" to "compared_groups")) {
            putString(local, (values[wire] as? JsonArray)?.let { encodeGroups(it) })
        }
        putString("favorite_groups", encodeGroups(ordered("favoriteGroups/", "favoriteGroupsOrder").map { values.getValue(it) }))
        for ((wire, local) in mapOf("navigator.recents" to "navigator_recent_places", "hiddenComparedGroups" to "compared_groups_hidden")) {
            putString(local, (values[wire] as? JsonArray)?.joinToString(RS) { it.jsonPrimitive.content })
        }
        putString("navigator_favorite_places", ordered("favoritePlaces/", "favoritePlacesOrder").filter { values[it] == JsonPrimitive(true) }.joinToString(RS) { it.removePrefix("favoritePlaces/") })
    }
}

internal fun MutablePreferences.switchPreferenceOwner(owner: String?) {
    val previous = this[preferenceOwner]
    val legacy = if (this[preferenceMigrated] != true && owner != null) PreferencesAdapter.read(this) else emptyMap()
    this[preferenceMigrated] = true
    if (previous == owner) return
    if (owner == null) remove(preferenceOwner) else this[preferenceOwner] = owner
    if (owner != null) {
        val state = syncState(owner).let { if (this[stateKey(owner)] == null) it.capture(emptyMap(), legacy + readSyncState(preferenceGuest).values()) else it }
        remove(preferenceGuest)
        saveState(owner, state)
        PreferencesAdapter.write(state.values(), this)
    } else if (previous != null) PreferencesAdapter.write(emptyMap(), this)
}
