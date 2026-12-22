package org.bonchhub.community.feature.teachers.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.mock.MockGroup
import org.bonchhub.community.core.mock.MockSubject
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.seededRandom
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.parseLessonTime
import org.bonchhub.community.feature.schedule.domain.model.LessonType
import org.bonchhub.community.feature.teachers.domain.GroupTeacherLink
import org.bonchhub.community.feature.teachers.domain.OwnReviewSnapshot
import org.bonchhub.community.feature.teachers.domain.ReviewContent
import org.bonchhub.community.feature.teachers.domain.ReviewRefusal
import org.bonchhub.community.feature.teachers.domain.ReviewRefusedException
import org.bonchhub.community.feature.teachers.domain.TeacherAiSummary
import org.bonchhub.community.feature.teachers.domain.TeacherLesson
import org.bonchhub.community.feature.teachers.domain.TeacherLessonGroup
import org.bonchhub.community.feature.teachers.domain.TeacherProfile
import org.bonchhub.community.feature.teachers.domain.TeacherReview
import org.bonchhub.community.feature.teachers.domain.mergeGroupDuplicates
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

private val DIRECTORY_FRESHNESS = 12.hours
private val DETAILS_FRESHNESS = 1.hours
private val GROUP_FRESHNESS = 6.hours
private val OWN_REVIEW_FRESHNESS = 5.minutes

@Serializable
data class TeacherDirectoryDto(val teachers: List<TeacherSummaryDto> = emptyList())

@Serializable
data class TeacherSummaryDto(
    val id: Int,
    @SerialName("full_name") val fullName: String,
    val department: String = "",
    val photo: String? = null,
    val subjects: List<String> = emptyList(),
    val rating: Double = 0.0,
    @SerialName("reviews_count") val reviewsCount: Int = 0,
)

@Serializable
data class TeacherDetailsDto(
    val teacher: TeacherSummaryDto,
    val about: String? = null,
    val phone: String? = null,
    val email: String? = null,
    val reviews: List<TeacherReviewDto> = emptyList(),
    val aiSummary: TeacherAiSummaryDto? = null,
)

@Serializable
data class TeacherAiSummaryDto(
    val text: String = "",
    val reviewsCount: Int = 0,
    val tagsCount: Int = 0,
    val generatedAt: String? = null,
)

@Serializable
data class TeacherReviewDto(
    val id: Int,
    val author: String,
    val stars: Int,
    val date: String,
    val text: String,
    val isEdited: Boolean = false,
)

@Serializable
data class TeacherLessonsDto(val lessons: List<TeacherLessonDto> = emptyList())

@Serializable
data class TeacherLessonDto(
    val date: String,
    val subject: String,
    val type: String = "",
    @SerialName("pair_number") val pairNumber: String = "",
    @SerialName("group_id") val groupId: Int? = null,
    @SerialName("group_name") val groupName: String = "",
    val room: String = "",
    @SerialName("time_start") val timeStart: String = "",
    @SerialName("time_end") val timeEnd: String = "",
)

@Serializable
data class GroupTeachersDto(
    @SerialName("group_id") val groupId: String,
    val teachers: List<GroupTeacherLinkDto> = emptyList(),
)

@Serializable
data class GroupTeacherLinkDto(
    @SerialName("teacher_id") val teacherId: Int,
    val subjects: List<String> = emptyList(),
    @SerialName("lessons_count") val lessonsCount: Int = 0,
)

interface TeachersRemoteDataSource {
    suspend fun fetchDirectory(): TeacherDirectoryDto
    suspend fun fetchTeachersByName(shortName: String): TeacherDirectoryDto
    suspend fun fetchDetails(teacherId: Int): TeacherDetailsDto
    suspend fun fetchGroupTeachers(groupId: String): GroupTeachersDto
    suspend fun fetchTeacherLessons(teacherId: Int): TeacherLessonsDto
}

