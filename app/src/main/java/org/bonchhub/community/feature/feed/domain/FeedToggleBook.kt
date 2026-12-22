package org.bonchhub.community.feature.feed.domain

class FeedToggleBook<K : Any> {
    private val entries = HashMap<K, Entry>()

    private class Entry(var confirmed: Boolean, var wanted: Boolean)

    fun set(key: K, value: Boolean): Boolean {
        val entry = entries[key]
        if (entry != null) {
            entry.wanted = value
            return false
        }
        entries[key] = Entry(confirmed = !value, wanted = value)
        return true
    }

    fun next(key: K): Boolean? {
        val entry = entries[key] ?: return null
        return entry.wanted.takeIf { it != entry.confirmed }
    }

    fun confirmed(key: K, value: Boolean) {
        entries[key]?.confirmed = value
    }

    fun finish(key: K): Boolean {
        val entry = entries.remove(key) ?: return false
        return entry.confirmed
    }

    fun failed(key: K): Boolean = entries.remove(key)?.wanted ?: false
}
