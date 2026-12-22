package org.bonchhub.community.feature.cabinet.data

import org.bonchhub.community.core.lkdirect.LkAccess
import org.bonchhub.community.core.lkdirect.LkCredentials
import org.bonchhub.community.core.lkdirect.LkDirectCabinet
import org.bonchhub.community.core.lkdirect.LkDirectHttp
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.feature.feed.data.FakeTokenStore
import org.bonchhub.community.testing.InMemoryLkCredentialStore
import org.bonchhub.community.testing.SteppingClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CabinetServicesSourceTest {
    private val credentials = LkCredentials("student", "login", "secret")
    private val store = InMemoryLkCredentialStore(credentials)
    private val clock = SteppingClock()
    private val pages = ArrayList<String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val cabinet = LkDirectCabinet(
        http = LkDirectHttp(cannedClient(), Dispatchers.Unconfined),
        store = store,
        clock = clock,
        parsing = Dispatchers.Unconfined,
        scope = scope,
    )
    private val access = LkAccess(store, FakeTokenStore("student"), { cabinet }, clock, scope, available = true)
    private val api = FakeApi()
    private val source = RetrofitCabinetServicesRemoteDataSource(api, access, cabinet, clock)

    @Test
    fun `the server is asked first and the phone stays out of the cabinet`() = runTest {
        assertEquals("server", source.serviceAccess("student").login)
        assertEquals(CabinetServiceRequest("student"), api.asked)
        assertTrue(pages.isEmpty())
    }

    @Test
    fun `the phone reads the page when the server cannot reach the cabinet`() = runTest {
        store.saveSession("student", "session")
        api.failure = ApiException(statusCode = 502)

        assertEquals("demo.student", source.serviceAccess("student").login)
        assertEquals(listOf("/cabinet/project/cabinet/forms/wifi.php"), pages)
    }

    @Test
    fun `the switch in the settings puts the phone first`() = runTest {
        store.saveSession("student", "session")
        store.setPrefersPhone(true)

        assertEquals("demo.student", source.serviceAccess("student").login)
        assertNull(api.asked)
    }

    @Test
    fun `without a password on the phone the server's failure is the answer`() = runTest {
        store.clear()
        val failure = ApiException(statusCode = 502)
        api.failure = failure

        assertSame(failure, runCatching { source.serviceAccess("student") }.exceptionOrNull())
        assertTrue(pages.isEmpty())
    }

    @Test
    fun `a page the server has never read is not an empty section`() = runTest {
        store.clear()
        listOf(null, "1970-01-02T03:00:00").forEach { mark ->
            api.answer = ServiceAccessDto(isCached = true, updatedAt = mark)
            val failure = runCatching { source.serviceAccess("student") }.exceptionOrNull()
            assertTrue("$mark: $failure", failure is CabinetSectionNotReadException)
        }

        api.answer = ServiceAccessDto(isCached = false, updatedAt = "2026-11-20T14:00:00")
        assertFalse(source.serviceAccess("student").hasContent)
    }

    @Test
    fun `the phone fills in for a page the server has never read`() = runTest {
        store.saveSession("student", "session")
        api.answer = ServiceAccessDto(isCached = true)

        assertEquals("demo.student", source.serviceAccess("student").login)
    }

    @Test
    fun `the default term is left out of the request`() = runTest {
        source.electives("student", "")
        assertEquals(ElectivesRequest("student", term = null), api.askedElectives)
        source.electives("student", "205")
        assertEquals(ElectivesRequest("student", term = "205"), api.askedElectives)
    }

    @Test
    fun `the password is asked for when it is missing or refused, and never in the demo`() = runTest {
        val password = CabinetPassword(access, available = true)
        assertFalse(password.state.first().isNeeded)
        assertEquals("login", password.state.first().login)

        store.markRejected(credentials)
        assertTrue(password.state.first().isNeeded)

        store.clear()
        assertTrue(password.state.first().isNeeded)
        assertFalse(CabinetPassword(access, available = false).state.first().isNeeded)
    }

    private fun cannedClient(): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            pages += chain.request().url.encodedPath
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(ACCESS_PAGE.toByteArray(LkDirectHttp.WINDOWS_1251).toResponseBody())
                .build()
        }
        .build()

    private class FakeApi : CabinetServicesApi {
        var asked: CabinetServiceRequest? = null
        var askedElectives: ElectivesRequest? = null
        var failure: Exception? = null
        var answer = ServiceAccessDto(login = "server")

        override suspend fun electives(request: ElectivesRequest): ElectivesDto {
            askedElectives = request
            return ElectivesDto(group = "ТС-0001", isCached = false, updatedAt = "2026-11-20T14:00:00")
        }

        override suspend fun teacherSurvey(request: CabinetServiceRequest) = TeacherSurveyDto()

        override suspend fun certificates(request: CabinetServiceRequest) = CertificatesDto()

        override suspend fun serviceAccess(request: CabinetServiceRequest): ServiceAccessDto {
            asked = request
            failure?.let { throw it }
            return answer
        }
    }

    private companion object {
        const val ACCESS_PAGE = "<h2>Доступ к информационным сервисам СПбГУТ</h2><p>Ваш логин: <b>demo.student</b></p>"
    }
}
