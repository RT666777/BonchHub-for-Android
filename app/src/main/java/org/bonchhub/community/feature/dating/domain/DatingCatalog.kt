package org.bonchhub.community.feature.dating.domain

object DatingCatalog {
    val promptIds: List<String> = listOf(
        "worst_pair", "best_pair", "between_pairs", "food_near", "last_search", "stipend", "late_reason",
        "rewatch", "dont_argue", "screen_time", "unpopular", "geek_out", "session_hack", "team_role",
        "two_truths", "song", "spb_place", "perfect_day", "weird_fact", "never", "learning", "travel",
        "together",
    )

    val retiredPromptIds: List<String> = listOf(
        "green_flag", "after_bonch", "first_date", "simple_joy", "looking_for", "superpower",
    )

    data class Interest(val id: String, val emoji: String)

    data class InterestGroup(val id: String, val interests: List<Interest>)

    val interestGroups: List<InterestGroup> = listOf(
        InterestGroup(
            "tech",
            listOf(
                Interest("programming", "💻"), Interest("gamedev", "🕹️"), Interest("hackathons", "⚡️"),
                Interest("networks", "🌐"), Interest("robotics", "🤖"), Interest("ai", "🧠"),
                Interest("design", "🎨"), Interest("security", "🔐"), Interest("radio", "📡"),
                Interest("electronics", "🔌"),
            ),
        ),
        InterestGroup(
            "creative",
            listOf(
                Interest("music", "🎧"), Interest("guitar", "🎸"), Interest("singing", "🎤"),
                Interest("photo", "📷"), Interest("drawing", "✏️"), Interest("writing", "📝"),
                Interest("theatre", "🎭"), Interest("dance", "🪩"), Interest("video", "🎬"),
                Interest("crafts", "🧶"),
            ),
        ),
        InterestGroup(
            "sport",
            listOf(
                Interest("gym", "🏋️"), Interest("running", "🏃"), Interest("football", "⚽️"),
                Interest("basketball", "🏀"), Interest("volleyball", "🏐"), Interest("swimming", "🏊"),
                Interest("climbing", "🧗"), Interest("cycling", "🚲"), Interest("yoga", "🧘"),
                Interest("esports", "🏆"), Interest("snow", "🏂"), Interest("martial_arts", "🥊"),
                Interest("table_tennis", "🏓"),
            ),
        ),
        InterestGroup(
            "city",
            listOf(
                Interest("walks", "🚶"), Interest("coffee", "☕️"), Interest("museums", "🏛️"),
                Interest("concerts", "🎶"), Interest("standup", "🎙️"), Interest("bars", "🍸"),
                Interest("rooftops", "🌇"), Interest("parties", "🎉"), Interest("food", "🍜"),
                Interest("quizzes", "🧩"),
            ),
        ),
        InterestGroup(
            "home",
            listOf(
                Interest("movies", "🍿"), Interest("series", "📺"), Interest("anime", "🌸"),
                Interest("books", "📚"), Interest("boardgames", "🎲"), Interest("videogames", "👾"),
                Interest("cooking", "🍳"), Interest("plants", "🪴"), Interest("cats", "🐈"),
                Interest("dogs", "🐕"),
            ),
        ),
        InterestGroup(
            "mind",
            listOf(
                Interest("travel", "✈️"), Interest("hiking", "🏕️"), Interest("languages", "🗣️"),
                Interest("science", "🔭"), Interest("history", "📜"), Interest("psychology", "💭"),
                Interest("volunteering", "🤝"), Interest("startups", "🚀"), Interest("chess", "♟️"),
                Interest("cars", "🏎️"), Interest("fashion", "👟"),
            ),
        ),
    )

    val interests: List<Interest> = interestGroups.flatMap(InterestGroup::interests)

    private val interestsById = interests.associateBy(Interest::id)
    private val promptSet = (promptIds + retiredPromptIds).toSet()

    fun interest(id: String): Interest? = interestsById[id]

    fun isKnownPrompt(id: String): Boolean = id in promptSet
}
