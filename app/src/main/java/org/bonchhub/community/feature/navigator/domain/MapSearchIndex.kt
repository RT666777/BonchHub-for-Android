package org.bonchhub.community.feature.navigator.domain

import java.text.Normalizer
import kotlin.math.abs

sealed interface MapSearchHit {
    val place: MapPlace
    val key: String

    data class Place(override val place: MapPlace) : MapSearchHit {
        override val key: String get() = "place:${place.id.value}"
    }

    data class Person(val person: PlacePerson, override val place: MapPlace) : MapSearchHit {
        override val key: String get() = "person:${place.id.value}:${person.name}"
    }
}

class MapSearchIndex(directory: PlaceDirectory) {
    data class Results(
        val places: List<MapSearchHit.Place> = emptyList(),
        val people: List<MapSearchHit.Person> = emptyList(),
    ) {
        val isEmpty: Boolean get() = places.isEmpty() && people.isEmpty()
    }

    private class Entry<H : MapSearchHit>(
        val hit: H,
        val keys: List<String>,
        val words: List<String>,
        val priority: Int,
        val floor: Floor,
        val order: String,
    )

    private val placeEntries: List<Entry<MapSearchHit.Place>>
    private val personEntries: List<Entry<MapSearchHit.Person>>

    init {
        val places = ArrayList<Entry<MapSearchHit.Place>>(directory.places.size)
        val people = ArrayList<Entry<MapSearchHit.Person>>()

        for (place in directory.places) {
            val phrases = phrasesOf(place)
            val extraWords = buildList {
                addAll(place.group.searchKeywords)
                place.info.description?.let(::add)
                place.amenity?.kind?.let { addAll(it.keywords) }
            }
            places += Entry(
                hit = MapSearchHit.Place(place),
                keys = phrases.map(::normalize).filter(String::isNotEmpty).distinct(),
                words = wordsOf(phrases + extraWords),
                priority = priorityOf(place),
                floor = place.floor,
                order = orderKeyOf(place),
            )

            for (person in place.info.people) {
                people += Entry(
                    hit = MapSearchHit.Person(person, place),
                    keys = listOf(normalize(person.name)),
                    words = wordsOf(listOfNotNull(person.name, person.position)),
                    priority = 0,
                    floor = place.floor,
                    order = person.name,
                )
            }
        }

        placeEntries = places
        personEntries = people
    }

    fun search(
        query: String,
        near: Floor? = null,
        placeLimit: Int = PLACE_LIMIT,
        personLimit: Int = PERSON_LIMIT,
    ): Results {
        val compact = normalize(query)
        val tokens = wordsOf(listOf(query))
        if (compact.isEmpty() || tokens.isEmpty()) return Results()

        return Results(
            places = rank(placeEntries, compact, tokens, near, placeLimit),
            people = rank(personEntries, compact, tokens, near, personLimit),
        )
    }

    private fun <H : MapSearchHit> rank(
        entries: List<Entry<H>>,
        compact: String,
        tokens: List<String>,
        near: Floor?,
        limit: Int,
    ): List<H> = entries
        .mapNotNull { entry -> scoreOf(entry, compact, tokens)?.let { entry to it } }
        .sortedWith(
            compareBy<Pair<Entry<H>, Int>> { it.second }
                .thenBy { it.first.priority }
                .thenBy { near?.let { floor -> abs(floor.number - it.first.floor.number) } ?: 0 }
                .thenBy { it.first.floor.number }
                .thenComparator { a, b -> NaturalOrder.compare(a.first.order, b.first.order) },
        )
        .take(limit)
        .map { it.first.hit }

