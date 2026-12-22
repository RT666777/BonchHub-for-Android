package org.bonchhub.community.feature.awards.domain

sealed class AwardsError : Exception() {
    data class PinLimitReached(val limit: Int) : AwardsError()

    data class CardStickerLimitReached(val limit: Int) : AwardsError()

    data object NotFound : AwardsError() {
        private fun readResolve(): Any = NotFound
    }

    data object Unavailable : AwardsError() {
        private fun readResolve(): Any = Unavailable
    }

    data class Refused(val text: String) : AwardsError()
}
