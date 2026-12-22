package org.bonchhub.community.feature.search.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Collator
import java.util.Locale

enum class SearchReach {
    OPEN,

    NEEDS_ACCOUNT,

    NOWHERE,
}

fun interface SearchReachability {
    fun reach(item: SearchItem): SearchReach
}

class LocalSearchCatalog private constructor(
    private val entries: List<Indexed>,
    private val synonyms: List<Synonym>,
    private val ignoredWords: Set<String>,
) {
    fun search(raw: String, reachability: SearchReachability, limit: Int = SECTION_LIMIT): SearchResponse {
        val hits = rankedHits(raw, reachability).toMutableList()

        val best = hits.firstOrNull()
        val second = hits.getOrNull(1)
        val topHit = best?.takeIf {
            !it.item.isLocked && it.score >= 80 &&
                (second == null || it.score - second.score >= 12 || it.tier == 100 && it.score > second.score)
        }?.item
        if (topHit != null) hits.removeAt(0)

        val sections = mutableListOf<SearchSection>()
        for ((id, title) in listOf(SearchSectionId.SETTINGS to SETTINGS_TITLE, SearchSectionId.ACTIONS to ACTIONS_TITLE)) {
            val all = hits.filter { it.section == id }.map { it.item }
            if (all.isEmpty()) continue
            sections += SearchSection(id, title, all.take(limit), total = all.size, hasMore = all.size > limit)
        }

        val trimmed = raw.trim()
        if (trimmed.startsWith(LINK_PREFIX, ignoreCase = true)) {
            val item = SearchItem(
                id = "link:$trimmed",
                kind = SearchKind.LINK,
                title = OPEN_LINK_TITLE,
                subtitle = trimmed,
                icon = "link",
                color = "blue",
                link = trimmed,
            )
            if (reachability.reach(item) == SearchReach.OPEN) {
                val index = sections.indexOfFirst { it.id == SearchSectionId.ACTIONS }
                if (index >= 0) {
                    sections[index] = sections[index].let { it.copy(items = listOf(item) + it.items, total = it.total + 1) }
                } else {
                    sections += SearchSection(SearchSectionId.ACTIONS, ACTIONS_TITLE, listOf(item), total = 1, hasMore = false)
                }
            }
        }

        return SearchResponse(query = raw, topHit = topHit, sections = sections)
    }

    fun allItems(raw: String, section: SearchSectionId, reachability: SearchReachability): List<SearchItem> =
        rankedHits(raw, reachability).filter { it.section == section }.map { it.item }

    private class Hit(val item: SearchItem, val section: SearchSectionId, val score: Double, val tier: Int)

    private fun rankedHits(raw: String, reachability: SearchReachability): List<Hit> {
        val variants = variants(raw)
        if (variants.isEmpty()) return emptyList()
        val isShort = raw.trim().length < 2

        val hits = entries.mapNotNull { indexed ->
            val entry = indexed.entry
            if (entry.availability == AVAILABILITY_ADMIN) return@mapNotNull null

            var bestScore = Double.NEGATIVE_INFINITY
            var bestTier = 0
            var bestWords = emptyList<String>()
            for (variant in variants) {
                val tier = tier(indexed, variant.words, isShort) ?: continue
                val score = tier - variant.penalty
                if (score > bestScore) {
                    bestScore = score
                    bestTier = tier
                    bestWords = variant.words
                }
            }
            if (bestTier == 0) return@mapNotNull null

            val item = SearchItem(
                id = entry.id,
                kind = entry.kind,
                title = entry.title,
                titleHighlights = indexed.title.highlights(bestWords),
                subtitle = entry.path.takeIf { it.isNotEmpty() }?.joinToString(PATH_SEPARATOR),
                path = entry.path,
                icon = entry.icon,
                color = entry.color,
                link = entry.link,
                action = entry.action,
            )
            val reach = reachability.reach(item)
            if (reach == SearchReach.NOWHERE) return@mapNotNull null
            val locked = reach == SearchReach.NEEDS_ACCOUNT
            val score = bestScore + entry.boost - if (locked) LOCK_PENALTY else 0.0
            if (score < MIN_SCORE) return@mapNotNull null

            Hit(
                item = if (locked) item.copy(locked = LOCKED_ACCOUNT) else item,
                section = if (entry.kind == SearchKind.ACTION) SearchSectionId.ACTIONS else SearchSectionId.SETTINGS,
                score = score,
                tier = bestTier,
            )
        }

        val collator = Collator.getInstance(Locale.forLanguageTag("ru-RU"))
        return hits.sortedWith(compareByDescending<Hit> { it.score }.thenComparator { a, b -> collator.compare(a.item.title, b.item.title) })
    }

    private class Variant(val words: List<String>, val penalty: Double)

    private fun variants(raw: String): List<Variant> {
        val result = mutableListOf<Variant>()
        val seen = mutableSetOf<List<String>>()

        fun add(words: List<String>, penalty: Double) {
            val meaningful = words.filter { it !in ignoredWords }
            val kept = meaningful.ifEmpty { words }
            if (kept.isEmpty() || !seen.add(kept)) return
            result += Variant(kept, penalty)
            val expanded = expandSynonyms(kept)
            if (expanded != null && seen.add(expanded)) result += Variant(expanded, penalty + SYNONYM_PENALTY)
        }

        val words = SearchText.words(raw)
        add(words, 0.0)
        val switched = SearchText.words(KeyboardLayout.switched(raw))
        if (switched != words) add(switched, LAYOUT_PENALTY)
        return result
    }

    private fun expandSynonyms(words: List<String>): List<String>? {
        val output = mutableListOf<String>()
        var index = 0
        var changed = false
        while (index < words.size) {
            val synonym = synonyms.firstOrNull { synonym ->
                index + synonym.term.size <= words.size && words.subList(index, index + synonym.term.size) == synonym.term
            }
            if (synonym != null) {
                output += synonym.canonical
                index += synonym.term.size
                changed = true
            } else {
                output += words[index]
                index += 1
            }
        }
        return output.takeIf { changed }
    }

    private class Indexed(
        val entry: CatalogEntryDto,
        val title: FoldedText,
        val foldedTitle: String,
        val keywords: List<String>,
        val keywordWords: List<String>,
        val pathWords: List<String>,
    ) {
        val titleWords: List<String> = title.words.map { it.text }
    }

    private class Synonym(val term: List<String>, val canonical: List<String>)

    companion object {
        const val SECTION_LIMIT = 4

        fun parse(json: String): LocalSearchCatalog {
            val payload = Json { ignoreUnknownKeys = true }.decodeFromString(CatalogPayloadDto.serializer(), json)
            val entries = payload.entries.map { entry ->
                Indexed(
                    entry = entry,
                    title = FoldedText(entry.title),
                    foldedTitle = SearchText.fold(entry.title),
                    keywords = entry.keywords.map(SearchText::fold),
                    keywordWords = entry.keywords.flatMap(SearchText::words),
                    pathWords = entry.path.flatMap(SearchText::words),
                )
            }
            val synonyms = payload.synonyms.flatMap { group ->
                val canonical = group.firstOrNull()?.let(SearchText::words).orEmpty()
                if (canonical.isEmpty()) return@flatMap emptyList()
                group.drop(1).map(SearchText::words).filter { it.isNotEmpty() }.map { Synonym(it, canonical) }
            }
                .sortedByDescending { it.term.size }
            return LocalSearchCatalog(
                entries = entries,
                synonyms = synonyms,
                ignoredWords = (payload.stopwords + payload.intents).map(SearchText::fold).toSet(),
            )
        }

        private fun tier(entry: Indexed, words: List<String>, isShort: Boolean): Int? {
            val phrase = words.joinToString(" ")
            val titleWords = entry.titleWords
            if (entry.foldedTitle == phrase) return 100
            if (entry.foldedTitle.startsWith(phrase)) return 90
            if (words.all { word -> titleWords.any { it.startsWith(word) } }) return 80
            if (isShort) return null
            if (phrase in entry.keywords) return 75
            val everything = titleWords + entry.keywordWords + entry.pathWords
            if (words.all { word -> everything.any { it.startsWith(word) } }) return 65
            val stems = words.map(SearchText::stem)
            if (stems.all { stem -> stem.length >= 4 && everything.any { it.startsWith(stem) } }) return 55
            return null
        }

        private const val MIN_SCORE = 50.0
        private const val LOCK_PENALTY = 10.0
        private const val LAYOUT_PENALTY = 5.0
        private const val SYNONYM_PENALTY = 8.0
        private const val AVAILABILITY_ADMIN = "admin"
        private const val LINK_PREFIX = "bonchhub://"
        const val LOCKED_ACCOUNT = "university_account"
        const val PATH_SEPARATOR = " › "

        private const val SETTINGS_TITLE = "Настройки и разделы"
        private const val ACTIONS_TITLE = "Действия"
        private const val OPEN_LINK_TITLE = "Открыть ссылку"
    }
}

@Serializable
internal class CatalogPayloadDto(
    val entries: List<CatalogEntryDto> = emptyList(),
    val synonyms: List<List<String>> = emptyList(),
    val stopwords: List<String> = emptyList(),
    val intents: List<String> = emptyList(),
)

@Serializable
internal class CatalogEntryDto(
    val id: String,
    val kind: String,
    val title: String,
    val path: List<String> = emptyList(),
    val icon: String = "",
    val color: String = "",
    val link: String = "",
    val keywords: List<String> = emptyList(),
    val availability: String = "always",
    val action: String? = null,
    val boost: Double = 0.0,
)

fun SearchResponse.fittedToThisBuild(reachability: SearchReachability): SearchResponse {
    fun SearchItem.opens() = reachability.reach(this) != SearchReach.NOWHERE
    return copy(
        topHit = topHit?.takeIf { it.opens() },
        sections = sections.mapNotNull { section ->
            val kept = section.items.filter { it.opens() }
            if (kept.isEmpty()) return@mapNotNull null
            section.copy(items = kept, total = (section.total - (section.items.size - kept.size)).coerceAtLeast(kept.size))
        },
    )
}
