package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.core.mock.MockUniversity
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.feature.feed.domain.FeedAudience
import org.bonchhub.community.feature.feed.domain.FeedReplyPolicy
import javax.inject.Inject
import javax.inject.Singleton

internal data class MockFeedPerson(
    val userId: String,
    val name: String,
    val username: String?,
    val academicGroup: String?,
    val shownGroup: String?,
    val isOfficial: Boolean,
    val profileVisible: Boolean,
) {
    fun author() = FeedAuthorDto(
        userId = userId,
        name = name,
        username = username,
        avatarUrl = null,
        group = shownGroup,
        isOfficial = isOfficial,
        profileVisible = profileVisible,
    )

    fun replyAuthor() = FeedAuthorDto(userId = userId, name = name, username = username, avatarUrl = null)
}

internal enum class MockFeedSlot { ALEXEY, MARIA, DANIIL, IGOR, SOFIA, COUNCIL, ITCLUB, PROFKOM }

internal class MockFeedPeople(
    val you: MockFeedPerson,
    private val slots: Map<MockFeedSlot, MockFeedPerson>,
) {
    fun of(slot: MockFeedSlot): MockFeedPerson = slots.getValue(slot)

    val all: List<MockFeedPerson> = (listOf(you) + slots.values).distinctBy { it.userId }

    fun byId(userId: String): MockFeedPerson? = all.firstOrNull { it.userId == userId }

    val initiallyFollowed: Set<String> =
        setOf(of(MockFeedSlot.COUNCIL).userId, of(MockFeedSlot.ITCLUB).userId, of(MockFeedSlot.MARIA).userId)

    val wallOwners: List<String> =
        (listOf(MockFeedSlot.ALEXEY, MockFeedSlot.MARIA, MockFeedSlot.DANIIL, MockFeedSlot.IGOR, MockFeedSlot.SOFIA)
            .map { of(it).userId } + you.userId).distinct()
}

private fun personOf(catalog: MockUniversity, studentName: String): MockFeedPerson {
    val profile = catalog.studentProfile(studentName)
    val academic = catalog.studentAcademicValues(studentName)["group"]
    val shown = academic?.takeIf { "group" in catalog.studentAcademicVisible(studentName) }
    return MockFeedPerson(
        userId = profile.userId,
        name = profile.fullName.ifBlank { studentName },
        username = profile.username,
        academicGroup = academic,
        shownGroup = shown,
        isOfficial = false,
        profileVisible = true,
    )
}

internal fun mockFeedPeople(catalog: MockUniversity): MockFeedPeople {
    val demo = catalog.demoStudent
    val you = personOf(catalog, demo)
    val students = catalog.students.filter { it != demo }.map { personOf(catalog, it) }
    val classmates = students.filter { you.academicGroup != null && it.academicGroup == you.academicGroup }
        .sortedByDescending { it.username != null }
    val others = students.filter { it !in classmates }

    val firstThree = (classmates + others).take(3)
    val lastTwo = (others + classmates).filter { it !in firstThree }.take(2)
    fun pick(pool: List<MockFeedPerson>, index: Int): MockFeedPerson =
        pool.getOrNull(index) ?: pool.firstOrNull() ?: students.firstOrNull() ?: you

    val community = { id: String, name: String, username: String ->
        MockFeedPerson(id, name, username, academicGroup = null, shownGroup = null, isOfficial = true, profileVisible = false)
    }
    return MockFeedPeople(
        you = you,
        slots = mapOf(
            MockFeedSlot.ALEXEY to pick(firstThree, 0),
            MockFeedSlot.MARIA to pick(firstThree, 1),
            MockFeedSlot.DANIIL to pick(firstThree, 2),
            MockFeedSlot.IGOR to pick(lastTwo, 0),
            MockFeedSlot.SOFIA to pick(lastTwo, 1),
            MockFeedSlot.COUNCIL to community("feed-council", "Студсовет", "studsovet"),
            MockFeedSlot.ITCLUB to community("feed-itclub", "IT-клуб", "itclub"),
            MockFeedSlot.PROFKOM to community("feed-profkom", "Профком", "profkom"),
        ),
    )
}

internal class SeedPhoto(val argb: Long, val portrait: Boolean = false)

internal class SeedVideo(
    val asset: String,
    val poster: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val hasAudio: Boolean,
)

internal class SeedPoll(val options: List<Pair<String, Int>>, val closesInMinutes: Long)

