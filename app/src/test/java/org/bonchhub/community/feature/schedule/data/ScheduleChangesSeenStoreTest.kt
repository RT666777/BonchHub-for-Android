package org.bonchhub.community.feature.schedule.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ScheduleChangesSeenStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var store: ScheduleChangesSeenStore

    private val noon = Instant.parse("2026-03-01T12:00:00Z")

    @Before
    fun setUp() {
        scope = CoroutineScope(UnconfinedTestDispatcher())
        dataStore = PreferenceDataStoreFactory.create(scope = scope) {
            folder.newFile("schedule_changes.preferences_pb")
        }
        store = ScheduleChangesSeenStore(dataStore)
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `a group that has never been looked at has no watermark at all`() = runTest {
        assertNull(store.lastSeen("101").first())
    }

    @Test
    fun `the watermark never moves backwards`() = runTest {
        store.markSeen("101", noon)
        store.markSeen("101", noon.minusSeconds(3600))

        assertEquals(noon, store.lastSeen("101").first())
    }

    @Test
    fun `a baseline is only set when there is none`() = runTest {
        store.markSeen("101", noon)
        store.markSeenIfUnset("101", noon.plusSeconds(86_400))

        assertEquals(noon, store.lastSeen("101").first())
    }

    @Test
    fun `a baseline is set for a group that has none`() = runTest {
        store.markSeenIfUnset("101", noon)

        assertEquals(noon, store.lastSeen("101").first())
    }

    @Test
    fun `two groups are marked apart`() = runTest {
        store.markSeen("101", noon)

        assertEquals(noon, store.lastSeen("101").first())
        assertNull(store.lastSeen("202").first())
    }
}
