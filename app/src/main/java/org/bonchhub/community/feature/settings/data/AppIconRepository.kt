package org.bonchhub.community.feature.settings.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import org.bonchhub.community.MainActivity
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.feature.settings.domain.AppIcon
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppIconRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dataStore: DataStore<Preferences>,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    val selected: Flow<AppIcon> = dataStore.data
        .map { preferences ->
            val stored = preferences[APP_ICON]
            AppIcon.entries.firstOrNull { it.name == stored } ?: AppIcon.Default
        }
        .distinctUntilChanged()

    suspend fun select(icon: AppIcon) {
        dataStore.edit { it[APP_ICON] = icon.name }
        apply(icon)
    }

    suspend fun reconcile() {
        val stored = dataStore.data.first()[APP_ICON]
        val chosen = AppIcon.entries.firstOrNull { it.name == stored } ?: return
        apply(chosen)
    }

    private suspend fun apply(icon: AppIcon) = withContext(io) {
        if (enabledAlias() == icon) return@withContext

        setEnabled(icon, enabled = true)
        AppIcon.entries.filter { it != icon }.forEach { setEnabled(it, enabled = false) }
    }

    private fun enabledAlias(): AppIcon? =
        AppIcon.entries.firstOrNull { icon ->
            when (context.packageManager.getComponentEnabledSetting(componentOf(icon))) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon.shipsEnabled
                else -> false
            }
        }

    private fun setEnabled(icon: AppIcon, enabled: Boolean) {
        context.packageManager.setComponentEnabledSetting(
            componentOf(icon),
            if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            },
            PackageManager.DONT_KILL_APP,
        )
    }

    private fun componentOf(icon: AppIcon): ComponentName =
        ComponentName(context, ManifestPackage + icon.alias)

    private companion object {
        val APP_ICON = stringPreferencesKey("app_icon")

        val ManifestPackage: String = MainActivity::class.java.name.substringBeforeLast('.')
    }
}
