package org.bonchhub.community.feature.dating.data

import org.bonchhub.community.feature.dating.domain.DatingAcademic
import org.bonchhub.community.feature.dating.domain.DatingAudience
import org.bonchhub.community.feature.dating.domain.DatingGender
import org.bonchhub.community.feature.dating.domain.DatingMode
import org.bonchhub.community.feature.dating.domain.DatingMode.FRIENDSHIP
import org.bonchhub.community.feature.dating.domain.DatingMode.RELATIONSHIP
import org.bonchhub.community.feature.dating.domain.DatingMode.STUDY
import org.bonchhub.community.feature.dating.domain.DatingPhoto
import org.bonchhub.community.feature.dating.domain.DatingProfile
import org.bonchhub.community.feature.dating.domain.DatingPromptAnswer
import org.bonchhub.community.feature.dating.domain.DatingRules
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

const val DATING_DEMO_SCHEME = "dating-demo"

private const val ART_HOST = "art"

data class DatingDemoArt(
    val key: String,
    val hue: Int,
    val initial: String?,
    val emoji: String?,
)

fun datingDemoArtUrl(key: String, hue: Int, initial: String? = null, emoji: String? = null): String = buildString {
    append(DATING_DEMO_SCHEME).append("://").append(ART_HOST).append('/').append(encode(key))
    append("?h=").append(Math.floorMod(hue, 360))
    initial?.let { append("&t=").append(encode(it)) }
    emoji?.let { append("&e=").append(encode(it)) }
}

fun parseDatingDemoArt(url: String): DatingDemoArt? {
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    if (uri.scheme != DATING_DEMO_SCHEME || uri.host != ART_HOST) return null
    val params = uri.rawQuery.orEmpty().split('&').filter { it.isNotEmpty() }.associate { pair ->
        val name = pair.substringBefore('=')
        name to decode(pair.substringAfter('=', ""))
    }
    return DatingDemoArt(
        key = decode(uri.rawPath.orEmpty().removePrefix("/")),
        hue = params["h"]?.toIntOrNull()?.let { Math.floorMod(it, 360) } ?: 0,
        initial = params["t"]?.takeIf { it.isNotEmpty() },
        emoji = params["e"]?.takeIf { it.isNotEmpty() },
    )
}

private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

private fun decode(value: String): String = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

data class DatingDemoPeer(val userId: String, val firstName: String)

internal enum class DatingDemoIncomingTarget { MAIN_PHOTO, LAST_PHOTO, FIRST_ANSWER, LAST_ANSWER }

internal data class DatingDemoIncoming(
    val target: DatingDemoIncomingTarget,
    val comment: String?,
    val hoursAgo: Double,
)

internal data class DatingDemoSeed(
    val candidate: DatingRules.Candidate,
    val likesMe: Boolean = false,
    val incoming: DatingDemoIncoming? = null,
) {
    val profile: DatingProfile get() = candidate.profile
}

@Suppress("LongParameterList")
private fun profile(
    id: String,
    name: String,
    age: Int,
    modes: List<DatingMode>,
    gender: DatingGender,
    audience: DatingAudience? = null,
    hue: Int,
    emoji: List<String>,
    about: String = "",
    answers: List<Pair<String, String>> = emptyList(),
    interests: List<String> = emptyList(),
    faculty: String? = null,
    course: Int? = null,
    verified: Boolean = false,
    group: String? = null,
    hides: Boolean = false,
): DatingRules.Candidate {
    val photos = buildList {
        val main = "$id-0"
        add(DatingPhoto(id = main, url = datingDemoArtUrl(main, hue, initial = name.take(1))))
        emoji.forEachIndexed { index, glyph ->
            val key = "$id-${index + 1}"
            add(DatingPhoto(id = key, url = datingDemoArtUrl(key, (hue + 37 * (index + 1)) % 360, emoji = glyph)))
        }
    }
    return DatingRules.Candidate(
        profile = DatingProfile(
            id = id,
            firstName = name,
            age = age,
            modes = modes,
            photos = photos,
            about = about,
            answers = answers.map { (prompt, answer) -> DatingPromptAnswer(prompt, answer) },
            interestIds = interests,
            academic = DatingAcademic(faculty, course).takeUnless { it.isEmpty },
            isVerifiedStudent = verified,
        ),
        gender = gender,
        audience = if (RELATIONSHIP in modes) audience ?: DatingAudience.EVERYONE else null,
        groupId = group,
        hidesFromClassmates = hides,
    )
}

