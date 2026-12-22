<picture>
  <source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/cover-dark.svg">
  <img alt="Bonch Hub. Расписание учебного дня: прошедшая пара отмечена, у текущей идёт обратный отсчёт" src="Documentation/Assets/cover-light.svg" width="100%">
</picture>

<p align="center">
  <a href="https://github.com/RT666777/BonchHub-for-Android/actions/workflows/build.yml"><img alt="Сборка" src="https://github.com/RT666777/BonchHub-for-Android/actions/workflows/build.yml/badge.svg"></a>
  <img alt="Android 10+" src="https://img.shields.io/badge/Android-10%2B-34A853">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF">
  <a href="LICENSE"><img alt="Apache 2.0" src="https://img.shields.io/badge/code-Apache%202.0-FF9500"></a>
</p>
<p align="center"><b>Русский</b> · <a href="README.en.md">English</a></p>

# Bonch Hub для Android

Приложение для студентов СПбГУТ. Показывает расписание, оценки и сообщения из личного кабинета. Кроме этого, в нём есть карта корпусов, чаты между студентами, лента и задачи.

Здесь лежит исходный код приложения для Android и его виджетов. Кода сервера в репозитории нет, поэтому сборка по умолчанию работает на вымышленных данных. Версия для iPhone лежит в [BonchHub-iOS](https://github.com/RT666777/BonchHub-iOS).

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/schedule-dark.webp"><img alt="Расписание" src="Documentation/Assets/screens/schedule-light.webp" width="32%"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/navigator-dark.webp"><img alt="Навигатор" src="Documentation/Assets/screens/navigator-light.webp" width="32%"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/users-dark.webp"><img alt="Сообщения" src="Documentation/Assets/screens/users-light.webp" width="32%"></picture>
</p>
<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/tasks-dark.webp"><img alt="Задачи" src="Documentation/Assets/screens/tasks-light.webp" width="32%"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/diary-dark.webp"><img alt="Дневник" src="Documentation/Assets/screens/diary-light.webp" width="32%"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/feed-dark.webp"><img alt="Лента" src="Documentation/Assets/screens/feed-light.webp" width="32%"></picture>
</p>

<details>
<summary>Ещё четыре экрана</summary>

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/profile-dark.webp"><img alt="Профиль" src="Documentation/Assets/screens/profile-light.webp" width="32%"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/group-dark.webp"><img alt="Группа" src="Documentation/Assets/screens/group-light.webp" width="32%"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/teachers-dark.webp"><img alt="Преподаватели" src="Documentation/Assets/screens/teachers-light.webp" width="32%"></picture>
</p>
<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/semester-progress-dark.webp"><img alt="Ход семестра" src="Documentation/Assets/screens/semester-progress-light.webp" width="32%"></picture>
</p>

</details>

## Разделы приложения

**Вкладки**

| Раздел | Что в нём |
|---|---|
| Меню | Разделы из таблицы ниже |
| Сообщения | Личные и групповые чаты, переписка с преподавателями, файлы группы |
| Расписание | Расписание группы, изменения в нём, сравнение с другими группами, фото аудиторий, отметка на паре |
| Профиль | Студенческая карточка, стена, друзья, награды, настройки |

**Меню**

| Раздел | Что в нём |
|---|---|
| Задачи | Личный список дел, задачу можно привязать к паре |
| Группа | Объявления и домашние задания |
| Дневник | Оценки, пропуски и средний балл |
| Аттестация, Зачётка, Учебный план | Данные из личного кабинета |
| Ход семестра | Сколько занятий по каждому предмету прошло и сколько осталось |
| Навигатор | Планы этажей, поиск аудитории и маршрут до неё |
| Автопосещение | Автоматическая отметка в начале занятия |
| Преподаватели | Расписание и отзывы |
| Лента | Записи студентов и сообществ |
| Знакомства | Анкеты студентов |
| Пользователи, Статистика | Список пользователей и цифры по приложению |

**Виджеты:** следующая пара и расписание на день.

## Запуск через ИИ-агента

Подойдёт агент, который умеет выполнять команды на вашем компьютере, например Claude Code. Скопируйте промпт и отправьте ему.

**Запустить в эмуляторе**

```text
Склонируй https://github.com/RT666777/BonchHub-for-Android, прочитай AGENTS.md и запусти приложение в эмуляторе. Если на компьютере чего-то не хватает, скажи, что установить.
```

**Поставить на свой телефон**

```text
Склонируй https://github.com/RT666777/BonchHub-for-Android, прочитай AGENTS.md и установи приложение с демо-данными на мой телефон. Он подключён кабелем. Говори, что мне нажимать.
```

**Что-то изменить**

```text
Склонируй https://github.com/RT666777/BonchHub-for-Android, прочитай AGENTS.md и сделай вот что: <опишите изменение>. Проверь в эмуляторе и покажи снимки до и после.
```

**Предложить изменение в проект**

```text
Проверь мои изменения по AGENTS.md и CONTRIBUTING.md, сделай форк https://github.com/RT666777/BonchHub-for-Android и открой пул-реквест. Перед отправкой покажи мне, что в него войдёт.
```

## Запуск вручную

Нужен компьютер с macOS или Linux и [Android Studio](https://developer.android.com/studio), а также эмулятор или телефон с Android 10 или новее. После клонирования одна команда проверит всё это, соберёт приложение и откроет его:

```bash
bash Scripts/setup.sh
```

То же самое в Android Studio, в том числе на Windows:

1. Открыть папку проекта и дождаться синхронизации Gradle.
2. Выбрать конфигурацию **app** и эмулятор или телефон.
3. Нажать **Run**.

Входить в аккаунт не нужно: приложение откроется от имени вымышленного студента.

Скрипт собирает приложение, открывает указанный экран и сохраняет снимок:

```bash
bash Scripts/demo.sh menu/navigator
```

Адреса остальных экранов есть в [карте экранов](Documentation/Features.md).

## Код

Приложение написано на Kotlin и Jetpack Compose. Минимальная версия: Android 10.

Общие части лежат в [core](app/src/main/java/org/bonchhub/community/core), разделы приложения в [feature](app/src/main/java/org/bonchhub/community/feature).

| Папка | Что в ней |
|---|---|
| [navigation](app/src/main/java/org/bonchhub/community/navigation) | Вкладки, переходы и ссылки на экраны |
| [schedule](app/src/main/java/org/bonchhub/community/feature/schedule), [lesson](app/src/main/java/org/bonchhub/community/feature/lesson), [comparison](app/src/main/java/org/bonchhub/community/feature/comparison) | Расписание, карточка пары, сравнение расписаний |
| [messenger](app/src/main/java/org/bonchhub/community/feature/messenger), [messages](app/src/main/java/org/bonchhub/community/feature/messages), [teacherchats](app/src/main/java/org/bonchhub/community/feature/teacherchats) | Чаты, вкладка «Сообщения», переписка с преподавателями и файлы группы ([описание](Documentation/Modules/Messenger.md)) |
| [navigator](app/src/main/java/org/bonchhub/community/feature/navigator) | Карта корпусов и маршруты ([описание](Documentation/Modules/Navigator.md)) |
| [menu](app/src/main/java/org/bonchhub/community/feature/menu), [search](app/src/main/java/org/bonchhub/community/feature/search), [spotlight](app/src/main/java/org/bonchhub/community/feature/spotlight) | Меню и поиск по приложению |
| [tasks](app/src/main/java/org/bonchhub/community/feature/tasks), [groupboard](app/src/main/java/org/bonchhub/community/feature/groupboard), [announcements](app/src/main/java/org/bonchhub/community/feature/announcements) | Задачи, раздел «Группа», объявления |
| [diary](app/src/main/java/org/bonchhub/community/feature/diary), [attestation](app/src/main/java/org/bonchhub/community/feature/attestation), [recordbook](app/src/main/java/org/bonchhub/community/feature/recordbook), [studyplan](app/src/main/java/org/bonchhub/community/feature/studyplan), [semester](app/src/main/java/org/bonchhub/community/feature/semester) | Дневник, аттестация, зачётка, учебный план, ход семестра |
| [teachers](app/src/main/java/org/bonchhub/community/feature/teachers), [teachertags](app/src/main/java/org/bonchhub/community/feature/teachertags) | Преподаватели и отзывы |
| [feed](app/src/main/java/org/bonchhub/community/feature/feed), [wall](app/src/main/java/org/bonchhub/community/feature/wall), [dating](app/src/main/java/org/bonchhub/community/feature/dating), [social](app/src/main/java/org/bonchhub/community/feature/social), [users](app/src/main/java/org/bonchhub/community/feature/users) | Лента, стена, знакомства, друзья, пользователи |
| [profile](app/src/main/java/org/bonchhub/community/feature/profile), [cardmetal](app/src/main/java/org/bonchhub/community/feature/cardmetal), [cardstickers](app/src/main/java/org/bonchhub/community/feature/cardstickers), [awards](app/src/main/java/org/bonchhub/community/feature/awards), [username](app/src/main/java/org/bonchhub/community/feature/username), [academicinfo](app/src/main/java/org/bonchhub/community/feature/academicinfo) | Профиль, студенческая карточка, награды |
| [auth](app/src/main/java/org/bonchhub/community/feature/auth), [identitylink](app/src/main/java/org/bonchhub/community/feature/identitylink), [university](app/src/main/java/org/bonchhub/community/feature/university) | Вход, привязка личного кабинета, автопосещение |
| [notifications](app/src/main/java/org/bonchhub/community/feature/notifications), [notificationfeed](app/src/main/java/org/bonchhub/community/feature/notificationfeed), [presence](app/src/main/java/org/bonchhub/community/feature/presence), [privacy](app/src/main/java/org/bonchhub/community/feature/privacy), [settings](app/src/main/java/org/bonchhub/community/feature/settings) | Уведомления, статус в сети, приватность, настройки |
| [calendarsync](app/src/main/java/org/bonchhub/community/feature/calendarsync), [widgets](app/src/main/java/org/bonchhub/community/feature/widgets) | Пары в календаре телефона, виджеты |
| [onboarding](app/src/main/java/org/bonchhub/community/feature/onboarding), [roadmap](app/src/main/java/org/bonchhub/community/feature/roadmap), [feedback](app/src/main/java/org/bonchhub/community/feature/feedback), [appstatus](app/src/main/java/org/bonchhub/community/feature/appstatus) | Первый запуск, дорожная карта, предложения, статистика |
| [core/network](app/src/main/java/org/bonchhub/community/core/network), [core/lkdirect](app/src/main/java/org/bonchhub/community/core/lkdirect) | Запросы к серверу и личному кабинету ([описание](Documentation/Modules/Network.md)) |
| [core/designsystem](app/src/main/java/org/bonchhub/community/core/designsystem) | Тема и общие элементы интерфейса |
| [core/winter](app/src/main/java/org/bonchhub/community/core/winter) | Зимний фон с декабря по февраль |
| [core/mock](app/src/main/java/org/bonchhub/community/core/mock) | Общие демо-данные |

Как части связаны между собой, описано в [архитектуре](Documentation/Architecture.md).

## Форк с настоящими аккаунтами

Нужен ключ доступа к серверу, его выдаёт автор проекта. Дальше по [инструкции](Documentation/Configuration.md).

> [!WARNING]
> Автор форка технически может прочитать пароль от личного кабинета, который вводят в его сборке. Устанавливайте сборки только от тех, кому доверяете.

## Ошибки и предложения

Их можно оставить в [Issues](https://github.com/RT666777/BonchHub-for-Android/issues) на русском или английском. Перед пул-реквестом прочитайте [правила](CONTRIBUTING.md) и [руководство по разработке](Documentation/Development.md). Об уязвимостях пишите [закрыто](SECURITY.md).

## Использование ИИ

Основная часть приложения создана с использованием ИИ. Если работаете над кодом с ИИ-агентом, желательно брать Claude Opus или модель выше уровнем. Готовые промпты есть [выше](#запуск-через-ии-агента), инструкция для агентов лежит в [AGENTS.md](AGENTS.md).

## Лицензия

Код под [Apache 2.0](LICENSE). На символику университета, планы зданий и справочники она не распространяется, подробнее в [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). В справочниках корпусов указаны рабочие контакты сотрудников, они могли устареть.
