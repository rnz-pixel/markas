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

    private val realtime = RealtimeClient(
        baseUrl = BuildConfig.SUPABASE_URL,
        publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY
    )

    /**
     * Live stream of new messages in a room over Supabase Realtime.
     * Returns null when there is no valid session; the UI keeps a slow
     * polling fallback either way.
     */
    suspend fun roomMessageStream(
        roomId: String,
        authorNameFor: (String) -> String
    ): Flow<ChatMessage>? {
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return null
        }
        return realtime.roomMessages(roomId, session.accessToken, authorNameFor)
    }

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

    // --- Rooms and chat (Batch 2) ---

    /** Total chat messages across every room of the team. */
    suspend fun countTeamMessages(teamId: String): TeamResult<Int> {
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return result
        }
        return try {
            val response = client.restCount(
                "/messages?select=id,rooms!inner(team_id)" +
                    "&rooms.team_id=eq.${SupabaseClient.encode(teamId)}&limit=1",
                session.accessToken
            )
            if (!response.isSuccess) return serverFailure(response)
            val total = response.headers["content-range"]
                ?.substringAfterLast('/')
                ?.toIntOrNull()
                ?: response.jsonArray()?.length()
                ?: 0
            TeamResult.Success(total)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    suspend fun listRooms(teamId: String): TeamResult<List<TeamRoom>> {
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return result
        }
        return try {
            val response = client.restGet(
                "/rooms?select=id,team_id,name,created_at" +
                    "&team_id=eq.${SupabaseClient.encode(teamId)}" +
                    "&order=created_at.asc",
                session.accessToken
            )
            if (!response.isSuccess) return serverFailure(response)
            val rooms = mutableListOf<TeamRoom>()
            val array = response.jsonArray()
            if (array != null) {
                for (i in 0 until array.length()) {
                    val row = array.optJSONObject(i) ?: continue
                    parseRoom(row, fallbackTeamId = teamId)?.let { rooms += it }
                }
            }
            TeamResult.Success(rooms)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    suspend fun createRoom(teamId: String, name: String): TeamResult<TeamRoom> {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            return failure(TeamErrorKind.VALIDATION, "Room name is required.")
        }
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return result
        }
        return try {
            // rooms has no created_by column; RLS only requires membership.
            val response = client.restPost(
                pathAndQuery = "/rooms",
                payload = JSONObject()
                    .put("team_id", teamId)
                    .put("name", cleanName),
                accessToken = session.accessToken,
                prefer = "return=representation"
            )
            if (!response.isSuccess) return serverFailure(response)
            val row = response.jsonArray()?.optJSONObject(0)
                ?: return failure(TeamErrorKind.SERVER, "Room was created without a response.")
            val room = parseRoom(row, fallbackTeamId = teamId)
                ?: return failure(TeamErrorKind.SERVER, "Room was created without an ID.")
            TeamResult.Success(room)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    /**
     * Newest [limit] messages in a room, returned oldest first for display.
     * Author names come from the profiles embed on author_id.
     */
    suspend fun listMessages(
        roomId: String,
        limit: Int = MESSAGE_PAGE_SIZE
    ): TeamResult<List<ChatMessage>> {
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return result
        }
        return try {
            val response = client.restGet(
                "/messages?select=id,room_id,author_id,body,created_at,profiles(display_name)" +
                    "&room_id=eq.${SupabaseClient.encode(roomId)}" +
                    "&order=created_at.desc&limit=$limit",
                session.accessToken
            )
            if (!response.isSuccess) return serverFailure(response)
            val messages = mutableListOf<ChatMessage>()
            val array = response.jsonArray()
            if (array != null) {
                for (i in 0 until array.length()) {
                    val row = array.optJSONObject(i) ?: continue
                    parseMessage(row, session)?.let { messages += it }
                }
            }
            TeamResult.Success(messages.reversed())
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    suspend fun sendMessage(roomId: String, body: String): TeamResult<ChatMessage> {
        val cleanBody = body.trim()
        if (cleanBody.isBlank()) {
            return failure(TeamErrorKind.VALIDATION, "Message is empty.")
        }
        if (cleanBody.length > MAX_MESSAGE_LENGTH) {
            return failure(
                TeamErrorKind.VALIDATION,
                "Message is longer than $MAX_MESSAGE_LENGTH characters."
            )
        }
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return result
        }
        return try {
            val response = client.restPost(
                pathAndQuery = "/messages?select=id,room_id,author_id,body,created_at,profiles(display_name)",
                payload = JSONObject()
                    .put("room_id", roomId)
                    .put("author_id", session.userId)
                    .put("body", cleanBody),
                accessToken = session.accessToken,
                prefer = "return=representation"
            )
            if (!response.isSuccess) return serverFailure(response)
            val row = response.jsonArray()?.optJSONObject(0)
                ?: return failure(TeamErrorKind.SERVER, "Message was sent without a response.")
            val message = parseMessage(row, session)
                ?: return failure(TeamErrorKind.SERVER, "Message was sent without an ID.")
            TeamResult.Success(message)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    // --- Content stock and skills (Batch 3) ---
    // Schema note: content_stock has no status/platform column and skills
    // has no assignee column, so both are list/add/delete shared with the
    // whole team. Skill transfer waits for an assignee column in the schema.

    suspend fun listContentStock(teamId: String): TeamResult<List<ContentStockItem>> {
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return result
        }
        return try {
            val response = client.restGet(
                "/content_stock?select=id,team_id,title,body,created_by,created_at,profiles(display_name)" +
                    "&team_id=eq.${SupabaseClient.encode(teamId)}" +
                    "&order=created_at.desc",
                session.accessToken
            )
            if (!response.isSuccess) return serverFailure(response)
            val items = mutableListOf<ContentStockItem>()
            val array = response.jsonArray()
            if (array != null) {
                for (i in 0 until array.length()) {
                    val row = array.optJSONObject(i) ?: continue
                    parseContentStock(row, session, fallbackTeamId = teamId)?.let { items += it }
                }
            }
            TeamResult.Success(items)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    suspend fun addContentStock(
        teamId: String,
        title: String,
        body: String
    ): TeamResult<ContentStockItem> {
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        if (cleanTitle.isBlank()) {
            return failure(TeamErrorKind.VALIDATION, "Content title is required.")
        }
        if (cleanBody.length > MAX_CONTENT_BODY_LENGTH) {
            return failure(
                TeamErrorKind.VALIDATION,
                "Content body is longer than $MAX_CONTENT_BODY_LENGTH characters."
            )
        }
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return result
        }
        return try {
            val response = client.restPost(
                pathAndQuery = "/content_stock?select=id,team_id,title,body,created_by,created_at,profiles(display_name)",
                payload = JSONObject()
                    .put("team_id", teamId)
                    .put("title", cleanTitle)
                    .put("body", cleanBody)
                    .put("created_by", session.userId),
                accessToken = session.accessToken,
                prefer = "return=representation"
            )
            if (!response.isSuccess) return serverFailure(response)
            val row = response.jsonArray()?.optJSONObject(0)
                ?: return failure(TeamErrorKind.SERVER, "Content was added without a response.")
            val item = parseContentStock(row, session, fallbackTeamId = teamId)
                ?: return failure(TeamErrorKind.SERVER, "Content was added without an ID.")
            TeamResult.Success(item)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    suspend fun deleteContentStock(itemId: String): TeamResult<Unit> {
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return result
        }
        return try {
            val response = client.restDelete(
                "/content_stock?id=eq.${SupabaseClient.encode(itemId)}",
                session.accessToken
            )
            if (!response.isSuccess) return serverFailure(response)
            TeamResult.Success(Unit)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    suspend fun listSkills(teamId: String): TeamResult<List<TeamSkill>> {
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return result
        }
        return try {
            val response = client.restGet(
                "/skills?select=id,team_id,name,description,payload,created_by,assignee_id,created_at," +
                    "creator:profiles!skills_created_by_fkey(display_name)," +
                    "assignee:profiles!skills_assignee_id_fkey(display_name)" +
                    "&team_id=eq.${SupabaseClient.encode(teamId)}" +
                    "&order=created_at.desc",
                session.accessToken
            )
            if (!response.isSuccess) return serverFailure(response)
            val skills = mutableListOf<TeamSkill>()
            val array = response.jsonArray()
            if (array != null) {
                for (i in 0 until array.length()) {
                    val row = array.optJSONObject(i) ?: continue
                    parseSkill(row, session, fallbackTeamId = teamId)?.let { skills += it }
                }
            }
            TeamResult.Success(skills)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    suspend fun addSkill(
        teamId: String,
        name: String,
        description: String
    ): TeamResult<TeamSkill> {
        val cleanName = name.trim()
        val cleanDescription = description.trim()
        if (cleanName.isBlank()) {
            return failure(TeamErrorKind.VALIDATION, "Skill name is required.")
        }
        if (cleanDescription.length > MAX_SKILL_DESCRIPTION_LENGTH) {
            return failure(
                TeamErrorKind.VALIDATION,
                "Skill description is longer than $MAX_SKILL_DESCRIPTION_LENGTH characters."
            )
        }
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return result
        }
        return try {
            val response = client.restPost(
                pathAndQuery = "/skills?select=id,team_id,name,description,payload,created_by,assignee_id,created_at," +
                    "creator:profiles!skills_created_by_fkey(display_name)," +
                    "assignee:profiles!skills_assignee_id_fkey(display_name)",
                payload = JSONObject()
                    .put("team_id", teamId)
                    .put("name", cleanName)
                    .put("description", cleanDescription)
                    .put("payload", JSONObject())
                    .put("created_by", session.userId),
                accessToken = session.accessToken,
                prefer = "return=representation"
            )
            if (!response.isSuccess) return serverFailure(response)
            val row = response.jsonArray()?.optJSONObject(0)
                ?: return failure(TeamErrorKind.SERVER, "Skill was added without a response.")
            val skill = parseSkill(row, session, fallbackTeamId = teamId)
                ?: return failure(TeamErrorKind.SERVER, "Skill was added without an ID.")
            TeamResult.Success(skill)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    /** Transfer a skill to a team member, or unassign with null. */
    suspend fun transferSkill(skillId: String, assigneeId: String?): TeamResult<TeamSkill> {
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return result
        }
        return try {
            val response = client.restPatch(
                pathAndQuery = "/skills?id=eq.${SupabaseClient.encode(skillId)}" +
                    "&select=id,team_id,name,description,payload,created_by,assignee_id,created_at," +
                    "creator:profiles!skills_created_by_fkey(display_name)," +
                    "assignee:profiles!skills_assignee_id_fkey(display_name)",
                payload = JSONObject().put(
                    "assignee_id",
                    assigneeId ?: JSONObject.NULL
                ),
                accessToken = session.accessToken,
                prefer = "return=representation"
            )
            if (!response.isSuccess) return serverFailure(response)
            val row = response.jsonArray()?.optJSONObject(0)
                ?: return failure(TeamErrorKind.SERVER, "Skill transfer returned no row.")
            val skill = parseSkill(row, session, fallbackTeamId = "")
                ?: return failure(TeamErrorKind.SERVER, "Skill transfer returned no ID.")
            TeamResult.Success(skill)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    suspend fun deleteSkill(skillId: String): TeamResult<Unit> {
        val session = when (val result = validSession()) {
            is TeamResult.Success -> result.value
            is TeamResult.Failure -> return result
        }
        return try {
            val response = client.restDelete(
                "/skills?id=eq.${SupabaseClient.encode(skillId)}",
                session.accessToken
            )
            if (!response.isSuccess) return serverFailure(response)
            TeamResult.Success(Unit)
        } catch (e: IOException) {
            networkFailure(e)
        } catch (e: Exception) {
            unknownFailure(e)
        }
    }

    private fun parseContentStock(
        row: JSONObject,
        session: TeamSession,
        fallbackTeamId: String
    ): ContentStockItem? {
        val id = row.optString("id")
        if (id.isBlank()) return null
        val createdById = row.optString("created_by")
        return ContentStockItem(
            id = id,
            teamId = row.optString("team_id").ifBlank { fallbackTeamId },
            title = row.optString("title"),
            body = row.optString("body"),
            createdById = createdById,
            createdByName = profileName(row, session, createdById),
            createdAt = row.optString("created_at")
        )
    }

    private fun parseSkill(
        row: JSONObject,
        session: TeamSession,
        fallbackTeamId: String
    ): TeamSkill? {
        val id = row.optString("id")
        if (id.isBlank()) return null
        val createdById = row.optString("created_by")
        val assigneeId = row.optString("assignee_id").ifBlank { null }
        return TeamSkill(
            id = id,
            teamId = row.optString("team_id").ifBlank { fallbackTeamId },
            name = row.optString("name"),
            description = row.optString("description"),
            payloadJson = row.optJSONObject("payload")?.toString() ?: "{}",
            createdById = createdById,
            createdByName = profileName(row, session, createdById, embedKey = "creator"),
            assigneeId = assigneeId,
            assigneeName = assigneeId?.let {
                profileName(row, session, it, embedKey = "assignee")
            },
            createdAt = row.optString("created_at")
        )
    }

    /** Display name from the profiles embed, with the same fallbacks as members. */
    private fun profileName(
        row: JSONObject,
        session: TeamSession,
        userId: String,
        embedKey: String = "profiles"
    ): String {
        val embedded = row.optJSONObject(embedKey)
            ?.optString("display_name")
            ?.trim()
            .orEmpty()
        return embedded.ifBlank {
            when {
                userId.isBlank() -> ""
                userId == session.userId -> session.displayName.ifBlank { session.email }
                else -> userId.take(8)
            }
        }
    }

    private fun parseRoom(row: JSONObject, fallbackTeamId: String): TeamRoom? {
        val id = row.optString("id")
        if (id.isBlank()) return null
        return TeamRoom(
            id = id,
            teamId = row.optString("team_id").ifBlank { fallbackTeamId },
            name = row.optString("name"),
            createdAt = row.optString("created_at")
        )
    }

    private fun parseMessage(row: JSONObject, session: TeamSession): ChatMessage? {
        val id = row.optString("id")
        if (id.isBlank()) return null
        val authorId = row.optString("author_id")
        val profileName = row.optJSONObject("profiles")
            ?.optString("display_name")
            ?.trim()
            .orEmpty()
        return ChatMessage(
            id = id,
            roomId = row.optString("room_id"),
            authorId = authorId,
            authorName = profileName.ifBlank {
                if (authorId == session.userId) {
                    session.displayName.ifBlank { session.email }
                } else {
                    authorId.take(8)
                }
            },
            body = row.optString("body"),
            createdAt = row.optString("created_at")
        )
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

    companion object {
        /** Chat history page: newest messages kept on screen. */
        const val MESSAGE_PAGE_SIZE = 100
        const val MAX_MESSAGE_LENGTH = 4000
        const val MAX_CONTENT_BODY_LENGTH = 10000
        const val MAX_SKILL_DESCRIPTION_LENGTH = 2000
    }
}
