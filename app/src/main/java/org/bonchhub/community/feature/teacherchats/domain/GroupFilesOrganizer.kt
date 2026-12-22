package org.bonchhub.community.feature.teacherchats.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.search.SearchQuery
import org.bonchhub.community.core.search.filterBySearch
import org.bonchhub.community.core.time.UniversityZone
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

enum class GroupFilesSort { NEWEST, OLDEST, NAME, SENDER }

enum class GroupFilesGrouping { DATE, SUBJECT, SENDER, NONE }

sealed interface GroupFileHeading {
    data object Today : GroupFileHeading
    data object Yesterday : GroupFileHeading
    data class Weekday(val day: DayOfWeek) : GroupFileHeading
    data class Month(val month: YearMonth, val withYear: Boolean) : GroupFileHeading
    data object Undated : GroupFileHeading
    data class Subject(val subject: String) : GroupFileHeading
    data object NoSubject : GroupFileHeading
    data class Sender(val sender: String) : GroupFileHeading
    data object NoSender : GroupFileHeading
}

@Immutable
data class GroupFileSection(
    val key: String,
    val heading: GroupFileHeading?,
    val files: List<GroupFileItem>,
) {
    val continuations: Set<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        files.zipWithNext().filter { (previous, file) -> previous.entryId == file.entryId }.mapTo(HashSet()) { it.second.id }
    }
}

fun organizeGroupFiles(
    files: List<GroupFileItem>,
    query: String = "",
    kind: GroupFileKind? = null,
    sender: GroupFileSenderFilter? = null,
    sort: GroupFilesSort = GroupFilesSort.NEWEST,
    grouping: GroupFilesGrouping = GroupFilesGrouping.DATE,
    today: LocalDate,
    zone: ZoneId = UniversityZone,
): List<GroupFileSection> {
    val order = GroupFileOrder()
    val matching = filterGroupFiles(files, query, kind, sender)
    val sorted = matching.sortedWith(order.files(sort))
    return group(sorted, grouping, sort, order, today, zone)
}

fun filterGroupFiles(
    files: List<GroupFileItem>,
    query: String,
    kind: GroupFileKind?,
    sender: GroupFileSenderFilter? = null,
): List<GroupFileItem> {
    return files
        .filter { file ->
            (kind == null || file.kind == kind) && (sender == null || sender.matches(file.sender))
        }
        .filterBySearch(SearchQuery.of(query)) { file -> listOf(file.fileName, file.subject, file.sender, file.note) }
}

fun groupFileDateHeading(date: LocalDate, today: LocalDate): GroupFileHeading = when {
    !date.isBefore(today) -> GroupFileHeading.Today
    date == today.minusDays(1) -> GroupFileHeading.Yesterday
    !date.isBefore(today.minusDays(RECENT_DAYS)) -> GroupFileHeading.Weekday(date.dayOfWeek)
    else -> GroupFileHeading.Month(YearMonth.from(date), withYear = date.year != today.year)
}

sealed interface GroupFileStamp {
    data class Time(val time: LocalTime) : GroupFileStamp
    data object Yesterday : GroupFileStamp
    data class DayMonth(val date: LocalDate) : GroupFileStamp
    data class FullDate(val date: LocalDate) : GroupFileStamp
}

fun groupFileStamp(sentAt: Instant, today: LocalDate, zone: ZoneId = UniversityZone): GroupFileStamp {
    val moment = sentAt.atZone(zone)
    val date = moment.toLocalDate()
    return when {
        date == today -> GroupFileStamp.Time(moment.toLocalTime())
        date == today.minusDays(1) -> GroupFileStamp.Yesterday
        date.year == today.year -> GroupFileStamp.DayMonth(date)
        else -> GroupFileStamp.FullDate(date)
    }
}

private fun group(
    files: List<GroupFileItem>,
    grouping: GroupFilesGrouping,
    sort: GroupFilesSort,
    order: GroupFileOrder,
    today: LocalDate,
    zone: ZoneId,
): List<GroupFileSection> {
    if (files.isEmpty()) return emptyList()
    if (grouping == GroupFilesGrouping.NONE) {
        return listOf(GroupFileSection(key = "all", heading = null, files = files))
    }

    val buckets = LinkedHashMap<Bucket, MutableList<GroupFileItem>>()
    files.forEach { file -> buckets.getOrPut(bucketOf(file, grouping, today, zone)) { mutableListOf() } += file }

    val ascending = sort == GroupFilesSort.OLDEST
    val keys = buckets.keys.sortedWith(
        compareBy<Bucket> { it.isTrailing }.then { left, right ->
            when (grouping) {
                GroupFilesGrouping.DATE ->
                    if (ascending) left.rank.compareTo(right.rank) else right.rank.compareTo(left.rank)
                else -> order.text.compare(left.name, right.name)
            }
        },
    )

    val hidesLoneHeading = keys.size == 1 && keys.single().isTrailing

    return keys.map { bucket ->
        GroupFileSection(
            key = bucket.key,
            heading = bucket.heading.takeUnless { hidesLoneHeading },
            files = buckets.getValue(bucket),
        )
    }
}

