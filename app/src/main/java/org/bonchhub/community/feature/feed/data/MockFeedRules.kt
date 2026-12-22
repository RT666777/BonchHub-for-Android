package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.feature.feed.domain.FeedReplyPolicy
import org.bonchhub.community.feature.feed.domain.FeedReplyPreviewReason
import org.bonchhub.community.feature.feed.domain.FeedReplySort
import org.bonchhub.community.feature.wall.data.WallDenialDto
import org.bonchhub.community.feature.wall.data.WallReactionDto
import org.bonchhub.community.feature.wall.domain.ReactionCatalog
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

internal fun isSubstantial(body: String): Boolean {
    val text = body.trim()
    var words = 0
    var inWord = false
    var index = 0
    while (index < text.length) {
        val codePoint = text.codePointAt(index)
        index += Character.charCount(codePoint)
        val isWordCharacter = Character.isLetter(codePoint) || Character.isDigit(codePoint) || codePoint == '_'.code
        if (isWordCharacter && !inWord) words++
        inWord = isWordCharacter
    }
    if (words == 0) return false
    return text.contains('?') || words >= 2 || text.codePointCount(0, text.length) >= 15
}

internal fun wilsonLower(successes: Int, trials: Int, z: Double = 1.64): Double {
    if (trials <= 0) return 0.0
    val n = trials.toDouble()
    val p = min(successes, trials) / n
    val z2 = z * z
    val center = p + z2 / (2 * n)
    val margin = z * sqrt(p * (1 - p) / n + z2 / (4 * n * n))
    return max(0.0, (center - margin) / (1 + z2 / n))
}

internal data class PreviewReply(
    val id: Long,
    val authorId: String,
    val body: String,
    val reactors: Int,
    val childAuthorIds: List<String>,
)

internal data class PreviewPick(val replyId: Long, val reason: FeedReplyPreviewReason)

private val ReasonRank = listOf(
    FeedReplyPreviewReason.FRIEND,
    FeedReplyPreviewReason.ANSWERED,
    FeedReplyPreviewReason.FOLLOWING,
    FeedReplyPreviewReason.AUTHOR,
    FeedReplyPreviewReason.POPULAR,
)

internal fun previewOptions(
    viewerId: String?,
    postAuthorId: String,
    postViews: Int,
    postReactors: Int,
    followed: Set<String>,
    roots: List<PreviewReply>,
): List<PreviewPick> {
    class Scored(val reply: PreviewReply, val reason: FeedReplyPreviewReason, val score: Double)

    val scored = roots.mapNotNull { reply ->
        if (reply.authorId == viewerId || !isSubstantial(reply.body)) return@mapNotNull null
        val reactors = reply.reactors
        val discussants = reply.childAuthorIds.toSet().minus(reply.authorId).size
        val answered = postAuthorId in reply.childAuthorIds
        val rate = wilsonLower(reactors, max(postViews, reactors))
        val reason = when {
            reply.authorId != postAuthorId && answered && reply.body.contains('?') -> FeedReplyPreviewReason.ANSWERED
            reply.authorId in followed -> FeedReplyPreviewReason.FOLLOWING
            reply.authorId == postAuthorId -> FeedReplyPreviewReason.AUTHOR
            reactors >= 3 && reactors >= 0.25 * postReactors && (rate >= 0.1 || discussants >= 3) ->
                FeedReplyPreviewReason.POPULAR
            else -> return@mapNotNull null
        }
        Scored(reply, reason, rate + 0.05 * discussants)
    }
    return scored
        .sortedWith(
            compareBy<Scored> { ReasonRank.indexOf(it.reason) }
                .thenByDescending { it.score }
                .thenBy { it.reply.id },
        )
        .map { PreviewPick(it.reply.id, it.reason) }
}

internal fun spacingPreviews(posts: List<FeedPostDto>): List<FeedPostDto> {
    var gap = 3
    return posts.map { post ->
        val reason = post.topReply?.let { FeedReplyPreviewReason.of(it.reason) }
        val personal = reason == FeedReplyPreviewReason.FRIEND ||
            reason == FeedReplyPreviewReason.ANSWERED ||
            reason == FeedReplyPreviewReason.FOLLOWING
        val shown = if (post.topReply != null && !personal && gap < 3) post.copy(topReply = null) else post
        gap = if (shown.topReply == null) gap + 1 else 0
        shown
    }
}

