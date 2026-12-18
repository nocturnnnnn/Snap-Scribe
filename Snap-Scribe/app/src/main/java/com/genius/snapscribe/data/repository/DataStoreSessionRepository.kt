package com.genius.snapscribe.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.genius.snapscribe.domain.model.BillingCycle
import com.genius.snapscribe.domain.model.Session
import com.genius.snapscribe.domain.model.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "snapscribe_session",
)

@Serializable
private data class StoredSession(
    val type: String,
    val name: String = "",
    val handle: String = "",
    val email: String = "",
    val phone: String = "",
    val memberSince: String = "",
    val emailVerified: Boolean = true,
    val hasUsedTrial: Boolean = false,
    val cycle: String = BillingCycle.MONTHLY.name,
    val renewsAt: String = "",
    val inTrial: Boolean = false,
)

class DataStoreSessionRepository(
    context: Context,
) : SessionRepository {

    private val dataStore = context.applicationContext.sessionDataStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    private val _session = MutableStateFlow<Session>(Session.Guest)
    override val session: StateFlow<Session> = _session.asStateFlow()

    init {
        scope.launch {
            val prefs = dataStore.data
                .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
                .first()
            prefs[KEY_SESSION]?.let { raw ->
                runCatching { decodeSession(raw) }.getOrNull()?.let { loaded ->
                    _session.value = loaded
                }
            }
        }
    }

    override suspend fun signIn(email: String, password: String) {
        val cleanEmail = email.trim().ifEmpty { "pengguna@email.com" }
        val localPart = cleanEmail.substringBefore('@')
            .replace('.', ' ')
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part ->
                part.replaceFirstChar { it.uppercaseChar() }
            }
            .ifBlank { "Pengguna" }

        saveAndEmit(
            Session.FreeAccount(
                user = UserProfile(
                    name = localPart,
                    handle = "@${cleanEmail.substringBefore('@').lowercase()}",
                    email = cleanEmail,
                    phone = "+62 812-3456-7890",
                    memberSince = "2026",
                ),
                hasUsedTrial = false,
            ),
        )
    }

    override suspend fun signInWithGoogle() {
        saveAndEmit(
            Session.FreeAccount(
                user = UserProfile(
                    name = "Pengguna Google",
                    handle = "@snapscribe",
                    email = "snapscribe@gmail.com",
                    phone = "+62 812-3456-7890",
                    memberSince = "2026",
                ),
                hasUsedTrial = false,
            ),
        )
    }

    override suspend fun register(name: String, email: String, password: String) {
        val cleanName = name.trim().ifBlank { "Pengguna Baru" }
        val cleanEmail = email.trim()
        saveAndEmit(
            Session.FreeAccount(
                user = UserProfile(
                    name = cleanName,
                    handle = "@${cleanName.lowercase().replace(Regex("[^a-z0-9]"), "")}",
                    email = cleanEmail,
                    phone = "+62 812-0000-0000",
                    memberSince = "2026",
                ),
                hasUsedTrial = false,
            ),
        )
    }

    override suspend fun continueOffline() {
        saveAndEmit(Session.Guest)
    }

    override suspend fun signOut() {
        saveAndEmit(Session.Guest)
    }

    override suspend fun startTrial(cycle: BillingCycle) {
        val user = extractUser() ?: return
        saveAndEmit(
            Session.Pro(
                user = user,
                cycle = cycle,
                renewsAt = "7 hari lagi",
                inTrial = true,
            ),
        )
    }

    override suspend fun subscribe(cycle: BillingCycle) {
        val user = extractUser() ?: return
        saveAndEmit(
            Session.Pro(
                user = user,
                cycle = cycle,
                renewsAt = if (cycle == BillingCycle.YEARLY) "1 Tahun" else "1 Bulan",
                inTrial = false,
            ),
        )
    }

    override suspend fun cancelSubscription() {
        val current = _session.value
        if (current is Session.Pro) {
            saveAndEmit(
                Session.FreeAccount(
                    user = current.user,
                    hasUsedTrial = true,
                ),
            )
        }
    }

    private suspend fun saveAndEmit(next: Session) {
        _session.value = next
        val encoded = encodeSession(next)
        dataStore.edit { prefs ->
            prefs[KEY_SESSION] = encoded
        }
    }

    private fun extractUser(): UserProfile? = when (val current = _session.value) {
        Session.Guest -> null
        is Session.FreeAccount -> current.user
        is Session.Pro -> current.user
    }

    private fun encodeSession(session: Session): String {
        val dto = when (session) {
            Session.Guest -> StoredSession(type = "GUEST")
            is Session.FreeAccount -> StoredSession(
                type = "FREE",
                name = session.user.name,
                handle = session.user.handle,
                email = session.user.email,
                phone = session.user.phone,
                memberSince = session.user.memberSince,
                emailVerified = session.user.emailVerified,
                hasUsedTrial = session.hasUsedTrial,
            )
            is Session.Pro -> StoredSession(
                type = "PRO",
                name = session.user.name,
                handle = session.user.handle,
                email = session.user.email,
                phone = session.user.phone,
                memberSince = session.user.memberSince,
                emailVerified = session.user.emailVerified,
                cycle = session.cycle.name,
                renewsAt = session.renewsAt,
                inTrial = session.inTrial,
            )
        }
        return json.encodeToString(dto)
    }

    private fun decodeSession(raw: String): Session {
        val dto = json.decodeFromString<StoredSession>(raw)
        val user = UserProfile(
            name = dto.name,
            handle = dto.handle,
            email = dto.email,
            phone = dto.phone,
            memberSince = dto.memberSince,
            emailVerified = dto.emailVerified,
        )
        return when (dto.type) {
            "FREE" -> Session.FreeAccount(user = user, hasUsedTrial = dto.hasUsedTrial)
            "PRO" -> Session.Pro(
                user = user,
                cycle = runCatching { BillingCycle.valueOf(dto.cycle) }.getOrDefault(BillingCycle.MONTHLY),
                renewsAt = dto.renewsAt,
                inTrial = dto.inTrial,
            )
            else -> Session.Guest
        }
    }

    private companion object {
        val KEY_SESSION = stringPreferencesKey("session_json")
    }
}
