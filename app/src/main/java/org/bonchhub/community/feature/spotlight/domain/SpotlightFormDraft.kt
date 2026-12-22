package org.bonchhub.community.feature.spotlight.domain

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException

data class SpotlightFormDraft(
    val form: SpotlightForm,
    val phase: Phase,
    val texts: Map<String, String>,
    val flags: Map<String, Boolean>,
    val errors: Map<String, SpotlightFieldError>,
    val generalError: SpotlightRefusal?,
    val rejections: Int,
    private val triedToSend: Boolean,
    private val initialTexts: Map<String, String>,
    private val initialFlags: Map<String, Boolean>,
) {
    enum class Phase { EDITING, SENDING, SENT }

    val hasUnsentChanges: Boolean
        get() = phase != Phase.SENT && (texts != initialTexts || flags != initialFlags)

    val isLocked: Boolean get() = phase != Phase.EDITING

    fun text(key: String): String = texts[key].orEmpty()

    fun flag(key: String): Boolean = flags[key] ?: false

    fun withText(key: String, value: String): SpotlightFormDraft {
        if (isLocked || texts[key] == value) return this
        return copy(texts = texts + (key to value)).cleared(key)
    }

    fun select(key: String, option: String): SpotlightFormDraft {
        if (isLocked) return this
        val next = if (texts[key] == option) "" else option
        return copy(texts = texts + (key to next)).cleared(key)
    }

    fun toggle(key: String): SpotlightFormDraft {
        if (isLocked) return this
        return copy(flags = flags + (key to !flag(key))).cleared(key)
    }

    fun leave(key: String): SpotlightFormDraft {
        val field = field(key) ?: return this
        val value = text(key)
        if (!triedToSend && value.isBlank()) return this
        val problem = fieldProblem(field, value, flags[key]) ?: return this
        return copy(errors = errors + (key to SpotlightFieldError.Rule(problem)))
    }

    private fun cleared(key: String): SpotlightFormDraft =
        if (key !in errors && generalError == null) this else copy(errors = errors - key, generalError = null)

    private fun field(key: String): SpotlightFormField? = form.fields.firstOrNull { it.key == key }

    fun submitted(): Submission {
        if (phase != Phase.EDITING) return Submission(this, null)
        val problems = form.fields.mapNotNull { field ->
            fieldProblem(field, text(field.key), flags[field.key])?.let { field.key to SpotlightFieldError.Rule(it) }
        }.toMap()
        if (problems.isNotEmpty()) {
            val first = form.fields.first { it.key in problems }.key
            return Submission(
                copy(errors = problems, generalError = null, triedToSend = true, rejections = rejections + 1),
                first,
            )
        }
        return Submission(copy(phase = Phase.SENDING, generalError = null, triedToSend = true), null)
    }

    data class Submission(val draft: SpotlightFormDraft, val firstProblem: String?)

    fun sent(): SpotlightFormDraft = copy(phase = Phase.SENT)

    fun restored(texts: Map<String, String>, flags: Map<String, Boolean>, sent: Boolean): SpotlightFormDraft = copy(
        texts = this.texts + texts.filterKeys { it in this.texts },
        flags = this.flags + flags.filterKeys { it in this.flags },
        phase = if (sent) Phase.SENT else Phase.EDITING,
    )

    fun rejected(refusal: SpotlightRefusal): Submission {
        val base = copy(phase = Phase.EDITING, rejections = rejections + 1)
        val key = (refusal as? SpotlightRefusal.Server)?.field
        if (key != null && field(key) != null) {
            return Submission(base.copy(errors = errors + (key to SpotlightFieldError.Server(refusal.message))), key)
        }
        return Submission(base.copy(generalError = refusal), null)
    }

    fun answers(): Map<String, SpotlightAnswer> = buildMap {
        for (field in form.fields) {
            if (field.kind == SpotlightFieldKind.CONSENT) {
                put(field.key, SpotlightAnswer.Flag(flag(field.key)))
                continue
            }
            val value = cleanedAnswer(text(field.key), field.kind)
            if (value.isNotEmpty()) put(field.key, SpotlightAnswer.Text(value))
        }
    }

    companion object {
        fun of(form: SpotlightForm): SpotlightFormDraft {
            val texts = mutableMapOf<String, String>()
            val flags = mutableMapOf<String, Boolean>()
            for (field in form.fields) {
                if (field.kind == SpotlightFieldKind.CONSENT) {
                    flags[field.key] = (field.value as? SpotlightAnswer.Flag)?.value ?: false
                } else {
                    var value = (field.value as? SpotlightAnswer.Text)?.text.orEmpty()
                    if (field.kind == SpotlightFieldKind.CHOICE && value !in field.options) value = ""
                    texts[field.key] = value
                }
            }
            return SpotlightFormDraft(
                form = form,
                phase = Phase.EDITING,
                texts = texts,
                flags = flags,
                errors = emptyMap(),
                generalError = null,
                rejections = 0,
                triedToSend = false,
                initialTexts = texts.toMap(),
                initialFlags = flags.toMap(),
            )
        }
    }
}

