package org.bonchhub.community.core.lkdirect

import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.coroutines.DefaultDispatcher
import org.bonchhub.community.core.time.AppClock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LkDirectCabinet @Inject constructor(
    private val http: LkDirectHttp,
    private val store: LkCredentialStore,
    private val clock: AppClock,
    @param:DefaultDispatcher private val parsing: CoroutineDispatcher,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val signInLock = Mutex()
    private var running: Pair<String, Deferred<String>>? = null
    private val midens = ConcurrentHashMap<String, String>()

    @Volatile private var scheduleKey: Pair<String, Instant>? = null

    @Volatile private var studyPlanCache: Triple<String, List<LkStudyPlanRow>, Instant>? = null

    @Volatile private var academicCache: Triple<String, LkAcademic, Instant>? = null

    private val loggedInReferer get() = "$BASE/?login=yes"

    suspend fun verify(credentials: LkCredentials) {
        signIn(credentials, force = true)
    }

    fun forgetSession(userId: String) {
        midens.remove(userId)
        academicCache = null
        studyPlanCache = null
    }

    private suspend fun currentMiden(credentials: LkCredentials): String {
        midens[credentials.userId]?.let { return it }
        store.session(credentials.userId)?.let {
            midens[credentials.userId] = it
            return it
        }
        return signIn(credentials, force = false)
    }

    private suspend fun signIn(credentials: LkCredentials, force: Boolean): String {
        val attempt = signInLock.withLock {
            running?.takeIf { (fingerprint, deferred) -> fingerprint == credentials.fingerprint && deferred.isActive }
                ?.second
                ?: run {
                    if (!force && store.isRejected(credentials)) throw LkDirectException.CredentialsRejected
                    scope.async { performSignIn(credentials) }.also { running = credentials.fingerprint to it }
                }
        }
        try {
            val miden = attempt.await()
            midens[credentials.userId] = miden
            store.saveSession(credentials.userId, miden)
            return miden
        } catch (refused: LkDirectException.CredentialsRejected) {
            if (!force) {
                store.markRejected(credentials)
                midens.remove(credentials.userId)
                store.clearSession(credentials.userId)
            }
            throw refused
        } finally {
            signInLock.withLock { if (running?.second === attempt) running = null }
        }
    }

    private suspend fun performSignIn(credentials: LkCredentials): String {
        val start = http.get(BASE)
        if (start.status !in 200..399) throw LkDirectException.forStatus(start.status)
        val miden = start.miden ?: throw LkDirectException.UnexpectedPage("Личный кабинет не выдал сессию.")

        val auth = http.post(
            "$BASE/lib/autentificationok.php",
            form = listOf("users" to credentials.login, "parole" to credentials.password),
            miden = miden,
        )
        if (auth.status !in 200..399) throw LkDirectException.forStatus(auth.status)

        val check = http.get("$BASE/?login=yes", miden = miden)
        if (check.status !in 200..399) throw LkDirectException.forStatus(check.status)
        if (LkPageParsers.looksLikeLoginPage(check.text)) throw LkDirectException.CredentialsRejected
        return miden
    }

    private suspend fun <T> withSession(credentials: LkCredentials, operation: suspend (String) -> T): T {
        val miden = currentMiden(credentials)
        return try {
            operation(miden)
        } catch (_: LkDirectException.SessionExpired) {
            midens.remove(credentials.userId)
            store.clearSession(credentials.userId)
            operation(signIn(credentials, force = false))
        }
    }

    private fun pageText(response: LkDirectHttp.Response): String {
        if (response.status !in 200..299) throw LkDirectException.forStatus(response.status)
        val text = response.text
        if (LkPageParsers.looksLikeLoginPage(text)) throw LkDirectException.SessionExpired
        return text
    }

    private suspend fun formPage(path: String, key: String, miden: String): String = pageText(
        http.post("$BASE/project/cabinet/forms/$path", listOf("key" to key), miden, loggedInReferer),
    )

    private suspend fun <T> parse(block: () -> T): T = withContext(parsing) { block() }

    suspend fun academic(credentials: LkCredentials): LkAcademic {
        academicCache?.let { (userId, value, at) ->
            if (userId == credentials.userId && Duration.between(at, clock.instant()) < ACADEMIC_LIFETIME) return value
        }
        val value = withSession(credentials) { miden ->
            val profile = formPage("profil.php", "1678", miden)
            val grafik = formPage("uch_grafik.php", "230", miden)
            parse {
                val course = LkPageParsers.parseProfileCourse(profile)
                val rows = LkPageParsers.parseUchGrafik(grafik)
                val today = clock.today()
                val resolved = LkPageParsers.resolveCourseAndSemester(course, rows, today)
                val resolvedCourse = resolved?.first ?: course
                LkAcademic(
                    course = resolvedCourse,
                    semester = resolved?.second,
                    subjects = LkPageParsers.selectSubjects(rows, resolvedCourse, today),
                )
            }
        }
        academicCache = Triple(credentials.userId, value, clock.instant())
        return value
    }

    suspend fun studyPlan(credentials: LkCredentials): List<LkStudyPlanRow> {
        val rows = withSession(credentials) { miden ->
            val html = formPage("uch_grafik.php", "805", miden)
            parse { LkPageParsers.parseStudyPlan(html) }
        }
        studyPlanCache = Triple(credentials.userId, rows, clock.instant())
        return rows
    }

    suspend fun zachetka(credentials: LkCredentials): List<LkZachetkaRow> {
        val entries = withSession(credentials) { miden ->
            val html = formPage("zachetka.php", "812", miden)
            parse { LkPageParsers.parseZachetka(html) }
        }
        val cached = studyPlanCache?.takeIf { (userId, _, at) ->
            userId == credentials.userId && Duration.between(at, clock.instant()) < STUDY_PLAN_LIFETIME
        }?.second
        val plan = cached ?: runCatching { studyPlan(credentials) }.getOrDefault(emptyList())
        return LkPageParsers.refineControls(entries, plan)
    }

    suspend fun attestations(credentials: LkCredentials, term: String?): LkAttestations = withSession(credentials) { miden ->
        val html = pageText(
            http.post(
                "$BASE/project/cabinet/forms/vedomost_attest_stud.php",
                form = if (term != null) listOf("semestr" to term) else listOf("key" to "1923"),
                miden = miden,
                referer = loggedInReferer,
            ),
        )
        parse { LkPageParsers.parseAttestations(html) }
    }

    suspend fun messages(credentials: LkCredentials, box: String): List<LkMessage> = withSession(credentials) { miden ->
        val url = "$BASE/project/cabinet/forms/message.php"
        val response = if (box == "in") {
            http.post(url, listOf("open" to "1", "open_id" to "0", "id" to "0", "key" to "840"), miden)
        } else {
            http.get("$url?type=$box", miden, loggedInReferer)
        }
        val html = pageText(response)
        parse { LkPageParsers.parseMessages(html) }
    }

    suspend fun messageDetail(credentials: LkCredentials, messageId: String): LkMessageRenderer.Rendered =
        withSession(credentials) { miden ->
            val response = http.post(
                "$BASE/project/cabinet/forms/sendto2.php",
                listOf("id" to messageId, "prosmotr" to ""),
                miden,
            )
            pageText(response)
            val annotation = (LkDirectHttp.json(response) as? JsonObject)?.get("annotation")
                ?: throw LkDirectException.UnexpectedPage("Личный кабинет прислал письмо в непонятном виде.")
            val html = (annotation as? JsonPrimitive)?.contentOrNull.orEmpty()
            parse { LkMessageRenderer.render(html) }
        }

    suspend fun recipients(credentials: LkCredentials): List<LkRecipient> = withSession(credentials) { miden ->
        val html = pageText(http.get("$BASE/project/cabinet/forms/message_create_stud.php", miden, loggedInReferer))
        parse { LkPageParsers.parseRecipients(html) }
    }

    class OutgoingFile(val fileName: String, val mimeType: String, val bytes: ByteArray)

    class SentLetter(val recipientName: String, val uploadedFiles: List<String>)

    suspend fun sendMessage(
        credentials: LkCredentials,
        recipientId: String,
        title: String,
        text: String,
        files: List<OutgoingFile>,
    ): SentLetter = withSession(credentials) { miden ->
        val form = "$BASE/project/cabinet/forms/message_create_stud.php"
        val recipientsPage = pageText(http.get(form, miden, loggedInReferer))
        val recipient = parse { LkPageParsers.parseRecipients(recipientsPage) }.firstOrNull { it.id == recipientId }
            ?: throw LkDirectException.Rejected("Указанный преподаватель недоступен для отправки в ЛК.")

        var idinfo = "0"
        val uploaded = ArrayList<String>()
        for (file in files) {
            val answer = pageText(
                http.uploadAttachment(form, idinfo, file.fileName, file.mimeType, file.bytes, miden, loggedInReferer),
            )
            val (draft, name) = LkPageParsers.parseUploadResponse(answer)
            idinfo = draft
            if (name.isNotEmpty()) uploaded += name
        }

        pageText(
            http.post(
                "$BASE/project/cabinet/forms/message.php",
                form = listOf(
                    "idinfo" to idinfo, "item" to "0", "title" to title,
                    "mes_otvet" to text, "adresat" to recipientId, "saveotv" to "",
                ),
                miden = miden,
                referer = loggedInReferer,
                extraHeaders = mapOf("X-Requested-With" to "XMLHttpRequest"),
            ),
        )
        SentLetter(recipient.name, uploaded)
    }

    suspend fun groupFiles(credentials: LkCredentials): LkPageParsers.GroupFilesPage = withSession(credentials) { miden ->
        val html = formPage("files_group_pr.php", "842", miden)
        val starostaHtml = runCatching { http.get(LkPageParsers.STAROSTA_FILES_URL, miden) }.getOrNull()
            ?.takeIf { it.status in 200..299 && !LkPageParsers.looksLikeLoginPage(it.text) }
            ?.text
        parse {
            val pps = LkPageParsers.parseGroupFiles(html)
            val starosta = starostaHtml?.let(LkPageParsers::parseStarostaEntries).orEmpty()
            LkPageParsers.GroupFilesPage(pps.groupName, LkPageParsers.sortGroupFiles(pps.entries + starosta))
        }
    }

    suspend fun journal(credentials: LkCredentials): List<LkJournalMark> = withSession(credentials) { miden ->
        val html = formPage("jurnal_dnevnik.php", "6119", miden)
        parse { LkPageParsers.parseJournal(html) }
            ?: throw LkDirectException.UnexpectedPage("Не удалось разобрать дневник из личного кабинета.")
    }

    private suspend fun scheduleFormKey(miden: String): String? {
        scheduleKey?.let { (key, at) ->
            if (Duration.between(at, clock.instant()) < SCHEDULE_KEY_LIFETIME) return key
        }
        val menu = pageText(http.get(loggedInReferer, miden))
        val key = parse { LkPageParsers.scheduleFormKey(menu) } ?: return null
        scheduleKey = key to clock.instant()
        return key
    }

    private suspend fun schedulePage(miden: String): String? {
        val key = scheduleFormKey(miden) ?: return null
        val response = http.post("$BASE/project/cabinet/forms/raspisanie.php", listOf("key" to key), miden)
        if (response.status != 200) {
            scheduleKey = null
            return null
        }
        if (LkPageParsers.looksLikeLoginPage(response.text)) throw LkDirectException.SessionExpired
        return response.text
    }

    suspend fun availableAttendance(credentials: LkCredentials): List<LkAvailableLesson> = withSession(credentials) { miden ->
        val html = schedulePage(miden)
            ?: throw LkDirectException.UnexpectedPage("Не удалось открыть расписание в личном кабинете.")
        parse {
            LkPageParsers.parseAttendancePage(html).mapNotNull { slot ->
                if (slot.state != LkAttendanceState.Open) return@mapNotNull null
                LkAvailableLesson(
                    raspId = slot.raspId ?: return@mapNotNull null,
                    weekId = slot.weekId ?: return@mapNotNull null,
                    subject = slot.subject.ifEmpty { "Неизвестный предмет" },
                    time = slot.time,
                    type = slot.type.ifEmpty { null },
                )
            }
        }
    }

    suspend fun markAttendance(credentials: LkCredentials, raspId: String, weekId: String): LkManualMark =
        withSession(credentials) { miden ->
            val response = http.post(
                "$BASE/project/cabinet/forms/raspisanie.php",
                listOf("open" to "1", "rasp" to raspId, "week" to weekId),
                miden,
            )
            if (response.status != 200) throw LkDirectException.forStatus(response.status)
            if (LkPageParsers.looksLikeLoginPage(response.text)) throw LkDirectException.SessionExpired
            val answer = LkDirectHttp.json(response) as? JsonObject
                ?: throw LkDirectException.UnexpectedPage("Личный кабинет ответил на отметку не JSON.")
            val data = answer["data"]
            if (answer["id"] != null && data != null) {
                LkManualMark(success = true, message = "Успешно", time = (data as? JsonPrimitive)?.contentOrNull ?: data.toString())
            } else {
                LkManualMark(success = false, message = "Неизвестный ответ ЛК", time = null)
            }
        }

    suspend fun electives(credentials: LkCredentials, term: String?): LkElectives = withSession(credentials) { miden ->
        val current = formPage("dv.php", "1888", miden).let { html -> parse { LkServicePages.parseElectives(html) } }
        if (term == null || current.terms.any { it.value == term && it.isSelected }) return@withSession current
        val asked = current.terms.firstOrNull { it.value == term }
            ?: throw LkDirectException.UnexpectedPage("В личном кабинете больше нет этого семестра.")
        val html = pageText(
            http.post(
                "$BASE/project/cabinet/forms/dv.php",
                listOf("schet" to asked.value, "group" to current.groupKey),
                miden,
                loggedInReferer,
            ),
        )
        val answer = parse { LkServicePages.parseElectives(html) }
        if (answer.terms.none { it.value == term && it.isSelected }) {
            throw LkDirectException.UnexpectedPage("Личный кабинет прислал другой семестр.")
        }
        answer
    }

    suspend fun teacherSurvey(credentials: LkCredentials): LkSurvey = withSession(credentials) { miden ->
        val html = formPage("anketa_prep.php", "2109", miden)
        parse { LkServicePages.parseSurvey(html) }
    }

    suspend fun certificates(credentials: LkCredentials): LkCertificates = withSession(credentials) { miden ->
        val list = formPage("doc_zakaz_el.php", "2042", miden)
        parse { LkServicePages.certificatesNotOffered(list) }?.let { return@withSession it }
        val documents = parse { LkServicePages.parseCertificateDocuments(list) }
        if (documents.none { it.id == LkServicePages.CERTIFICATE_OF_STUDY }) return@withSession LkCertificates(documents)
        val form = pageText(
            http.get(
                "$BASE/project/cabinet/forms/doc_zakaz_el.php?typedoc=${LkServicePages.CERTIFICATE_OF_STUDY}",
                miden,
                loggedInReferer,
            ),
        )
        parse { LkServicePages.parseCertificateForm(form, documents) }
    }

    suspend fun serviceAccess(credentials: LkCredentials): LkServiceAccess = withSession(credentials) { miden ->
        val html = formPage("wifi.php", "691", miden)
        parse { LkServicePages.parseServiceAccess(html) }
    }

    private companion object {
        const val BASE = LkPageParsers.CABINET_BASE
        val ACADEMIC_LIFETIME: Duration = Duration.ofMinutes(10)
        val STUDY_PLAN_LIFETIME: Duration = Duration.ofHours(24)
        val SCHEDULE_KEY_LIFETIME: Duration = Duration.ofHours(6)
    }
}
