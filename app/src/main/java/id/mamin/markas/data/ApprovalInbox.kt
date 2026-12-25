package com.markas.app.data

import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import androidx.compose.runtime.mutableStateListOf

/**
 * Manual approval inbox for web permission requests.
 *
 * Nothing is ever granted automatically: every request from a page waits
 * here until the user explicitly approves or denies it in the UI.
 */
object ApprovalInbox {

    sealed class Pending {
        abstract val id: Long
        abstract val slotName: String
        abstract val origin: String
        abstract val resources: List<String>

        class Web(
            override val id: Long,
            override val slotName: String,
            val request: PermissionRequest
        ) : Pending() {
            override val origin: String = request.origin?.toString().orEmpty()
            override val resources: List<String> = request.resources.toList()
        }

        class Geo(
            override val id: Long,
            override val slotName: String,
            override val origin: String,
            val callback: GeolocationPermissions.Callback
        ) : Pending() {
            override val resources: List<String> = listOf("geolocation")
        }
    }

    data class Decision(
        val slotName: String,
        val origin: String,
        val resources: List<String>,
        val approved: Boolean,
        val atMillis: Long
    )

    val pending = mutableStateListOf<Pending>()
    val history = mutableStateListOf<Decision>()

    private var nextId = 1L

    fun enqueueWeb(
        slotName: String,
        request: PermissionRequest
    ): Pending.Web {
        val item = Pending.Web(nextId++, slotName, request)
        pending.add(item)
        return item
    }

    fun enqueueGeo(
        slotName: String,
        origin: String,
        callback: GeolocationPermissions.Callback
    ): Pending.Geo {
        val item = Pending.Geo(nextId++, slotName, origin, callback)
        pending.add(item)
        return item
    }

    /** Record the user's decision; granting itself is done by the caller. */
    fun resolve(item: Pending, approved: Boolean) {
        pending.remove(item)
        history.add(
            0,
            Decision(
                slotName = item.slotName,
                origin = item.origin,
                resources = item.resources,
                approved = approved,
                atMillis = System.currentTimeMillis()
            )
        )
        while (history.size > 50) history.removeAt(history.lastIndex)
    }
}
