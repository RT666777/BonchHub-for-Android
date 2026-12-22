package org.bonchhub.community.feature.feed.domain

import java.time.Duration
import java.time.Instant

sealed interface FeedRelativeTime {
    data object Now : FeedRelativeTime
    data class Minutes(val n: Int) : FeedRelativeTime
    data class Hours(val n: Int) : FeedRelativeTime
    data class Days(val n: Int) : FeedRelativeTime
}

fun feedRelativeTime(at: Instant, now: Instant): FeedRelativeTime {
    val seconds = maxOf(0L, Duration.between(at, now).seconds)
    return when {
        seconds < 60 -> FeedRelativeTime.Now
        seconds < 3_600 -> FeedRelativeTime.Minutes((seconds / 60).toInt())
        seconds < 86_400 -> FeedRelativeTime.Hours((seconds / 3_600).toInt())
        else -> FeedRelativeTime.Days((seconds / 86_400).toInt())
    }
}

sealed interface FeedCount {
    data class Exact(val value: Int) : FeedCount

    data class Thousands(val text: String) : FeedCount
}

fun feedCount(value: Int): FeedCount {
    if (value < 1_000) return FeedCount.Exact(value)
    val tenths = (value + 50) / 100
    val whole = tenths / 10
    val fraction = tenths % 10
    return FeedCount.Thousands(if (fraction == 0) "$whole" else "$whole,$fraction")
}

val FeedLesson.details: String
    get() = listOf(kind, time, room).filter(String::isNotEmpty).joinToString(" · ")

val FeedReplyAddressee.mention: String
    get() = "@" + (username ?: name)
