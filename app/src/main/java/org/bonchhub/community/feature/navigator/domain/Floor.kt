package org.bonchhub.community.feature.navigator.domain

enum class Floor(val number: Int) {
    FIRST(1),
    SECOND(2),
    THIRD(3),
    FOURTH(4),
    FIFTH(5),
    SIXTH(6),
    SEVENTH(7),
    ;

    companion object {
        private val byNumber = entries.associateBy(Floor::number)

        fun of(number: Int): Floor? = byNumber[number]
    }
}
