package com.markas.app.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/** System notifications for pending manual approvals. */
object ApprovalNotifier {
    private const val CHANNEL_ID = "approval"
    private const val BASE_ID = 7000

    fun notifyPending(
        context: Context,
        item: ApprovalInbox.Pending,
        slotId: String
    ) {
        val ctx = context.applicationContext
        val manager = ctx.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Approval izin",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Permintaan izin dari slot yang " +
                        "menunggu keputusan kamu"
                }
            )
        }
        val what = item.resources.joinToString(", ") { friendly(it) }
        val intent = Intent().apply {
            setClassName(ctx, "com.markas.app.SlotActivity")
            data = Uri.parse("markas://slot/$slotId")
            putExtra("slot_id", slotId)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_DOCUMENT or
                    Intent.FLAG_ACTIVITY_NEW_TASK
            )
        }
        val pending = PendingIntent.getActivity(
            ctx,
            item.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Slot ${item.slotName} butuh approval")
            .setContentText("$what — ${item.origin}")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("$what\n${item.origin}")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            NotificationManagerCompat.from(ctx)
                .notify(BASE_ID + item.id.toInt(), notification)
        } catch (e: SecurityException) {
            // Notification permission not granted yet; the in-app
            // approval card still waits for the user.
        }
    }

    fun cancel(context: Context, itemId: Long) {
        NotificationManagerCompat.from(context.applicationContext)
            .cancel(BASE_ID + itemId.toInt())
    }

    private fun friendly(resource: String): String = when (resource) {
        "android.webkit.resource.VIDEO_CAPTURE" -> "Kamera"
        "android.webkit.resource.AUDIO_CAPTURE" -> "Mikrofon"
        "android.webkit.resource.PROTECTED_MEDIA_ID" ->
            "Media terproteksi"
        "android.webkit.resource.MIDI_SYSEX" -> "MIDI"
        "geolocation" -> "Lokasi"
        else -> resource
    }
}
