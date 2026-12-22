package id.mamin.markas.data

import id.mamin.markas.BuildConfig
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONObject

/**
 * Repository for the team feature. The UI talks only to this class, never to
 * Supabase directly. Session tokens persist in the local DataStore store and
 * refresh automatically shortly before they expire.
 */
class TeamRepository(
    private val store: MarkasStore,
    private val client: SupabaseClient = SupabaseClient(
        baseUrl = BuildConfig.SUPABASE_URL,
        publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY
    )
) {
    val isConfigured: Boolean get() = client.isConfigured

    val session: Flow<TeamSession?> = store.teamSession

    suspend fun signUp(
        email: String,
        password: String,
        displayName: String
    ): TeamResult<TeamSession> {
        if (!isConfigured) return notConfigured()
        val cleanEmail = email.trim()
        val cleanName = displayName.trim()
        validateCredentials(cleanEmail, password)?.let { return it }
        if (cleanName.isBlank()) {
            return failure(TeamErrorKind.VALIDATION, "Display name is required.")
        }
        return try {
            val response = client.authPost(
                path = "/signup",
                payload = JSONObject()
                    .put("email", cleanEmail)
                    .put("password", password)
                    .put("data", JSONObject().put("display_name", cleanName))
            )
            if (!response.isSuccess) return authFailure(response)
            val session = parseSession(response.jsonObject(), fallbackName = cleanName)
                ?: return failure(
                    TeamErrorKind.EMAIL_CONFIRMATION,
                    "Confirm your email, then sign in."
                )
            store.saveTeamSession(session)
            upsertProfile(session, cleanName)
            TeamResult.Success(session)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    suspend fun signIn(email: String, password: String): TeamResult<TeamSession> {
        if (!isConfigured) return notConfigured()
        val cleanEmail = email.trim()
        validateCredentials(cleanEmail, password)?.let { return it }
        return try {
            val response = client.authPost(
                path = "/token?grant_type=password",
                payload = JSONObject()
                    .put("email", cleanEmail)
                    .put("password", password)
            )
            if (!response.isSuccess) return authFailure(response)
            val parsed = parseSession(response.jsonObject(), fallbackName = "")
                ?: return failure(TeamErrorKind.AUTH, "Sign-in did not return a session.")
            store.saveTeamSession(parsed)
            val session = ensureProfile(parsed)
            store.saveTeamSession(session)
            TeamResult.Success(session)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    suspend fun signOut(): TeamResult<Unit> {
        val current = store.teamSession.first()
        if (current != null && isConfigured) {
            try {
                client.authPost(path = "/logout", payload = JSONObject(), accessToken = current.accessToken)
            } catch (e: Exception) {
                // Local sign-out still proceeds, the token expires on its own.
            }
        }
        store.clearTeamSession()
        return TeamResult.Success(Unit)
    }

    suspend fun listMyTeams(): TeamResult<List<Team>> {
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return result
        }
        return try {
            val teamsResponse = client.restGet(
                "/teams?select=id,name,owner_id,created_at&order=created_at.asc",
                session.accessToken
            )
            if (!teamsResponse.isSuccess) return serverFailure(teamsResponse)
            val rolesResponse = client.restGet(
                "/team_members?select=team_id,role" +
                    "&user_id=eq.${SupabaseClient.encode(session.userId)}",
                session.accessToken
            )
            val roles = mutableMapOf<String, String>()
            if (rolesResponse.isSuccess) {
                val array = rolesResponse.jsonArray()
                if (array != null) {
                    for (i in 0 until array.length()) {
                        val row = array.optJSONObject(i) ?: continue
                        roles[row.optString("team_id")] = row.optString("role", "member")
                    }
                }
            }
            val teams = mutableListOf<Team>()
            val array = teamsResponse.jsonArray()
            if (array != null) {
                for (i in 0 until array.length()) {
                    val row = array.optJSONObject(i) ?: continue
                    val id = row.optString("id")
                    if (id.isBlank()) continue
                    val ownerId = row.optString("owner_id")
                    teams += Team(
                        id = id,
                        name = row.optString("name"),
                        ownerId = ownerId,
                        createdAt = row.optString("created_at"),
                        myRole = roles[id]
                            ?: if (ownerId == session.userId) "owner" else "member"
                    )
                }
            }
            TeamResult.Success(teams)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    suspend fun createTeam(name: String): TeamResult<Team> {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            return failure(TeamErrorKind.VALIDATION, "Team name is required.")
        }
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return result
        }
        return try {
            val response = client.restPost(
                pathAndQuery = "/teams",
                payload = JSONObject()
                    .put("name", cleanName)
                    .put("owner_id", session.userId),
                accessToken = session.accessToken,
                prefer = "return=representation"
            )
            if (!response.isSuccess) return serverFailure(response)
            val row = response.jsonArray()?.optJSONObject(0)
                ?: return failure(TeamErrorKind.SERVER, "Team was created without a response.")
            val team = Team(
                id = row.optString("id"),
                name = row.optString("name", cleanName),
                ownerId = row.optString("owner_id", session.userId),
                createdAt = row.optString("created_at"),
                myRole = "owner"
            )
            if (team.id.isBlank()) {
                return failure(TeamErrorKind.SERVER, "Team was created without an ID.")
            }
            val membership = client.restPost(
                pathAndQuery = "/team_members?on_conflict=team_id,user_id",
                payload = JSONObject()
                    .put("team_id", team.id)
                    .put("user_id", session.userId)
                    .put("role", "owner"),
                accessToken = session.accessToken,
                prefer = "resolution=ignore-duplicates,return=minimal"
            )
            if (!membership.isSuccess) return serverFailure(membership)
            TeamResult.Success(team)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    suspend fun joinTeam(teamId: String): TeamResult<Team> {
        val cleanId = teamId.trim()
        if (!isUuid(cleanId)) {
            return failure(TeamErrorKind.VALIDATION, "Team ID is not a valid ID.")
        }
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return result
        }
        return try {
            val membership = client.restPost(
                pathAndQuery = "/team_members?on_conflict=team_id,user_id",
                payload = JSONObject()
                    .put("team_id", cleanId)
                    .put("user_id", session.userId)
                    .put("role", "member"),
                accessToken = session.accessToken,
                prefer = "resolution=ignore-duplicates,return=minimal"
            )
            if (!membership.isSuccess) return serverFailure(membership)
            val response = client.restGet(
                "/teams?select=id,name,owner_id,created_at" +
                    "&id=eq.${SupabaseClient.encode(cleanId)}",
                session.accessToken
            )
            if (!response.isSuccess) return serverFailure(response)
            val row = response.jsonArray()?.optJSONObject(0)
                ?: return failure(TeamErrorKind.SERVER, "Joined, but the team could not be loaded.")
            TeamResult.Success(
                Team(
                    id = row.optString("id", cleanId),
                    name = row.optString("name"),
                    ownerId = row.optString("owner_id"),
                    createdAt = row.optString("created_at"),
                    myRole = if (row.optString("owner_id") == session.userId) "owner" else "member"
                )
            )
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    suspend fun listMembers(teamId: String): TeamResult<List<TeamMember>> {
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return result
        }
        return try {
            val response = client.restGet(
                "/team_members?select=user_id,role,joined_at,profiles(display_name)" +
                    "&team_id=eq.${SupabaseClient.encode(teamId)}" +
                    "&order=joined_at.asc",
                session.accessToken
            )
            if (!response.isSuccess) return serverFailure(response)
            val members = mutableListOf<TeamMember>()
            val array = response.jsonArray()
            if (array != null) {
                for (i in 0 until array.length()) {
                    val row = array.optJSONObject(i) ?: continue
                    val userId = row.optString("user_id")
                    if (userId.isBlank()) continue
                    val profileName = row.optJSONObject("profiles")
                        ?.optString("display_name")
                        ?.trim()
                        .orEmpty()
                    members += TeamMember(
                        userId = userId,
                        displayName = profileName.ifBlank {
                            if (userId == session.userId) {
                                session.displayName.ifBlank { session.email }
                            } else {
                                userId.take(8)
                            }
                        },
                        role = row.optString("role", "member"),
                        joinedAt = row.optString("joined_at")
                    )
                }
            }
            TeamResult.Success(members)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    // --- Session handling ---

    private suspend fun validSession(): TeamResult<TeamSession> {
        if (!isConfigured) return notConfigured()
        val current = store.teamSession.first()
            ?: return failure(TeamErrorKind.SESSION_EXPIRED, "You are signed out.")
        val nowSeconds = System.currentTimeMillis() / 1000
        if (!current.isExpiringSoon(nowSeconds)) return TeamResult.Success(current)
        if (current.refreshToken.isBlank()) {
            store.clearTeamSession()
            return failure(TeamErrorKind.SESSION_EXPIRED, "Session expired, sign in again.")
        }
        return try {
            val response = client.authPost(
                path = "/token?grant_type=refresh_token",
                payload = JSONObject().put("refresh_token", current.refreshToken)
            )
            if (!response.isSuccess) {
                store.clearTeamSession()
                return failure(TeamErrorKind.SESSION_EXPIRED, "Session expired, sign in again.")
            }
            val refreshed = parseSession(response.jsonObject(), fallbackName = current.displayName)
            if (refreshed == null) {
                store.clearTeamSession()
                return failure(TeamErrorKind.SESSION_EXPIRED, "Session expired, sign in again.")
            }
            val merged = refreshed.copy(
                displayName = refreshed.displayName.ifBlank { current.displayName },
                email = refreshed.email.ifBlank { current.email }
            )
            store.saveTeamSession(merged)
            TeamResult.Success(merged)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    private fun parseSession(obj: JSONObject?, fallbackName: String): TeamSession? {
        if (obj == null) return null
        val accessToken = obj.optString("access_token")
        if (accessToken.isBlank()) return null
        val user = obj.optJSONObject("user")
        val userId = user?.optString("id").orEmpty()
        if (userId.isBlank()) return null
        val email = user?.optString("email").orEmpty()
        val metadataName = user?.optJSONObject("user_metadata")
            ?.optString("display_name")
            ?.trim()
            .orEmpty()
        val expiresAt = obj.optLong("expires_at", 0L).takeIf { it > 0 }
            ?: (System.currentTimeMillis() / 1000 + obj.optLong("expires_in", 3600L))
        return TeamSession(
            userId = userId,
            email = email,
            displayName = metadataName.ifBlank { fallbackName },
            accessToken = accessToken,
            refreshToken = obj.optString("refresh_token"),
            expiresAtEpochSeconds = expiresAt
        )
    }

    /** Loads the profile row, creating it on first sign-in. Never overwrites a name. */
    private suspend fun ensureProfile(session: TeamSession): TeamSession {
        return try {
            val response = client.restGet(
                "/profiles?select=id,display_name&id=eq.${SupabaseClient.encode(session.userId)}",
                session.accessToken
            )
            val row = if (response.isSuccess) response.jsonArray()?.optJSONObject(0) else null
            val existingName = row?.optString("display_name")?.trim().orEmpty()
            when {
                existingName.isNotBlank() -> session.copy(displayName = existingName)
                row != null -> {
                    val name = session.displayName.ifBlank { session.email.substringBefore("@") }
                    upsertProfile(session, name)
                    session.copy(displayName = name)
                }
                else -> {
                    val name = session.displayName.ifBlank { session.email.substringBefore("@") }
                    upsertProfile(session, name)
                    session.copy(displayName = name)
                }
            }
        } catch (e: Exception) {
            session
        }
    }

    private suspend fun upsertProfile(session: TeamSession, displayName: String) {
        try {
            client.restPost(
                pathAndQuery = "/profiles?on_conflict=id",
                payload = JSONObject()
                    .put("id", session.userId)
                    .put("display_name", displayName),
                accessToken = session.accessToken,
                prefer = "resolution=merge-duplicates,return=minimal"
            )
        } catch (e: Exception) {
            // Profile row is retried on the next sign-in.
        }
    }

    // --- Helpers ---

    private fun validateCredentials(email: String, password: String): TeamResult.Failure? = when {
        email.isBlank() || !email.contains("@") ->
            failure(TeamErrorKind.VALIDATION, "Enter a valid email address.")
        password.length < 6 ->
            failure(TeamErrorKind.VALIDATION, "Password must be at least 6 characters.")
        else -> null
    }

    private fun isUuid(value: String): Boolean = try {
        UUID.fromString(value)
        true
    } catch (e: Exception) {
        false
    }

    private fun notConfigured(): TeamResult.Failure = failure(
        TeamErrorKind.NOT_CONFIGURED,
        "Team backend is not configured in this build."
    )

    private fun authFailure(response: SupabaseClient.Response): TeamResult.Failure =
        failure(TeamErrorKind.AUTH, response.errorMessage())

    private fun serverFailure(response: SupabaseClient.Response): TeamResult.Failure {
        val kind = if (response.statusCode == 401 || response.statusCode == 403) {
            TeamErrorKind.SESSION_EXPIRED
        } else {
            TeamErrorKind.SERVER
        }
        return failure(kind, response.errorMessage())
    }

    private fun networkFailure(e: IOException): TeamResult.Failure = failure(
        TeamErrorKind.NETWORK,
        e.message?.takeIf { it.isNotBlank() } ?: "Network error."
    )

    private fun unknownFailure(e: Exception): TeamResult.Failure = failure(
        TeamErrorKind.UNKNOWN,
        e.message?.takeIf { it.isNotBlank() } ?: "Unexpected error."
    )

    private fun failure(kind: TeamErrorKind, message: String): TeamResult.Failure =
        TeamResult.Failure(kind = kind, message = message)
}