@Singleton
class MockTeachersRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val clock: AppClock,
    private val ownReviews: MockOwnReviews,
) : TeachersRemoteDataSource {
    override suspend fun fetchDirectory(): TeacherDirectoryDto {
        university.simulateNetworkLatency()
        val catalog = university.catalog()
        return TeacherDirectoryDto(
            teachers = catalog.teacherNames.map { name -> summaryOf(name) },
        )
    }

    override suspend fun fetchTeachersByName(shortName: String): TeacherDirectoryDto {
        university.simulateNetworkLatency()
        val query = shortName.replace('.', ' ').split(' ').filter { it.isNotBlank() }
        val surname = query.firstOrNull()?.lowercase()?.replace('ё', 'е')
            ?: return TeacherDirectoryDto()
        val initials = query.drop(1).map { it.first().lowercaseChar() }

        val matches = university.catalog().teacherNames.filter { name ->
            val parts = name.split(' ').filter { it.isNotBlank() }
            val matchesSurname = parts.firstOrNull()?.lowercase()?.replace('ё', 'е') == surname
            matchesSurname && initials.withIndex().all { (index, initial) ->
                parts.getOrNull(index + 1)?.first()?.lowercaseChar() == initial
            }
        }

        return TeacherDirectoryDto(teachers = matches.map { summaryOf(it) })
    }

    override suspend fun fetchDetails(teacherId: Int): TeacherDetailsDto {
        university.simulateNetworkLatency()
        val catalog = university.catalog()
        val name = catalog.teacherNameOf(teacherId)
            ?: throw IllegalArgumentException("Unknown teacher id: $teacherId")
        val profile = catalog.profileFor(name)
        val summary = summaryOf(name)

        val random = seededRandom("reviews", name)
        val today = clock.today()
        val own = ownReviews.reviewAsListed(teacherId)
        val generated = List(summary.reviewsCount - if (own != null) 1 else 0) { index ->
            TeacherReviewDto(
                id = teacherId * 1000 + index,
                author = if (random.nextInt(100) < 30) {
                    ANONYMOUS_AUTHOR
                } else {
                    catalog.students.random(random)
                },
                stars = starsFor(random.nextInt(100)),
                date = today.minusDays(random.nextInt(3, 420).toLong()).toString(),
                text = catalog.reviewTexts.random(random),
            )
        }

        return TeacherDetailsDto(
            teacher = summary,
            about = profile?.about,
            phone = profile?.phone,
            email = profile?.email,
            reviews = (listOfNotNull(own) + generated).sortedByDescending { it.date },
            aiSummary = summaryParagraphOf(name, builtFrom = generated.size),
        )
    }

    private suspend fun summaryParagraphOf(name: String, builtFrom: Int): TeacherAiSummaryDto? {
        if (builtFrom < TeacherAiSummary.MINIMUM_REVIEWS) return null
        val texts = university.catalog().summaryTexts
        val random = seededRandom("ai_summary", name)
        if (texts.isEmpty() || random.nextInt(100) < 20) return null
        return TeacherAiSummaryDto(
            text = texts.random(random),
            reviewsCount = builtFrom,
            tagsCount = if (random.nextInt(100) < 20) 0 else random.nextInt(1, 15),
            generatedAt = clock.instant()
                .minus(random.nextInt(2, 60).toLong(), ChronoUnit.DAYS)
                .truncatedTo(ChronoUnit.SECONDS)
                .toString(),
        )
    }

    override suspend fun fetchGroupTeachers(groupId: String): GroupTeachersDto {
        university.simulateNetworkLatency()
        val catalog = university.catalog()
        val random = seededRandom("group_teachers", groupId)

        val links = catalog.subjects
            .shuffled(random)
            .take(random.nextInt(6, 10))
            .flatMap { subject -> subject.teachers.map { it to subject.subject } }
            .groupBy({ it.first }, { it.second })
            .mapNotNull { (teacherName, subjects) ->
                val id = catalog.teacherIdOf(teacherName) ?: return@mapNotNull null
                GroupTeacherLinkDto(
                    teacherId = id,
                    subjects = subjects.distinct(),
                    lessonsCount = subjects.size * random.nextInt(2, 6),
                )
            }

        return GroupTeachersDto(groupId = groupId, teachers = links)
    }

    override suspend fun fetchTeacherLessons(teacherId: Int): TeacherLessonsDto {
        university.simulateNetworkLatency()
        val catalog = university.catalog()
        val name = catalog.teacherNameOf(teacherId) ?: return TeacherLessonsDto()
        val subjects = catalog.subjects.filter { name in it.teachers }
        if (subjects.isEmpty()) return TeacherLessonsDto()

        val random = seededRandom("teacher_lessons", name)
        val groups = catalog.faculties.flatMap { it.groups }
        val today = clock.today()

        val lessons = (0 until LESSON_WINDOW_DAYS).flatMap { dayOffset ->
            val date = today.plusDays(dayOffset.toLong())
            if (date.dayOfWeek == DayOfWeek.SUNDAY) return@flatMap emptyList()

            BELL_SCHEDULE.indices
                .shuffled(random)
                .take(random.nextInt(0, 4))
                .sorted()
                .flatMap { slot ->
                    publishedRows(
                        date = date,
                        slot = slot,
                        subject = subjects.random(random),
                        groups = groups,
                        rooms = catalog.rooms,
                        random = random,
                    )
                }
        }

        return TeacherLessonsDto(lessons)
    }

    private fun publishedRows(
        date: LocalDate,
        slot: Int,
        subject: MockSubject,
        groups: List<MockGroup>,
        rooms: List<String>,
        random: Random,
    ): List<TeacherLessonDto> {
        val rawType = subject.types.random(random)
        val type = LessonType.fromRawServerType(rawType)
        val (start, end) = BELL_SCHEDULE[slot]

        val audience = groups.shuffled(random).take(
            when (type) {
                LessonType.LECTURE -> random.nextInt(1, 4)
                LessonType.LAB -> 2
                else -> 1
            },
        )
        val hall = rooms.random(random)

        return audience.map { group ->
            TeacherLessonDto(
                date = date.toString(),
                subject = subject.subject,
                type = rawType,
                pairNumber = (slot + 1).toString(),
                groupId = group.groupId.toIntOrNull(),
                groupName = group.groupName,
                room = if (type == LessonType.LAB) rooms.random(random) else hall,
                timeStart = start,
                timeEnd = end,
            )
        }
    }

    private suspend fun summaryOf(name: String): TeacherSummaryDto {
        val catalog = university.catalog()
        val id = catalog.teacherIdOf(name) ?: 0
        val random = seededRandom("teacher", name)
        val seededCount = if (random.nextInt(100) < 16) 0 else random.nextInt(1, 24)
        val seededRating = if (seededCount == 0) {
            0.0
        } else {
            (32 + random.nextInt(0, 18)) / 10.0
        }
        val own = ownReviews.reviewAsListed(id)
        val reviewCount = seededCount + if (own != null) 1 else 0
        val rating = if (own == null) {
            seededRating
        } else {
            (seededRating * seededCount + own.stars) / reviewCount
        }
        return TeacherSummaryDto(
            id = id,
            fullName = catalog.profileFor(name)?.fullName ?: name,
            department = catalog.profileFor(name)?.department.orEmpty(),
            subjects = catalog.subjectsOf(name),
            rating = rating,
            reviewsCount = reviewCount,
        )
    }

    private fun starsFor(roll: Int): Int = when {
        roll < 46 -> 5
        roll < 76 -> 4
        roll < 90 -> 3
        roll < 97 -> 2
        else -> 1
    }

    private companion object {
        const val ANONYMOUS_AUTHOR = "Аноним"
        const val LESSON_WINDOW_DAYS = 21

        val BELL_SCHEDULE = listOf(
            "09:00" to "10:35",
            "10:45" to "12:20",
            "13:00" to "14:35",
            "14:45" to "16:20",
            "16:30" to "18:05",
        )
    }
}

