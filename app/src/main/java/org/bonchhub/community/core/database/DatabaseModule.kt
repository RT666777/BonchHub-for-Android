package org.bonchhub.community.core.database

import android.content.Context
import androidx.room.Room
import org.bonchhub.community.core.database.cache.CachedDocumentDao
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.SystemAppClock
import org.bonchhub.community.feature.schedule.data.local.LessonNoteDao
import org.bonchhub.community.feature.schedule.data.local.ScheduleDao
import org.bonchhub.community.feature.schedule.data.local.StudyGroupDao
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): BonchHubDatabase =
        Room.databaseBuilder(context, BonchHubDatabase::class.java, BonchHubDatabase.NAME)
            .build()

    @Provides
    fun provideScheduleDao(database: BonchHubDatabase): ScheduleDao = database.scheduleDao()

    @Provides
    fun provideStudyGroupDao(database: BonchHubDatabase): StudyGroupDao = database.studyGroupDao()

    @Provides
    fun provideLessonNoteDao(database: BonchHubDatabase): LessonNoteDao = database.lessonNoteDao()

    @Provides
    fun provideCachedDocumentDao(database: BonchHubDatabase): CachedDocumentDao =
        database.cachedDocumentDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ClockModule {
    @Binds
    @Singleton
    abstract fun bindAppClock(impl: SystemAppClock): AppClock
}
