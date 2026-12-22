package org.bonchhub.community.core.lkdirect

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class LkElectiveTerm(val value: String, val label: String, val isSelected: Boolean = false)

@Immutable
@Serializable
data class LkElective(
    val index: String,
    val name: String,
    val shortName: String = "",
    val department: String = "",
    val priority: String = "",
    val note: String = "",
)

@Immutable
@Serializable
data class LkElectiveBlock(val title: String, val electives: List<LkElective>)

@Immutable
@Serializable
data class LkElectives(
    val group: String = "",
    val groupKey: String = "",
    val terms: List<LkElectiveTerm> = emptyList(),
    val notice: String = "",
    val acceptsChoice: Boolean = false,
    val blocks: List<LkElectiveBlock> = emptyList(),
)

@Immutable
@Serializable
data class LkSurveyEntry(val term: String, val subject: String, val teacher: String, val isDone: Boolean) {
    val id: String get() = "$term|$subject|$teacher"
}

@Immutable
@Serializable
data class LkSurvey(val entries: List<LkSurveyEntry> = emptyList())

@Immutable
@Serializable
data class LkCertificateDocument(val id: String, val title: String)

@Immutable
@Serializable
data class LkCertificateOffice(val group: String, val title: String, val address: String, val note: String)

@Immutable
@Serializable
data class LkCertificates(
    val documents: List<LkCertificateDocument> = emptyList(),
    val destinations: List<String> = emptyList(),
    val offices: List<LkCertificateOffice> = emptyList(),
    val notes: List<String> = emptyList(),
)

@Immutable
@Serializable
data class LkServiceAccess(
    val login: String = "",
    val mainNetwork: String = "",
    val mainSecurity: String = "",
    val openNetwork: String = "",
    val openNetworkKey: String = "",
    val lmsUrl: String = "",
    val lmsCodeWord: String = "",
    val lmsSupport: String = "",
)

object LkServicePages {
    const val CERTIFICATE_OF_STUDY = "1"

    private val Spaces = Regex("[\\s\\u00A0]+")
    private val SpaceBefore = Regex(" ([.,;:)»])")
    private val SpaceAfter = Regex("([(«]) ")
    private val DocumentType = Regex("typedoc=(\\d+)")
    private val LmsAddress = Regex("https?://lms\\.(sut|spbgut)\\.ru(/.*)?")
    private val CodeWord = Regex("Кодовое слово\\s*[-–—:]\\s*(\\S+)")
    private val Email = Regex("[\\w.+-]+@[\\w-]+\\.[\\w.]+")

    private fun clean(node: LkHtmlNode): String =
        node.text(" ")
            .replace(Spaces, " ")
            .replace(SpaceBefore, "$1")
            .replace(SpaceAfter, "$1")
            .trim()

    private fun requireHeading(document: LkHtmlNode, part: String) {
        if (document.elements("h2").none { part in clean(it) }) {
            throw LkDirectException.UnexpectedPage("Личный кабинет изменил страницу «$part».")
        }
    }

    private fun isEnabled(node: LkHtmlNode): Boolean =
        node.attribute("disabled") == null && node.attribute("readonly") == null

    private fun isChoiceControl(node: LkHtmlNode): Boolean = when (node.name) {
        "select", "textarea" -> true
        "input" -> node.attribute("type").orEmpty().lowercase() !in setOf("hidden", "button", "submit", "reset", "image")
        else -> false
    }

    private fun valueOf(cell: LkHtmlNode): String {
        cell.first("select")?.let { select ->
            val chosen = select.elements("option").firstOrNull { it.attribute("selected") != null } ?: return ""
            return clean(chosen).takeUnless { it == "..." || it == "0" }.orEmpty()
        }
        val fields = cell.elements("input").filter(::isChoiceControl)
        if (fields.isNotEmpty()) {
            val marked = fields.firstOrNull { it.attribute("checked") != null }
                ?: fields.firstOrNull { it.attribute("type").orEmpty().lowercase() !in setOf("radio", "checkbox") }
            return marked?.attribute("value").orEmpty().trim().takeUnless { it == "0" }.orEmpty()
        }
        return clean(cell)
    }

    fun parseElectives(html: String): LkElectives {
        val document = LkHtmlParser.parse(html)
        requireHeading(document, "Дисциплины по выбору")

        val terms = document.first { it.name == "select" && it.attribute("name") == "schet" }
            ?.elements("option").orEmpty()
            .mapNotNull { option ->
                val value = option.attribute("value").orEmpty()
                val label = clean(option)
                if (value.isEmpty() || value == "0" || label.isEmpty()) {
                    null
                } else {
                    LkElectiveTerm(value, label, isSelected = option.attribute("selected") != null)
                }
            }

        val blocks = ArrayList<LkElectiveBlock>()
        var acceptsChoice = false
        for (table in document.elements { it.name == "table" && it.hasClass("simple-little-table") }) {
            var title = ""
            var electives = ArrayList<LkElective>()
            fun finish() {
                if (electives.isNotEmpty()) blocks += LkElectiveBlock(title, electives)
                electives = ArrayList()
            }
            for (row in table.elements("tr")) {
                val cells = row.elements("td")
                if (cells.size == 1) {
                    finish()
                    title = clean(cells.single())
                }
                if (cells.size < 6) continue
                val name = clean(cells[1])
                if (name.isEmpty()) continue
                if (cells[4].first { isChoiceControl(it) && isEnabled(it) } != null) acceptsChoice = true
                electives += LkElective(
                    index = clean(cells[0]),
                    name = name,
                    shortName = clean(cells[2]),
                    department = clean(cells[3]),
                    priority = valueOf(cells[4]),
                    note = clean(cells[5]),
                )
            }
            finish()
        }

        return LkElectives(
            group = document.elements("h2").map(::clean).firstOrNull { it.startsWith("Группа") }
                ?.removePrefix("Группа")?.trim().orEmpty(),
            groupKey = document.first { it.name == "input" && it.attribute("name") == "group" }
                ?.attribute("value").orEmpty(),
            terms = terms,
            notice = document.elements { it.name == "div" && it.hasClass("alert") }.map(::clean)
                .firstOrNull { it.isNotEmpty() }.orEmpty(),
            acceptsChoice = acceptsChoice,
            blocks = blocks,
        )
    }

