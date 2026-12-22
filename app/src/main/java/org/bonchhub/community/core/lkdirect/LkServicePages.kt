package org.bonchhub.community.core.lkdirect

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

data class LkElectiveTerm(val value: String, val label: String, val isSelected: Boolean = false)

data class LkElective(
    val index: String,
    val name: String,
    val shortName: String = "",
    val department: String = "",
    val priority: String = "",
    val note: String = "",
)

data class LkElectiveBlock(val title: String, val electives: List<LkElective>)

data class LkElectives(
    val group: String = "",
    val groupKey: String = "",
    val terms: List<LkElectiveTerm> = emptyList(),
    val notice: String = "",
    val acceptsChoice: Boolean = false,
    val blocks: List<LkElectiveBlock> = emptyList(),
)

data class LkSurveyEntry(val term: String, val subject: String, val teacher: String, val isDone: Boolean) {
    val id: String get() = "$term|$subject|$teacher"
}

data class LkSurvey(val entries: List<LkSurveyEntry> = emptyList())

data class LkCertificateDocument(val id: String, val title: String)

data class LkCertificateOffice(val group: String, val title: String, val address: String, val note: String)

data class LkCertificates(
    val documents: List<LkCertificateDocument> = emptyList(),
    val destinations: List<String> = emptyList(),
    val offices: List<LkCertificateOffice> = emptyList(),
    val notes: List<String> = emptyList(),
)

@Serializable
data class LkWifiNetwork(
    val ssid: String,
    val label: String,
    val password: String?,
    val security: String?,
    @SerialName("eap_methods") val eapMethods: List<String>,
    @SerialName("web_auth") val webAuth: Boolean,
    @SerialName("validate_server_certificate") val validateServerCertificate: Boolean?,
)

data class LkServiceAccess(
    val networks: List<LkWifiNetwork> = emptyList(),
    val login: String? = null,
    val lmsUrl: String? = null,
    val lmsCodeWord: String? = null,
    val lmsSupport: String? = null,
)

object LkServicePages {
    const val CERTIFICATE_OF_STUDY = "1"

    private val Spaces = Regex("[\\s\\u00A0]+")
    private val SpaceBefore = Regex(" ([.,;:)»])")
    private val SpaceAfter = Regex("([(«]) ")
    private val DocumentType = Regex("typedoc=(\\d+)")
    private val LmsAddress = Regex("https?://lms\\.(sut|spbgut)\\.ru(/.*)?")
    private val Email = Regex("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+")
    private const val STUB_MAX_CHARS = 200
    private val NotOffered = Regex(
        "(?:сейчас\\s+)?выбор\\s+дисциплин\\s+закрыт(?![а-я])|нет\\s+опроса(?![а-я])|сервис\\s+доступен\\s+только(?![а-я])",
        RegexOption.IGNORE_CASE,
    )
    private val AccessDenied = Regex("ошибка\\s+доступа\\s*[.!]?", RegexOption.IGNORE_CASE)
    private const val NOT_AVAILABLE = "Раздел недоступен в вашем кабинете."
    private val WifiWord = Regex("wi-?fi", RegexOption.IGNORE_CASE)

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

    private fun notOffered(document: LkHtmlNode): String? {
        val text = clean(document)
        if (AccessDenied.matches(text)) return NOT_AVAILABLE
        return text.takeIf { it.length <= STUB_MAX_CHARS && NotOffered.find(it)?.range?.first == 0 }
    }

    fun certificatesNotOffered(html: String): LkCertificates? =
        notOffered(LkHtmlParser.parse(html))?.let { LkCertificates(documents = emptyList(), notes = listOf(it)) }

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
        notOffered(document)?.let { return LkElectives(notice = it) }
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
                .filter { it.isNotEmpty() }.distinct().joinToString("\n"),
            acceptsChoice = acceptsChoice,
            blocks = blocks,
        )
    }

    fun parseSurvey(html: String): LkSurvey {
        val document = LkHtmlParser.parse(html)
        if (notOffered(document) != null) return LkSurvey(emptyList())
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

        val paragraphs = document.elements("p")
        val networks = paragraphs.mapNotNull(::parseNetwork)
        if (networks.isEmpty() && WifiWord.containsMatchIn(clean(document))) {
            throw LkDirectException.UnexpectedPage("Личный кабинет изменил страницу доступа к Wi-Fi.")
        }
        return LkServiceAccess(
            networks = networks,
            login = paragraphs.firstNotNullOfOrNull { boldAfter(it, "Ваш логин:") },
            lmsUrl = document.elements("a").map { it.attribute("href").orEmpty().trim() }.firstOrNull { LmsAddress.matches(it) },
            lmsCodeWord = elementAfter(document, "Кодовое слово")?.let(::clean)?.ifEmpty { null },
            lmsSupport = elementAfter(document, "Тех.поддержка")?.let { Email.find(clean(it))?.value },
        )
    }

    private fun parseNetwork(paragraph: LkHtmlNode): LkWifiNetwork? {
        val opening = paragraph.children.takeWhile { it.kind == LkHtmlNode.Kind.TEXT }
        val heading = opening.joinToString("") { it.text }.replace(Spaces, " ").trim()
        if (!heading.endsWith(":") || !WifiWord.containsMatchIn(heading)) return null
        val ssid = paragraph.children.getOrNull(opening.size)?.takeIf { it.name == "b" }?.let(::clean).orEmpty()
        if (ssid.isEmpty()) return null

        val label = heading.dropLast(1).trim()
        val securityAt = boldIndexAfter(paragraph, "Тип безопасности:")
        return LkWifiNetwork(
            ssid = ssid,
            label = label,
            password = boldAfter(paragraph, "Ключ сети:"),
            security = boldAfter(paragraph, "Тип безопасности:"),
            eapMethods = if (securityAt == null) {
                emptyList()
            } else {
                paragraph.children.drop(securityAt + 1).filter { it.name == "b" }.map(::clean).filter { it.isNotEmpty() }
            },
            webAuth = "web-аутентификац" in label.lowercase(),
            validateServerCertificate = if ("без проверки сертификата" in clean(paragraph).lowercase()) false else null,
        )
    }

    private fun boldIndexAfter(paragraph: LkHtmlNode, label: String): Int? =
        paragraph.children.indices.firstOrNull { index ->
            index > 0 && paragraph.children[index].name == "b" &&
                paragraph.children[index - 1].text.trimEnd().endsWith(label, ignoreCase = true)
        }

    private fun boldAfter(paragraph: LkHtmlNode, label: String): String? =
        boldIndexAfter(paragraph, label)?.let { clean(paragraph.children[it]) }?.ifEmpty { null }

    private fun elementAfter(document: LkHtmlNode, label: String): LkHtmlNode? {
        for (parent in listOf(document) + document.descendants) {
            val at = parent.children.indexOfFirst { it.kind == LkHtmlNode.Kind.TEXT && label in it.text }
            if (at >= 0) return parent.children.drop(at + 1).firstOrNull { it.kind == LkHtmlNode.Kind.ELEMENT }
        }
        return null
    }
}
