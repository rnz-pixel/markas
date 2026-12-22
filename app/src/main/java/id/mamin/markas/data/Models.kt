package id.mamin.markas.data

/** One isolated account slot. Login itself happens on muse.ai inside the slot. */
data class Slot(
    val id: String,
    val name: String,
    val colorIndex: Int,
    val createdAt: Long,
    val lastOpenedAt: Long = 0L,
    val openCount: Int = 0,
    val totalDurationMs: Long = 0L,
    val sessionActive: Boolean = false
)

enum class SlotStatus { NOT_LOGGED_IN, ACTIVE, WORKING }

fun Slot.status(workingIds: Set<String>): SlotStatus = when {
    id in workingIds -> SlotStatus.WORKING
    sessionActive -> SlotStatus.ACTIVE
    else -> SlotStatus.NOT_LOGGED_IN
}

enum class DraftStatus { QUEUED, OPENED, DONE }

/** A broadcast draft queued for one slot. Sending is always manual, per slot. */
data class BroadcastDraft(
    val id: String,
    val slotId: String,
    val message: String,
    val createdAt: Long,
    val status: DraftStatus = DraftStatus.QUEUED
)

data class AppSettings(
    val language: String = "id", // "id" | "en"
    val theme: String = "dark", // "dark" | "light" | "system"
    val keepAlive: Boolean = true,
    val wallpaper: String = "aurora" // aurora | sunset | ocean | mono
)

object AppInfo {
    const val VERSION_NAME = "0.4.0"
    const val HOME_URL = "https://muse.ai"
}
