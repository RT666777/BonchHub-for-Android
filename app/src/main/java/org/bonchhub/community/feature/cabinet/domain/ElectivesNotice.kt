package org.bonchhub.community.feature.cabinet.domain

import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime

class ElectivesNotice private constructor(
    val startsAt: LocalDateTime?,
    val endsAt: LocalDateTime?,
    private val saysFinished: Boolean,
) {
    fun statusAt(now: LocalDateTime, hasActiveFields: Boolean): ElectivesStatus = when {
        endsAt != null && endsAt.isBefore(now) -> ElectivesStatus.CLOSED
        startsAt != null && startsAt.isAfter(now) -> ElectivesStatus.UPCOMING
        hasActiveFields -> ElectivesStatus.OPEN
        saysFinished -> ElectivesStatus.CLOSED
        endsAt != null -> ElectivesStatus.OPEN
        else -> ElectivesStatus.UNKNOWN
    }

    private enum class Edge { START, END }

    companion object {
        private const val MOMENT = "(?<![\\d.:])(?:(\\d{1,2}):(\\d{2})\\s+)?" +
            "(\\d{1,2})\\.(\\d{1,2})(?:\\.(\\d{4}|\\d{2}))?(?!\\.?\\d)" +
            "(?:\\s+(?:в\\s+)?(\\d{1,2}):(\\d{2}))?"

        private val Moment = Regex(MOMENT)
        private val Spaces = Regex("[\\s\\u00A0]+")
        private val SentenceEnd = Regex("(?<=[.!?])\\s+(?=[А-ЯЁA-Z«])")
        private val ClauseEnd = Regex("[,;]|:(?=\\s)|\\s(?:и|а|но)\\s")

        private val Choice = Regex(
            "(?<![а-я])(?:выбор(?![а-я])|выбрать|выбира|выбер|запись на дисциплин|" +
                "(?:период|срок|нач|оконч|заверш|откры|закры|продл)[а-я]*\\s+(?:периода\\s+|для\\s+)?выбора(?![а-я]))",
        )
        private val OtherSubject = Regex(
            "(?<![а-я])(?:результат|итог|списк|список|приказ|зачислен|распределен|сесси|справк|заявлен|оплат)",
        )

        private val Until = Regex("(?:^|\\s)(?:до|по|не позднее)$")
        private val From = Regex("(?:^|\\s)(?:с|со|от)$")
        private val ClosedUntil = Regex("(?<![а-я])закрыт[а-я]*\\s+до$")
        private val ClosedUntilDate = Regex("(?<![а-я])закрыт[а-я]*\\s+до\\s+\\d")
        private val Dash = Regex("(?:г\\.?|года)?\\s*[-–—]")
        private val Closing = Regex("(?<![а-я])(?:закр|законч|заканч|заверш|оконч|продл)")
        private val Opening = Regex("(?<![а-я])(?:откр|нач|старт)")
        private val Finished = Regex(
            "(?<![а-я])(?<!не )(?:(?:закончил|завершил)(?:ся|ась|ось|ись)|(?:закончен|завершен|закрыт)[аоы]?(?![а-я])|истек(?:ла|ло|ли)?(?![а-я]))",
        )
        private val Future = Regex("(?<![а-я])буд(?:ет|ут)(?![а-я])")

        private val Months = listOf(
            "января", "февраля", "марта", "апреля", "мая", "июня",
            "июля", "августа", "сентября", "октября", "ноября", "декабря",
        )
        private val WordDate = Regex(
            "(?<!\\d)(\\d{1,2})\\s+(${Months.joinToString("|")})(?![а-яё])(?:\\s+(\\d{4})(?!\\d))?",
            RegexOption.IGNORE_CASE,
        )
        private val CommaBeforeTime = Regex("(?<=\\.\\d{4}),\\s*(?=\\d{1,2}:\\d{2})")

        fun parse(text: String): ElectivesNotice {
            val starts = ArrayList<LocalDateTime>()
            val ends = ArrayList<LocalDateTime>()
            var saysFinished = false
            for (sentence in text.lines().flatMap { numericDates(it.replace(Spaces, " ").trim()).split(SentenceEnd) }) {
                var aboutChoice: Boolean? = null
                for (clause in sentence.lowercase().replace('ё', 'е').split(ClauseEnd)) {
                    if (Choice.containsMatchIn(clause)) {
                        aboutChoice = true
                    } else if (OtherSubject.containsMatchIn(clause)) {
                        aboutChoice = false
                    }
                    val isPast = !Future.containsMatchIn(clause) && !ClosedUntilDate.containsMatchIn(clause)
                    if (aboutChoice != false && isPast && Finished.containsMatchIn(clause)) {
                        saysFinished = true
                    }
                    if (aboutChoice == true) collectDates(clause, starts, ends)
                }
            }
            val isExtended = text.contains("продл", ignoreCase = true)
            return ElectivesNotice(
                startsAt = starts.firstOrNull(),
                endsAt = if (isExtended) ends.lastOrNull() else ends.firstOrNull(),
                saysFinished = saysFinished,
            )
        }

        private fun numericDates(text: String): String = text
            .replace(WordDate) { match ->
                val (day, month, year) = match.destructured
                val number = Months.indexOf(month.lowercase()) + 1
                if (year.isEmpty()) "$day.$number" else "$day.$number.$year"
            }
            .replace(CommaBeforeTime, " ")

        private fun collectDates(clause: String, starts: MutableList<LocalDateTime>, ends: MutableList<LocalDateTime>) {
            val found = Moment.findAll(clause).toList()
            val edges = arrayOfNulls<Edge>(found.size)
            var leadStart = 0
            found.forEachIndexed { index, match ->
                val lead = clause.substring(leadStart, match.range.first).trim()
                leadStart = match.range.last + 1
                if (index > 0 && Dash.matches(lead)) {
                    if (edges[index - 1] == null) edges[index - 1] = Edge.START
                    edges[index] = Edge.END
                } else {
                    edges[index] = edgeAfter(lead)
                }
            }
            found.forEachIndexed { index, match ->
                val dated = found.drop(index).firstOrNull { it.groupValues[5].isNotEmpty() } ?: return@forEachIndexed
                when (edges[index]) {
                    Edge.START -> momentOf(match, dated, hour = 0, minute = 0)?.let(starts::add)
                    Edge.END -> momentOf(match, dated, hour = 23, minute = 59)?.let(ends::add)
                    null -> Unit
                }
            }
        }

        private fun edgeAfter(lead: String): Edge? {
            val closing = Closing.findAll(lead).lastOrNull()?.range?.first ?: -1
            val opening = Opening.findAll(lead).lastOrNull()?.range?.first ?: -1
            return when {
                ClosedUntil.containsMatchIn(lead) -> Edge.START
                Until.containsMatchIn(lead) -> Edge.END
                closing > opening -> Edge.END
                opening >= 0 || From.containsMatchIn(lead) -> Edge.START
                else -> null
            }
        }

        private fun momentOf(match: MatchResult, dated: MatchResult, hour: Int, minute: Int): LocalDateTime? {
            val parts = match.groupValues
            val year = parts[5].ifEmpty { dated.groupValues[5] }.toInt().let { if (it < 100) 2000 + it else it }
            val limit = dateOf(dated, year) ?: return null
            val date = dateOf(match, year)?.let { if (it.isAfter(limit)) it.minusYears(1) else it } ?: return null
            val hours = parts[6].toIntOrNull() ?: parts[1].toIntOrNull() ?: hour
            val minutes = parts[7].toIntOrNull() ?: parts[2].toIntOrNull() ?: minute
            if (hours > 24 || minutes > 59) return null
            return date.atStartOfDay().plusHours(hours.toLong()).plusMinutes(minutes.toLong())
        }

        private fun dateOf(match: MatchResult, year: Int): LocalDate? = try {
            LocalDate.of(year, match.groupValues[4].toInt(), match.groupValues[3].toInt())
        } catch (_: DateTimeException) {
            null
        }
    }
}
