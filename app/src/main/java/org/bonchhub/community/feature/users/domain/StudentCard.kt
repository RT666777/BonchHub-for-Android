package org.bonchhub.community.feature.users.domain

fun studentCardNumber(userId: String, digits: Int = STUDENT_CARD_DIGITS): String? {
    val trimmed = userId.trim()
    if (trimmed.isEmpty()) return null

    var hash = FNV_OFFSET_BASIS
    for (byte in trimmed.encodeToByteArray()) {
        hash = (hash xor byte.toUByte().toULong()) * FNV_PRIME
    }
    var modulo = 1uL
    repeat(digits) { modulo *= 10uL }
    return (hash % modulo).toString().padStart(digits, '0')
}

fun studentCardRole(roleName: String?): String? {
    val trimmed = roleName?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.equals(NO_ROLE_NAME, ignoreCase = true)) return null
    return trimmed
}

private const val STUDENT_CARD_DIGITS = 9
private const val FNV_OFFSET_BASIS = 1469598103934665603uL
private const val FNV_PRIME = 1099511628211uL
private const val NO_ROLE_NAME = "Пользователь"
