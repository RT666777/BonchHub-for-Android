package org.bonchhub.community.feature.wall.domain

import androidx.compose.runtime.Immutable

@Immutable
data class ReactionCount(val emoji: String, val count: Int)

@Immutable
data class ReactionSummary(
    val counts: List<ReactionCount>,
    val mine: String?,
    val version: Long,
    val isMineKnown: Boolean,
) {
    val isEmpty: Boolean get() = counts.isEmpty()

    val knownMine: String? get() = if (isMineKnown) mine else null

    fun merged(incoming: ReactionSummary): ReactionSummary {
        if (incoming.version < version) return this
        return ReactionSummary(
            counts = incoming.counts,
            mine = if (incoming.isMineKnown) incoming.mine else mine,
            version = incoming.version,
            isMineKnown = incoming.isMineKnown || isMineKnown,
        )
    }

    fun showing(desired: String?): ReactionSummary {
        val previous = knownMine
        if (previous == desired) return copy(mine = desired, isMineKnown = true)

        val counts = counts.toMutableList()
        if (previous != null) {
            val index = counts.indexOfFirst { it.emoji == previous }
            if (index >= 0) counts[index] = counts[index].copy(count = counts[index].count - 1)
        }
        if (desired != null) {
            val index = counts.indexOfFirst { it.emoji == desired }
            if (index >= 0) {
                counts[index] = counts[index].copy(count = counts[index].count + 1)
            } else {
                counts += ReactionCount(desired, 1)
            }
        }
        return ReactionSummary(
            counts = counts.filter { it.count > 0 },
            mine = desired,
            version = version,
            isMineKnown = true,
        )
    }

    companion object {
        val None = ReactionSummary(counts = emptyList(), mine = null, version = 0, isMineKnown = true)
    }
}

object ReactionCatalog {
    val Quick: List<String> = listOf("👍", "👎", "❤️", "🔥", "💩", "🍌", "🌭")
    val Extra: List<String> = listOf("🤡", "💀", "🎓", "🤓", "🤔", "🫩", "🤯", "😱", "🙏")
    val All: List<String> = Quick + Extra

    const val DoubleTap: String = "❤️"

    fun canonical(emoji: String): String =
        emoji.filterNot { it == VARIATION_EMOJI || it == VARIATION_TEXT }

    fun display(canonicalEmoji: String): String {
        All.firstOrNull { canonical(it) == canonicalEmoji }?.let { return it }
        val codePoints = canonicalEmoji.codePointCount(0, canonicalEmoji.length)
        return if (codePoints == 1 && canonicalEmoji.codePointAt(0) < BASIC_PLANE_END) {
            canonicalEmoji + VARIATION_EMOJI
        } else {
            canonicalEmoji
        }
    }

    private const val VARIATION_EMOJI = '️'
    private const val VARIATION_TEXT = '︎'
    private const val BASIC_PLANE_END = 0x10000
}

class ReactionIntentBook<K : Any> {
    private val stored = HashMap<K, ReactionSummary>()
    private val intents = HashMap<K, Intent>()

    private class Intent(var desired: String?, var held: ReactionSummary? = null)

    fun reactions(id: K): ReactionSummary? {
        val intent = intents[id] ?: return stored[id]
        return (stored[id] ?: ReactionSummary.None).showing(intent.desired)
    }

    fun mine(id: K): String? = reactions(id)?.knownMine

    fun apply(reactions: ReactionSummary, id: K) {
        val intent = intents[id]
        if (intent != null) {
            if ((intent.held?.version ?: Long.MIN_VALUE) <= reactions.version) {
                intent.held = (intent.held ?: reactions).merged(reactions)
            }
            return
        }
        stored[id] = (stored[id] ?: reactions).merged(reactions)
    }

    fun begin(id: K, desired: String?) {
        val intent = intents[id]
        if (intent == null) intents[id] = Intent(desired) else intent.desired = desired
    }

    fun desired(id: K): Desired? = intents[id]?.let { Desired(it.desired) }

    fun applyResponse(reactions: ReactionSummary, id: K): Boolean {
        stored[id] = (stored[id] ?: reactions).merged(reactions)
        val intent = intents[id] ?: return true
        if (intent.desired != reactions.mine) return false
        intents.remove(id)
        intent.held?.let { held -> stored[id] = stored.getValue(id).merged(held) }
        return true
    }

    fun abandon(id: K) {
        val intent = intents.remove(id) ?: return
        intent.held?.let { held -> stored[id] = (stored[id] ?: held).merged(held) }
    }

    fun forget(id: K) {
        stored.remove(id)
        intents.remove(id)
    }

    data class Desired(val emoji: String?)
}
