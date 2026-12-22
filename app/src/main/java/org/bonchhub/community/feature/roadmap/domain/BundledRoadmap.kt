package org.bonchhub.community.feature.roadmap.domain

import org.bonchhub.community.feature.roadmap.domain.RoadmapStage.IN_PROGRESS
import org.bonchhub.community.feature.roadmap.domain.RoadmapStage.PLANNED
import org.bonchhub.community.feature.roadmap.domain.RoadmapStage.RELEASED
import org.bonchhub.community.feature.roadmap.domain.RoadmapTopic.MESSENGER
import org.bonchhub.community.feature.roadmap.domain.RoadmapTopic.NAVIGATOR
import org.bonchhub.community.feature.roadmap.domain.RoadmapTopic.OTHER
import org.bonchhub.community.feature.roadmap.domain.RoadmapTopic.PROFILE
import org.bonchhub.community.feature.roadmap.domain.RoadmapTopic.SCHEDULE
import org.bonchhub.community.feature.roadmap.domain.RoadmapTopic.STUDY
import org.bonchhub.community.feature.roadmap.domain.RoadmapTopic.TEACHERS

val BundledRoadmap: Roadmap = Roadmap(
    revision = 0,
    milestones = listOf(
        RoadmapMilestone(
            id = "planned", title = "В планах", stage = PLANNED,
            items = listOf(
                RoadmapItem("chat-photos", "photo.on.rectangle.angled", MESSENGER, "Фото в чатах", "Альбомы до 10 фото с подписью."),
                RoadmapItem("chat-reactions", "face.smiling", MESSENGER, "Реакции на сообщения", "Как на отзывах — долгим нажатием на пузырь."),
                RoadmapItem("chat-swipe-reply", "arrowshape.turn.up.left", MESSENGER, "Ответ свайпом", "Смахните сообщение влево, чтобы ответить на него."),
            ),
        ),
        RoadmapMilestone(
            id = "v1-9", title = "Версия 1.9", stage = IN_PROGRESS, progress = 90,
            items = listOf(
                RoadmapItem("feed", "newspaper", PROFILE, "Лента записей", "Подписки, реакции и записи со стен — рядом с меню или отдельной вкладкой.", "bonchhub://menu/feed"),
                RoadmapItem("tasks", "checklist", SCHEDULE, "Задачи к парам", "Домашка прямо у пары, напоминание и виджет.", "bonchhub://menu/tasks"),
                RoadmapItem("group-compare", "person.2", SCHEDULE, "Сравнение с другой группой", "Общие перерывы, когда можно уйти домой вместе, и номер учебной недели в шапке."),
                RoadmapItem("college-moika", "building.2", NAVIGATOR, "Колледж на Мойке", "Второе здание в навигаторе и выбор здания в заголовке.", "bonchhub://menu/navigator"),
                RoadmapItem("everyday-polish", "slider.horizontal.3", OTHER, "Удобнее каждый день", "Оценки и пропуски в уведомлениях, перенос вкладок зажатием, преподаватели по кафедре и «на паре»."),
            ),
        ),
        RoadmapMilestone(
            id = "v1-8", title = "Версия 1.8", stage = RELEASED, date = "1 октября",
            items = listOf(
                RoadmapItem("study-plan", "graduationcap", STUDY, "Учебный план", "Предметы по курсам, экзамены и зачёты.", "bonchhub://menu/study-plan"),
                RoadmapItem("review-photos", "photo", TEACHERS, "Фото в отзывах", "До 4 фото над текстом отзыва."),
                RoadmapItem("map-rotation", "safari", NAVIGATOR, "Поворот карты", "Двумя пальцами, а компас выпрямит её."),
                RoadmapItem("profile-wall", "text.bubble", PROFILE, "Стена в профиле", "Записи с фото, реакциями и комментариями."),
                RoadmapItem("week-view", "calendar", SCHEDULE, "Вся неделя сразу", "Все дни расписания на одном экране."),
            ),
        ),
        RoadmapMilestone(
            id = "v1-7", title = "Версия 1.7", stage = RELEASED, date = "16 сентября",
            items = listOf(
                RoadmapItem("navigator", "map", NAVIGATOR, "Навигатор по корпусу", "Карта этажей и маршрут до аудитории."),
                RoadmapItem("semester-progress", "chart.bar.doc.horizontal", STUDY, "Ход семестра", "«Лекция 3 из 10» на карточке пары.", "bonchhub://menu/semester-progress"),
                RoadmapItem("awards", "rosette", PROFILE, "Награды", "Анимированные медали в профиле."),
                RoadmapItem("teacher-tags", "tag", TEACHERS, "Теги преподавателей", "Голоса за и против, свои теги."),
            ),
        ),
        RoadmapMilestone(
            id = "v1-6", title = "Версия 1.6", stage = RELEASED, date = "11 сентября",
            items = listOf(
                RoadmapItem("wifi", "wifi", OTHER, "Wi-Fi вуза", "Подключение одной кнопкой из меню.", "bonchhub://menu/wifi"),
                RoadmapItem("favorite-groups", "star", SCHEDULE, "Избранные группы", "Быстрый выбор чужого расписания."),
                RoadmapItem("online-rail", "circle.fill", MESSENGER, "Кто сейчас в сети", "Полка над каталогом профилей."),
            ),
        ),
        RoadmapMilestone(
            id = "v1-5", title = "Версия 1.5", stage = RELEASED, date = "4 сентября",
            items = listOf(
                RoadmapItem("schedule-changes", "calendar.badge.clock", SCHEDULE, "Изменения расписания", "Карточки «было → стало»."),
                RoadmapItem("room-on-map", "mappin.and.ellipse", NAVIGATOR, "Аудитория на карте", "Из карточки пары — сразу с маршрутом."),
                RoadmapItem("group-files", "folder", MESSENGER, "Файлы группы", "Открываются кнопкой-папкой в сообщениях.", "bonchhub://messages/files"),
            ),
        ),
    ),
)