internal class SeedReply(
    val id: Long,
    val author: MockFeedSlot,
    val minutesAgo: Long,
    val body: String,
    val reactions: List<Pair<String, Int>> = emptyList(),
    val replyTo: Long? = null,
    val children: List<SeedReply> = emptyList(),
)

internal class SeedPost(
    val id: Long,
    val author: MockFeedSlot,
    val minutesAgo: Long?,
    val body: String,
    val audience: FeedAudience = FeedAudience.EVERYONE,
    val replyPolicy: FeedReplyPolicy = FeedReplyPolicy.EVERYONE,
    val views: Int,
    val lesson: FeedLessonDto? = null,
    val reactions: List<Pair<String, Int>> = emptyList(),
    val photos: List<SeedPhoto> = emptyList(),
    val video: SeedVideo? = null,
    val poll: SeedPoll? = null,
    val replies: List<SeedReply> = emptyList(),
)

internal val MockFeedLessons: List<FeedLessonDto> = listOf(
    FeedLessonDto("Математический анализ", "Лекция", "пн, 2-я пара", "512/1"),
    FeedLessonDto("Операционные системы", "Практика", "вт, 3-я пара", "334/2"),
    FeedLessonDto("Физика", "Лабораторная", "ср, 1-я пара", "220/1"),
    FeedLessonDto("Английский язык", "Практика", "чт, 4-я пара", "618/1"),
)

private const val BLUE = 0xFF1E88E5L
private const val ORANGE = 0xFFFB8C00L
private const val GREEN = 0xFF43A047L
private const val PURPLE = 0xFF8E24AAL
private const val INDIGO = 0xFF3949AAL
private const val TEAL = 0xFF00897BL
private const val PINK = 0xFFD81B60L

