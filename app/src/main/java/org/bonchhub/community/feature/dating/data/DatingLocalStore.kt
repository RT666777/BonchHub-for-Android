package org.bonchhub.community.feature.dating.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import org.bonchhub.community.feature.dating.domain.DatingAudience
import org.bonchhub.community.feature.dating.domain.DatingFilters
import org.bonchhub.community.feature.dating.domain.DatingGender
import org.bonchhub.community.feature.dating.domain.DatingMode
import org.bonchhub.community.feature.dating.domain.DatingPhoto
import org.bonchhub.community.feature.dating.domain.DatingProfileDraft
import org.bonchhub.community.feature.dating.domain.DatingPromptAnswer
import org.bonchhub.community.feature.dating.domain.DatingRules
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

private val Context.datingDataStore: DataStore<Preferences> by preferencesDataStore(name = "dating")

@Singleton
class DatingLocalStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun filters(userId: String): DatingFilters {
        val raw = context.datingDataStore.data.first()[filtersKey(userId)] ?: return DatingFilters()
        val stored = runCatching { json.decodeFromString(StoredFilters.serializer(), raw) }.getOrNull()
            ?: return DatingFilters()
        return DatingRules.clampFilters(
            DatingFilters(
                mode = DatingMode.of(stored.mode),
                ageMin = stored.ageMin,
                ageMax = stored.ageMax,
                verifiedOnly = stored.verifiedOnly,
                courses = stored.courses.toSet(),
            ),
        )
    }

    suspend fun saveFilters(userId: String, filters: DatingFilters) {
        val stored = StoredFilters(
            mode = filters.mode?.wireName,
            ageMin = filters.ageMin,
            ageMax = filters.ageMax,
            verifiedOnly = filters.verifiedOnly,
            courses = filters.courses.sorted(),
        )
        context.datingDataStore.edit { it[filtersKey(userId)] = json.encodeToString(StoredFilters.serializer(), stored) }
    }

    suspend fun wizard(userId: String, keepPhoto: (DatingPhoto) -> Boolean): StoredWizard {
        val raw = context.datingDataStore.data.first()[wizardKey(userId)] ?: return StoredWizard()
        val stored = runCatching { json.decodeFromString(StoredWizardDto.serializer(), raw) }.getOrNull()
            ?: return StoredWizard()
        val draft = DatingProfileDraft(
            modes = stored.modes.mapNotNull(DatingMode::of),
            birthDate = stored.birthDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            gender = DatingGender.of(stored.gender),
            audience = DatingAudience.of(stored.audience),
            photos = stored.photos.map { DatingPhoto(it.id, it.url, it.fullUrl ?: it.url) }.filter(keepPhoto),
            answers = stored.answers.map { DatingPromptAnswer(it.promptId, it.answer) },
            interestIds = stored.interestIds,
            about = stored.about,
            showsAcademic = stored.showsAcademic,
            hidesFromClassmates = stored.hidesFromClassmates,
        )
        return StoredWizard(draft, DatingRules.WizardStep.entries.firstOrNull { it.name == stored.step })
    }

    suspend fun saveWizard(userId: String, draft: DatingProfileDraft, step: DatingRules.WizardStep?) {
        val stored = StoredWizardDto(
            modes = draft.modes.map { it.wireName },
            birthDate = draft.birthDate?.toString(),
            gender = draft.gender?.wireName,
            audience = draft.audience?.wireName,
            photos = draft.photos.map { StoredPhoto(it.id, it.url, it.fullUrl) },
            answers = draft.answers.map { StoredAnswer(it.promptId, it.answer) },
            interestIds = draft.interestIds,
            about = draft.about,
            showsAcademic = draft.showsAcademic,
            hidesFromClassmates = draft.hidesFromClassmates,
            step = step?.name,
        )
        context.datingDataStore.edit { it[wizardKey(userId)] = json.encodeToString(StoredWizardDto.serializer(), stored) }
    }

    suspend fun clearWizard(userId: String) {
        context.datingDataStore.edit { it.remove(wizardKey(userId)) }
    }

    suspend fun eraseAll() {
        context.datingDataStore.edit { it.clear() }
    }

    private fun filtersKey(userId: String) = stringPreferencesKey("filters.$userId")
    private fun wizardKey(userId: String) = stringPreferencesKey("wizard.$userId")
}

data class StoredWizard(
    val draft: DatingProfileDraft = DatingProfileDraft(),
    val step: DatingRules.WizardStep? = null,
)

@Serializable
private data class StoredFilters(
    val mode: String? = null,
    val ageMin: Int = DatingRules.FILTER_AGE_MIN,
    val ageMax: Int = DatingRules.FILTER_AGE_MAX,
    val verifiedOnly: Boolean = false,
    val courses: List<Int> = emptyList(),
)

@Serializable
private data class StoredPhoto(val id: String, val url: String, val fullUrl: String? = null)

@Serializable
private data class StoredAnswer(val promptId: String, val answer: String)

@Serializable
private data class StoredWizardDto(
    val modes: List<String> = emptyList(),
    val birthDate: String? = null,
    val gender: String? = null,
    val audience: String? = null,
    val photos: List<StoredPhoto> = emptyList(),
    val answers: List<StoredAnswer> = emptyList(),
    val interestIds: List<String> = emptyList(),
    val about: String = "",
    val showsAcademic: Boolean = true,
    val hidesFromClassmates: Boolean = false,
    val step: String? = null,
)
