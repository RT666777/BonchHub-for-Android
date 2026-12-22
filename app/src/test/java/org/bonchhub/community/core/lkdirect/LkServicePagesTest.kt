package org.bonchhub.community.core.lkdirect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LkServicePagesTest {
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
    fun `a closed choice keeps its list and its notice`() {
        val page = LkServicePages.parseElectives(electivesPage("Период выбора дисциплин закончился 19.12.2026 23:59."))

        assertEquals("ТС-0001", page.group)
        assertEquals("1_2_3", page.groupKey)
        assertEquals(listOf(true, false), page.terms.map { it.isSelected })
        assertEquals("Блок ДВ02", page.blocks.single().title)
        assertEquals(listOf("Радиоавтоматика", "Основы ПЛИС"), page.blocks.single().electives.map { it.name })
        assertEquals("Период выбора дисциплин закончился 19.12.2026 23:59.", page.notice)
        assertFalse(page.acceptsChoice)
    }

    @Test
    fun `a priority that can be set is an active field`() {
        val select = "<select name=\"p1\"><option value=\"0\">...</option><option value=\"2\" selected>2</option></select>"
        val page = LkServicePages.parseElectives(electivesPage("Выберите дисциплины", select))

        assertTrue(page.acceptsChoice)
        assertEquals("2", page.blocks.single().electives.first().priority)
    }

    @Test
    fun `a disabled or read-only field is not active`() {
        listOf("disabled", "readonly").forEach { state ->
            val page = LkServicePages.parseElectives(electivesPage("", "<input type=\"text\" value=\"1\" $state>"))
            assertFalse(state, page.acceptsChoice)
            assertEquals("1", page.blocks.single().electives.first().priority)
        }
    }

    @Test
    fun `waiting surveys are found by their field even without the usual row`() {
        val survey = LkServicePages.parseSurvey(
            """<h2>Анкета - Преподаватель глазами студента</h2><h4>1 семестр</h4><p>Физика (<i>Иванов И.И.</i>)</p>
            <p><input name="dis" res="Химия (Петров П.П.)"></p><input name="dis" res="Физика (Иванов И.И.)">
            <h4>2 семестр</h4><p><input name="dis" res="История (Сидоров С.С.)"></p>""",
        )
        assertEquals(listOf("Физика", "Химия", "История"), survey.entries.filterNot { it.isDone }.map { it.subject })
        assertEquals("1 семестр", survey.entries.first { it.subject == "Химия" }.term)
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
        assertEquals(listOf("Петров П.П."), survey.entries.filterNot { it.isDone }.map { it.teacher })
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
    fun `every network is read with its own way in, and the open page's unclosed paragraph does not mix them`() {
        val access = LkServicePages.parseServiceAccess(accessPage())

        assertEquals(
            listOf(
                LkWifiNetwork("Demo Lite", "Сеть WiFi с web-аутентификацией", "test-key", null, emptyList(), true, null),
                LkWifiNetwork("Demo", "Основная сеть WiFi", null, "WPA2-Enterprise", listOf("EAP-PEAP", "MS-CHAPv2"), false, false),
            ),
            access.networks,
        )
        assertEquals("demo.student", access.login)
        assertEquals("http://lms.spbgut.ru/", access.lmsUrl)
        assertEquals("ТС-0001", access.lmsCodeWord)
        assertEquals("help@example.com", access.lmsSupport)
    }

    @Test
    fun `what the page leaves blank stays unknown`() {
        val access = LkServicePages.parseServiceAccess(
            accessPage().replace("demo.student", "").replace(">ТС-0001<", "><").replace("lms.spbgut.ru", "lms.example.com"),
        )

        assertEquals(2, access.networks.size)
        assertNull(access.login)
        assertNull(access.lmsCodeWord)
        assertNull(access.lmsUrl)
        assertEquals("help@example.com", access.lmsSupport)
    }

    @Test
    fun `a page without Wi-Fi has no networks, a changed one is an error`() {
        val heading = "<h2>Доступ к информационным сервисам СПбГУТ</h2>"
        val access = LkServicePages.parseServiceAccess("$heading<p>Ваш логин: <b>demo.student</b></p>")
        assertEquals(emptyList<LkWifiNetwork>(), access.networks)
        assertEquals("demo.student", access.login)

        val changed = accessPage().replace("<b>Demo Lite</b>", "<strong>Demo Lite</strong>").replace("<b>Demo</b>", "<strong>Demo</strong>")
        assertThrows(LkDirectException.UnexpectedPage::class.java) { LkServicePages.parseServiceAccess(changed) }
    }

    private fun accessPage() = """
        <div class="container-fluid"><h2>Доступ к информационным сервисам СПбГУТ</h2><br />
        <div class="alert alert-info" role="alert"><svg width="1em"></svg><b>Система дистанционного обучения (СДО) </b></div>
        <a href="https://example.com/lms.sut.ru">x</a>
        Очная форма обучения - <a href='http://lms.spbgut.ru/' target='_blank'> http://lms.spbgut.ru/</a> <br />
        Кодовое слово - <em style="font-weight: normal">ТС-0001</em><br />
        Тех.поддержка СДО: <b><!--old@example.com-->help@example.com</b></p><br />
        <div class="alert alert-info" role="alert"><b>WiFi и КИМ</b></div>
        <p align='left'>На данный момент, используя ваш индивидуальный логин и пароль, вы можете:</p>
        <ul><li align='left'>получить доступ к сети Интернет СПбГУТ через WiFi</li></ul><br />
        <p>Сеть WiFi с web-аутентификацией: <b>Demo Lite</b> (Ключ сети: <b>test-key</b>)</p>
        <p>Основная сеть WiFi: <b>Demo</b>. Тип безопасности: <b>WPA2-Enterprise</b> (<b>EAP-PEAP</b>, <b>MS-CHAPv2</b>, без проверки сертификата сервера)
        <p>Ваш логин: <b>demo.student</b></p>
        <p>Вы можете создать или восстановить свой <b style='color:red;'>пароль</b>&nbsp;&nbsp;для сервисного логина.</p></div>"""

    @Test
    fun `a section the cabinet does not offer is an answer, not an error`() {
        listOf("Сейчас выбор дисциплин закрыт.", "Выбор дисциплин закрыт.").forEach { text ->
            assertEquals(LkElectives(notice = text), LkServicePages.parseElectives("<p>$text</p>"))
        }
        assertTrue(LkServicePages.parseSurvey("Нет опроса для Вашей группы").entries.isEmpty())

        val reason = "Сервис доступен только для студентов очной формы обучения!"
        assertEquals(LkCertificates(notes = listOf(reason)), LkServicePages.certificatesNotOffered(reason))
        assertNull(LkServicePages.certificatesNotOffered("<h2>Единый цифровой деканат</h2>"))

        val denied = LkServicePages.parseElectives("Ошибка доступа.")
        assertEquals(LkElectives(notice = "Раздел недоступен в вашем кабинете."), denied)
        assertThrows(LkDirectException.UnexpectedPage::class.java) {
            LkServicePages.parseElectives("Ошибка доступа к базе данных, повторите позже")
        }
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
