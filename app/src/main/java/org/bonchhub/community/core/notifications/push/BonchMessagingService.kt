package org.bonchhub.community.core.notifications.push

import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.notifications.BonchNotifier
import org.bonchhub.community.core.notifications.NotificationPreferencesRepository
import org.bonchhub.community.core.notifications.PushMessage
import org.bonchhub.community.feature.notificationfeed.data.NotificationBellSource
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

@AndroidEntryPoint
class BonchMessagingService : FirebaseMessagingService() {
    @Inject
    lateinit var notifier: BonchNotifier

    @Inject
    lateinit var preferences: NotificationPreferencesRepository

    @Inject
    lateinit var registrar: PushTokenRegistrar

    @Inject
    lateinit var bell: NotificationBellSource

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        val message = PushMessage.from(
            data = remoteMessage.data,
            collapseKey = remoteMessage.collapseKey,
        ) ?: return

        runBlocking(ioDispatcher) {
            notifier.show(message, preferences.current())
        }
        bell.onPushReceived(message.type)
    }

    override fun onNewToken(token: String) {
        registrar.onTokenRotated(token)
    }
}