    fun parseSurvey(html: String): LkSurvey {
        val document = LkHtmlParser.parse(html)
        requireHeading(document, "Преподаватель глазами")

        val entries = ArrayList<LkSurveyEntry>()
        val seen = ArrayList<LkHtmlNode>()
        var term = ""
        for (node in document.elements { it.name == "h4" || it.name == "p" || isSurveyField(it) }) {
            if (node.name == "h4") {
                clean(node).takeIf { "семестр" in it.lowercase() }?.let { term = it }
                continue
            }
            if (node.name == "p") {
                val fields = node.elements(::isSurveyField)
                val teacher = node.elements("i").singleOrNull()?.let(::clean).orEmpty()
                if (teacher.isEmpty() || fields.size > 1) continue
                seen += fields
                entries += LkSurveyEntry(
                    term = term,
                    subject = clean(node).substringBeforeLast(teacher).trim().trimEnd('(').trim(),
                    teacher = teacher,
                    isDone = fields.isEmpty(),
                )
                continue
            }
            if (seen.any { it === node }) continue
            val label = LkPageParsers.cleanText(node.attribute("res").orEmpty())
            if (label.isEmpty()) continue
            val teacher = label.substringAfterLast('(', missingDelimiterValue = "").substringBefore(')').trim()
            entries += LkSurveyEntry(
                term = term,
                subject = if (teacher.isEmpty()) label else label.substringBeforeLast('(').trim(),
                teacher = teacher,
                isDone = false,
            )
        }
        return LkSurvey(entries.groupBy { it.id }.values.map { same -> same.firstOrNull { !it.isDone } ?: same.first() })
    }

    private fun isSurveyField(node: LkHtmlNode): Boolean = node.name == "input" && node.attribute("name") == "dis"

    fun parseCertificateDocuments(html: String): List<LkCertificateDocument> {
        val document = LkHtmlParser.parse(html)
        requireHeading(document, "Единый цифровой деканат")
        return document.elements("button").mapNotNull { button ->
            val id = DocumentType.find(button.attribute("onclick").orEmpty())?.groupValues?.get(1)
            val title = clean(button)
            if (id == null || title.isEmpty()) null else LkCertificateDocument(id, title)
        }
    }

    fun parseCertificateForm(html: String, documents: List<LkCertificateDocument>): LkCertificates {
        val document = LkHtmlParser.parse(html)
        requireHeading(document, "Единый цифровой деканат")
        val offices = ArrayList<LkCertificateOffice>()
        var group = ""
        for (row in document.elements { it.name == "table" && it.hasClass("simple-little-table") }.flatMap { it.elements("tr") }) {
            row.first("th")?.let { group = clean(it).trimEnd(':').replaceFirstChar(Char::uppercase) }
            val cells = row.elements("td")
            if (cells.size < 3) continue
            offices += LkCertificateOffice(
                group = group,
                title = clean(cells[0]).replaceFirstChar(Char::uppercase),
                address = clean(cells[1]),
                note = clean(cells[2]),
            )
        }
        val notes = document.elements { it.name == "p" || (it.name == "div" && it.hasClass("alert")) }
            .map(::clean)
            .filter { it.isNotEmpty() }
        val destinations = document.first { it.name == "select" && it.attribute("name") == "org" }
            ?.elements("option").orEmpty()
            .filter { it.attribute("value") != "0" }
            .map(::clean)
            .filter { it.isNotEmpty() }
        return LkCertificates(documents, destinations, offices, notes.distinct())
    }

    fun parseServiceAccess(html: String): LkServiceAccess {
        val document = LkHtmlParser.parse(html)
        requireHeading(document, "Доступ к информационным сервисам")

        val paragraphs = document.elements("p").map { clean(it) to it.elements("b").map(::clean) }
        val open = paragraphs.firstOrNull { "Ключ сети" in it.first }?.second.orEmpty()
        val main = paragraphs.firstOrNull { "Основная сеть" in it.first }?.second.orEmpty()
        val login = paragraphs.firstOrNull { "Ваш логин" in it.first }?.second?.firstOrNull().orEmpty()
        val lms = document.elements("a").firstOrNull { LmsAddress.matches(it.attribute("href").orEmpty().trim()) }

        return LkServiceAccess(
            login = login,
            mainNetwork = main.firstOrNull().orEmpty(),
            mainSecurity = main.drop(1).joinToString(" · "),
            openNetwork = open.firstOrNull().orEmpty(),
            openNetworkKey = open.getOrNull(1).orEmpty(),
            lmsUrl = lms?.attribute("href")?.trim().orEmpty(),
            lmsCodeWord = CodeWord.find(clean(document))?.groupValues?.get(1).orEmpty(),
            lmsSupport = Email.find(clean(document).substringAfter("Тех.поддержка", missingDelimiterValue = ""))?.value.orEmpty(),
        )
    }
}
