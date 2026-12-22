package org.bonchhub.community.feature.awards.ui

import androidx.annotation.DrawableRes
import org.bonchhub.community.R

@DrawableRes
fun awardPatternDrawable(symbol: String): Int =
    PATTERNS[symbol.trim().removeSuffix(".fill")] ?: R.drawable.award_pattern_star

private val PATTERNS: Map<String, Int> = mapOf(
    "star" to R.drawable.award_pattern_star,
    "sparkles" to R.drawable.award_pattern_sparkles,
    "sparkle" to R.drawable.award_pattern_sparkles,
    "heart" to R.drawable.award_pattern_heart,
    "bolt" to R.drawable.award_pattern_bolt,
    "crown" to R.drawable.award_pattern_crown,
    "flame" to R.drawable.award_pattern_flame,
    "leaf" to R.drawable.award_pattern_leaf,
    "snowflake" to R.drawable.award_pattern_snowflake,
    "moon" to R.drawable.award_pattern_moon,
    "lightbulb" to R.drawable.award_pattern_lightbulb,
    "graduationcap" to R.drawable.award_pattern_graduationcap,
    "book" to R.drawable.award_pattern_book,
    "book.closed" to R.drawable.award_pattern_book,
    "trophy" to R.drawable.award_pattern_trophy,
    "paperplane" to R.drawable.award_pattern_paperplane,
    "pawprint" to R.drawable.award_pattern_pawprint,
    "music.note" to R.drawable.award_pattern_music_note,
    "hammer" to R.drawable.award_pattern_hammer,
    "diamond" to R.drawable.award_pattern_diamond,
    "rocket" to R.drawable.award_pattern_rocket,
)
