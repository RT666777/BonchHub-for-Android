package org.bonchhub.community.feature.spotlight.domain

data class SpotlightForm(
    val fields: List<SpotlightFormField>,
    val submitTitle: String?,
    val successTitle: String?,
    val successBody: String?,
)

data class SpotlightFormField(
    val key: String,
    val kind: SpotlightFieldKind,
    val label: String,
    val placeholder: String?,
    val required: Boolean,
    val options: List<String>,
    val value: SpotlightAnswer?,
)

enum class SpotlightFieldKind {
    EMAIL,
    PHONE,

    TEXT,

    LONG_TEXT,

    CHOICE,

    CONSENT,
    ;

    val isTyped: Boolean get() = this != CHOICE && this != CONSENT

    companion object {
        fun ofWire(raw: String): SpotlightFieldKind = when (raw) {
            "email" -> EMAIL
            "phone" -> PHONE
            "longText" -> LONG_TEXT
            "choice" -> CHOICE
            "consent" -> CONSENT
            else -> TEXT
        }
    }
}

sealed interface SpotlightAnswer {
    data class Text(val text: String) : SpotlightAnswer

    data class Flag(val value: Boolean) : SpotlightAnswer
}

enum class SpotlightOutcome {
    DISMISSED,

    ACTION,

    SUBMITTED,
    ;

    val event: SpotlightEvent?
        get() = when (this) {
            DISMISSED -> SpotlightEvent.DISMISSED
            ACTION -> SpotlightEvent.ACTION
            SUBMITTED -> null
        }
}
