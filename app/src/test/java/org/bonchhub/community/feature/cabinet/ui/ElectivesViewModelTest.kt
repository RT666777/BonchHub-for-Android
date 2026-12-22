package org.bonchhub.community.feature.cabinet.ui

import org.bonchhub.community.core.account.AccountRemoteDataSource
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.feature.cabinet.data.CabinetServicesRemoteDataSource
import org.bonchhub.community.feature.cabinet.data.CabinetServicesRepository
import org.bonchhub.community.feature.cabinet.data.CertificatesDto
import org.bonchhub.community.feature.cabinet.data.ElectiveTermDto
import org.bonchhub.community.feature.cabinet.data.ElectivesDto
import org.bonchhub.community.feature.cabinet.data.ServiceAccessDto
import org.bonchhub.community.feature.cabinet.data.TeacherSurveyDto
import org.bonchhub.community.feature.cabinet.domain.ElectivesStatus
import org.bonchhub.community.feature.feed.data.FakeTokenStore
import org.bonchhub.community.feature.feed.data.InMemoryPreferences
import org.bonchhub.community.testing.FakeCachedDocumentDao
import org.bonchhub.community.testing.SteppingClock
import org.bonchhub.community.testing.serverOnlyLkAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.lang.reflect.Proxy
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ElectivesViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = SteppingClock(Instant.parse("2026-12-15T17:00:00Z"))
    private val remote = FakeRemote()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the cabinet's own term is loaded first, a chosen one by its value`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        assertEquals(listOf(""), remote.asked)
        assertEquals("term-1", viewModel.selectedTerm())

        viewModel.onTermSelected("term-2")
        runCurrent()

        assertEquals(listOf("", "term-2"), remote.asked)
        assertEquals("term-2", viewModel.selectedTerm())
        assertFalse(viewModel.isDefaultTerm.value)
    }

    @Test
    fun `a term that does not load leaves a way back`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        remote.failure = IOException("offline")

        viewModel.onTermSelected("term-2")
        runCurrent()
        assertNull(viewModel.uiState.value.content)
        assertEquals(LoadError.NETWORK, viewModel.uiState.value.status.error)

        viewModel.onDefaultTermSelected()
        runCurrent()
        assertEquals("term-1", viewModel.selectedTerm())
        assertFalse(viewModel.uiState.value.status.hasFailed)
        assertTrue(viewModel.isDefaultTerm.value)
    }

    @Test
    fun `a failed refresh keeps what was loaded and says so`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        remote.failure = IOException("offline")

        viewModel.onRefresh()
        runCurrent()

        assertEquals("term-1", viewModel.selectedTerm())
        assertTrue(viewModel.uiState.value.status.hasFailed)
    }

    @Test
    fun `the status follows the clock, not the moment of loading`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val electives = checkNotNull(viewModel.uiState.value.content)
        assertEquals(ElectivesStatus.OPEN, viewModel.statusOf(electives))

        clock.now = Instant.parse("2026-12-26T09:00:00Z")
        assertEquals(ElectivesStatus.CLOSED, viewModel.statusOf(electives))
    }

    private fun ElectivesViewModel.selectedTerm(): String? =
        uiState.value.content?.terms?.firstOrNull { it.isSelected }?.value

    private fun TestScope.createViewModel(): ElectivesViewModel {
        val tokens = FakeTokenStore("student")
        val viewModel = ElectivesViewModel(
            accounts = AccountRepository(tokens, InMemoryPreferences(), unusedAccounts(), serverOnlyLkAccess(tokens)),
            repository = CabinetServicesRepository(remote, DocumentCache(FakeCachedDocumentDao(), clock, dispatcher)),
            clock = clock,
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        backgroundScope.launch { viewModel.isDefaultTerm.collect {} }
        runCurrent()
        return viewModel
    }

    private fun unusedAccounts(): AccountRemoteDataSource = Proxy.newProxyInstance(
        AccountRemoteDataSource::class.java.classLoader,
        arrayOf(AccountRemoteDataSource::class.java),
    ) { _, method, _ -> throw AssertionError("unexpected call of ${method.name}") } as AccountRemoteDataSource

    private class FakeRemote : CabinetServicesRemoteDataSource {
        val asked = ArrayList<String>()
        var failure: Exception? = null

        override suspend fun electives(userId: String, term: String): ElectivesDto {
            asked += term
            failure?.let { throw it }
            val chosen = term.ifEmpty { "term-1" }
            return ElectivesDto(
                terms = listOf("term-1", "term-2").map { ElectiveTermDto(it, it, isSelected = it == chosen) },
                status = "open",
                endsAt = "2026-12-25T23:59:00",
            )
        }

        override suspend fun teacherSurvey(userId: String) = TeacherSurveyDto()

        override suspend fun certificates(userId: String) = CertificatesDto()

        override suspend fun serviceAccess(userId: String) = ServiceAccessDto()
    }
}
