package org.bonchhub.community.feature.schedule.domain

fun formatRooms(rooms: List<String>): String {
    val parts = rooms.map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.isEmpty()) return ""

    val addressIndex = parts.indexOfFirst { part ->
        part.contains("Б22", ignoreCase = true) || part.contains("пр", ignoreCase = true)
    }
    if (addressIndex < 0) return parts.joinToString("; ")

    val building = parts[addressIndex].substringAfterLast('/', missingDelimiterValue = "")
    val rest = parts.filterIndexed { index, _ -> index != addressIndex }
    return when {
        rest.isEmpty() -> parts[addressIndex]
        building.isEmpty() -> rest.joinToString("; ")
        else -> rest.joinToString("; ") { "$it/$building" }
    }
}
