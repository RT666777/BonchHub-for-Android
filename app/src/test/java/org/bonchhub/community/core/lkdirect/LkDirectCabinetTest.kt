package org.bonchhub.community.core.lkdirect

import org.bonchhub.community.testing.InMemoryLkCredentialStore
import org.bonchhub.community.testing.SteppingClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Collections

class LkDirectCabinetTest {
    private val server = MockWebServer()
    private val cabinet = FakeCabinet()
    private val store = InMemoryLkCredentialStore()
    private val credentials = LkCredentials("student", "ivanov@sut.ru", "p&ss=wo+rd")

    @Before
    fun start() {
        server.dispatcher = cabinet
        server.start()
    }

    @After
    fun stop() = server.close()

    private fun cabinetClient(): LkDirectCabinet {
        val reroute = Interceptor { chain ->
            val original = chain.request()
            val local = original.url.newBuilder().scheme("http").host(server.hostName).port(server.port).build()
            chain.proceed(original.newBuilder().url(local).header("X-Original-Url", original.url.toString()).build())
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(reroute)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
        return LkDirectCabinet(
            http = LkDirectHttp(client, Dispatchers.IO),
            store = store,
            clock = SteppingClock(),
            parsing = Dispatchers.Default,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        )
    }

    @Test
    fun `signing in is three requests and the cookie handed out on a redirect`() = runTest {
        cabinetClient().journal(credentials)

        val paths = cabinet.requests.map { "${it.method} ${it.url.encodedPath}" }
        assertEquals(
            listOf(
                "GET /cabinet",
                "GET /cabinet/",
                "POST /cabinet/lib/autentificationok.php",
                "GET /cabinet/",
                "POST /cabinet/project/cabinet/forms/jurnal_dnevnik.php",
            ),
            paths,
        )
        assertEquals("https://lk.sut.ru/cabinet/?first=1", cabinet.requests[1].headers["X-Original-Url"])
        assertEquals("miden=${FakeCabinet.FIRST_MIDEN}", cabinet.requests[2].headers["Cookie"])
        assertEquals("users=ivanov%40sut.ru&parole=p%26ss%3Dwo%2Brd", cabinet.requests[2].body!!.utf8())
        assertEquals("miden=${FakeCabinet.FIRST_MIDEN}", cabinet.requests[4].headers["Cookie"])
        assertEquals(FakeCabinet.FIRST_MIDEN, store.session("student"))
    }

    @Test
    fun `a session that died on the way is signed into once more and the page asked again`() = runTest {
        store.saveSession("student", "stale")

        val marks = cabinetClient().journal(credentials)

        assertEquals(listOf(LkJournalMark("2026-11-18", "Физика", "5")), marks)
        val pages = cabinet.requests.filter { it.url.encodedPath.endsWith("jurnal_dnevnik.php") }
        assertEquals(listOf("miden=stale", "miden=${FakeCabinet.FIRST_MIDEN}"), pages.map { it.headers["Cookie"] })
        assertEquals(1, cabinet.signIns)
    }

    @Test
    fun `a refused password is remembered and never sent again`() = runTest {
        cabinet.acceptsPassword = false
        val client = cabinetClient()

        val first = runCatching { client.journal(credentials) }.exceptionOrNull()
        val requestsAfterFirst = cabinet.requests.size
        val second = runCatching { client.journal(credentials) }.exceptionOrNull()

        assertEquals(LkDirectException.CredentialsRejected, first)
        assertEquals(LkDirectException.CredentialsRejected, second)
        assertTrue(store.isRejected(credentials))
        assertEquals(requestsAfterFirst, cabinet.requests.size)
    }

    @Test
    fun `checking a password in settings does not mark the stored one refused`() = runTest {
        cabinet.acceptsPassword = false

        val failure = runCatching { cabinetClient().verify(credentials) }.exceptionOrNull()

        assertEquals(LkDirectException.CredentialsRejected, failure)
        assertTrue(!store.isRejected(credentials))
    }

    @Test
    fun `screens opened together sign in once`() = runTest {
        val client = cabinetClient()

        listOf(async { client.journal(credentials) }, async { client.journal(credentials) }).awaitAll()

        assertEquals(1, cabinet.signIns)
    }

    @Test
    fun `the record book is read in windows-1251 and its form refined by the plan`() = runTest {
        val rows = cabinetClient().zachetka(credentials)

        assertEquals(1, rows.size)
        assertEquals("Высшая математика", rows.single().name)
        assertEquals("course_project", rows.single().control)
        assertEquals(listOf("Петров П.П."), rows.single().teachers)
    }

    private class FakeCabinet : Dispatcher() {
        val requests: MutableList<RecordedRequest> = Collections.synchronizedList(ArrayList())
        @Volatile var acceptsPassword = true
        @Volatile var signIns = 0
        private val live = Collections.synchronizedSet(HashSet<String>())

        override fun dispatch(request: RecordedRequest): MockResponse {
            requests += request
            val cookie = request.headers["Cookie"]?.removePrefix("miden=")
            val path = request.url.encodedPath
            return when {
                path == "/cabinet" && request.method == "GET" -> {
                    signIns++
                    MockResponse.Builder()
                        .code(302)
                        .addHeader("Set-Cookie", "miden=$FIRST_MIDEN; path=/")
                        .addHeader("Location", "http://lk.sut.ru:443/cabinet/?first=1")
                        .build()
                }
                path == "/cabinet/lib/autentificationok.php" -> {
                    if (acceptsPassword && cookie != null) live += cookie
                    page("<html>ok</html>")
                }
                path == "/cabinet/" -> page(
                    if (request.url.queryParameter("login") == "yes" && cookie !in live) LOGIN_STUB else "<html>Меню</html>",
                )
                cookie !in live -> page(LOGIN_STUB)
                path.endsWith("jurnal_dnevnik.php") -> page(JOURNAL)
                path.endsWith("zachetka.php") -> page(ZACHETKA)
                path.endsWith("uch_grafik.php") -> page(STUDY_PLAN)
                else -> MockResponse.Builder().code(404).build()
            }
        }

        private fun page(html: String) = MockResponse.Builder()
            .addHeader("Content-Type", "text/html; charset=windows-1251")
            .body(Buffer().write(html.toByteArray(LkDirectHttp.WINDOWS_1251)))
            .build()

        companion object {
            const val FIRST_MIDEN = "m1d3n"
            const val LOGIN_STUB = "<form action=\"/cabinet/lib/autentificationok.php\"></form>"
            const val JOURNAL = """<table class="smalltab"><thead><tr><th>№</th><th>Дата</th><th>Физика</th></tr></thead>
                <tbody><tr date1="2026-11-18"><td>1</td><td>18.11.2026</td><td>5</td></tr></tbody></table>"""
            const val ZACHETKA = """<table><tr><th>Курс</th>
                <tr><td>1</td><td>2</td><td>Высшая математика</td><td>144</td><td>5</td><td></td><td>Петров П.П.<br>2026-06-20</td>
                </table>"""
            const val STUDY_PLAN = """<table><tr><td>1</td><td>2</td><td>Б1.О.01</td><td>Высшая математика</td><td></td>
                <td>144</td><td>64</td><td></td><td></td><td></td><td>1</td><td></td></tr></table>"""
        }
    }
}
