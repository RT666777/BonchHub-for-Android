package org.bonchhub.community.feature.lesson.data

import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.lkdirect.LkAccess
import org.bonchhub.community.core.lkdirect.LkDirectCabinet
import org.bonchhub.community.core.lkdirect.LkRequestKind
import org.bonchhub.community.core.mock.MockPair
import org.bonchhub.community.core.mock.MockPresence
import org.bonchhub.community.core.mock.MockTimetable
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.mockPresence
import org.bonchhub.community.core.mock.seededRandom
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.network.CabinetRequest
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.STUDY_DAYS_PER_WEEK
import org.bonchhub.community.core.time.startOfStudyWeek
import kotlinx.coroutines.flow.first
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

interface LessonRemoteDataSource {
    suspend fun fetchAvailableAttendance(userId: String): AvailableAttendanceDto

    suspend fun fetchAttendanceMarks(userId: String, weekStart: LocalDate): AttendanceMarksDto

    suspend fun markAttendance(
        userId: String,
        raspId: String,
        weekId: String,
        subject: String,
        time: String,
    ): MarkAttendanceResponse

    suspend fun fetchRoomPhotos(roomName: String): RoomPhotosDto

    suspend fun suggestRoomPhoto(userId: String, roomName: String, jpeg: ByteArray)
}

@Singleton
class RetrofitLessonRemoteDataSource @Inject constructor(
    private val api: LessonApi,
    private val access: LkAccess,
    private val cabinet: LkDirectCabinet,
) : LessonRemoteDataSource {
    override suspend fun fetchAvailableAttendance(userId: String): AvailableAttendanceDto = access.perform(
        resource = "available_attendance",
        server = { api.availableAttendance(CabinetRequest(userId)) },
        phone = { credentials ->
            AvailableAttendanceDto(
                lessons = cabinet.availableAttendance(credentials).map {
                    AvailableLessonDto(raspId = it.raspId, weekId = it.weekId, subject = it.subject, time = it.time, type = it.type)
                },
            )
        },
    )

    override suspend fun fetchAttendanceMarks(
        userId: String,
        weekStart: LocalDate,
    ): AttendanceMarksDto = api.attendanceMarks(
        AttendanceMarksRequest(userId = userId, weekStart = weekStart.format(IsoDate)),
    )

    override suspend fun markAttendance(
        userId: String,
        raspId: String,
        weekId: String,
        subject: String,
        time: String,
    ): MarkAttendanceResponse = access.perform(
        resource = "mark_attendance",
        kind = LkRequestKind.IDEMPOTENT_ACTION,
        server = {
            api.markAttendance(
                MarkAttendanceRequest(
                    userId = userId,
                    raspId = raspId,
                    weekId = weekId,
                    subject = subject,
                    time = time,
                ),
            )
        },
        phone = { credentials ->
            cabinet.markAttendance(credentials, raspId, weekId).let {
                MarkAttendanceResponse(success = it.success, message = it.message, time = it.time)
            }
        },
    )

    override suspend fun fetchRoomPhotos(roomName: String): RoomPhotosDto =
        RoomPhotosDto(api.roomPhotos(roomName))

    override suspend fun suggestRoomPhoto(userId: String, roomName: String, jpeg: ByteArray) {
        api.suggestRoomPhoto(
            userId = userId.asFormField(),
            roomName = roomName.asFormField(),
            file = MultipartBody.Part.createFormData(
                name = "file",
                filename = "photo.jpg",
                body = jpeg.toRequestBody(JpegMediaType),
            ),
        )
    }

    private fun String.asFormField(): RequestBody = toRequestBody(TextMediaType)

    private companion object {
        val IsoDate: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
        val JpegMediaType = "image/jpeg".toMediaType()
        val TextMediaType = "text/plain".toMediaType()
    }
}

