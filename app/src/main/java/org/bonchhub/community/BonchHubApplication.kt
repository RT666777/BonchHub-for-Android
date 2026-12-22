package org.bonchhub.community

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.mock.DemoFirstLaunch
import org.bonchhub.community.core.notifications.BonchNotificationChannel
import org.bonchhub.community.core.notifications.push.FirebaseInitializer
import org.bonchhub.community.feature.cabinet.data.CabinetWatcher
import org.bonchhub.community.feature.messenger.data.MessengerConnectionManager
import org.bonchhub.community.feature.settings.data.AppIconRepository
import org.bonchhub.community.feature.tasks.data.TasksSyncManager
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

@HiltAndroidApp
class BonchHubApplication : Application(), SingletonImageLoader.Factory {
    @Inject
    lateinit var imageLoader: Lazy<ImageLoader>

    @Inject
    lateinit var demoFirstLaunch: Lazy<DemoFirstLaunch>

    @Inject
    lateinit var messengerConnection: MessengerConnectionManager

    @Inject
    lateinit var tasksSync: TasksSyncManager

    @Inject
    lateinit var groupBoardSync: org.bonchhub.community.feature.groupboard.data.GroupBoardSyncManager

    @Inject
    lateinit var socialStore: org.bonchhub.community.feature.social.data.SocialStore

    @Inject
    lateinit var preferencesSync: org.bonchhub.community.core.preferences.AccountPreferencesSync

    @Inject
    lateinit var appIcons: Lazy<AppIconRepository>

    @Inject
    lateinit var calendarSync: org.bonchhub.community.feature.calendarsync.data.CalendarSyncService

    @Inject
    lateinit var cabinetWatcher: Lazy<CabinetWatcher>

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.USE_MOCK_DATA) runBlocking { demoFirstLaunch.get().prepare() }
        BonchNotificationChannel.registerAll(this)
        FirebaseInitializer.initialize(this)
        messengerConnection.start()
        tasksSync.start()
        groupBoardSync.start()
        socialStore.start()
        preferencesSync.start()
        calendarSync.start()
        cabinetWatcher.get().start()
        applicationScope.launch { appIcons.get().reconcile() }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = imageLoader.get()
}
