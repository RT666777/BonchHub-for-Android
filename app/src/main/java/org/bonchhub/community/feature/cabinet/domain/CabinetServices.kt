package org.bonchhub.community.feature.cabinet.domain

import org.bonchhub.community.core.lkdirect.LkElectives
import org.bonchhub.community.core.lkdirect.LkSurvey
import org.bonchhub.community.core.lkdirect.LkSurveyEntry
import java.time.LocalDateTime

const val CABINET_URL = "https://lk.sut.ru/cabinet/?login=yes"

const val LIBRARY_URL = "http://elibsut.ru/jirbis2_spbgut/"

enum class ElectivesPhase { OPEN, UPCOMING, CLOSED, UNKNOWN }

private const val MOMENT = "(\\d{2})\\.(\\d{2})\\.(\\d{4})(?:\\s+(\\d{1,2}):(\\d{2}))?"
private val EndPattern = Regex("(?:^|\\s)(?:до|по)\\s+$MOMENT")
private val StartPattern = Regex("(?:(?:^|\\s)с|начнет\\S*|начина\\S*|откроет\\S*)\\s+$MOMENT")
private val ClosedPattern = Regex("(?<!не )(?:закончил|закончен|завершил|завершен|закрыт)")
private val StartWord = Regex("начнет|откроет")

private fun Regex.momentIn(text: String, hour: Int, minute: Int): LocalDateTime? {
    val parts = find(text)?.groupValues ?: return null
    return runCatching {
        LocalDateTime.of(
            parts[3].toInt(),
            parts[2].toInt(),
            parts[1].toInt(),
            parts[4].toIntOrNull() ?: hour,
            parts[5].toIntOrNull() ?: minute,
        )
    }.getOrNull()
}

fun LkElectives.phase(now: LocalDateTime): ElectivesPhase {
    val text = notice.lowercase().replace('ё', 'е')
    val start = StartPattern.momentIn(text, hour = 0, minute = 0)
    val end = EndPattern.momentIn(text, hour = 23, minute = 59)
    return when {
        ClosedPattern.containsMatchIn(text) -> ElectivesPhase.CLOSED
        end != null && end.isBefore(now) -> ElectivesPhase.CLOSED
        start != null && start.isAfter(now) -> ElectivesPhase.UPCOMING
        acceptsChoice -> ElectivesPhase.OPEN
        start == null && StartWord.containsMatchIn(text) -> ElectivesPhase.UPCOMING
        end != null && "выбор" in text -> ElectivesPhase.OPEN
        else -> ElectivesPhase.UNKNOWN
    }
}

val LkSurvey.pending: List<LkSurveyEntry> get() = entries.filterNot { it.isDone }

object CabinetWatch {
    fun electivesMark(electives: LkElectives): String =
        electives.terms.firstOrNull { it.isSelected }?.value ?: electives.group

    fun surveyMark(entry: LkSurveyEntry): String = entry.id.hashCode().toString()

    fun newSurveys(survey: LkSurvey, seen: Set<String>): List<LkSurveyEntry> =
        survey.pending.filter { surveyMark(it) !in seen }
}