@Singleton
class MockLessonRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val timetable: MockTimetable,
    private val userPreferences: UserPreferencesRepository,
    private val clock: AppClock,
) : LessonRemoteDataSource {
    private val submitted = mutableMapOf<String, Int>()

    private val markedByHand = mutableMapOf<String, LocalDateTime>()

    override suspend fun fetchAvailableAttendance(userId: String): AvailableAttendanceDto {
        university.simulateNetworkLatency()
        val today = clock.today()
        val open = register(today)?.open ?: return AvailableAttendanceDto()

        return AvailableAttendanceDto(
            lessons = listOf(
                AvailableLessonDto(
                    raspId = raspIdOf(today, open),
                    weekId = today.startOfStudyWeek().toString(),
                    subject = open.subject,
                    time = open.slot.cabinetTime,
                    type = open.type,
                ),
            ),
        )
    }

    override suspend fun fetchAttendanceMarks(
        userId: String,
        weekStart: LocalDate,
    ): AttendanceMarksDto {
        university.simulateNetworkLatency()
        return AttendanceMarksDto(weekStart = weekStart.toString(), marks = marksOf(weekStart))
    }

    internal suspend fun marksOf(weekStart: LocalDate): List<AttendanceMarkDto> {
        val weekId = weekStart.toString()
        return (0 until STUDY_DAYS_PER_WEEK).flatMap { offset ->
            val date = weekStart.plusDays(offset.toLong())
            val day = register(date) ?: return@flatMap emptyList()
            day.closed.map { pair -> markOf(date, weekId, pair) }
        }
    }

    override suspend fun markAttendance(
        userId: String,
        raspId: String,
        weekId: String,
        subject: String,
        time: String,
    ): MarkAttendanceResponse {
        university.simulateNetworkLatency()
        val now = clock.now()
        markedByHand[raspId] = now
        return MarkAttendanceResponse(
            success = true,
            message = "Успешно",
            time = now.toLocalTime().withSecond(0).withNano(0).toString(),
        )
    }

    override suspend fun fetchRoomPhotos(roomName: String): RoomPhotosDto {
        university.simulateNetworkLatency()
        val random = seededRandom("room_photos", roomName)
        if (random.nextInt(100) < EMPTY_ROOM_PERCENT) return RoomPhotosDto()

        return RoomPhotosDto(
            photos = List(random.nextInt(1, 5)) { index ->
                RoomPhotoDto(
                    id = random.nextInt(1, 100_000),
                    roomName = roomName,
                    photoUrl = "https://mock.invalid/rooms/$roomName/$index.jpg",
                    status = "accepted",
                )
            },
        )
    }

    override suspend fun suggestRoomPhoto(userId: String, roomName: String, jpeg: ByteArray) {
        university.simulateNetworkLatency()
        val attempts = submitted.merge(roomName, 1, Int::plus) ?: 1
        if (attempts >= BAN_AFTER_ATTEMPTS) {
            throw ApiException(statusCode = 403, serverMessage = "User is banned from suggesting photos")
        }
    }

    private suspend fun register(date: LocalDate): MockDayRegister? {
        val groupId = userPreferences.selectedGroup.first()?.id ?: return null
        if (university.catalog().groupName(groupId) == null) return null

        return mockDayRegister(
            pairs = timetable.day(groupId, date),
            date = date,
            today = clock.today(),
            now = clock.now().toLocalTime(),
            isMarkedByHand = { pair -> raspIdOf(date, pair) in markedByHand },
            wasMarked = { pair -> mockPresence(date, pair) == MockPresence.ATTENDED },
        )
    }

    private fun markOf(date: LocalDate, weekId: String, pair: MockPair): AttendanceMarkDto {
        val raspId = raspIdOf(date, pair)
        val byHand = markedByHand[raspId]
        return AttendanceMarkDto(
            raspId = raspId,
            weekId = weekId,
            subject = pair.subject,
            lessonTime = pair.slot.cabinetTime,
            lessonDate = date.toString(),
            markType = when {
                byHand != null -> "manual"
                seededRandom("attendance", date.toEpochDay(), pair.slot.number)
                    .nextInt(100) < AUTOMATIC_PERCENT -> "auto"
                else -> "manual"
            },
            markedAt = (byHand ?: date.atTime(pair.slot.start).plusMinutes(MARKED_AFTER_MINUTES))
                .toString(),
        )
    }

    private fun raspIdOf(date: LocalDate, pair: MockPair): String = "$date#${pair.slot.number}"

    private companion object {
        const val EMPTY_ROOM_PERCENT = 35
        const val BAN_AFTER_ATTEMPTS = 3
        const val AUTOMATIC_PERCENT = 50
        const val MARKED_AFTER_MINUTES = 4L
    }
}

internal data class MockDayRegister(val closed: List<MockPair>, val open: MockPair?)

internal fun mockDayRegister(
    pairs: List<MockPair>,
    date: LocalDate,
    today: LocalDate,
    now: LocalTime,
    isMarkedByHand: (MockPair) -> Boolean,
    wasMarked: (MockPair) -> Boolean = { true },
): MockDayRegister {
    val timed = pairs.filterNot { it.isTimeless }
    if (timed.isEmpty() || date > today) return MockDayRegister(closed = emptyList(), open = null)
    if (date < today) return MockDayRegister(closed = timed.filter(wasMarked), open = null)

    val open = timed.firstOrNull { now < it.slot.end } ?: timed.last()
    val pressed = isMarkedByHand(open)

    return MockDayRegister(
        closed = timed.takeWhile { it !== open } + listOfNotNull(open.takeIf { pressed }),
        open = open.takeUnless { pressed },
    )
}
