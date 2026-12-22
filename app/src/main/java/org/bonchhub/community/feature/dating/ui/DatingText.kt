package org.bonchhub.community.feature.dating.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.feature.dating.data.DatingDraftInvalidException
import org.bonchhub.community.feature.dating.data.DatingException
import org.bonchhub.community.feature.dating.domain.DatingAcademic
import org.bonchhub.community.feature.dating.domain.DatingAudience
import org.bonchhub.community.feature.dating.domain.DatingGender
import org.bonchhub.community.feature.dating.domain.DatingMode
import org.bonchhub.community.feature.dating.domain.DatingProfile
import org.bonchhub.community.feature.dating.domain.DatingRules
import org.bonchhub.community.core.time.UniversityZone
import java.time.Instant
import java.time.format.DateTimeFormatter

object DatingCatalogText {
    @StringRes
    fun prompt(id: String): Int = when (id) {
        "perfect_day" -> R.string.dating_prompt_perfect_day
        "best_pair" -> R.string.dating_prompt_best_pair
        "spb_place" -> R.string.dating_prompt_spb_place
        "unpopular" -> R.string.dating_prompt_unpopular
        "geek_out" -> R.string.dating_prompt_geek_out
        "green_flag" -> R.string.dating_prompt_green_flag
        "after_bonch" -> R.string.dating_prompt_after_bonch
        "first_date" -> R.string.dating_prompt_first_date
        "learning" -> R.string.dating_prompt_learning
        "simple_joy" -> R.string.dating_prompt_simple_joy
        "song" -> R.string.dating_prompt_song
        "session_hack" -> R.string.dating_prompt_session_hack
        "looking_for" -> R.string.dating_prompt_looking_for
        "team_role" -> R.string.dating_prompt_team_role
        "two_truths" -> R.string.dating_prompt_two_truths
        "never" -> R.string.dating_prompt_never
        "travel" -> R.string.dating_prompt_travel
        "superpower" -> R.string.dating_prompt_superpower
        "weird_fact" -> R.string.dating_prompt_weird_fact
        "together" -> R.string.dating_prompt_together
        "worst_pair" -> R.string.dating_prompt_worst_pair
        "between_pairs" -> R.string.dating_prompt_between_pairs
        "food_near" -> R.string.dating_prompt_food_near
        "last_search" -> R.string.dating_prompt_last_search
        "stipend" -> R.string.dating_prompt_stipend
        "late_reason" -> R.string.dating_prompt_late_reason
        "rewatch" -> R.string.dating_prompt_rewatch
        "dont_argue" -> R.string.dating_prompt_dont_argue
        "screen_time" -> R.string.dating_prompt_screen_time
        else -> R.string.dating_prompt_unknown
    }

    @StringRes
    fun interestGroup(id: String): Int = when (id) {
        "tech" -> R.string.dating_interest_group_tech
        "creative" -> R.string.dating_interest_group_creative
        "sport" -> R.string.dating_interest_group_sport
        "city" -> R.string.dating_interest_group_city
        "home" -> R.string.dating_interest_group_home
        else -> R.string.dating_interest_group_mind
    }

