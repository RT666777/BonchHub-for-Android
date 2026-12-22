package org.bonchhub.community.core.lkdirect

internal object LkUrls {
    private val SchemePattern = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")

    fun join(base: String, reference: String): String {
        if (reference.isEmpty()) return base
        if (SchemePattern.containsMatchIn(reference)) return reference

        val scheme = base.substringBefore(':')
        val afterScheme = base.substring(scheme.length + 1)
        if (reference.startsWith("//")) return "$scheme:$reference"

        val authorityEnd = if (afterScheme.startsWith("//")) {
            afterScheme.indexOfAny(charArrayOf('/', '?', '#'), startIndex = 2).let { if (it < 0) afterScheme.length else it }
        } else {
            0
        }
        val authority = afterScheme.substring(0, authorityEnd)
        val rest = afterScheme.substring(authorityEnd)
        val basePath = rest.substringBefore('#').substringBefore('?')
        val baseQuery = rest.substringBefore('#').substringAfter('?', missingDelimiterValue = "")
        val prefix = "$scheme:$authority"

        return when {
            reference.startsWith("#") -> prefix + basePath + (if (baseQuery.isNotEmpty()) "?$baseQuery" else "") + reference
            reference.startsWith("?") -> prefix + basePath + reference
            reference.startsWith("/") -> prefix + resolveWithQuery(reference) { it }
            else -> prefix + resolveWithQuery(reference) { path ->
                val directory = basePath.substringBeforeLast('/', missingDelimiterValue = "")
                if (authority.isNotEmpty() && basePath.isEmpty()) "/$path" else "$directory/$path"
            }
        }
    }

    private inline fun resolveWithQuery(reference: String, merge: (String) -> String): String {
        val tailStart = reference.indexOfAny(charArrayOf('?', '#')).let { if (it < 0) reference.length else it }
        val path = reference.substring(0, tailStart)
        return removeDotSegments(merge(path)) + reference.substring(tailStart)
    }

    private fun removeDotSegments(path: String): String {
        val output = ArrayList<String>()
        val segments = path.split('/')
        segments.forEachIndexed { index, segment ->
            val last = index == segments.lastIndex
            when (segment) {
                "." -> if (last) output += ""
                ".." -> {
                    if (output.size > 1) output.removeAt(output.size - 1)
                    if (last) output += ""
                }
                else -> output += segment
            }
        }
        val joined = output.joinToString("/")
        return if (path.startsWith("/") && !joined.startsWith("/")) "/$joined" else joined
    }
}
