package org.bonchhub.community.feature.widgets.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import org.bonchhub.community.feature.widgets.domain.WidgetBackground
import org.bonchhub.community.feature.widgets.domain.WidgetConfig
import org.bonchhub.community.feature.widgets.domain.WidgetTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WidgetPreferencesRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val store = PreferenceDataStoreFactory.create(
        scope = scope,
        produceFile = { File(folder.root, "widgets.preferences_pb") },
    )
    private val repository = WidgetPreferencesRepository(store)

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `a widget nobody configured is drawn as designed`() = runTest {
        assertEquals(WidgetConfig(), repository.currentConfig(7))
    }

    @Test
    fun `the background every widget shared before 1_0_16 carries over until a widget picks its own`() = runTest {
        store.edit { it[stringPreferencesKey("widget_background")] = WidgetBackground.TRANSLUCENT.name }

        assertEquals(WidgetBackground.TRANSLUCENT, repository.currentConfig(7).background)

        repository.updateConfig(7) { it.copy(background = WidgetBackground.SOLID) }
        assertEquals(WidgetBackground.SOLID, repository.currentConfig(7).background)
        assertEquals(WidgetBackground.TRANSLUCENT, repository.currentConfig(8).background)
    }

    @Test
    fun `configuring one widget leaves the others as they were`() = runTest {
        repository.updateConfig(7) { it.copy(showTeacher = false, theme = WidgetTheme.DARK) }
        repository.updateConfig(8) { it.copy(compactRows = true) }

        assertEquals(WidgetConfig(showTeacher = false, theme = WidgetTheme.DARK), repository.currentConfig(7))
        assertEquals(WidgetConfig(compactRows = true), repository.currentConfig(8))
    }

    @Test
    fun `a removed widget leaves nothing behind in the shared file`() = runTest {
        repository.updateConfig(7) { it.copy(showEnded = false) }
        repository.updateConfig(8) { it.copy(showCountdown = false) }

        repository.forget(intArrayOf(7))

        assertTrue(store.data.first().asMap().keys.none { it.name.startsWith("widget_7_") })
        assertEquals(WidgetConfig(showCountdown = false), repository.currentConfig(8))
    }

    @Test
    fun `a restore carries each configuration to the widget's new id`() = runTest {
        repository.updateConfig(3) { it.copy(background = WidgetBackground.TRANSPARENT) }
        repository.updateConfig(4) { it.copy(showAttendance = false) }

        repository.move(oldIds = intArrayOf(3, 4), newIds = intArrayOf(41, 42))

        assertEquals(WidgetConfig(background = WidgetBackground.TRANSPARENT), repository.currentConfig(41))
        assertEquals(WidgetConfig(showAttendance = false), repository.currentConfig(42))
        assertEquals(WidgetConfig(), repository.currentConfig(3))
    }

    @Test
    fun `a stored name this build does not know reads as the default`() {
        val preferences = mutablePreferencesOf(
            stringPreferencesKey("widget_5_theme") to "SEPIA",
            stringPreferencesKey("widget_5_background") to "BLURRED",
        )

        assertEquals(WidgetConfig(), widgetConfigOf(preferences, 5))
    }
}