private const val SLOT_MARIA = 2
private const val SLOT_DANIIL = 0
private const val SLOT_SOFIA = 3
private const val SLOT_IGOR = 1
private const val SLOT_ALEXEY = 4

internal const val DATING_DEMO_PEER_COUNT = 5

internal fun datingDemoSeeds(peers: List<DatingDemoPeer>): List<DatingDemoSeed> {
    fun peer(slot: Int, fallbackName: String): DatingDemoPeer =
        peers.getOrNull(slot) ?: DatingDemoPeer("dating-demo-peer-$slot", fallbackName)

    val maria = peer(SLOT_MARIA, "Мария")
    val daniil = peer(SLOT_DANIIL, "Даниил")
    val sofia = peer(SLOT_SOFIA, "Софья")
    val igor = peer(SLOT_IGOR, "Игорь")
    val alexey = peer(SLOT_ALEXEY, "Алексей")

    return listOf(
        DatingDemoSeed(
            profile(
                maria.userId, maria.firstName, age = 20, modes = listOf(RELATIONSHIP, FRIENDSHIP),
                gender = DatingGender.FEMALE, audience = DatingAudience.EVERYONE,
                hue = 330, emoji = listOf("📷", "☕️", "🎵"),
                about = "Снимаю на плёнку, коллекционирую кофейни на Петроградке. Ищу, с кем ходить на концерты в «Ласточку».",
                answers = listOf(
                    "spb_place" to "Крыша на Рубинштейна в белые ночи — там видно полгорода.",
                    "between_pairs" to "На подоконнике у библиотеки, там розетка",
                ),
                interests = listOf("photo", "coffee", "concerts", "walks", "museums", "parties"),
                faculty = "СЦТ", course = 2, verified = true,
            ),
            incoming = DatingDemoIncoming(DatingDemoIncomingTarget.MAIN_PHOTO, "Какой классный свет на фото! Это где?", 2.0),
        ),
        DatingDemoSeed(
            profile(
                daniil.userId, daniil.firstName, age = 21, modes = listOf(FRIENDSHIP, STUDY),
                gender = DatingGender.MALE,
                hue = 210, emoji = listOf("🏀", "💻"),
                about = "Пишу бэкенд на Go, по выходным — баскетбол на Ваське. Собираю команду на хакатон в декабре.",
                answers = listOf(
                    "team_role" to "Пишет сервер в ночь перед дедлайном и всё равно успевает",
                    "together" to "Сделаем пет-проект, который не бросим через неделю",
                ),
                interests = listOf("programming", "hackathons", "basketball", "startups"),
                faculty = "ИСиТ", course = 3, verified = true,
            ),
            likesMe = true,
        ),
        DatingDemoSeed(
            profile(
                sofia.userId, sofia.firstName, age = 19, modes = listOf(FRIENDSHIP),
                gender = DatingGender.FEMALE,
                hue = 280, emoji = listOf("🎭", "📖", "🐾"),
                about = "Играю в студенческом театре, читаю по книге в неделю и знаю всех котов на районе по именам.",
                answers = listOf(
                    "geek_out" to "Почему «Мастер и Маргарита» — лучший роман про Москву, хотя он про всех нас",
                    "rewatch" to "«Шрек 2». Без вариантов",
                ),
                interests = listOf("theatre", "books", "cats", "writing"),
                faculty = "ЦЭУБИ", course = 1,
            ),
            incoming = DatingDemoIncoming(DatingDemoIncomingTarget.FIRST_ANSWER, null, 5.0),
        ),
        DatingDemoSeed(
            profile(
                igor.userId, igor.firstName, age = 22, modes = listOf(STUDY),
                gender = DatingGender.MALE,
                hue = 160, emoji = listOf("∑", "📡"),
                about = "Готовлюсь к олимпиаде по сетям. Объясняю матан так, что понимают даже гуманитарии.",
                answers = listOf(
                    "session_hack" to "Карточки по Лейтнеру и никакого кофе после шести",
                    "learning" to "Cisco CCNA и немного японского",
                ),
                interests = listOf("networks", "science", "chess", "languages"),
                faculty = "ИКСС", course = 4, verified = true,
            ),
            incoming = DatingDemoIncoming(
                DatingDemoIncomingTarget.LAST_ANSWER,
                "Тоже готовлюсь к сессии — давай вместе в библиотеке?",
                20.0,
            ),
        ),
        DatingDemoSeed(
            profile(
                alexey.userId, alexey.firstName, age = 20, modes = listOf(FRIENDSHIP, STUDY),
                gender = DatingGender.FEMALE,
                hue = 25, emoji = listOf("🎸", "⛰️"),
                about = "Играю на гитаре в группе, которая пока репетирует в гараже. Летом — походы по Карелии.",
                answers = listOf("perfect_day" to "Утром скалодром, вечером квартирник у друзей"),
                interests = listOf("guitar", "hiking", "climbing", "concerts"),
                faculty = "РТС", course = 2,
            ),
            incoming = DatingDemoIncoming(DatingDemoIncomingTarget.LAST_PHOTO, null, 30.0),
        ),

        DatingDemoSeed(
            profile(
                "dating-demo-ksenia", "Ксения", age = 19, modes = listOf(RELATIONSHIP, FRIENDSHIP),
                gender = DatingGender.FEMALE, audience = DatingAudience.MEN,
                hue = 350, emoji = listOf("🎨", "🌿", "☀️"),
                about = "Рисую скетчи в метро и потом дорисовываю людям крылья.",
                answers = listOf(
                    "worst_pair" to "Матан в 8:00 по понедельникам",
                    "two_truths" to "Была на Байкале зимой. Умею свистеть двумя пальцами. Люблю дождь.",
                ),
                interests = listOf("drawing", "plants", "walks", "anime", "coffee"),
                faculty = "СЦТ", course = 1, verified = true,
            ),
        ),
        DatingDemoSeed(
            profile(
                "dating-demo-artem", "Саша", age = 23, modes = listOf(RELATIONSHIP),
                gender = DatingGender.MALE, audience = DatingAudience.WOMEN,
                hue = 200, emoji = listOf("🚲", "🎬"),
                about = "Езжу на работу на велосипеде круглый год. Да, и зимой тоже.",
                answers = listOf(
                    "unpopular" to "Шаверма на Сенной лучше, чем в любом ресторане",
                    "food_near" to "Шаверма у метро, если очередь не до угла",
                ),
                interests = listOf("cycling", "movies", "food", "startups"),
                faculty = "ИКСС", course = 4, verified = true,
            ),
        ),
        DatingDemoSeed(
            profile(
                "dating-demo-vika", "Вика", age = 21, modes = listOf(FRIENDSHIP, STUDY),
                gender = DatingGender.FEMALE,
                hue = 45, emoji = listOf("🏃", "🎮"),
                about = "Бегаю по набережной, играю в Valorant и ищу людей на «Что? Где? Когда?» по средам.",
                answers = listOf("together" to "Соберём команду на квиз и наконец займём первое место"),
                interests = listOf("running", "videogames", "quizzes", "esports"),
                faculty = "ИСиТ", course = 3,
            ),
        ),
        DatingDemoSeed(
            profile(
                "dating-demo-nikita", "Никита", age = 20, modes = listOf(RELATIONSHIP, FRIENDSHIP),
                gender = DatingGender.MALE, audience = DatingAudience.WOMEN,
                hue = 260, emoji = listOf("✈️", "🍴", "🌙"),
                about = "Учу корейский, готовлю рамен лучше, чем в Муракамисе, мечтаю съездить в Сеул.",
                answers = listOf(
                    "travel" to "Сеул, а по дороге — Владивосток",
                    "never" to "Никогда не откажусь от ночной прогулки по Невскому",
                ),
                interests = listOf("languages", "cooking", "travel", "anime", "series"),
                faculty = "ЦЭУБИ", course = 2, verified = true,
            ),
        ),
        DatingDemoSeed(
            profile(
                "dating-demo-alina", "Алина", age = 22, modes = listOf(RELATIONSHIP),
                gender = DatingGender.FEMALE, audience = DatingAudience.MEN,
                hue = 10, emoji = listOf("💃", "🎤", "✨"),
                about = "Танцую хай-хилс, пою в караоке громче всех. Работаю SMM-щицей.",
                answers = listOf(
                    "last_search" to "как отстирать кофе с белой футболки",
                    "stipend" to "Кофе. Вся стипендия уходит на кофе",
                ),
                interests = listOf("dance", "singing", "bars", "coffee"),
                faculty = "СЦТ", course = 4,
            ),
        ),
        DatingDemoSeed(
            profile(
                "dating-demo-egor", "Егор", age = 19, modes = listOf(STUDY, FRIENDSHIP),
                gender = DatingGender.MALE,
                hue = 120, emoji = listOf("🔌", "🎲"),
                about = "Паяю роботов в лаборатории на втором этаже. Зову всех на настолки по пятницам.",
                answers = listOf(
                    "best_pair" to "Лабы по схемотехнике, когда у меня впервые всё заработало с первого раза",
                    "weird_fact" to "Помню число пи до сотого знака, но не помню, где ключи",
                ),
                interests = listOf("robotics", "boardgames", "electronics", "science"),
                faculty = "РТС", course = 1, verified = true,
            ),
        ),
        DatingDemoSeed(
            profile(
                "dating-demo-kira", "Кира", age = 20, modes = listOf(RELATIONSHIP, FRIENDSHIP, STUDY),
                gender = DatingGender.FEMALE, audience = DatingAudience.EVERYONE,
                hue = 300, emoji = listOf("🎧", "📚", "⭐️", "❤️"),
                about = "Делаю инди-игру про петербургские дворы. Нужен композитор и, может быть, кто-то ещё.",
                answers = listOf(
                    "screen_time" to "Unity. Телефон не в счёт",
                    "song" to "Кино — «Кукушка», но в версии Полины Гагариной, не судите",
                    "late_reason" to "Перепутала корпус",
                ),
                interests = listOf("gamedev", "music", "design", "books", "videogames"),
                faculty = "ИСиТ", course = 2, verified = true,
            ),
        ),
        DatingDemoSeed(
            profile(
                "dating-demo-maksim", "Максим", age = 24, modes = listOf(FRIENDSHIP),
                gender = DatingGender.MALE,
                hue = 190, emoji = listOf("🧗", "⛺️"),
                about = "Магистрант, инструктор на скалодроме. Научу не бояться высоты.",
                answers = listOf("perfect_day" to "Выезд на скалы в Кузнечное и костёр вечером"),
                interests = listOf("climbing", "hiking", "travel", "gym"),
                faculty = "ИКСС", course = 5,
            ),
        ),
        DatingDemoSeed(
            profile(
                "dating-demo-dasha", "Даша", age = 18, modes = listOf(FRIENDSHIP, STUDY),
                gender = DatingGender.FEMALE,
                hue = 60, emoji = listOf("🎓", "🌅"),
                about = "Первокурсница, только переехала из Мурманска. Покажите мне город!",
                answers = listOf(
                    "spb_place" to "Пока что — общежитие на Бонч-Бруевича, но я открыта к предложениям",
                    "learning" to "Не теряться в корпусах университета",
                ),
                interests = listOf("walks", "museums", "volunteering", "psychology"),
                faculty = "ФФП", course = 1,
            ),
        ),
        DatingDemoSeed(
            profile(
                "dating-demo-timur", "Тимур", age = 21, modes = listOf(RELATIONSHIP, STUDY),
                gender = DatingGender.MALE, audience = DatingAudience.WOMEN,
                hue = 230, emoji = listOf("🛡️", "🚗"),
                about = "Кибербезопасность, CTF и старые японские машины.",
                answers = listOf(
                    "geek_out" to "Как я взломал свой же роутер, потому что забыл пароль",
                    "dont_argue" to "Linux или Windows",
                ),
                interests = listOf("security", "cars", "hackathons", "music"),
                faculty = "ИКСС", course = 3, verified = true,
            ),
        ),
        DatingDemoSeed(
            profile(
                "dating-demo-lera", "Лера", age = 23, modes = listOf(RELATIONSHIP, FRIENDSHIP),
                gender = DatingGender.FEMALE, audience = DatingAudience.MEN,
                hue = 15, emoji = listOf("🍷", "🎭"),
                about = "Пишу диплом про цифровую экономику, хожу на стендапы и в Мариинку — иногда в один вечер.",
                answers = listOf(
                    "unpopular" to "Балет — это весело, если сесть поближе",
                    "late_reason" to "Лифт в общаге",
                ),
                interests = listOf("standup", "theatre", "bars", "history"),
                faculty = "ЦЭУБИ", course = 4,
            ),
        ),
        DatingDemoSeed(
            profile(
                "dating-demo-sasha", "Саша", age = 20, modes = listOf(FRIENDSHIP, STUDY),
                gender = DatingGender.FEMALE,
                hue = 140, emoji = listOf("🌿", "🐕"),
                about = "Волонтёрю в приюте для собак, выращиваю базилик на подоконнике общаги.",
                answers = listOf("worst_pair" to "Физра. Я её прогуливаю, но она всё равно тяжёлая"),
                interests = listOf("dogs", "volunteering", "plants", "cooking"),
                faculty = "СЦТ", course = 2, verified = true,
            ),
        ),
        DatingDemoSeed(
            profile(
                "dating-demo-leva", "Лёва", age = 22, modes = listOf(RELATIONSHIP, FRIENDSHIP),
                gender = DatingGender.MALE, audience = DatingAudience.EVERYONE,
                hue = 275, emoji = listOf("🎶", "📺"),
                about = "Диджей на студенческих вечеринках. Знаю, что поставить, чтобы все пошли танцевать.",
                answers = listOf(
                    "song" to "Что-нибудь из Daft Punk — сам выбери",
                    "together" to "Устроим вечеринку в стиле нулевых",
                ),
                interests = listOf("music", "concerts", "dance", "series"),
                faculty = "РТС", course = 3,
            ),
        ),
        DatingDemoSeed(
            profile(
                "dating-demo-yana", "Яна", age = 19, modes = listOf(STUDY),
                gender = DatingGender.FEMALE,
                hue = 95, emoji = listOf("🧠", "📊"),
                about = "Аналитика данных и нейросети. Ищу напарника на курсовую по машинному обучению.",
                answers = listOf(
                    "team_role" to "Делает красивые графики и презентацию в последний вечер",
                    "session_hack" to "Помодоро по 25 минут и чай с имбирём",
                ),
                interests = listOf("ai", "programming", "psychology", "books"),
                faculty = "ИСиТ", course = 2, verified = true,
            ),
        ),
        DatingDemoSeed(
            profile(
                "dating-demo-gleb", "Глеб", age = 20, modes = listOf(FRIENDSHIP),
                gender = DatingGender.MALE,
                hue = 175, emoji = listOf("⚽️", "🍿"),
                about = "Капитан футбольной команды факультета. Ищу людей на мини-футбол и киномарафоны.",
                answers = listOf("perfect_day" to "Матч днём, потом три фильма Нолана подряд"),
                interests = listOf("football", "movies", "gym", "boardgames"),
                faculty = "ФФП", course = 2, group = "ИКПИ-31", hides = true,
            ),
        ),
    )
}
