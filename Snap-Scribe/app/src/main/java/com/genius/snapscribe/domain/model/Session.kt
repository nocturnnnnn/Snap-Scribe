package com.genius.snapscribe.domain.model


data class UserProfile(
    val name: String,
    val handle: String,
    val email: String,
    val phone: String,
    val memberSince: String,
    val emailVerified: Boolean = true,
) {
    val initials: String
        get() = name.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifEmpty { "S" }
}

sealed interface Session {
    data object Guest : Session

    data class FreeAccount(val user: UserProfile) : Session
}
