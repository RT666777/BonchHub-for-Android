package org.bonchhub.community.feature.calendarsync.data

import android.accounts.Account
import android.app.Service
import android.content.AbstractThreadedSyncAdapter
import android.content.ContentProviderClient
import android.content.Intent
import android.content.SyncResult
import android.os.Bundle
import android.os.IBinder
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

@AndroidEntryPoint
class CalendarSyncAdapterService : Service() {
    @Inject
    lateinit var sync: CalendarSyncService

    private val adapter by lazy {
        object : AbstractThreadedSyncAdapter(applicationContext, true) {
            override fun onPerformSync(
                account: Account?,
                extras: Bundle?,
                authority: String?,
                provider: ContentProviderClient?,
                syncResult: SyncResult?,
            ) {
                runBlocking { sync.syncNow() }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder = adapter.syncAdapterBinder
}
