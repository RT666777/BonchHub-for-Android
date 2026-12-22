package org.bonchhub.community.core.lkdirect

import org.bonchhub.community.feature.cabinet.domain.CabinetWatch
import org.bonchhub.community.feature.cabinet.domain.ElectivesPhase
import org.bonchhub.community.feature.cabinet.domain.pending
import org.bonchhub.community.feature.cabinet.domain.phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class LkServicePagesTest {
    private val evening = LocalDateTime.of(2026, 12, 15, 20, 0)

    private fun electivesPage(notice: String, priority: String = "") = """
        <h2>Дисциплины по выбору</h2><form id="frm"><table><tr><td>Учебный год</td><td><select id="schet" name="schet">
        <option value="205.2728/1_5" selected>1 семестр 27/28 уч.г.</option><option value="205.2627/2_4">2 семестр 26/27 уч.г.</option>
        </select></td><td><input type="button" value="Показать"></td></tr><input type="hidden" name="group" value="1_2_3"></table></form>
        <h2>Группа ТС-0001</h2><div class="alert alert-danger" role="alert">$notice</div>
        <h2>1 семестр 27/28 уч.г.</h2><table class="simple-little-table"><tr><th>№</th><th>Наименование</th></tr>
        <tr><td colspan="8"><b>Блок ДВ02</b></td></tr>
        <tr><td>1</td><td>Радиоавтоматика </td><td>Радиоавтом</td><td>РТ</td><td>$priority</td><td></td><td></td></tr>
        <tr><td>2</td><td>Основы ПЛИС </td><td>ОПЭС</td><td>БТС</td><td></td><td></td><td></td></tr></table>"""

    @Test
    fun `a closed choice keeps its list and says when it ended`() {
        val page = LkServicePages.parseElectives(electivesPage("Период выбора дисциплин закончился 19.12.2026 23:59."))

        assertEquals("ТС-0001", page.group)
        assertEquals("1_2_3", page.groupKey)
        assertEquals(listOf(true, false), page.terms.map { it.isSelected })
        assertEquals("Блок ДВ02", page.blocks.single().title)
        assertEquals(listOf("Радиоавтоматика", "Основы ПЛИС"), page.blocks.single().electives.map { it.name })
        assertFalse(page.acceptsChoice)
        assertEquals(ElectivesPhase.CLOSED, page.phase(evening))
    }

    @Test
    fun `a priority that can be set means the choice is open`() {
        val select = "<select name=\"p1\"><option value=\"0\">...</option><option value=\"2\" selected>2</option></select>"
        val page = LkServicePages.parseElectives(electivesPage("Выберите дисциплины", select))

        assertTrue(page.acceptsChoice)
        assertEquals("2", page.blocks.single().electives.first().priority)
        assertEquals(ElectivesPhase.OPEN, page.phase(evening))
    }

    @Test
    fun `a period that has not begun is not announced as open`() {
        val page = LkServicePages.parseElectives(electivesPage("Период выбора дисциплин начнётся 20.12.2026 00:00."))
        assertEquals(ElectivesPhase.UPCOMING, page.phase(evening))
    }

    @Test
    fun `only a period of choice opens it, not any date`() {
        mapOf(
            "Период выбора дисциплин до 20.12.2026 23:59." to ElectivesPhase.OPEN,
            "Выбор завершится, успейте до 20.12.2026" to ElectivesPhase.OPEN,
            "Выбор дисциплин с 10.12.2026 до 20.12.2026" to ElectivesPhase.OPEN,
            "Выбор дисциплин с 18.12.2026 до 25.12.2026" to ElectivesPhase.UPCOMING,
            "Выбор дисциплин до 10.12.2026" to ElectivesPhase.CLOSED,
            "Результаты выбора будут опубликованы 20.12.2026" to ElectivesPhase.UNKNOWN,
        ).forEach { (notice, expected) ->
            assertEquals(notice, expected, LkServicePages.parseElectives(electivesPage(notice)).phase(evening))
        }
    }

    @Test
    fun `a disabled field does not open the choice`() {
        val page = LkServicePages.parseElectives(electivesPage("", "<input type=\"text\" value=\"1\" disabled>"))
        assertFalse(page.acceptsChoice)
        assertEquals("1", page.blocks.single().electives.first().priority)
    }

    @Test
    fun `waiting surveys are found by their field even without the usual row`() {
        val survey = LkServicePages.parseSurvey(
            """<h2>Анкета - Преподаватель глазами студента</h2><h4>1 семестр</h4><p>Физика (<i>Иванов И.И.</i>)</p>
            <p><input name="dis" res="Химия (Петров П.П.)"></p><input name="dis" res="Физика (Иванов И.И.)">
            <h4>2 семестр</h4><p><input name="dis" res="История (Сидоров С.С.)"></p>""",
        )
        assertEquals(listOf("Физика", "Химия", "История"), survey.pending.map { it.subject })
        assertEquals("1 семестр", survey.entries.first { it.subject == "Химия" }.term)
    }

    @Test
    fun `a notice without a period or a form promises nothing`() {
        val page = LkServicePages.parseElectives(electivesPage("Обратитесь в деканат."))
        assertEquals(ElectivesPhase.UNKNOWN, page.phase(evening))
    }

    @Test
    fun `answered teachers are plain text and waiting ones have a button`() {
        val survey = LkServicePages.parseSurvey(
            """<h2>Анкета - Преподаватель глазами студента </h2><form id="frm"><h4>ТС-0001</h4><h4>2 семестр 25/26 уч.г.</h4>
            <p style="color:#b3b3b3;"> Физика (<i>Иванов И.И.</i>)</p>
            <p><input type="radio" name="dis" value="7" res="Химия (Петров П.П.)"> Химия (<i>Петров П.П.</i>)</p></form>""",
        )

        assertEquals(listOf("Физика", "Химия"), survey.entries.map { it.subject })
        assertEquals("2 семестр 25/26 уч.г.", survey.entries.first().term)
        assertEquals(listOf("Петров П.П."), survey.pending.map { it.teacher })
        assertEquals(1, CabinetWatch.newSurveys(survey, emptySet()).size)
        assertEquals(0, CabinetWatch.newSurveys(survey, survey.pending.map(CabinetWatch::surveyMark).toSet()).size)
    }

    @Test
    fun `certificates carry their places and rules, never the student`() {
        val documents = LkServicePages.parseCertificateDocuments(
            """<h2>Единый цифровой деканат</h2><button onclick="openpage('doc_zakaz_el.php?typedoc=1')">Справка об обучении</button>
            <button onclick="openpage('doc_zakaz_el.php?typedoc=3')">Характеристика</button>""",
        )
        val page = LkServicePages.parseCertificateForm(
            """<h2>Единый цифровой деканат</h2><p>Справки изготавливаются в течение <b>трех рабочих дней</b>.</p>
            <table class="simple-little-table"><tr><th colspan="3"><b>Готовые справки выдаются:</b></th></tr>
            <tr><td><b>в отделе кадров</b></td><td>каб. 1</td><td>по будням</td></tr></table>
            <select name="org"><option value="0">...</option><option value="6605">в МФЦ</option></select>
            <input name="fio" value="Иванов Иван Иванович"><input name="email" value="ivanov@example.com">""",
            documents,
        )

        assertEquals(listOf("1", "3"), page.documents.map { it.id })
        assertEquals(listOf("в МФЦ"), page.destinations)
        assertEquals(LkCertificateOffice("Готовые справки выдаются", "В отделе кадров", "каб. 1", "по будням"), page.offices.single())
        assertEquals(listOf("Справки изготавливаются в течение трех рабочих дней."), page.notes)
        assertFalse("Иванов" in page.toString() || "example.com" in page.toString())
    }

    @Test
    fun `networks and the code word are read, and a missing login stays empty`() {
        val access = LkServicePages.parseServiceAccess(
            """<h2>Доступ к информационным сервисам СПбГУТ</h2><a href="https://evil.example.com/lms.sut.ru">x</a><em>Внимание</em><a href="http://lms.spbgut.ru/"> lms </a><br>
            Кодовое слово - <em>ТС-0001</em><br>Тех.поддержка СДО: <b>help@example.com</b><p></p>
            <p>Сеть WiFi с web-аутентификацией: <b>Bonch Lite</b> (Ключ сети: <b>test-key</b>)</p>
            <p>Основная сеть WiFi: <b>Bonch</b>. Тип безопасности: <b>WPA2-Enterprise</b> (<b>EAP-PEAP</b>)
            </p><p>Ваш логин: <b></b></p>""",
        )

        assertEquals("Bonch Lite", access.openNetwork)
        assertEquals("test-key", access.openNetworkKey)
        assertEquals("Bonch", access.mainNetwork)
        assertEquals("WPA2-Enterprise · EAP-PEAP", access.mainSecurity)
        assertEquals("", access.login)
        assertEquals("ТС-0001", access.lmsCodeWord)
        assertEquals("http://lms.spbgut.ru/", access.lmsUrl)
        assertEquals("help@example.com", access.lmsSupport)
    }

    @Test
    fun `an unfamiliar page is an error, not an empty section`() {
        listOf<(String) -> Any>(
            LkServicePages::parseElectives,
            LkServicePages::parseSurvey,
            LkServicePages::parseCertificateDocuments,
            LkServicePages::parseServiceAccess,
        ).forEach { parser ->
            assertThrows(LkDirectException.UnexpectedPage::class.java) { parser("<h2>Технические работы</h2>") }
        }
    }
}