internal fun mockFeedSeeds(alexeyUsername: String?): List<SeedPost> = listOf(
    SeedPost(
        id = 6,
        author = MockFeedSlot.MARIA,
        minutesAgo = 62,
        body = "Во сколько удобнее консультация по ОС перед экзаменом? Преподаватель сказал выбрать самим",
        audience = FeedAudience.GROUP,
        views = 310,
        lesson = MockFeedLessons[1],
        reactions = listOf("👍" to 14, "🔥" to 3),
        poll = SeedPoll(
            options = listOf("После 4-й пары" to 33, "В субботу утром" to 21, "Онлайн вечером" to 9),
            closesInMinutes = 3 * 24 * 60,
        ),
        replies = listOf(
            SeedReply(101, MockFeedSlot.DANIIL, 50, "После пар, в субботу не могу никак", listOf("👍" to 9)),
            SeedReply(
                102, MockFeedSlot.ALEXEY, 41, "Суббота, я в будни работаю", listOf("👍" to 4),
                children = listOf(
                    SeedReply(103, MockFeedSlot.MARIA, 30, "Учту, спрошу, можно ли записать на видео", listOf("🙏" to 2)),
                ),
            ),
            SeedReply(104, MockFeedSlot.IGOR, 20, "А можно онлайн?"),
        ),
    ),
    SeedPost(
        id = 5,
        author = MockFeedSlot.COUNCIL,
        minutesAgo = 125,
        body = "Посвят первокурсников прошёл! Спасибо всем, кто пришёл в актовый зал. Остальные фото — в альбоме сообщества.",
        views = 1240,
        reactions = listOf("❤️" to 96, "🔥" to 41, "🎓" to 11),
        photos = listOf(SeedPhoto(BLUE), SeedPhoto(ORANGE), SeedPhoto(GREEN), SeedPhoto(PURPLE)),
        replies = listOf(
            SeedReply(
                201, MockFeedSlot.SOFIA, 70, "Когда следующий? Хочу на сцену", listOf("❤️" to 12),
                children = listOf(
                    SeedReply(202, MockFeedSlot.COUNCIL, 40, "Весной, анонс будет здесь", listOf("👍" to 8)),
                    SeedReply(203, MockFeedSlot.SOFIA, 35, "Жду!"),
                    SeedReply(204, MockFeedSlot.IGOR, 33, "Тоже хочу, давай вместе номер?", replyTo = 201),
                    SeedReply(205, MockFeedSlot.DANIIL, 31, "А весной — это до сессии или после?", replyTo = 202),
                    SeedReply(208, MockFeedSlot.COUNCIL, 28, "До сессии, в апреле", listOf("👍" to 2)),
                    SeedReply(209, MockFeedSlot.SOFIA, 25, "Давай! Напиши мне", replyTo = 204),
                ),
            ),
            SeedReply(206, MockFeedSlot.IGOR, 50, "Звук был огонь", listOf("🔥" to 6)),
            SeedReply(207, MockFeedSlot.DANIIL, 45, "Где посмотреть все фото?", listOf("👍" to 3)),
        ),
    ),
    SeedPost(
        id = 4,
        author = MockFeedSlot.IGOR,
        minutesAgo = 190,
        body = "Кто нашёл чёрный зонт после матана? Оставил на подоконнике у окна." +
            (alexeyUsername?.let { " @$it, ты вроде последним выходил" } ?: ""),
        views = 220,
        lesson = MockFeedLessons[0],
        reactions = listOf("🤔" to 2),
        replies = listOf(
            SeedReply(301, MockFeedSlot.ALEXEY, 150, "Видел на вахте, спроси там", listOf("🙏" to 7)),
        ),
    ),
    SeedPost(
        id = 3,
        author = MockFeedSlot.ITCLUB,
        minutesAgo = 300,
        body = "48 часов, 22 команды, 3 кейса от партнёров. Поздравляем «Нулевой указатель» с первым местом на хакатоне!\n\n" +
            "Разбор кейсов — sut.ru/news",
        views = 2310,
        reactions = listOf("🔥" to 52, "🤯" to 9, "👍" to 7),
        video = SeedVideo(
            asset = "mock/feed/open_day.mp4",
            poster = "mock/feed/open_day_poster.jpg",
            width = 1280,
            height = 720,
            durationMs = 8_000,
            hasAudio = true,
        ),
        replies = listOf(
            SeedReply(
                401, MockFeedSlot.DANIIL, 200, "Когда следующий набор в клуб?", listOf("👍" to 11),
                children = listOf(SeedReply(402, MockFeedSlot.ITCLUB, 180, "В ноябре, следите за лентой", listOf("👍" to 6))),
            ),
        ),
    ),
    SeedPost(
        id = 2,
        author = MockFeedSlot.PROFKOM,
        minutesAgo = 600,
        body = "Открыта запись на материальную помощь до 1 ноября. Документы — в 128/1, с 10 до 17.",
        replyPolicy = FeedReplyPolicy.NOBODY,
        views = 3050,
        reactions = listOf("🙏" to 30, "👍" to 11),
    ),
    SeedPost(
        id = 1,
        author = MockFeedSlot.SOFIA,
        minutesAgo = 1500,
        body = "Ищу пару на лабу по физике: все приборы есть, нужен второй человек на замеры",
        audience = FeedAudience.GROUP,
        views = 140,
        lesson = MockFeedLessons[2],
        photos = listOf(SeedPhoto(PINK, portrait = true)),
    ),
)

internal fun mockFeedIncoming(): List<SeedPost> = listOf(
    SeedPost(
        id = 0,
        author = MockFeedSlot.ALEXEY,
        minutesAgo = null,
        body = "Столовая на 2 этаже сегодня до 19:00 — для тех, у кого пары допоздна",
        views = 18,
        reactions = listOf("🌭" to 4),
    ),
    SeedPost(
        id = 0,
        author = MockFeedSlot.DANIIL,
        minutesAgo = null,
        body = "Кто-нибудь записал, что задали по английскому?",
        audience = FeedAudience.GROUP,
        views = 9,
        lesson = MockFeedLessons[3],
    ),
)

@Singleton
class MockFeedSocialGraph @Inject constructor(
    private val university: MockUniversitySource,
) {
    private val lock = Any()
    private val followed = LinkedHashSet<String>()
    private var seededFor: Any? = NeverSeeded

    suspend fun ensureSeeded(viewerId: String?) {
        if (synchronized(lock) { seededFor == viewerId }) return
        val initial = if (viewerId == null) emptySet() else mockFeedPeople(university.catalog()).initiallyFollowed
        synchronized(lock) {
            if (seededFor == viewerId) return
            followed.clear()
            followed.addAll(initial)
            seededFor = viewerId
        }
    }

    fun follows(userId: String): Boolean = synchronized(lock) { userId in followed }

    fun setFollowing(userId: String, following: Boolean): Boolean = synchronized(lock) {
        if (following) followed.add(userId) else followed.remove(userId)
    }

    fun snapshot(): Set<String> = synchronized(lock) { followed.toSet() }

    private object NeverSeeded
}
