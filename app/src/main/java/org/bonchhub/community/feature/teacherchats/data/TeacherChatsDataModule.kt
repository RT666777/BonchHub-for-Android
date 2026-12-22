package org.bonchhub.community.feature.teacherchats.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.database.BonchHubDatabase
import org.bonchhub.community.core.media.MediaClient
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.seededRandom
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.teacherchats.data.local.GroupFileSaveDao
import org.bonchhub.community.feature.teacherchats.domain.MailBox
import org.bonchhub.community.feature.teacherchats.domain.TeacherReference
import org.bonchhub.community.feature.teachers.data.TeachersRepository
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val GROUP_FILE_READ_TIMEOUT_SECONDS = 60L

private const val LETTER_SEND_TIMEOUT_SECONDS = 180L

@Module
@InstallIn(SingletonComponent::class)
object TeacherChatsDataModule {
    @Provides
    @Singleton
    fun provideTeacherChatsApi(@SessionClient retrofit: Retrofit): TeacherChatsApi =
        retrofit.create(TeacherChatsApi::class.java)

    @Provides
    @Singleton
    fun provideTeacherLetterApi(
        @SessionClient retrofit: Retrofit,
        @SessionClient client: OkHttpClient,
    ): TeacherLetterApi = retrofit.newBuilder()
        .client(
            client.newBuilder()
                .writeTimeout(LETTER_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(LETTER_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .callTimeout(LETTER_SEND_TIMEOUT_SECONDS + 30, TimeUnit.SECONDS)
                .build(),
        )
        .build()
        .create(TeacherLetterApi::class.java)

    @Provides
    @Singleton
    fun provideTeacherChatsRemoteDataSource(
        mock: Lazy<MockTeacherChatsRemoteDataSource>,
        real: Lazy<RetrofitTeacherChatsRemoteDataSource>,
    ): TeacherChatsRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()

    @Provides
    @Singleton
    @GroupFileClient
    fun provideGroupFileClient(@MediaClient client: OkHttpClient): OkHttpClient =
        client.newBuilder()
            .callTimeout(0, TimeUnit.SECONDS)
            .readTimeout(GROUP_FILE_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()

    @Provides
    @Singleton
    fun provideGroupFileDownloader(
        mock: Lazy<MockGroupFileDownloader>,
        real: Lazy<HttpGroupFileDownloader>,
    ): GroupFileDownloader = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()

    @Provides
    fun provideGroupFileSaveDao(database: BonchHubDatabase): GroupFileSaveDao = database.groupFileSaveDao()

    @Provides
    @Singleton
    fun provideTeacherDirectoryLookup(
        teachers: TeachersRepository,
    ): TeacherDirectoryLookup = TeacherDirectoryLookup {
        if (!teachers.directory.isFresh(teachers.sharedKey)) {
            runCatching { teachers.directory.refresh(teachers.sharedKey) }
        }
        teachers.directory.peek(teachers.sharedKey)
            .orEmpty()
            .map { TeacherReference(id = it.id, fullName = it.fullName, avatarUrl = it.avatarUrl) }
    }
}

@Singleton
class MockTeacherChatsRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val clock: AppClock,
) : TeacherChatsRemoteDataSource {
    override suspend fun mailbox(userId: String): TeacherMailboxDto {
        university.simulateNetworkLatency()
        val catalog = university.catalog()
        val teachers = catalog.teacherNames.take(TEACHER_COUNT)

        val inbox = ArrayList<SutMessageDto>()
        val outbox = ArrayList<SutMessageDto>()
        var messageId = 100

        teachers.forEachIndexed { index, teacher ->
            val random = seededRandom("mock_teacher_mail", teacher)
            val letters = random.nextInt(1, 5)
            repeat(letters) { letter ->
                val at = clock.instant().minus((index * 3L + letter + 1), ChronoUnit.DAYS)
                val incoming = random.nextInt(100) < 65
                val dto = SutMessageDto(
                    id = (messageId++).toString(),
                    date = CabinetDate.format(LocalDateTime.ofInstant(at, UniversityZone)),
                    time = CabinetTime.format(LocalDateTime.ofInstant(at, UniversityZone)),
                    subject = SUBJECTS.random(random),
                    sender = if (incoming) abbreviate(teacher) else teacher,
                    fileName = if (random.nextInt(100) < 25) "методичка.pdf" else null,
                    fileLink = if (random.nextInt(100) < 25) "https://lk.sut.ru/files/mock.pdf" else null,
                    content = if (random.nextInt(2) == 0) BODIES.random(random) else null,
                )
                if (incoming) inbox += dto else outbox += dto
            }
        }

        return TeacherMailboxDto(
            inbox = inbox,
            outbox = outbox,
            recipients = teachers.mapIndexed { index, name ->
                TeacherRecipientDto(id = (index + 1).toString(), name = name)
            },
        )
    }

    override suspend fun letterBody(userId: String, messageId: String, box: MailBox): String {
        university.simulateNetworkLatency()
        return BODIES.random(seededRandom("mock_teacher_body", messageId, box.wireName))
    }

    override suspend fun send(
        userId: String,
        recipientId: String,
        title: String,
        text: String,
        attachments: List<TeacherAttachment>,
    ) {
        university.simulateNetworkLatency()
    }

    override suspend fun groupFiles(userId: String, cached: GroupFilesDto?): GroupFilesDto {
        university.simulateNetworkLatency()
        val catalog = university.catalog()
        val teachers = catalog.teacherNames
        val now = clock.now()

        return GroupFilesDto(
            groupName = catalog.faculties.firstOrNull()?.groups?.firstOrNull()?.groupName,
            files = GROUP_FILE_POSTINGS.mapIndexed { index, posting ->
                val at = now.minusDays(posting.daysAgo).minusMinutes(index * 37L)
                GroupFileEntryDto(
                    id = "gf-${index + 1}",
                    sender = posting.sender ?: teachers.getOrElse(index % teachers.size.coerceAtLeast(1)) { "" },
                    date = CabinetDate.format(at),
                    time = CabinetTime.format(at),
                    subject = posting.subject,
                    message = posting.message,
                    messageMarkdown = posting.markdown,
                    isRead = true,
                    files = posting.files.mapIndexed { position, name ->
                        GroupFileAttachmentDto(
                            fileName = name,
                            fileUrl = "https://lk.sut.ru/cabinet/ini/subconto/sendto/101/${index + 1}0$position/mock",
                        )
                    },
                )
            },
        )
    }

    private fun abbreviate(fullName: String): String {
        val tokens = fullName.split(' ').filter { it.isNotBlank() }
        if (tokens.size < 2) return fullName
        val initials = tokens.drop(1).joinToString(".") { it.take(1) }
        return "${tokens.first()} $initials."
    }

    private companion object {
        const val TEACHER_COUNT = 6

        class MockPosting(
            val daysAgo: Long,
            val subject: String,
            val message: String,
            val files: List<String>,
            val sender: String? = null,
            val markdown: String? = null,
        )

        val GROUP_FILE_POSTINGS = listOf(
            MockPosting(
                0,
                "Лабораторная работа №5",
                "Методичка и шаблон отчёта. Сдать до пятницы.\nОсновная задача: Сделать блок-схему работы команды choice /c\nОтчёт загружайте в общую папку, файл называйте по фамилии. Вопросы — на консультации в четверг или в чате группы.\nОбщая папка",
                listOf("Лабораторная_5_методичка.pdf", "Шаблон отчёта.docx"),
                markdown = "Методичка и шаблон отчёта. Сдать до пятницы.\nОсновная задача: **Сделать блок-схему работы команды** *choice /c*\nОтчёт загружайте в общую папку, файл называйте по фамилии. Вопросы — на консультации в четверг или в чате группы.\n[Общая папка](<https://disk.yandex.ru/d/demo-lab5>)",
            ),
            MockPosting(
                2,
                "Сданные работы",
                "Прикладываю табличку, кто что сдал.\nАктуальный список сданных работ",
                emptyList(),
                markdown = "Прикладываю табличку, кто что сдал.\n[Актуальный список сданных работ](<https://docs.google.com/spreadsheets/d/demo>)",
            ),
            MockPosting(
                4,
                "Тесты по лекциям",
                "Тест Лекция 1 https://forms.gle/demo1\nТест Лекция 2 https://forms.gle/demo2",
                emptyList(),
            ),
            MockPosting(1, "Вопросы к коллоквиуму", "-", listOf("Вопросы к коллоквиуму.pdf")),
            MockPosting(3, "Результаты контрольной", "Проверьте свои баллы, вопросы — на консультации.", listOf("Результаты КР-1.xlsx")),
            MockPosting(5, "Лекция 10", "Слайды с сегодняшней лекции.", listOf("Лекция 10. Графы.pptx")),
            MockPosting(8, "", "", listOf("Расписание консультаций.jpg"), sender = "Староста группы"),
            MockPosting(12, "Лекция 2", "Слайды.", listOf("Лекция 2. Введение.pptx")),
            MockPosting(20, "Курсовая работа", "Требования к оформлению и темы на выбор.", listOf("Темы курсовых.docx", "ГОСТ 7.32 — оформление.pdf", "Пример курсовой.zip")),
            MockPosting(45, "Задания для самостоятельной работы", ".", listOf("Задания СР.pdf")),
            MockPosting(70, "Запись вебинара", "Ссылка не открывается у части группы — выкладываю файлом.", listOf("Вебинар 14.03.mp4")),
            MockPosting(400, "Программа дисциплины", "Рабочая программа на весь курс.", listOf("Рабочая программа.pdf", "readme.txt")),
        )

        val CabinetDate: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy")
        val CabinetTime: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

        val SUBJECTS = listOf(
            "Консультация перед экзаменом",
            "Материалы к лабораторной работе",
            "Перенос занятия",
            "Курсовая работа: замечания",
            "Дополнительные баллы за доклад",
        )

        val BODIES = listOf(
            "Добрый день! Консультация перенесена на четверг, 15:00, аудитория 305.",
            "Во вложении методические указания к лабораторной работе №4. Отчёт принимаю до пятницы.",
            "Ваша работа принята. Замечаний нет, зачёт выставлю на следующей неделе.",
            "Напоминаю, что защита курсовой состоится 24 числа. Презентацию пришлите заранее.",
            "Здравствуйте! Прошу подойти на кафедру в понедельник после третьей пары.",
        )
    }
}
