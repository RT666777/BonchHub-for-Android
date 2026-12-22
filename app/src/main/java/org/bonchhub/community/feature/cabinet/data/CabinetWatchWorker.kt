package org.bonchhub.community.feature.cabinet.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.R
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.lkdirect.LkDirectException
import org.bonchhub.community.core.notifications.BonchNotifier
import org.bonchhub.community.core.notifications.NotificationPreferences
import org.bonchhub.community.core.notifications.NotificationPreferencesRepository
import org.bonchhub.community.core.notifications.PushLinks
import org.bonchhub.community.core.notifications.PushMessage
import org.bonchhub.community.core.notifications.PushType
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.cabinet.domain.CabinetWatch
import org.bonchhub.community.feature.cabinet.domain.ElectivesPhase
import org.bonchhub.community.feature.cabinet.domain.phase
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CabinetWatcher @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: CabinetServicesRepository,
    private val accounts: AccountRepository,
    private val preferences: NotificationPreferencesRepository,
    private val notifier: BonchNotifier,
    private val dataStore: DataStore<Preferences>,
    private val clock: AppClock,
) {
    fun start() {
        if (BuildConfig.USE_MOCK_DATA) return
        val request = PeriodicWorkRequestBuilder<CabinetWatchWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
            .setInitialDelay(FIRST_CHECK_MINUTES, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    suspend fun check(): Boolean {
        val userId = accounts.account.first()?.userId
        if (userId == null) {
            notifier.cancel(ELECTIVES_TAG)
            notifier.cancel(SURVEY_TAG)
            return true
        }
        if (!notifier.isPermitted) return true
        val settings = preferences.current()
        val electives = !PushType.ELECTIVES.isAllowedBy(settings) || reached { checkElectives(userId, settings) }
        val survey = !PushType.TEACHER_SURVEY.isAllowedBy(settings) || reached { checkSurvey(userId, settings) }
        return electives && survey
    }

    private suspend fun isCurrent(userId: String): Boolean = accounts.account.first()?.userId == userId

    private suspend fun checkElectives(userId: String, settings: NotificationPreferences) {
        val section = repository.electives("")
        section.refresh(userId)
        val electives = section.peek(userId) ?: return
        val key = stringPreferencesKey("cabinet_watch_electives:$userId")
        val phase = electives.phase(clock.now())
        if (phase == ElectivesPhase.CLOSED) dataStore.edit { it.remove(key) }
        if (phase != ElectivesPhase.OPEN) return
        val mark = CabinetWatch.electivesMark(electives)
        if (dataStore.data.first()[key] == mark || !isCurrent(userId)) return
        notifier.show(
            PushMessage(
                type = PushType.ELECTIVES,
                title = context.getString(R.string.electives_push_title),
                body = electives.notice.ifEmpty { context.getString(R.string.electives_push_body) },
                collapseKey = ELECTIVES_TAG,
                links = listOf(PushLinks.MENU_ELECTIVES),
            ),
            settings,
        )
        dataStore.edit { it[key] = mark }
    }

    private suspend fun checkSurvey(userId: String, settings: NotificationPreferences) {
        repository.survey.refresh(userId)
        val survey = repository.survey.peek(userId) ?: return
        val key = stringSetPreferencesKey("cabinet_watch_survey:$userId")
        val fresh = CabinetWatch.newSurveys(survey, dataStore.data.first()[key].orEmpty())
        if (fresh.isEmpty() || !isCurrent(userId)) return
        notifier.show(
            PushMessage(
                type = PushType.TEACHER_SURVEY,
                title = context.getString(R.string.teacher_survey_push_title),
                body = context.resources.getQuantityString(R.plurals.teacher_survey_push_body, fresh.size, fresh.size),
                collapseKey = SURVEY_TAG,
                links = listOf(PushLinks.MENU_TEACHER_SURVEY),
            ),
            settings,
        )
        dataStore.edit { stored -> stored[key] = stored[key].orEmpty() + fresh.map(CabinetWatch::surveyMark) }
    }

    private inline fun reached(block: () -> Unit): Boolean = try {
        block()
        true
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (failure: Exception) {
        failure != LkDirectException.Offline && failure !is LkDirectException.Unreachable
    }

    private companion object {
        const val WORK_NAME = "cabinet-watch"
        const val ELECTIVES_TAG = "electives"
        const val SURVEY_TAG = "teacher-survey"
        const val INTERVAL_HOURS = 6L
        const val FIRST_CHECK_MINUTES = 15L
    }
}

private const val MAX_RETRIES = 3

class CabinetWatchWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun watcher(): CabinetWatcher
    }

    override suspend fun doWork(): Result {
        EntryPointAccessors.fromApplication(applicationContext, Dependencies::class.java).watcher()
            .check()
            .let { reached -> return if (reached || runAttemptCount >= MAX_RETRIES) Result.success() else Result.retry() }
    }
}