private data class Bucket(
    val key: String,
    val heading: GroupFileHeading,
    val rank: Long = 0,
    val name: String = "",
    val isTrailing: Boolean = false,
)

private fun bucketOf(
    file: GroupFileItem,
    grouping: GroupFilesGrouping,
    today: LocalDate,
    zone: ZoneId,
): Bucket = when (grouping) {
    GroupFilesGrouping.DATE -> {
        val sentAt = file.sentAt
        if (sentAt == null) {
            Bucket(key = "undated", heading = GroupFileHeading.Undated, isTrailing = true)
        } else {
            val date = sentAt.atZone(zone).toLocalDate()
            when (val heading = groupFileDateHeading(date, today)) {
                is GroupFileHeading.Month -> Bucket(
                    key = "month-${heading.month}",
                    heading = heading,
                    rank = heading.month.atDay(1).toEpochDay(),
                )
                GroupFileHeading.Today -> Bucket(key = "day-today", heading = heading, rank = today.toEpochDay())
                else -> Bucket(key = "day-$date", heading = heading, rank = date.toEpochDay())
            }
        }
    }

    GroupFilesGrouping.SUBJECT ->
        if (file.subject.isEmpty()) {
            Bucket(key = "no-subject", heading = GroupFileHeading.NoSubject, isTrailing = true)
        } else {
            Bucket(key = "subject-${file.subject}", heading = GroupFileHeading.Subject(file.subject), name = file.subject)
        }

    GroupFilesGrouping.SENDER ->
        if (file.sender.isEmpty()) {
            Bucket(key = "no-sender", heading = GroupFileHeading.NoSender, isTrailing = true)
        } else {
            Bucket(key = "sender-${file.sender}", heading = GroupFileHeading.Sender(file.sender), name = file.sender)
        }

    GroupFilesGrouping.NONE -> Bucket(key = "all", heading = GroupFileHeading.Undated)
}

private class GroupFileOrder {
    val text: Comparator<String> = Comparator { left, right ->
        compareNatural(left, right).takeIf { it != 0 } ?: left.compareTo(right)
    }

    private val newest: Comparator<GroupFileItem> = Comparator { left, right ->
        val a = left.sentAt
        val b = right.sentAt
        when {
            a == null && b == null -> text.compare(left.fileName, right.fileName)
            a == null -> 1
            b == null -> -1
            a != b -> b.compareTo(a)
            else -> text.compare(left.fileName, right.fileName)
        }
    }

    private val oldest: Comparator<GroupFileItem> = Comparator { left, right ->
        val a = left.sentAt
        val b = right.sentAt
        when {
            a == null && b == null -> text.compare(left.fileName, right.fileName)
            a == null -> 1
            b == null -> -1
            a != b -> a.compareTo(b)
            else -> text.compare(left.fileName, right.fileName)
        }
    }

    fun files(sort: GroupFilesSort): Comparator<GroupFileItem> = when (sort) {
        GroupFilesSort.NEWEST -> newest
        GroupFilesSort.OLDEST -> oldest
        GroupFilesSort.NAME -> Comparator<GroupFileItem> { l, r -> text.compare(l.fileName, r.fileName) }.then(newest)
        GroupFilesSort.SENDER -> compareBy<GroupFileItem> { it.sender.isEmpty() }
            .then { l, r -> text.compare(l.sender, r.sender) }
            .then(newest)
    }

    private fun compareNatural(left: String, right: String): Int {
        val a = Chunk.findAll(left).map { it.value }.toList()
        val b = Chunk.findAll(right).map { it.value }.toList()
        for (index in 0 until minOf(a.size, b.size)) {
            val x = a[index]
            val y = b[index]
            val result = if (x.first().isDigit() && y.first().isDigit()) compareNumbers(x, y) else compareText(x, y)
            if (result != 0) return result
        }
        return a.size.compareTo(b.size)
    }

    private fun compareNumbers(x: String, y: String): Int {
        val a = x.trimStart('0')
        val b = y.trimStart('0')
        return if (a.length != b.length) a.length.compareTo(b.length) else a.compareTo(b)
    }

    private fun compareText(x: String, y: String): Int {
        for (index in 0 until minOf(x.length, y.length)) {
            val result = rank(x[index]).compareTo(rank(y[index]))
            if (result != 0) return result
        }
        return x.length.compareTo(y.length)
    }

    private fun rank(char: Char): Int {
        val lower = char.lowercaseChar().let { if (it == 'ё') 'е' else it }
        return when (lower) {
            in 'а'..'я' -> CYRILLIC_RANK + (lower - 'а')
            in 'a'..'z' -> LATIN_RANK + (lower - 'a')
            else -> if (lower.isLetter()) OTHER_LETTER_RANK + lower.code else lower.code
        }
    }
}

private const val CYRILLIC_RANK = 0x10000
private const val LATIN_RANK = 0x20000
private const val OTHER_LETTER_RANK = 0x30000

private const val RECENT_DAYS = 6L

private val Chunk = Regex("\\d+|\\D+")