internal fun preparedCapabilities(
    viewerId: String?,
    authorId: String,
    policy: FeedReplyPolicy,
    follows: Boolean,
): FeedCapabilitiesDto {
    if (viewerId == null) {
        return FeedCapabilitiesDto(
            replyDenial = WallDenialDto("sign_in", "Войдите в профиль, чтобы отвечать."),
        )
    }
    val isMine = viewerId == authorId
    val canReply = isMine || policy == FeedReplyPolicy.EVERYONE || (policy == FeedReplyPolicy.FOLLOWERS && follows)
    val denial = when {
        canReply -> null
        policy == FeedReplyPolicy.NOBODY -> WallDenialDto("replies_off", "Автор выключил ответы.")
        else -> WallDenialDto("followers_only", "Отвечать могут только подписчики автора.")
    }
    return FeedCapabilitiesDto(
        isMine = isMine,
        canReply = canReply,
        replyDenial = denial,
        canReact = true,
        canDelete = isMine,
        followsAuthor = follows && !isMine,
    )
}

internal fun <T> sortedRoots(roots: List<T>, sort: FeedReplySort, idOf: (T) -> Long, reactionsOf: (T) -> Int): List<T> =
    when (sort) {
        FeedReplySort.TOP -> roots.sortedWith(compareByDescending<T> { reactionsOf(it) }.thenBy { idOf(it) })
        FeedReplySort.RECENT -> roots.sortedByDescending { idOf(it) }
    }

internal fun <T> pageByOffset(ordered: List<T>, offset: Int, limit: Int): Pair<List<T>, Int?> {
    val page = ordered.drop(offset.coerceAtLeast(0)).take(limit)
    val end = offset.coerceAtLeast(0) + page.size
    return page to (end.takeIf { it < ordered.size })
}

internal sealed interface ReplyPlacement {
    data object NewRoot : ReplyPlacement

    data class InThread(val rootId: Long, val replyToId: Long?) : ReplyPlacement

    data object TargetMissing : ReplyPlacement
}

internal fun placeReply(target: Long?, threads: Map<Long, List<Long>>): ReplyPlacement {
    if (target == null) return ReplyPlacement.NewRoot
    if (target in threads) return ReplyPlacement.InThread(rootId = target, replyToId = null)
    val root = threads.entries.firstOrNull { target in it.value }?.key ?: return ReplyPlacement.TargetMissing
    return ReplyPlacement.InThread(rootId = root, replyToId = target)
}

internal class MockReactionBook(base: List<Pair<String, Int>> = emptyList(), initialVersion: Long = 0) {
    private val baseCounts = LinkedHashMap<String, Int>()
    private val chosen = LinkedHashMap<String, String>()

    var version: Long = initialVersion
        private set

    init {
        base.forEach { (emoji, count) ->
            if (count > 0) baseCounts.merge(ReactionCatalog.canonical(emoji), count, Int::plus)
        }
    }

    fun counts(): List<WallReactionDto> {
        val totals = LinkedHashMap(baseCounts)
        chosen.values.forEach { totals.merge(it, 1, Int::plus) }
        return totals.entries
            .withIndex()
            .sortedWith(compareByDescending<IndexedValue<Map.Entry<String, Int>>> { it.value.value }.thenBy { it.index })
            .map { WallReactionDto(it.value.key, it.value.value) }
    }

    val total: Int get() = baseCounts.values.sum() + chosen.size

    fun mineOf(viewerId: String?): String? = viewerId?.let(chosen::get)

    fun react(viewerId: String, emoji: String?): Boolean {
        val canonical = emoji?.let(ReactionCatalog::canonical)
        if (chosen[viewerId] == canonical) return false
        if (canonical == null) chosen.remove(viewerId) else chosen[viewerId] = canonical
        version++
        return true
    }
}

internal fun isKnownReaction(emoji: String): Boolean {
    val canonical = ReactionCatalog.canonical(emoji)
    return ReactionCatalog.All.any { ReactionCatalog.canonical(it) == canonical }
}
