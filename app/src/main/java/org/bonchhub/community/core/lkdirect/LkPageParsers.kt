package org.bonchhub.community.core.lkdirect

import org.bonchhub.community.core.time.UniversityZone
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object LkPageParsers {
    const val CABINET_BASE = "https://lk.sut.ru/cabinet"
    const val STAROSTA_FILES_URL = "https://lk.sut.ru/cabinet/project/cabinet/forms/files_group.php?star"

    fun looksLikeLoginPage(html: String): Boolean {
        if (html.isEmpty()) return false
        val lowered = html.lowercase()
        if ("autorize_h" in lowered || "autentificationok.php" in lowered) return true
        if (html.codePointCount(0, html.length) > 1000) return false
        if ("нет прав доступа" in lowered || "undefined index: fizlico" in lowered) return true
        return "login=no" in lowered && "session_error" !in lowered
    }

    fun cleanText(raw: String): String {
        val unescaped = LkHtmlEntities.decode(raw)
        val untagged = LkRegex.tags.replace(unescaped, "")
        return LkRegex.whitespace.replace(untagged, " ").trim()
    }

    private fun stripTags(raw: String): String = LkRegex.tags.replace(raw, "")

    private val IntPattern = LkRegex("-?\\d+")

    fun safeInt(value: String?): Int? = value?.let { IntPattern.firstMatch(it)?.get(0)?.toIntOrNull() }

    private val SemesterSelect = LkRegex("<select[^>]+name=['\"]semestr['\"][^>]*>(.*?)</select>")
    private val AttestationOption = LkRegex("<option\\b([^>]*)value\\s*=\\s*['\"]?([^'\"\\s>]+)['\"]?([^>]*)>(.*?)</option>")
    private val AttestationTable = LkRegex("<table\\b[^>]*class=['\"][^'\"]*simple-little-table[^'\"]*['\"][^>]*>(.*?)</table>")
    private val SectionCell = LkRegex("<td\\b([^>]*)colspan\\s*=\\s*['\"]?5['\"]?([^>]*)>(.*?)</td>")
    private val Cell = LkRegex("<td\\b[^>]*>(.*?)</td>")
    private val Row = LkRegex("<tr\\b[^>]*>(.*?)</tr>")

    fun parseAttestations(html: String): LkAttestations {
        val terms = ArrayList<LkAttestationTerm>()
        SemesterSelect.firstMatch(html)?.get(1)?.let { select ->
            for (groups in AttestationOption.allMatches(select)) {
                val attributes = "${groups[1].orEmpty()} ${groups[3].orEmpty()}"
                val value = groups[2].orEmpty().trim()
                val label = cleanText(groups[4].orEmpty())
                if (value.isEmpty() || value == "0" || label.isEmpty() || label == "...") continue
                terms += LkAttestationTerm(value, label, isSelected = "selected" in attributes.lowercase())
            }
        }

        val table = AttestationTable.firstMatch(html)?.get(1)
        if (table == null) {
            if (terms.isNotEmpty()) return LkAttestations(terms, emptyList())
            if (LkRegex("<h2[^>]*>\\s*Итоги\\s+промежуточной\\s+аттестации").firstMatch(html) != null &&
                LkRegex("Записей\\s+не\\s+найдено").firstMatch(html) != null
            ) {
                return LkAttestations(emptyList(), emptyList())
            }
            throw LkDirectException.UnexpectedPage("Не удалось найти таблицу аттестаций в ответе ЛК.")
        }

        val sections = ArrayList<Pair<String, MutableList<LkAttestationEntry>>>()
        for (row in Row.allMatches(table)) {
            val rowHtml = row[1].orEmpty()
            val title = SectionCell.firstMatch(rowHtml)?.get(3)
            if (title != null) {
                sections += cleanText(title) to ArrayList()
                continue
            }
            if (sections.isEmpty()) continue
            val cells = Cell.allMatches(rowHtml).map { it[1].orEmpty() }
            if (cells.size < 5) continue
            val entry = LkAttestationEntry(
                index = cleanText(cells[0]),
                discipline = cleanText(cells[1]),
                grade = cleanText(cells[2]),
                reason = cleanText(cells[3]),
                teacher = cleanText(cells[4]),
            )
            if (entry.discipline.isNotEmpty()) sections.last().second += entry
        }
        return LkAttestations(terms, sections.map { (title, entries) -> LkAttestationSection(title, entries) })
    }

    private val MessageRow = LkRegex("<tr[^>]+id=['\"]tr_(\\d+)['\"][^>]*>(.*?)</tr>")
    private val CabinetDate = LkRegex("\\d{2}-\\d{2}-\\d{4}")
    private val CabinetTime = LkRegex("\\d{2}:\\d{2}:\\d{2}")

    fun parseMessages(html: String): List<LkMessage> = MessageRow.allMatches(html).mapNotNull { match ->
        val id = match[1] ?: return@mapNotNull null
        val cells = Cell.allMatches(match[2].orEmpty()).map { it[1].orEmpty() }
        if (cells.size < 4) return@mapNotNull null

        val firstCell = cleanText(cells[0])
        val files = LkHtmlParser.parse(cells[2]).elements("a").mapNotNull { link ->
            val href = link.attribute("href")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val url = LkUrls.join("$CABINET_BASE/", href)
            val scheme = url.substringBefore(':', missingDelimiterValue = "").lowercase()
            if (scheme != "http" && scheme != "https") return@mapNotNull null
            val name = link.text(" ").ifEmpty {
                val last = url.substringBefore('?').substringBefore('#').trimEnd('/').substringAfterLast('/')
                runCatching { java.net.URLDecoder.decode(last, "UTF-8") }.getOrDefault(last)
                    .takeUnless { it.isEmpty() || it == "/" } ?: "Файл"
            }
            LkFileLink(name, url)
        }

        val body = LkRegex("<span[^>]+id=['\"]annotation_${LkRegex.escape(id)}['\"]>(.*?)</span>").firstMatch(html)?.get(1)
        LkMessage(
            id = id,
            date = CabinetDate.firstMatch(firstCell)?.get(0).orEmpty(),
            time = CabinetTime.firstMatch(firstCell)?.get(0).orEmpty(),
            subject = cleanText(cells[1]),
            sender = cleanText(cells[3]),
            fileName = files.firstOrNull()?.fileName,
            fileLink = files.firstOrNull()?.fileUrl,
            files = files,
            content = body?.let { LkMessageRenderer.render(it).plain }.orEmpty(),
        )
    }

    private val RecipientSelect = LkRegex("<select[^>]+name=\"adresat\"[^>]*>(.*?)</select>")
    private val RecipientOption = LkRegex("<option\\s+value\\s*=\\s*['\"]?(\\d+)['\"]?[^>]*>(.*?)</option>")

    fun parseRecipients(html: String): List<LkRecipient> {
        val select = RecipientSelect.firstMatch(html)?.get(1)
            ?: throw LkDirectException.UnexpectedPage("Не удалось получить список преподавателей из ЛК.")
        return RecipientOption.allMatches(select).mapNotNull { groups ->
            val value = groups[1].orEmpty()
            val name = cleanText(groups[2].orEmpty())
            if (value == "0" || name.isEmpty()) null else LkRecipient(value, name)
        }
    }

    internal fun jsAssignment(script: String, key: String): String? {
        val pattern = "data\\.${LkRegex.escape(key)}\\s*=\\s*\"((?:\\\\.|[^\"])*)\""
        val raw = LkRegex(pattern, dotAll = false).firstMatch(script)?.get(1) ?: return null
        return raw
            .replace("\\\\", "\\")
            .replace("\\\"", "\"")
            .replace("\\'", "'")
            .replace("\\r", "\r")
            .replace("\\n", "\n")
            .trim()
    }

    fun parseUploadResponse(text: String): Pair<String, String> {
        val errors = cleanText(jsAssignment(text, "errors").orEmpty())
        if (errors.isNotEmpty()) throw LkDirectException.Rejected(errors)
        val idinfo = jsAssignment(text, "idinfo")?.takeIf { it.isNotEmpty() }
            ?: throw LkDirectException.UnexpectedPage("ЛК вернул неожиданный ответ при загрузке файла.")
        return idinfo to cleanText(jsAssignment(text, "name").orEmpty())
    }

    private val ProfileCourse = LkRegex("<th>\\s*Курс:?\\s*</th>\\s*<td[^>]*>\\s*(\\d+)\\s*</td>")
    private val UchGrafikRow = LkRegex(
        "<tr>\\s*<td[^>]*>\\s*(\\d+)\\s*</td>\\s*<td[^>]*>\\s*(\\d+)\\s*</td>" +
            "\\s*<td[^>]*>.*?</td>\\s*<td[^>]*>(.*?)</td>",
    )

    fun parseProfileCourse(html: String): Int? = ProfileCourse.firstMatch(html)?.get(1)?.toIntOrNull()

    fun parseUchGrafik(html: String): List<LkUchGrafikRow> = UchGrafikRow.allMatches(html).mapNotNull { groups ->
        val course = groups[1]?.toIntOrNull() ?: return@mapNotNull null
        val semester = groups[2]?.toIntOrNull() ?: return@mapNotNull null
        val name = LkHtmlEntities.decode(stripTags(groups[3].orEmpty()).trim())
        if (name.isEmpty()) null else LkUchGrafikRow(course, semester, name)
    }

    fun semesterForCourse(course: Int, today: LocalDate): Int {
        val isAutumn = today.monthValue in setOf(7, 8, 9, 10, 11, 12, 1)
        return if (isAutumn) course * 2 - 1 else course * 2
    }

    fun resolveSemester(course: Int, today: LocalDate, published: List<Int>): Int {
        val expected = semesterForCourse(course, today)
        val matching = published.filter { it > 0 && it % 2 == expected % 2 }
        return matching.minWithOrNull(compareBy<Int>({ kotlin.math.abs(it - expected) }, { it })) ?: expected
    }

    private fun courseForSemester(semester: Int): Int? = if (semester <= 0) null else (semester + 1) / 2

    fun resolveCourseAndSemester(course: Int?, rows: List<LkUchGrafikRow>, today: LocalDate): Pair<Int, Int>? {
        if (course != null) {
            val published = rows.filter { it.course == course }.map { it.semester }
            return course to resolveSemester(course, today, published)
        }
        val all = rows.map { it.semester }
        val inferred = all.maxOrNull()?.let(::courseForSemester) ?: return null
        return inferred to resolveSemester(inferred, today, all)
    }

    private fun subjectNames(rows: List<LkUchGrafikRow>, semester: Int? = null, course: Int? = null): List<String> =
        rows.filter { (semester == null || it.semester == semester) && (course == null || it.course == course) }
            .map { it.name }
            .toSortedSet()
            .toList()

    fun selectSubjects(rows: List<LkUchGrafikRow>, course: Int?, today: LocalDate): List<String> {
        if (course == null) {
            val earliest = rows.minOfOrNull { it.semester } ?: return emptyList()
            return subjectNames(rows, semester = earliest)
        }
        val published = rows.filter { it.course == course }.map { it.semester }
        val names = subjectNames(rows, semester = resolveSemester(course, today, published))
        return names.ifEmpty { subjectNames(rows, course = course) }
    }

    private val PlanCell = LkRegex("<td[^>]*>(.*?)</td>")
    private val PlanRow = LkRegex("<tr[^>]*>(.*?)</tr>")

    fun parseStudyPlan(html: String): List<LkStudyPlanRow> = PlanRow.allMatches(html).mapNotNull { match ->
        val rowHtml = match[1].orEmpty()
        if ("<th" in rowHtml.lowercase()) return@mapNotNull null
        val cells = PlanCell.allMatches(rowHtml).map { stripTags(it[1].orEmpty()).trim() }
        if (cells.size < 12) return@mapNotNull null
        val course = safeInt(cells[0]) ?: return@mapNotNull null
        val semester = safeInt(cells[1]) ?: return@mapNotNull null
        val name = LkHtmlEntities.decode(cells[3]).trim()
        if (name.isEmpty()) return@mapNotNull null

        fun hasMark(value: String) = value.trim().let { it.isNotEmpty() && it != "0" }

        LkStudyPlanRow(
            course = course,
            semester = semester,
            code = LkHtmlEntities.decode(cells[2]).trim(),
            name = name,
            hoursTotal = safeInt(cells[5]),
            hoursAudit = safeInt(cells[6]),
            exam = hasMark(cells[7]),
            zachet = hasMark(cells[8]),
            zachetWithGrade = hasMark(cells[9]),
            courseProject = hasMark(cells[10]),
            courseWork = hasMark(cells[11]),
        )
    }

    private val FirstTable = LkRegex("<table[^>]*>(.*?)</table>")
    private val RowStart = LkRegex("<tr[^>]*>")
    private val IsoDate = LkRegex("(\\d{4}-\\d{2}-\\d{2})")
    private val LineBreak = LkRegex("<br\\s*/?>")

    fun parseZachetka(html: String): List<LkZachetkaRow> {
        val table = FirstTable.firstMatch(html)?.get(1) ?: html
        return RowStart.split(table).drop(1).mapNotNull { rowHtml ->
            if ("<th" in rowHtml.lowercase()) return@mapNotNull null
            val cells = PlanCell.allMatches(rowHtml).map { it[1].orEmpty() }
            if (cells.size < 7) return@mapNotNull null
            val course = safeInt(cells[0]) ?: return@mapNotNull null
            val semester = safeInt(cells[1]) ?: return@mapNotNull null
            val name = cleanText(cells[2])
            if (name.isEmpty()) return@mapNotNull null

            val examGrade = cleanText(cells[4])
            val zachetGrade = cleanText(cells[5])
            val (control, grade) = when {
                examGrade.isNotEmpty() -> "exam" to examGrade
                zachetGrade.isNotEmpty() -> "zachet" to zachetGrade
                else -> "unknown" to ""
            }

            val examDate = IsoDate.firstMatch(cells[6])?.get(1)
            var namesText = cleanText(LineBreak.split(cells[6], maxSplits = 1).first())
            if (examDate != null) namesText = namesText.replace(examDate, " ")
            val teachers = namesText.split(",").map(::cleanText).filter { it.isNotEmpty() }

            LkZachetkaRow(
                course = course,
                semester = semester,
                name = name,
                hours = safeInt(cells[3]),
                control = control,
                grade = grade,
                gradeValue = grade.takeIf { it.length == 1 && it in setOf("2", "3", "4", "5") }?.toInt(),
                teachers = teachers,
                date = examDate,
            )
        }
    }

    private val DisciplinePunctuation = LkRegex("[\"'«»()\\[\\].,;:]+")

    private fun normalizedDisciplineName(name: String): String {
        val text = name.replace('ё', 'е').replace('Ё', 'Е').lowercase()
        return LkRegex.whitespace.replace(DisciplinePunctuation.replace(text, " "), " ").trim()
    }

    fun refineControls(entries: List<LkZachetkaRow>, plan: List<LkStudyPlanRow>): List<LkZachetkaRow> {
        if (entries.isEmpty() || plan.isEmpty()) return entries

        data class Key(val course: Int, val semester: Int, val name: String)

        val index = HashMap<Key, MutableSet<String>>()
        for (row in plan) {
            val name = normalizedDisciplineName(row.name)
            if (name.isEmpty()) continue
            val flags = index.getOrPut(Key(row.course, row.semester, name)) { HashSet() }
            if (row.exam) flags += "exam"
            if (row.courseProject) flags += "course_project"
            if (row.courseWork) flags += "course_work"
            if (row.zachet) flags += "zachet"
            if (row.zachetWithGrade) flags += "zachet_with_grade"
        }

        val examColumn = listOf("exam" to "exam", "course_project" to "course_project", "course_work" to "course_work")
        val allForms = examColumn + listOf("zachet" to "zachet", "zachet_with_grade" to "zachet")

        return entries.map { entry ->
            val candidates = when (entry.control) {
                "exam" -> examColumn
                "unknown" -> allForms
                else -> emptyList()
            }
            if (candidates.isEmpty()) return@map entry
            val flags = index[Key(entry.course, entry.semester, normalizedDisciplineName(entry.name))]
                ?: return@map entry
            val marked = candidates.filter { it.first in flags }.map { it.second }.toSet()
            if (marked.size == 1) entry.copy(control = marked.single()) else entry
        }
    }

    fun scheduleFormKey(menuHtml: String): String? {
        val document = LkHtmlParser.parse(menuHtml)
        val link = document.first { it.name == "a" && it.attribute("title") == "Расписание" && it.attribute("itemnumber") != null }
            ?: document.first { node ->
                node.name == "a" && node.attribute("itemnumber") != null && node.children.size == 1 &&
                    node.children.single().kind == LkHtmlNode.Kind.TEXT &&
                    "Расписание" in node.children.single().text
            }
        return link?.attribute("key")?.takeIf { it.isNotEmpty() }
    }

    private val PageWeek = LkRegex("неделю\\s*№\\s*(\\d+)")
    private val OpenZan = LkRegex("open_zan\\s*\\(\\s*(\\d+)\\s*,\\s*(\\d+)\\s*\\)")
    private val UpdateZan = LkRegex("update_zan\\s*\\(\\s*(\\d+)\\s*\\)")
    private val DayHeading = LkRegex("(\\d{2})\\.(\\d{2})\\.(\\d{4})")
    private val OpensAt = LkRegex("появится\\s+в\\s+(\\d{1,2}):(\\d{2})")
    private val MarkedAt = LkRegex("^(\\d{1,2}):(\\d{2})$")
    private val KnopId = LkRegex("^knop(\\d+)$")

    fun parseAttendancePage(html: String): List<LkAttendanceSlot> {
        val document = LkHtmlParser.parse(html)
        val pageWeekId = PageWeek.firstMatch(document.text(" "))?.get(1)

        val slots = ArrayList<LkAttendanceSlot>()
        val seenOpen = HashSet<String>()
        var lessonDate: String? = null

        for (row in document.elements("tr")) {
            val cells = row.elements("td")
            if (cells.size == 1) {
                val day = DayHeading.firstMatch(cells[0].text(" "))
                if (day != null) {
                    lessonDate = "${day[3]}-${day[2]}-${day[1]}"
                    continue
                }
            }
            if (cells.size < 3) continue

            val time = cells[0].text()
            val (subject, type) = attendanceLessonDetails(cells[1])

            val buttons = row.elements { node -> node.attribute("onclick")?.let { OpenZan.firstMatch(it) } != null }
                .mapNotNull { OpenZan.firstMatch(it.attribute("onclick").orEmpty()) }

            if (buttons.isNotEmpty()) {
                for (groups in buttons) {
                    val rasp = groups[1] ?: continue
                    val week = groups[2] ?: continue
                    if (!seenOpen.add("$rasp|$week")) continue
                    slots += LkAttendanceSlot(lessonDate, time, subject, type, LkAttendanceState.Open, rasp, week)
                }
                continue
            }

            val cell = cells.last()
            val text = cell.text()
            if (text.isEmpty()) continue

            val pending = cell.first { UpdateZan.firstMatch(it.attribute("onclick").orEmpty()) != null }
            if (pending != null) {
                val opensAt = OpensAt.firstMatch(text)?.let { clockOf(it[1], it[2]) }
                slots += LkAttendanceSlot(
                    lessonDate, time, subject, type,
                    LkAttendanceState.Pending(opensAt),
                    raspId = UpdateZan.firstMatch(pending.attribute("onclick").orEmpty())?.get(1),
                    weekId = pageWeekId,
                )
                continue
            }

            val knopId = (listOf(cell) + cell.elements { it.attribute("id") != null }).firstNotNullOfOrNull { node ->
                KnopId.firstMatch(node.attribute("id").orEmpty().trim())?.get(1)
            }

            val marked = MarkedAt.firstMatch(text)?.let { clockOf(it[1], it[2]) }
            slots += LkAttendanceSlot(
                lessonDate, time, subject, type,
                if (marked != null) LkAttendanceState.Marked(marked) else LkAttendanceState.Unknown,
                raspId = knopId,
                weekId = pageWeekId,
            )
        }
        return slots
    }

    private fun clockOf(hours: String?, minutes: String?): String? {
        val h = hours?.toIntOrNull() ?: return null
        val m = minutes?.toIntOrNull() ?: return null
        return if (h < 24 && m < 60) String.format(Locale.ROOT, "%02d:%02d", h, m) else null
    }

    private val KnownTypes = setOf("lecture", "practice", "lab", "seminar")

    private fun attendanceLessonDetails(cell: LkHtmlNode): Pair<String, String> {
        var subject = cell.first("b")?.text().orEmpty()
        var type = cell.first { it.hasClass("vt243") }?.text().orEmpty()
        val strings = cell.strippedStrings
        if (subject.isEmpty()) strings.firstOrNull()?.let { subject = it }

        if (type.isEmpty()) {
            strings.firstOrNull { it != subject && attendanceTypeCode(it) in KnownTypes }?.let { type = it }
        }
        if (type.isEmpty()) {
            var cleaned = cell.text(" ")
            if (subject.isNotEmpty()) {
                val at = cleaned.indexOf(subject)
                if (at >= 0) cleaned = cleaned.removeRange(at, at + subject.length)
            }
            cleaned = cleaned.trim { it in " -—–,;:()[]" }
            if (attendanceTypeCode(cleaned) in KnownTypes) type = cleaned
        }
        return subject to type
    }

    private val LectureShort = LkRegex("\\b(лк|лек)\\b")
    private val PracticeShort = LkRegex("\\b(пр|пз)\\b")
    private val LabShort = LkRegex("\\bлр\\b")

    fun attendanceTypeCode(value: String): String {
        val normalized = LkRegex.whitespace.replace(value.replace('ё', 'е').trim().lowercase(), " ")
        return when {
            normalized.isEmpty() -> ""
            "лекц" in normalized || LectureShort.firstMatch(normalized) != null -> "lecture"
            "практ" in normalized || PracticeShort.firstMatch(normalized) != null -> "practice"
            "лаб" in normalized || LabShort.firstMatch(normalized) != null -> "lab"
            "семинар" in normalized -> "seminar"
            else -> normalized
        }
    }

    class GroupFilesPage(val groupName: String?, val entries: List<LkGroupFileEntry>)

    fun parseGroupFiles(html: String): GroupFilesPage {
        val document = LkHtmlParser.parse(html)
        val groupName = document.elements("h2").map { it.text() }.firstOrNull { it.startsWith("Группа") }
            ?.replace("Группа", "")?.trim()

        val entries = document.elements { it.name == "tr" && it.attribute("id").orEmpty().startsWith("tr_") }
            .mapNotNull { row ->
                val id = row.attribute("id").orEmpty().substring(3)
                val cells = row.elements("td")
                if (cells.size < 6) return@mapNotNull null

                val dateText = cells[2].text()
                val time = cells[2].first("small")?.text().orEmpty()
                val message = LkMessageRenderer.render(cells[4])
                LkGroupFileEntry(
                    id = id,
                    sender = cells[1].text(),
                    date = (if (time.isEmpty()) dateText else dateText.replace(time, "")).trim(),
                    time = time,
                    subject = cells[3].text(),
                    message = message.plain,
                    messageMarkdown = message.markdown,
                    files = cells[5].elements("a").mapNotNull { link ->
                        val name = link.text()
                        val url = link.attribute("href").orEmpty()
                        if (name.isEmpty() || url.isEmpty()) null else LkFileLink(name, url)
                    },
                    source = "pps",
                )
            }
        return GroupFilesPage(groupName, entries)
    }

    private val StarostaStamp = LkRegex("(\\d{2}-\\d{2}-\\d{4})\\s+(\\d{2}:\\d{2}(?::\\d{2})?)")

    fun parseStarostaEntries(html: String): List<LkGroupFileEntry>? {
        val document = LkHtmlParser.parse(html)
        if (document.elements("h2").none { it.text() == "Файлы группы" }) return null

        val entries = ArrayList<LkGroupFileEntry>()
        for (table in document.elements { it.name == "table" && it.hasClass("simple-little-table") }) {
            for (row in table.elements("tr")) {
                val first = row.elements("td").firstOrNull() ?: continue
                val stamp = StarostaStamp.firstMatch(first.text(" ")) ?: continue
                val date = stamp[1] ?: continue
                val time = stamp[2] ?: continue

                val files = row.elements("a").mapNotNull { link ->
                    val href = link.attribute("href")?.trim()
                    if (href.isNullOrEmpty() || href.startsWith("#") || href.startsWith("javascript:")) return@mapNotNull null
                    val name = link.text().ifEmpty { href.split("/").lastOrNull { it.isNotEmpty() }.orEmpty() }
                    LkFileLink(name, LkUrls.join(STAROSTA_FILES_URL, href))
                }
                if (files.isEmpty()) continue

                val digest = MessageDigest.getInstance("SHA-1")
                    .digest((listOf(date, time) + files.map { it.fileUrl }).joinToString("|").toByteArray())
                    .joinToString("") { String.format(Locale.ROOT, "%02x", it) }
                entries += LkGroupFileEntry(
                    id = "starosta-${digest.take(16)}",
                    sender = "Староста группы",
                    date = date,
                    time = time,
                    subject = "",
                    message = "",
                    messageMarkdown = "",
                    files = files,
                    source = "starosta",
                )
            }
        }
        return entries
    }

    private val SentAtFormats = listOf("dd-MM-yyyy HH:mm:ss", "dd-MM-yyyy HH:mm").map(DateTimeFormatter::ofPattern)
    private val SentOnFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy")

    fun sortGroupFiles(entries: List<LkGroupFileEntry>): List<LkGroupFileEntry> {
        fun sentAt(entry: LkGroupFileEntry): LocalDateTime? {
            val stamp = "${entry.date} ${entry.time}".trim()
            SentAtFormats.forEach { format -> runCatching { return LocalDateTime.parse(stamp, format) } }
            return runCatching { LocalDate.parse(stamp, SentOnFormat).atStartOfDay() }.getOrNull()
        }

        val newestFirst = Comparator<Pair<LkGroupFileEntry, LocalDateTime?>> { left, right ->
            val l = left.second
            val r = right.second
            when {
                l != null && r != null && l != r -> r.compareTo(l)
                l != null && r == null -> -1
                l == null && r != null -> 1
                else -> {
                    val li = left.first.id.toIntOrNull() ?: 0
                    val ri = right.first.id.toIntOrNull() ?: 0
                    if (li != ri) ri.compareTo(li) else right.first.id.compareTo(left.first.id)
                }
            }
        }
        return entries.map { it to sentAt(it) }.sortedWith(newestFirst).map { it.first }
    }

    private val DottedDate = LkRegex("^(\\d{2})\\.(\\d{2})\\.(\\d{4})$")
    private val IsoDatePrefix = LkRegex("^(\\d{4}-\\d{2}-\\d{2})")

    fun parseJournal(html: String): List<LkJournalMark>? {
        val document = LkHtmlParser.parse(html)
        val table = document.first { node -> node.name == "table" && node.classes.any { "smalltab" in it } } ?: return null
        val headerRow = table.first("thead")?.first("tr") ?: return null
        val body = table.first("tbody") ?: return null

        val subjects = headerRow.elements("th").drop(2).map { it.text() }
        val marks = ArrayList<LkJournalMark>()
        for (row in body.elements("tr")) {
            val cells = row.elements("td")
            if (cells.size < subjects.size + 2) continue
            val date = journalDate(row.attribute("date1").orEmpty().ifEmpty { cells[1].text() })

            cells.drop(2).forEachIndexed { offset, cell ->
                val mark = cell.text().replace("\u00A0", "")
                if (mark.isEmpty()) return@forEachIndexed
                marks += LkJournalMark(date, subjects.getOrElse(offset) { "Неизвестный предмет" }, mark)
            }
        }
        return marks
    }

    private fun journalDate(raw: String): String {
        val value = raw.trim()
        DottedDate.firstMatch(value)?.let { return "${it[3]}-${it[2]}-${it[1]}" }
        IsoDatePrefix.firstMatch(value)?.get(1)?.let { return it }
        return value
    }

    fun timestamp(now: java.time.Instant): String =
        LocalDateTime.ofInstant(now, UniversityZone).withNano(0).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
}
