package com.markas.app.data

/** One isolated account slot. Login itself happens on muse.ai inside the slot. */
data class Slot(
    val id: String,
    val name: String,
    val colorIndex: Int,
    val createdAt: Long,
    val lastOpenedAt: Long = 0L,
    val openCount: Int = 0,
    val totalDurationMs: Long = 0L,
    val sessionActive: Boolean = false,
    /** Manual proxy for this slot, e.g. socks5://host:1080; blank = inherit global. */
    val proxy: String = "",
    /** Avatar shape: 0 squircle, 1 ring, 2 orb. */
    val avatarShape: Int = 0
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
    val wallpaper: String = "aurora", // aurora | sunset | ocean | mono
    /** Manual proxy for all accounts; blank = direct. Slot proxy wins. */
    val globalProxy: String = "",
    /** Warm keep-alive WebViews kept in RAM: 1, 3, 5, or 0 = unlimited. */
    val warmWebViews: Int = 3
)

object AppInfo {
    const val VERSION_NAME = "0.5.43"
    const val HOME_URL = "https://muse.ai"
}