@Singleton
class TeachersRepository @Inject constructor(
    private val remote: TeachersRemoteDataSource,
    private val ownReviews: OwnReviewRemoteDataSource,
    private val cache: DocumentCache,
) {
    val sharedKey: String = "all"

    val directory = DocumentSection(
        cache = cache,
        serializer = TeacherDirectoryDto.serializer(),
        keyPrefix = "teachers",
        freshness = DIRECTORY_FRESHNESS,
        fetch = { remote.fetchDirectory() },
        toDomain = TeacherDirectoryDto::toDomain,
    )

    fun byName(shortName: String) = DocumentSection(
        cache = cache,
        serializer = TeacherDirectoryDto.serializer(),
        keyPrefix = "teacher_by_name",
        freshness = DIRECTORY_FRESHNESS,
        fetch = { name -> remote.fetchTeachersByName(name) },
        toDomain = TeacherDirectoryDto::toDomain,
    ).let { TeacherNameLookup(shortName, it) }

    fun details(teacherId: Int) = DocumentSection(
        cache = cache,
        serializer = TeacherDetailsDto.serializer(),
        keyPrefix = "teacher_details:$teacherId",
        freshness = DETAILS_FRESHNESS,
        fetch = { remote.fetchDetails(teacherId) },
        toDomain = TeacherDetailsDto::toDomain,
    )

    fun lessons(teacherId: Int) = DocumentSection(
        cache = cache,
        serializer = TeacherLessonsDto.serializer(),
        keyPrefix = "teacher_lessons:$teacherId",
        freshness = DETAILS_FRESHNESS,
        fetch = { remote.fetchTeacherLessons(teacherId) },
        toDomain = TeacherLessonsDto::toDomain,
    )

    fun groupTeachers(groupId: String) = DocumentSection(
        cache = cache,
        serializer = GroupTeachersDto.serializer(),
        keyPrefix = "group_teachers:$groupId",
        freshness = GROUP_FRESHNESS,
        fetch = { remote.fetchGroupTeachers(groupId) },
        toDomain = GroupTeachersDto::toDomain,
    )

    fun ownReview(teacherId: Int): DocumentSection<OwnReviewDocument, OwnReviewSnapshot> =
        ownReviewSections.getOrPut(teacherId) {
            DocumentSection(
                cache = cache,
                serializer = OwnReviewDocument.serializer(),
                keyPrefix = "own_teacher_review:$teacherId",
                freshness = OWN_REVIEW_FRESHNESS,
                fetch = { ownReviews.snapshot(teacherId) },
                toDomain = OwnReviewDocument::toDomain,
            )
        }

    private val ownReviewSections =
        ConcurrentHashMap<Int, DocumentSection<OwnReviewDocument, OwnReviewSnapshot>>()

    suspend fun createReview(userId: String, teacherId: Int, content: ReviewContent) =
        write(userId, teacherId) { ownReviews.create(teacherId, content.normalized()) }

    suspend fun updateReview(userId: String, teacherId: Int, reviewId: Int, content: ReviewContent) =
        write(userId, teacherId) { ownReviews.update(reviewId, content.normalized()) }

    suspend fun deleteReview(userId: String, teacherId: Int, reviewId: Int) =
        write(userId, teacherId) {
            try {
                ownReviews.delete(reviewId)
            } catch (gone: ReviewRefusedException) {
                if (gone.refusal != ReviewRefusal.NotFound) throw gone
                ownReviews.snapshot(teacherId)
            }
        }

    private suspend fun write(userId: String, teacherId: Int, request: suspend () -> OwnReviewDocument) {
        val section = ownReview(teacherId)
        val document = try {
            request()
        } catch (refused: ReviewRefusedException) {
            if (refused.refusal is ReviewRefusal.AlreadyReviewed || refused.refusal == ReviewRefusal.NotFound) {
                bestEffort { section.refresh(userId) }
            }
            throw refused
        }
        section.replace(userId, document)
        bestEffort { details(teacherId).refresh(sharedKey) }
        bestEffort { directory.refresh(sharedKey) }
    }

    private suspend fun bestEffort(block: suspend () -> Unit) {
        try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
        }
    }
}