sealed interface SpotlightFieldError {
    data class Rule(val problem: SpotlightFieldProblem) : SpotlightFieldError

    data class Server(val message: String) : SpotlightFieldError
}

enum class SpotlightFieldProblem {
    CONSENT_REQUIRED,
    CHOICE_REQUIRED,
    EMAIL_REQUIRED,
    PHONE_REQUIRED,
    REQUIRED,
    TOO_LONG,
    EMAIL_TYPO,
    PHONE_TYPO,
}

sealed interface SpotlightRefusal {
    data class Server(val message: String, val field: String?) : SpotlightRefusal

    data object FormClosed : SpotlightRefusal

    data object ServerDown : SpotlightRefusal

    data object SignedOut : SpotlightRefusal

    data object Offline : SpotlightRefusal

    data object AlreadyShown : SpotlightRefusal

    data object Failed : SpotlightRefusal
}

fun spotlightRefusalOf(error: Throwable): SpotlightRefusal = when {
    error.isShownAsRateLimitAlert -> SpotlightRefusal.AlreadyShown
    error is ApiException -> {
        val message = error.serverMessage?.trim().orEmpty()
        when {
            error.statusCode < 500 && error.code != null && message.isNotEmpty() && error.code != "no_form" ->
                SpotlightRefusal.Server(message, error.detailField())
            error.statusCode == 404 || error.statusCode == 409 -> SpotlightRefusal.FormClosed
            error.isUnauthorized -> SpotlightRefusal.SignedOut
            else -> SpotlightRefusal.ServerDown
        }
    }
    error is IOException -> SpotlightRefusal.Offline
    else -> SpotlightRefusal.Failed
}

private fun ApiException.detailField(): String? =
    (detail?.get("field") as? JsonPrimitive)
        ?.takeIf { it.isString }
        ?.content

fun answerLimit(kind: SpotlightFieldKind): Int? = when (kind) {
    SpotlightFieldKind.EMAIL -> 254
    SpotlightFieldKind.PHONE -> 32
    SpotlightFieldKind.TEXT -> 200
    SpotlightFieldKind.LONG_TEXT -> 1000
    SpotlightFieldKind.CHOICE, SpotlightFieldKind.CONSENT -> null
}

fun cleanedAnswer(text: String, kind: SpotlightFieldKind): String = when (kind) {
    SpotlightFieldKind.EMAIL -> text.filterNot(Char::isWhitespace)
    SpotlightFieldKind.LONG_TEXT -> text.trim()
    else -> foldSpaces(text)
}

private fun foldSpaces(text: String): String = buildString {
    var pendingSpace = false
    for (char in text) {
        if (char.isWhitespace()) {
            pendingSpace = isNotEmpty()
        } else {
            if (pendingSpace) append(' ')
            pendingSpace = false
            append(char)
        }
    }
}

fun fieldProblem(field: SpotlightFormField, text: String, flag: Boolean?): SpotlightFieldProblem? {
    if (field.kind == SpotlightFieldKind.CONSENT) {
        return if (field.required && flag != true) SpotlightFieldProblem.CONSENT_REQUIRED else null
    }
    val value = cleanedAnswer(text, field.kind)
    if (value.isEmpty()) {
        if (!field.required) return null
        return when (field.kind) {
            SpotlightFieldKind.CHOICE -> SpotlightFieldProblem.CHOICE_REQUIRED
            SpotlightFieldKind.EMAIL -> SpotlightFieldProblem.EMAIL_REQUIRED
            SpotlightFieldKind.PHONE -> SpotlightFieldProblem.PHONE_REQUIRED
            else -> SpotlightFieldProblem.REQUIRED
        }
    }
    val limit = answerLimit(field.kind)
    if (limit != null && value.codePointCount(0, value.length) > limit) return SpotlightFieldProblem.TOO_LONG
    return when (field.kind) {
        SpotlightFieldKind.EMAIL -> if (isEmailAddress(value)) null else SpotlightFieldProblem.EMAIL_TYPO
        SpotlightFieldKind.PHONE -> if (isPhoneNumber(value)) null else SpotlightFieldProblem.PHONE_TYPO
        SpotlightFieldKind.CHOICE -> if (value in field.options) null else SpotlightFieldProblem.CHOICE_REQUIRED
        else -> null
    }
}

internal fun isEmailAddress(value: String): Boolean = EMAIL.matches(value)

internal fun isPhoneNumber(value: String): Boolean {
    val body = value.removePrefix("+")
    if (body.isEmpty()) return false
    val allowed = body.all { it.isDigit() || it.isWhitespace() || it in PHONE_PUNCTUATION }
    return allowed && body.count(Char::isDigit) in 6..15
}

private val EMAIL = Regex("""[^@\s]{1,64}@[^@\s]+\.[^@\s.]{2,}""")
private const val PHONE_PUNCTUATION = "()-."
