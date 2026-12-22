package org.bonchhub.community.core.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import org.bonchhub.community.core.database.cache.CachedDocumentDao
import org.bonchhub.community.core.database.cache.CachedDocumentEntity
import org.bonchhub.community.feature.messenger.data.local.ChatEntity
import org.bonchhub.community.feature.messenger.data.local.ChatMemberEntity
import org.bonchhub.community.feature.messenger.data.local.ChatMessageEntity
import org.bonchhub.community.feature.messenger.data.local.ChatOutboxEntity
import org.bonchhub.community.feature.messenger.data.local.MessengerDao
import org.bonchhub.community.feature.messenger.data.local.MessengerSyncEntity
import org.bonchhub.community.feature.schedule.data.local.LessonEntity
import org.bonchhub.community.feature.schedule.data.local.LessonNoteDao
import org.bonchhub.community.feature.schedule.data.local.LessonNoteEntity
import org.bonchhub.community.feature.schedule.data.local.ScheduleDao
import org.bonchhub.community.feature.schedule.data.local.StudyGroupDao
import org.bonchhub.community.feature.schedule.data.local.StudyGroupEntity
import org.bonchhub.community.feature.schedule.data.local.WeekSyncEntity
import org.bonchhub.community.feature.tasks.data.local.TaskEntity
import org.bonchhub.community.feature.tasks.data.local.TaskSyncEntity
import org.bonchhub.community.feature.tasks.data.local.TasksDao
import org.bonchhub.community.feature.teacherchats.data.local.GroupFileSaveDao
import org.bonchhub.community.feature.teacherchats.data.local.GroupFileSaveEntity

@Database(
    entities = [
        LessonEntity::class,
        LessonNoteEntity::class,
        StudyGroupEntity::class,
        WeekSyncEntity::class,
        CachedDocumentEntity::class,
        ChatEntity::class,
        ChatMessageEntity::class,
        ChatOutboxEntity::class,
        MessengerSyncEntity::class,
        TaskEntity::class,
        TaskSyncEntity::class,
        GroupFileSaveEntity::class,
        ChatMemberEntity::class,
    ],
    version = 13,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11),
        AutoMigration(from = 11, to = 12),
        AutoMigration(from = 12, to = 13),
    ],
)
@TypeConverters(Converters::class)
abstract class BonchHubDatabase : RoomDatabase() {
    abstract fun scheduleDao(): ScheduleDao
    abstract fun lessonNoteDao(): LessonNoteDao
    abstract fun studyGroupDao(): StudyGroupDao
    abstract fun cachedDocumentDao(): CachedDocumentDao
    abstract fun messengerDao(): MessengerDao
    abstract fun tasksDao(): TasksDao
    abstract fun groupFileSaveDao(): GroupFileSaveDao

    companion object {
        const val NAME = "bonchhub.db"
    }
}
