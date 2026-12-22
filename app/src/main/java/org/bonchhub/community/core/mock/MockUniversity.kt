package org.bonchhub.community.core.mock

import android.content.Context
import org.bonchhub.community.core.coroutines.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

@Serializable
data class MockUniversity(
    val faculties: List<MockFaculty>,
    @SerialName("campus_address") val campusAddress: String,
    val rooms: List<String>,
    val subjects: List<MockSubject>,
    @SerialName("teacher_profiles") val teacherProfiles: List<MockTeacherProfile> = emptyList(),
    val students: List<String> = emptyList(),
    @SerialName("demo_student") val demoStudent: String = "",
    @SerialName("review_texts") val reviewTexts: List<String> = emptyList(),
    @SerialName("summary_texts") val summaryTexts: List<String> = emptyList(),
    @SerialName("status_lines") val statusLines: List<String> = emptyList(),
) {
    val teacherNames: List<String> =
        subjects.flatMap { it.teachers }.distinct().sorted()

    fun profileFor(teacherName: String): MockTeacherProfile? =
        teacherProfiles.firstOrNull { it.name == teacherName }

    fun teacherIdOf(teacherName: String): Int? =
        teacherNames.indexOf(teacherName).takeIf { it >= 0 }?.plus(1)

    fun teacherNameOf(teacherId: Int): String? = teacherNames.getOrNull(teacherId - 1)

    fun studentIdOf(studentName: String): String = "student-${studentName.hashCode().toUInt()}"

    fun studentProfile(studentName: String): MockStudentProfile {
        val random = seededRandom("public_user", studentName)
        val parts = studentName.split(' ', limit = 2)
        return MockStudentProfile(
            userId = studentIdOf(studentName),
            firstName = parts.firstOrNull().orEmpty(),
            lastName = parts.getOrNull(1).orEmpty(),
            status = if (random.nextInt(100) < 62) statusLines.random(random) else null,
            about = if (random.nextInt(100) < 35) reviewTexts.random(random) else null,
            emojiId = if (random.nextInt(100) < 40) STUDENT_EMOJI.random(random) else null,
            username = usernameOf(studentName, random),
        )
    }

    fun studentAcademicValues(studentName: String): Map<String, String> {
        val random = seededRandom("academic", studentName)
        val faculty = faculties.filter { it.groups.isNotEmpty() }.randomOrNull(random) ?: return emptyMap()
        return mapOf(
            "group" to faculty.groups.random(random).groupName,
            "course" to (1 + random.nextInt(4)).toString(),
            "faculty" to faculty.facultyName,
        )
    }

    fun studentAcademicVisible(studentName: String): Set<String> {
        val random = seededRandom("academic_visible", studentName)
        return buildSet {
            if (random.nextInt(100) < 80) add("group")
            if (random.nextInt(100) < 50) add("course")
            if (random.nextInt(100) < 30) add("faculty")
        }
    }

    private fun usernameOf(studentName: String, random: Random): String? {
        if (studentName == demoStudent) return "demo"
        if (random.nextInt(100) >= 55) return null

        val parts = studentName.split(' ').filter { it.isNotBlank() }
        val first = transliterate(parts.firstOrNull().orEmpty())
        val initial = transliterate(parts.getOrNull(1).orEmpty()).take(1)
        val value = listOf(first, initial).filter { it.isNotEmpty() }.joinToString("_")
        return value.takeIf { it.length >= 3 }
    }

    fun subjectsOf(teacherName: String): List<String> =
        subjects.filter { teacherName in it.teachers }.map { it.subject }

    fun groupName(groupId: String): String? = faculties
        .flatMap { it.groups }
        .firstOrNull { it.groupId == groupId }
        ?.groupName
}

private val STUDENT_EMOJI = listOf("🎓", "☕️", "🌧", "🐈", "🎧", "📚")

private val CYRILLIC_LATIN = mapOf(
    'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "e",
    'ж' to "zh", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m",
    'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u",
    'ф' to "f", 'х' to "h", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "sch", 'ъ' to "",
    'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya",
)

private fun transliterate(value: String): String =
    value.lowercase().map { CYRILLIC_LATIN[it] ?: if (it in 'a'..'z') it.toString() else "" }
        .joinToString("")

data class MockStudentProfile(
    val userId: String,
    val firstName: String,
    val lastName: String,
    val status: String?,
    val about: String?,
    val emojiId: String?,
    val username: String? = null,
) {
    val fullName: String get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
}

@Serializable
data class MockFaculty(
    @SerialName("faculty_name") val facultyName: String,
    val groups: List<MockGroup>,
)

@Serializable
data class MockGroup(
    @SerialName("group_id") val groupId: String,
    @SerialName("group_name") val groupName: String,
)

@Serializable
data class MockSubject(
    val subject: String,
    val teachers: List<String>,
    val types: List<String>,
)

@Serializable
data class MockTeacherProfile(
    val name: String,
    @SerialName("full_name") val fullName: String,
    val department: String,
    val phone: String? = null,
    val email: String? = null,
    val about: String? = null,
)

@Singleton
class MockUniversitySource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var cached: MockUniversity? = null

    suspend fun catalog(): MockUniversity = mutex.withLock {
        cached ?: withContext(ioDispatcher) {
            val raw = context.assets.open(CATALOG_ASSET).bufferedReader().use { it.readText() }
            json.decodeFromString<MockUniversity>(raw)
        }.also { cached = it }
    }

    suspend fun simulateNetworkLatency() = delay(Random.nextLong(250, 650))

    private companion object {
        const val CATALOG_ASSET = "mock/catalog.json"
    }
}

fun seededRandom(vararg parts: Any): Random {
    var seed = 17L
    parts.forEach { part -> seed = seed * 31L + part.hashCode() }
    return Random(seed)
}