    @StringRes
    fun interest(id: String): Int = when (id) {
        "programming" -> R.string.dating_interest_programming
        "gamedev" -> R.string.dating_interest_gamedev
        "hackathons" -> R.string.dating_interest_hackathons
        "networks" -> R.string.dating_interest_networks
        "robotics" -> R.string.dating_interest_robotics
        "ai" -> R.string.dating_interest_ai
        "design" -> R.string.dating_interest_design
        "security" -> R.string.dating_interest_security
        "radio" -> R.string.dating_interest_radio
        "electronics" -> R.string.dating_interest_electronics
        "music" -> R.string.dating_interest_music
        "guitar" -> R.string.dating_interest_guitar
        "singing" -> R.string.dating_interest_singing
        "photo" -> R.string.dating_interest_photo
        "drawing" -> R.string.dating_interest_drawing
        "writing" -> R.string.dating_interest_writing
        "theatre" -> R.string.dating_interest_theatre
        "dance" -> R.string.dating_interest_dance
        "video" -> R.string.dating_interest_video
        "crafts" -> R.string.dating_interest_crafts
        "gym" -> R.string.dating_interest_gym
        "running" -> R.string.dating_interest_running
        "football" -> R.string.dating_interest_football
        "basketball" -> R.string.dating_interest_basketball
        "volleyball" -> R.string.dating_interest_volleyball
        "swimming" -> R.string.dating_interest_swimming
        "climbing" -> R.string.dating_interest_climbing
        "cycling" -> R.string.dating_interest_cycling
        "yoga" -> R.string.dating_interest_yoga
        "esports" -> R.string.dating_interest_esports
        "snow" -> R.string.dating_interest_snow
        "martial_arts" -> R.string.dating_interest_martial_arts
        "table_tennis" -> R.string.dating_interest_table_tennis
        "walks" -> R.string.dating_interest_walks
        "coffee" -> R.string.dating_interest_coffee
        "museums" -> R.string.dating_interest_museums
        "concerts" -> R.string.dating_interest_concerts
        "standup" -> R.string.dating_interest_standup
        "bars" -> R.string.dating_interest_bars
        "rooftops" -> R.string.dating_interest_rooftops
        "parties" -> R.string.dating_interest_parties
        "food" -> R.string.dating_interest_food
        "quizzes" -> R.string.dating_interest_quizzes
        "movies" -> R.string.dating_interest_movies
        "series" -> R.string.dating_interest_series
        "anime" -> R.string.dating_interest_anime
        "books" -> R.string.dating_interest_books
        "boardgames" -> R.string.dating_interest_boardgames
        "videogames" -> R.string.dating_interest_videogames
        "cooking" -> R.string.dating_interest_cooking
        "plants" -> R.string.dating_interest_plants
        "cats" -> R.string.dating_interest_cats
        "dogs" -> R.string.dating_interest_dogs
        "travel" -> R.string.dating_interest_travel
        "hiking" -> R.string.dating_interest_hiking
        "languages" -> R.string.dating_interest_languages
        "science" -> R.string.dating_interest_science
        "history" -> R.string.dating_interest_history
        "psychology" -> R.string.dating_interest_psychology
        "volunteering" -> R.string.dating_interest_volunteering
        "startups" -> R.string.dating_interest_startups
        "chess" -> R.string.dating_interest_chess
        "cars" -> R.string.dating_interest_cars
        else -> R.string.dating_interest_fashion
    }
}

@get:StringRes
val DatingMode.titleRes: Int
    get() = when (this) {
        DatingMode.RELATIONSHIP -> R.string.dating_mode_relationship
        DatingMode.FRIENDSHIP -> R.string.dating_mode_friendship
        DatingMode.STUDY -> R.string.dating_mode_study
    }

@get:StringRes
val DatingMode.lookingForRes: Int
    get() = when (this) {
        DatingMode.RELATIONSHIP -> R.string.dating_looking_relationship
        DatingMode.FRIENDSHIP -> R.string.dating_looking_friendship
        DatingMode.STUDY -> R.string.dating_looking_study
    }

@get:StringRes
val DatingMode.subtitleRes: Int
    get() = when (this) {
        DatingMode.RELATIONSHIP -> R.string.dating_mode_relationship_subtitle
        DatingMode.FRIENDSHIP -> R.string.dating_mode_friendship_subtitle
        DatingMode.STUDY -> R.string.dating_mode_study_subtitle
    }

val DatingMode.icon: ImageVector
    @Composable get() = when (this) {
        DatingMode.RELATIONSHIP -> Icons.Outlined.FavoriteBorder
        DatingMode.FRIENDSHIP -> BonchIcons.Groups
        DatingMode.STUDY -> BonchIcons.School
    }

val DatingMode.selectedIcon: ImageVector
    @Composable get() = when (this) {
        DatingMode.RELATIONSHIP -> Icons.Filled.Favorite
        else -> icon
    }

@get:StringRes
val DatingGender.titleRes: Int
    get() = when (this) {
        DatingGender.MALE -> R.string.dating_gender_male
        DatingGender.FEMALE -> R.string.dating_gender_female
    }

@get:StringRes
val DatingAudience.titleRes: Int
    get() = when (this) {
        DatingAudience.MEN -> R.string.dating_audience_men
        DatingAudience.WOMEN -> R.string.dating_audience_women
        DatingAudience.EVERYONE -> R.string.dating_audience_everyone
    }

