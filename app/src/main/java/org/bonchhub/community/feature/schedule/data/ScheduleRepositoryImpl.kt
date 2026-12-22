package org.bonchhub.community.feature.schedule.data

import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.STUDY_DAYS_PER_WEEK
import org.bonchhub.community.feature.schedule.data.local.LessonNoteDao
import org.bonchhub.community.feature.schedule.data.local.LessonNoteEntity
import org.bonchhub.community.feature.schedule.data.local.ScheduleDao
import org.bonchhub.community.feature.schedule.data.local.StudyGroupDao
import org.bonchhub.community.feature.schedule.data.remote.ScheduleRemoteDataSource
import org.bonchhub.community.feature.schedule.domain.AssessmentForms
import org.bonchhub.community.feature.schedule.domain.ScheduleRepository
import org.bonchhub.community.feature.schedule.domain.withGradedCredit
import org.bonchhub.community.feature.schedule.domain.withGradedCredits
import org.bonchhub.community.feature.schedule.domain.mergeSubgroupDuplicates
import org.bonchhub.community.feature.schedule.domain.slotKey
import org.bonchhub.community.feature.schedule.domain.model.Faculty
import org.bonchhub.community.feature.schedule.domain.model.Lesson
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ScheduleRepositoryImpl @Inject constructor(
    private val scheduleDao: ScheduleDao,
    private val lessonNoteDao: LessonNoteDao,
    private val studyGroupDao: StudyGroupDao,
    private val remoteDataSource: ScheduleRemoteDataSource,
    private val clock: AppClock,
    private val assessmentForms: AssessmentForms,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ScheduleRepository {
    override fun observeLessons(
        groupId: String,
        from: LocalDate,
        to: LocalDate,
    ): Flow<List<Lesson>> = scheduleDao.observeLessons(groupId, from, to)
        .map { entities -> entities.map { it.toDomain() }.mergeSubgroupDuplicates() }
        .withPlannedCredits(groupId)
        .flowOn(ioDispatcher)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun Flow<List<Lesson>>.withPlannedCredits(groupId: String): Flow<List<Lesson>> =
        flatMapLatest { lessons ->
            if (lessons.none { it.type == LessonType.CREDIT }) {
                flowOf(lessons)
            } else {
                assessmentForms.gradedCredits(groupId).map { lessons.withGradedCredits(it) }
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeLesson(lessonId: String): Flow<Lesson?> = scheduleDao.observeLesson(lessonId)
        .distinctUntilChanged()
        .flatMapLatest { entity ->
            if (entity == null) return@flatMapLatest flowOf(null)
            val slot = entity.toDomain().slotKey()
            scheduleDao.observeLessons(entity.groupId, entity.date, entity.date)
                .map { day ->
                    day.map { it.toDomain() }
                        .mergeSubgroupDuplicates()
                        .firstOrNull { it.slotKey() == slot }
                }
                .flatMapLatest { lesson ->
                    if (lesson?.type != LessonType.CREDIT) {
                        flowOf(lesson)
                    } else {
                        assessmentForms.gradedCredits(entity.groupId).map { lesson.withGradedCredit(it) }
                    }
                }
        }
        .flowOn(ioDispatcher)

    override fun observeNote(lessonId: String): Flow<String?> = lessonNoteDao.observe(lessonId)
        .map { it?.text?.takeIf(String::isNotEmpty) }
        .flowOn(ioDispatcher)

    override suspend fun saveNote(lessonId: String, text: String) {
        withContext(ioDispatcher) {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) {
                lessonNoteDao.delete(lessonId)
            } else {
                lessonNoteDao.upsert(
                    LessonNoteEntity(
                        lessonId = lessonId,
                        text = trimmed,
                        updatedAt = clock.instant(),
                    ),
                )
            }
        }
    }

    override fun observeNotes(): Flow<Map<String, String>> = lessonNoteDao.observeAll()
        .map { notes -> notes.associate { it.lessonId to it.text } }
        .distinctUntilChanged()
        .flowOn(ioDispatcher)

    override fun observeNotedLessons(
        groupId: String,
        from: LocalDate,
        to: LocalDate,
    ): Flow<Set<String>> = lessonNoteDao.observeNotedLessons(groupId, from, to)
        .map { it.toSet() }
        .distinctUntilChanged()
        .flowOn(ioDispatcher)

    override fun observeWeekFreshness(groupId: String): Flow<Map<LocalDate, Instant>> =
        scheduleDao.observeSyncedWeeks(groupId)
            .map { rows -> rows.associate { it.weekStart to it.fetchedAt } }
            .flowOn(ioDispatcher)

    override suspend fun refreshWeek(groupId: String, weekStart: LocalDate) {
        withContext(ioDispatcher) {
            val days = remoteDataSource.fetchWeek(groupId, weekStart)
            scheduleDao.replaceWeek(
                groupId = groupId,
                from = weekStart,
                to = weekStart.plusDays((STUDY_DAYS_PER_WEEK - 1).toLong()),
                lessons = days.flatMap { it.toEntities(groupId) },
                fetchedAt = clock.instant(),
            )
        }
    }

    override fun observeFaculties(): Flow<List<Faculty>> = studyGroupDao.observeGroups()
        .map { it.toFaculties() }
        .flowOn(ioDispatcher)

    override suspend fun refreshFaculties() {
        withContext(ioDispatcher) {
            studyGroupDao.replaceAll(remoteDataSource.fetchFaculties().toEntities())
        }
    }
}
