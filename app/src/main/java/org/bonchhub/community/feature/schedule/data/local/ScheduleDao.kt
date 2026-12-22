package org.bonchhub.community.feature.schedule.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

@Dao
interface ScheduleDao {
    @Query(
        """
        SELECT * FROM lessons
        WHERE groupId = :groupId AND date BETWEEN :from AND :to
        ORDER BY date, startTime IS NULL, startTime, CAST(pairNumber AS INTEGER)
        """,
    )
    fun observeLessons(groupId: String, from: LocalDate, to: LocalDate): Flow<List<LessonEntity>>

    @Query("SELECT * FROM lessons WHERE id = :id")
    fun observeLesson(id: String): Flow<LessonEntity?>

    @Query("SELECT * FROM week_sync WHERE groupId = :groupId")
    fun observeSyncedWeeks(groupId: String): Flow<List<WeekSyncEntity>>

    @Transaction
    suspend fun replaceWeek(
        groupId: String,
        from: LocalDate,
        to: LocalDate,
        lessons: List<LessonEntity>,
        fetchedAt: Instant,
    ) {
        deleteWeek(groupId, from, to)
        upsertLessons(lessons)
        upsertWeekSync(WeekSyncEntity(groupId = groupId, weekStart = from, fetchedAt = fetchedAt))
    }

    @Query("DELETE FROM lessons WHERE groupId = :groupId AND date BETWEEN :from AND :to")
    suspend fun deleteWeek(groupId: String, from: LocalDate, to: LocalDate)

    @Upsert
    suspend fun upsertLessons(lessons: List<LessonEntity>)

    @Upsert
    suspend fun upsertWeekSync(sync: WeekSyncEntity)
}

@Dao
interface LessonNoteDao {
    @Query("SELECT * FROM lesson_notes WHERE lessonId = :lessonId")
    fun observe(lessonId: String): Flow<LessonNoteEntity?>

    @Query(
        """
        SELECT n.lessonId FROM lesson_notes n
        JOIN lessons l ON l.id = n.lessonId
        WHERE l.groupId = :groupId AND l.date BETWEEN :from AND :to AND n.text != ''
        """,
    )
    fun observeNotedLessons(groupId: String, from: LocalDate, to: LocalDate): Flow<List<String>>

    @Query("SELECT * FROM lesson_notes WHERE text != ''")
    fun observeAll(): Flow<List<LessonNoteEntity>>

    @Upsert
    suspend fun upsert(note: LessonNoteEntity)

    @Query("DELETE FROM lesson_notes WHERE lessonId = :lessonId")
    suspend fun delete(lessonId: String)
}

@Dao
interface StudyGroupDao {
    @Query("SELECT * FROM study_groups ORDER BY sortIndex")
    fun observeGroups(): Flow<List<StudyGroupEntity>>

    @Transaction
    suspend fun replaceAll(groups: List<StudyGroupEntity>) {
        deleteAll()
        upsertGroups(groups)
    }

    @Query("DELETE FROM study_groups")
    suspend fun deleteAll()

    @Upsert
    suspend fun upsertGroups(groups: List<StudyGroupEntity>)
}
