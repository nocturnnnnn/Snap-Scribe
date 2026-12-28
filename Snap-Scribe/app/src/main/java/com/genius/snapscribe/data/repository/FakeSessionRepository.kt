package com.genius.snapscribe.data.repository

import com.genius.snapscribe.domain.model.Session
import com.genius.snapscribe.domain.model.UserProfile
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeSessionRepository(
    initialSession: Session = Session.Guest,
    private val delayMs: Long = 600L,
) : SessionRepository {

    private val _session = MutableStateFlow(initialSession)
    override val session: StateFlow<Session> = _session.asStateFlow()

    override suspend fun signIn(email: String, password: String) {
        if (delayMs > 0L) delay(delayMs)
        val cleanEmail = email.trim().ifEmpty { "budi.santoso@email.com" }
        val localPart = cleanEmail.substringBefore('@')
            .replace('.', ' ')
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part ->
                part.replaceFirstChar { it.uppercaseChar() }
            }
            .ifBlank { "Budi Santoso" }

        _session.value = Session.FreeAccount(
            user = UserProfile(
                name = localPart,
                handle = "@${cleanEmail.substringBefore('@').lowercase()}",
                email = cleanEmail,
                phone = "+62 812-3456-7890",
                memberSince = "Nov 2024",
            ),
        )
    }

    override suspend fun signInWithGoogle() {
        if (delayMs > 0L) delay(delayMs)
        _session.value = Session.FreeAccount(
            user = UserProfile(
                name = "Budi Santoso",
                handle = "@budisantoso",
                email = "budi.santoso@gmail.com",
                phone = "+62 812-3456-7890",
                memberSince = "Nov 2024",
            ),
        )
    }

    override suspend fun register(name: String, email: String, password: String) {
        if (delayMs > 0L) delay(delayMs)
        val cleanName = name.trim().ifBlank { "Pengguna Baru" }
        val cleanEmail = email.trim()
        _session.value = Session.FreeAccount(
            user = UserProfile(
                name = cleanName,
                handle = "@${cleanName.lowercase().replace(Regex("[^a-z0-9]"), "")}",
                email = cleanEmail,
                phone = "+62 812-0000-0000",
                memberSince = "Nov 2026",
            ),
        )
    }

    override suspend fun continueOffline() {
        _session.value = Session.Guest
    }

    override suspend fun signOut() {
        _session.value = Session.Guest
    }

}
