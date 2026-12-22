package org.bonchhub.community.feature.navigator.domain

class ScheduleRoomLocator(map: BuildingMap) {
    sealed interface Failure {
        data object OtherCampus : Failure

        data object NotMapped : Failure

        data object AmbiguousWing : Failure

        data object Empty : Failure
    }

    private val byNumberAndWing: Map<String, MapNode>

    private val byNumber: Map<String, List<MapNode>>

    init {
        val numberAndWing = HashMap<String, MapNode>()
        val number = HashMap<String, MutableList<MapNode>>()
        for (node in map.nodes) {
            val room = node.kind as? NodeKind.Room ?: continue
            val wing = room.wing ?: continue
            numberAndWing[MapSearchIndex.normalize("${room.number}/$wing")] = node
            number.getOrPut(MapSearchIndex.normalize(room.number)) { mutableListOf() } += node
        }
        byNumberAndWing = numberAndWing
        byNumber = number
    }

    fun locate(raw: String): Result {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return Result.Missing(Failure.Empty)

        val lowered = trimmed.lowercase()
        val mentionsAddress = ADDRESS_MARKERS.any(lowered::contains)
        val mentionsCampus = CAMPUS_MARKERS.any(lowered::contains)
        if (mentionsAddress && !mentionsCampus) return Result.Missing(Failure.OtherCampus)

        val parts = trimmed.split(';', ',').map(String::trim).filter(String::isNotEmpty)
        val sharedWing = parts.firstNotNullOfOrNull(::trailingWing)

        val found = LinkedHashSet<MapNode>()
        var sawAmbiguousNumber = false
        for (part in parts) {
            val number = roomNumberIn(part) ?: continue

            byNumberAndWing[number]?.let {
                found += it
                continue
            }
            if (sharedWing != null) {
                byNumberAndWing[MapSearchIndex.normalize("$number/$sharedWing")]?.let {
                    found += it
                    continue
                }
            }
            val candidates = byNumber[number]
            when {
                candidates == null -> Unit
                candidates.size == 1 -> found += candidates.single()
                else -> sawAmbiguousNumber = true
            }
        }

        if (found.isNotEmpty()) return Result.Found(found.toList())
        return Result.Missing(if (sawAmbiguousNumber) Failure.AmbiguousWing else Failure.NotMapped)
    }

    sealed interface Result {
        data class Found(val nodes: List<MapNode>) : Result
        data class Missing(val failure: Failure) : Result
    }

    private companion object {
        val CAMPUS_MARKERS = listOf("б22", "большевик")
        val ADDRESS_MARKERS = listOf("пр.", "наб.", "ул.")

        fun roomNumberIn(part: String): String? {
            val token = part.split(' ', '\t').firstOrNull { word -> word.any(Char::isDigit) } ?: part
            return MapSearchIndex.normalize(token).ifEmpty { null }
        }

        fun trailingWing(part: String): String? {
            val slash = part.lastIndexOf('/')
            if (slash < 0) return null
            val tail = part.substring(slash + 1).trim()
            return tail.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        }
    }
}

fun resolveLessonPlace(rooms: List<String>, locator: ScheduleRoomLocator): MapNode? {
    val entry = rooms.map(String::trim).filter(String::isNotEmpty).joinToString("; ")
    val found = locator.locate(entry) as? ScheduleRoomLocator.Result.Found ?: return null
    return found.nodes.distinctBy(MapNode::id).singleOrNull()
}
