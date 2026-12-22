package id.mamin.markas.data

/**
 * Team feature models (Supabase backend). These are separate from the local
 * account slots: a team identity is an email account on the Markas backend,
 * never a Muse account credential, which stays on the device.
 */

/** Persisted Supabase auth session for the team feature. */
data class TeamSession(
    val userId: String,
    val email: String,
    val displayName: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSeconds: Long
) {
    fun isExpiringSoon(nowEpochSeconds: Long): Boolean =
        expiresAtEpochSeconds in 1..(nowEpochSeconds + 60)
}

data class Team(
    val id: String,
    val name: String,
    val ownerId: String,
    val createdAt: String,
    val myRole: String
)

data class TeamMember(
    val userId: String,
    val displayName: String,
    val role: String,
    val joinedAt: String
)

/** Division room inside a team. The schema has no creator column. */
data class TeamRoom(
    val id: String,
    val teamId: String,
    val name: String,
    val createdAt: String
)

/** One chat message. [authorName] is resolved from the author's profile. */
data class ChatMessage(
    val id: String,
    val roomId: String,
    val authorId: String,
    val authorName: String,
    val body: String,
    val createdAt: String
)

/**
 * One shared content stock item. The schema has no status or platform
 * column, only title, body, and who added it.
 */
data class ContentStockItem(
    val id: String,
    val teamId: String,
    val title: String,
    val body: String,
    val createdById: String,
    val createdByName: String,
    val createdAt: String
)

/**
 * One shared skill registry entry. [assigneeId] is who currently holds the
 * skill (null = unassigned, shared with the whole team); transferring a
 * skill updates it. [payloadJson] is the raw jsonb payload.
 */
data class TeamSkill(
    val id: String,
    val teamId: String,
    val name: String,
    val description: String,
    val payloadJson: String,
    val createdById: String,
    val createdByName: String,
    val assigneeId: String?,
    val assigneeName: String?,
    val createdAt: String
)

enum class TeamErrorKind {
    NOT_CONFIGURED,
    VALIDATION,
    AUTH,
    EMAIL_CONFIRMATION,
    SESSION_EXPIRED,
    NETWORK,
    SERVER,
    UNKNOWN
}

/** Typed result so the UI can localize common failures and show the rest. */
sealed interface TeamResult<out T> {
    data class Success<T>(val value: T) : TeamResult<T>
    data class Failure(
        val kind: TeamErrorKind,
        val message: String
    ) : TeamResult<Nothing>
}

fun <T> TeamResult<T>.valueOrNull(): T? = (this as? TeamResult.Success)?.value