class TeacherNameLookup(
    private val shortName: String,
    private val section: DocumentSection<TeacherDirectoryDto, List<TeacherProfile>>,
) {
    fun observe() = section.observe(shortName)
    suspend fun peek() = section.peek(shortName)
    suspend fun isFresh() = section.isFresh(shortName)
    suspend fun refresh() = section.refresh(shortName)
}

data class TeacherDetails(
    val profile: TeacherProfile,
    val reviews: List<TeacherReview>,
    val summary: TeacherAiSummary? = null,
)

internal fun TeacherDirectoryDto.toDomain(): List<TeacherProfile> = teachers.map { it.toDomain() }

private fun TeacherSummaryDto.toDomain(
    about: String? = null,
    phone: String? = null,
    email: String? = null,
) = TeacherProfile(
    id = id,
    fullName = fullName,
    department = department,
    avatarUrl = photo?.takeIf { it.isNotBlank() },
    about = about,
    phone = phone,
    email = email,
    subjects = subjects,
    rating = rating,
    reviewCount = reviewsCount,
)

internal fun TeacherDetailsDto.toDomain() = TeacherDetails(
    profile = teacher.toDomain(about = about, phone = phone, email = email),
    reviews = reviews.mapNotNull { review ->
        val date = runCatching { LocalDate.parse(review.date) }.getOrNull() ?: return@mapNotNull null
        TeacherReview(
            id = review.id,
            authorName = review.author,
            rating = review.stars.coerceIn(0, 5),
            date = date,
            text = review.text,
            isEdited = review.isEdited,
        )
    },
    summary = aiSummary?.toDomain(),
)