    companion object {
        private const val PLACE_LIMIT = 50
        private const val PERSON_LIMIT = 20

        private fun scoreOf(entry: Entry<*>, compact: String, tokens: List<String>): Int? = when {
            compact in entry.keys -> 0
            entry.keys.any { it.startsWith(compact) } -> 1
            tokens.all { token -> entry.words.any { it.startsWith(token) } } -> 2
            compact.length >= 3 && entry.keys.any { it.contains(compact) } -> 3
            else -> null
        }

        private fun phrasesOf(place: MapPlace): List<String> = buildList {
            place.name?.let(::add)
            place.roomNumber?.let { number ->
                add(number)
                place.wing?.let { add("$number/$it") }
                (place.node.kind as? NodeKind.Room)?.let { add(it.numberText) }
            }
            place.label?.text?.let(::add)
            addAll(place.info.aliases)
            place.category?.title?.let(::add)
            place.amenity?.kind?.let {
                add(it.title)
                add(it.pluralTitle)
            }
            when (val kind = place.node.kind) {
                is NodeKind.Restroom -> addAll(restroomPhrases(kind.kind))
                is NodeKind.Elevator -> {
                    add("лифт")
                    shaftNumber(kind.shaft)?.let { add("лифт $it") }
                }
                is NodeKind.Stairs -> add("лестница")
                NodeKind.Entrance -> add("главный вход")
                else -> Unit
            }
        }

        private fun restroomPhrases(kind: RestroomKind): List<String> = when (kind) {
            RestroomKind.ANY -> listOf("туалет")
            RestroomKind.MAN -> listOf("мужской туалет")
            RestroomKind.WOMAN -> listOf("женский туалет")
            RestroomKind.INV -> listOf("туалет для маломобильных", "инвалидный туалет")
        }

        private fun priorityOf(place: MapPlace): Int = when (place.node.kind) {
            is NodeKind.Room, NodeKind.Poi -> if (place.name != null) 0 else 1
            is NodeKind.Amenity -> 1
            NodeKind.Entrance, is NodeKind.Restroom -> 2
            is NodeKind.Elevator -> 3
            is NodeKind.Stairs, NodeKind.Waypoint -> 4
        }

        private fun orderKeyOf(place: MapPlace): String =
            place.name ?: place.amenity?.kind?.title ?: place.roomNumberText ?: place.id.value

        fun normalize(value: String): String {
            var text = fold(value).trim()
            for (prefix in ROOM_PREFIXES) {
                if (text.startsWith(prefix)) {
                    text = text.removePrefix(prefix)
                    break
                }
            }
            return text.filterNot(Char::isWhitespace)
        }

        fun wordsOf(phrases: List<String>): List<String> {
            val result = ArrayList<String>()
            for (phrase in phrases) {
                val folded = fold(phrase)
                val word = StringBuilder()
                fun flush() {
                    if (word.isNotEmpty()) {
                        val text = word.toString()
                        if (text !in ROOM_WORDS) result += text
                        word.clear()
                    }
                }
                for (c in folded) {
                    if (c.isLetterOrDigit() || c == '/') word.append(c) else flush()
                }
                flush()
            }
            return result
        }

        private fun fold(value: String): String =
            Normalizer.normalize(value.lowercase().replace('ё', 'е'), Normalizer.Form.NFD)
                .filterNot { Character.getType(it) == Character.NON_SPACING_MARK.toInt() }

        private val ROOM_PREFIXES = listOf("аудитория", "ауд.", "ауд", "кабинет", "каб.", "каб")
        private val ROOM_WORDS = setOf("ауд", "аудитория", "каб", "кабинет")
    }
}

object NaturalOrder : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val left = a[i]
            val right = b[j]
            if (left.isDigit() && right.isDigit()) {
                val leftEnd = digitsEnd(a, i)
                val rightEnd = digitsEnd(b, j)
                val leftNumber = a.substring(i, leftEnd).trimStart('0')
                val rightNumber = b.substring(j, rightEnd).trimStart('0')
                if (leftNumber.length != rightNumber.length) {
                    return leftNumber.length - rightNumber.length
                }
                val digits = leftNumber.compareTo(rightNumber)
                if (digits != 0) return digits
                i = leftEnd
                j = rightEnd
                continue
            }
            val order = left.lowercaseChar().compareTo(right.lowercaseChar())
            if (order != 0) return order
            i++
            j++
        }
        return (a.length - i) - (b.length - j)
    }

    private fun digitsEnd(value: String, from: Int): Int {
        var end = from
        while (end < value.length && value[end].isDigit()) end++
        return end
    }
}