@Composable
fun yearsText(age: Int): String = pluralStringResource(R.plurals.dating_years, age, age)

@Composable
fun nameLine(profile: DatingProfile): String =
    if (profile.age > 0) stringResource(R.string.dating_name_age, profile.firstName, profile.age) else profile.firstName

fun nameLine(resources: Resources, profile: DatingProfile): String =
    if (profile.age > 0) resources.getString(R.string.dating_name_age, profile.firstName, profile.age) else profile.firstName

@Composable
fun academicLine(academic: DatingAcademic?): String? {
    academic ?: return null
    val parts = listOfNotNull(
        academic.faculty?.takeIf { it.isNotBlank() }?.let(::facultyShortName),
        academic.course?.let { stringResource(R.string.dating_course, it) },
    )
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

internal fun facultyShortName(name: String): String {
    val key = name.trim().lowercase().removePrefix("факультет").trim().replace(Regex("\\s+"), " ")
    return FacultyShortNames[key] ?: name.trim()
}

private val FacultyShortNames = mapOf(
    "инфокоммуникационных сетей и систем" to "ИКСС",
    "информационных технологий и программной инженерии" to "ИТПИ",
    "информационных систем и технологий" to "ИСиТ",
    "радиотехнологий связи" to "РТС",
    "цифровой экономики, управления и бизнес-информатики" to "ЦЭУБИ",
    "социальных цифровых технологий" to "СЦТ",
    "фундаментальной подготовки" to "ФФП",
)

private val ResetTime =DateTimeFormatter.ofPattern("H:mm")

fun resetTimeText(instant: Instant): String = ResetTime.format(instant.atZone(UniversityZone))

fun datingErrorText(resources: Resources, error: Throwable): String = when (error) {
    is DatingDraftInvalidException -> issueText(resources, error.issue)
    is DatingException.SignInRequired -> resources.getString(R.string.dating_error_sign_in)
    is DatingException.ProfileRequired -> resources.getString(R.string.dating_error_profile_required)
    is DatingException.QuotaExhausted -> resources.getString(R.string.dating_error_quota)
    is DatingException.NotFound -> resources.getString(R.string.dating_error_not_found)
    is DatingException.PhotoTooLarge -> resources.getString(R.string.dating_error_photo_large)
    is DatingException.Refused -> when {
        error.code == "photo_unreadable" -> resources.getString(R.string.dating_error_photo_unreadable)
        !error.serverMessage.isNullOrBlank() -> error.serverMessage
        else -> resources.getString(R.string.dating_error_refused)
    }
    is DatingException.Unavailable -> resources.getString(R.string.dating_error_unavailable)
    else -> resources.getString(R.string.dating_error_generic)
}

@Composable
fun datingErrorText(error: Throwable): String = datingErrorText(LocalResources.current, error)

fun issueText(resources: Resources, issue: DatingRules.Issue): String = when (issue) {
    DatingRules.Issue.NoModes -> resources.getString(R.string.dating_issue_modes)
    DatingRules.Issue.NoBirthDate -> resources.getString(R.string.dating_issue_birth)
    DatingRules.Issue.NoGender -> resources.getString(R.string.dating_issue_gender)
    DatingRules.Issue.NoAudience -> resources.getString(R.string.dating_issue_audience)
    DatingRules.Issue.NoPhotos -> resources.getString(R.string.dating_issue_photos)
    DatingRules.Issue.TooManyPhotos -> resources.getString(R.string.dating_issue_too_many_photos, DatingRules.MAX_PHOTOS)
    DatingRules.Issue.TooManyAnswers -> resources.getString(R.string.dating_issue_too_many_answers, DatingRules.MAX_ANSWERS)
    is DatingRules.Issue.AnswerTooLong -> resources.getString(R.string.dating_issue_answer_long, DatingRules.ANSWER_LIMIT)
    is DatingRules.Issue.EmptyAnswer -> resources.getString(R.string.dating_issue_answer_empty)
    DatingRules.Issue.TooManyInterests -> resources.getString(R.string.dating_issue_interests, DatingRules.MAX_INTERESTS)
    DatingRules.Issue.AboutTooLong -> resources.getString(R.string.dating_issue_about, DatingRules.ABOUT_LIMIT)
}