private fun TeacherAiSummaryDto.toDomain(): TeacherAiSummary? {
    val paragraph = text.trim().ifEmpty { return null }
    return TeacherAiSummary(
        text = paragraph,
        reviewsCount = reviewsCount,
        tagsCount = tagsCount,
        generatedAt = generatedAt?.let { stamp -> runCatching { Instant.parse(stamp.trim()) }.getOrNull() },
    )
}

internal fun TeacherLessonsDto.toDomain(): List<TeacherLesson> =
    lessons.mapNotNull { it.toDomain() }.mergeGroupDuplicates()

private fun TeacherLessonDto.toDomain(): TeacherLesson? {
    val day = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
    val name = subject.trim().ifEmpty { return null }

    return TeacherLesson(
        date = day,
        pairNumber = pairNumber.trim(),
        startTime = parseLessonTime(timeStart),
        endTime = parseLessonTime(timeEnd),
        subject = name,
        type = LessonType.fromRawServerType(type),
        groups = listOf(
            TeacherLessonGroup(id = groupId, name = groupName.trim(), room = room.trim()),
        ),
    )
}

internal fun GroupTeachersDto.toDomain(): List<GroupTeacherLink> = teachers.map {
    GroupTeacherLink(teacherId = it.teacherId, subjects = it.subjects, lessonCount = it.lessonsCount)
}

@Module
@InstallIn(SingletonComponent::class)
object TeachersDataModule {
    @Provides
    @Singleton
    fun provideTeachersApi(@SessionClient retrofit: Retrofit): TeachersApi =
        retrofit.create(TeachersApi::class.java)

    @Provides
    @Singleton
    fun provideOwnReviewApi(@SessionClient retrofit: Retrofit): OwnReviewApi =
        retrofit.create(OwnReviewApi::class.java)

    @Provides
    @Singleton
    fun provideOwnReviewRemoteDataSource(
        mock: dagger.Lazy<MockOwnReviews>,
        real: dagger.Lazy<RetrofitOwnReviewRemoteDataSource>,
    ): OwnReviewRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()

    @Provides
    @Singleton
    fun provideTeachersRemoteDataSource(
        mock: dagger.Lazy<MockTeachersRemoteDataSource>,
        real: dagger.Lazy<RetrofitTeachersRemoteDataSource>,
    ): TeachersRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
