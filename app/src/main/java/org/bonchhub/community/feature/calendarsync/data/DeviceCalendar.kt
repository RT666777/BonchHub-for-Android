package org.bonchhub.community.feature.calendarsync.data

import android.Manifest
import android.accounts.Account
import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import androidx.core.content.ContextCompat
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.calendarsync.domain.CalendarChanges
import org.bonchhub.community.feature.calendarsync.domain.CalendarEventDraft
import org.bonchhub.community.feature.calendarsync.domain.ExistingCalendarEvent
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

data class DeviceCalendarInfo(
    val id: Long,
    val displayName: String,
    val color: Int,
)

@Singleton
class DeviceCalendar @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val resolver get() = context.contentResolver

    fun ensureAccount() {
        val manager = AccountManager.get(context)
        val account = Account(ACCOUNT_NAME, ACCOUNT_TYPE)
        if (manager.getAccountsByType(ACCOUNT_TYPE).none { it.name == ACCOUNT_NAME }) {
            manager.addAccountExplicitly(account, null, null)
        }
        manager.setAccountVisibility(account, AccountManager.PACKAGE_NAME_KEY_LEGACY_VISIBLE, AccountManager.VISIBILITY_VISIBLE)
        ContentResolver.setIsSyncable(account, CalendarContract.AUTHORITY, 1)
        ContentResolver.setSyncAutomatically(account, CalendarContract.AUTHORITY, false)
    }

    fun hasGoogleCalendar(): Boolean =
        context.packageManager.getLaunchIntentForPackage(GOOGLE_CALENDAR_PACKAGE) != null

    fun hasPermission(): Boolean = CALENDAR_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun calendar(id: Long): DeviceCalendarInfo? = queryCalendars(
        selection = "${Calendars._ID} = ? AND ${Calendars.ACCOUNT_NAME} = ? AND ${Calendars.ACCOUNT_TYPE} = ?",
        args = arrayOf(id.toString(), ACCOUNT_NAME, ACCOUNT_TYPE),
    ).firstOrNull()

    fun findOwn(): DeviceCalendarInfo? = queryCalendars(
        selection = "${Calendars.NAME} = ? AND ${Calendars.ACCOUNT_NAME} = ? AND ${Calendars.ACCOUNT_TYPE} = ?",
        args = arrayOf(CALENDAR_NAME, ACCOUNT_NAME, ACCOUNT_TYPE),
    ).firstOrNull()

    fun create(displayName: String, color: Int): Long? {
        ensureAccount()
        val values = ContentValues().apply {
            put(Calendars.ACCOUNT_NAME, ACCOUNT_NAME)
            put(Calendars.ACCOUNT_TYPE, ACCOUNT_TYPE)
            put(Calendars.NAME, CALENDAR_NAME)
            put(Calendars.CALENDAR_DISPLAY_NAME, displayName)
            put(Calendars.CALENDAR_COLOR, color)
            put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_READ)
            put(Calendars.OWNER_ACCOUNT, ACCOUNT_NAME)
            put(Calendars.VISIBLE, 1)
            put(Calendars.SYNC_EVENTS, 1)
            put(Calendars.CALENDAR_TIME_ZONE, UniversityZone.id)
            put(Calendars.ALLOWED_REMINDERS, Reminders.METHOD_ALERT.toString())
            put(Calendars.ALLOWED_AVAILABILITY, Events.AVAILABILITY_BUSY.toString())
        }
        return resolver.insert(Calendars.CONTENT_URI.asSyncAdapter(), values)?.lastPathSegment?.toLongOrNull()
    }

    fun rename(id: Long, displayName: String) {
        val values = ContentValues().apply { put(Calendars.CALENDAR_DISPLAY_NAME, displayName) }
        resolver.update(Calendars.CONTENT_URI.asSyncAdapter(), values, "${Calendars._ID} = ?", arrayOf(id.toString()))
    }

    fun removeAccount() {
        AccountManager.get(context).removeAccountExplicitly(Account(ACCOUNT_NAME, ACCOUNT_TYPE))
    }

    fun delete(id: Long) {
        resolver.delete(Calendars.CONTENT_URI.asSyncAdapter(), "${Calendars._ID} = ?", arrayOf(id.toString()))
    }

    fun events(calendarId: Long, from: Instant, to: Instant): List<ExistingCalendarEvent> {
        val projection = arrayOf(Events._ID, Events.DTSTART, Events.ALL_DAY, Events.SYNC_DATA1)
        val selection = "${Events.CALENDAR_ID} = ? AND ${Events.DTSTART} >= ? AND ${Events.DTSTART} < ? AND ${Events.DELETED} = 0"
        val args = arrayOf(calendarId.toString(), from.toEpochMilli().toString(), to.toEpochMilli().toString())
        return resolver.query(Events.CONTENT_URI.asSyncAdapter(), projection, selection, args, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val start = Instant.ofEpochMilli(cursor.getLong(1))
                    val allDay = cursor.getInt(2) == 1
                    add(
                        ExistingCalendarEvent(
                            id = cursor.getLong(0),
                            date = start.atZone(if (allDay) ZoneOffset.UTC else UniversityZone).toLocalDate(),
                            fingerprint = cursor.getString(3),
                        ),
                    )
                }
            }
        }.orEmpty()
    }

    fun apply(calendarId: Long, changes: CalendarChanges) {
        changes.deletions.chunked(DELETE_CHUNK).forEach { ids ->
            val operation = ContentProviderOperation.newDelete(Events.CONTENT_URI.asSyncAdapter())
                .withSelection("${Events._ID} IN (${ids.joinToString(",")})", null)
                .build()
            resolver.applyBatch(CalendarContract.AUTHORITY, arrayListOf(operation))
        }
        changes.insertions.chunked(INSERT_CHUNK).forEach { drafts ->
            val operations = ArrayList<ContentProviderOperation>(drafts.size * 2)
            drafts.forEach { draft ->
                val eventIndex = operations.size
                operations += ContentProviderOperation.newInsert(Events.CONTENT_URI.asSyncAdapter())
                    .withValues(draft.toValues(calendarId))
                    .build()
                draft.reminderMinutes?.let { minutes ->
                    operations += ContentProviderOperation.newInsert(Reminders.CONTENT_URI.asSyncAdapter())
                        .withValueBackReference(Reminders.EVENT_ID, eventIndex)
                        .withValue(Reminders.MINUTES, minutes)
                        .withValue(Reminders.METHOD, Reminders.METHOD_ALERT)
                        .build()
                }
            }
            resolver.applyBatch(CalendarContract.AUTHORITY, operations)
        }
    }

    private fun CalendarEventDraft.toValues(calendarId: Long) = ContentValues().apply {
        put(Events.CALENDAR_ID, calendarId)
        put(Events.TITLE, title)
        put(Events.EVENT_LOCATION, location)
        put(Events.DESCRIPTION, description)
        if (start != null && end != null) {
            put(Events.DTSTART, start.atZone(UniversityZone).toInstant().toEpochMilli())
            put(Events.DTEND, end.atZone(UniversityZone).toInstant().toEpochMilli())
            put(Events.EVENT_TIMEZONE, UniversityZone.id)
            put(Events.ALL_DAY, 0)
        } else {
            put(Events.DTSTART, date.utcMidnight())
            put(Events.DTEND, date.plusDays(1).utcMidnight())
            put(Events.EVENT_TIMEZONE, "UTC")
            put(Events.ALL_DAY, 1)
        }
        put(Events.AVAILABILITY, Events.AVAILABILITY_BUSY)
        put(Events.HAS_ALARM, if (reminderMinutes != null) 1 else 0)
        put(Events.EVENT_COLOR, color)
        put(Events.GUESTS_CAN_MODIFY, 0)
        put(Events.CUSTOM_APP_PACKAGE, context.packageName)
        put(Events.CUSTOM_APP_URI, link)
        put(Events.SYNC_DATA1, fingerprint)
    }

    private fun queryCalendars(selection: String, args: Array<String>): List<DeviceCalendarInfo> {
        val projection = arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.CALENDAR_COLOR)
        return resolver.query(Calendars.CONTENT_URI, projection, selection, args, null)?.use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.toInfo()) }
        }.orEmpty()
    }

    private fun Cursor.toInfo() = DeviceCalendarInfo(
        id = getLong(0),
        displayName = getString(1).orEmpty(),
        color = getInt(2),
    )

    private fun Uri.asSyncAdapter(): Uri = buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(Calendars.ACCOUNT_NAME, ACCOUNT_NAME)
        .appendQueryParameter(Calendars.ACCOUNT_TYPE, ACCOUNT_TYPE)
        .build()

    private fun LocalDate.utcMidnight(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    companion object {
        val CALENDAR_PERMISSIONS = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

        private const val GOOGLE_CALENDAR_PACKAGE = "com.google.android.calendar"

        private const val ACCOUNT_TYPE = BuildConfig.CALENDAR_ACCOUNT_TYPE

        private val ACCOUNT_NAME = if (BuildConfig.USE_MOCK_DATA) "Bonch Hub Demo" else "Bonch Hub"

        private const val CALENDAR_NAME = "${BuildConfig.APPLICATION_ID}.lessons"

        private const val DELETE_CHUNK = 200

        private const val INSERT_CHUNK = 100
    }
}
