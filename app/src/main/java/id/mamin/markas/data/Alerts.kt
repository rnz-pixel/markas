package com.markas.app.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.markas.app.R
import com.markas.app.ui.AlertStrings

/** "Account finished" and "quota reset" notifications, one channel each. */
object Alerts {
    const val WATCH_ID = 6000
    private const val RESET_ID = 6001
    private const val WATCH_CHANNEL = "watch"
    private const val DONE_CHANNEL = "done"
    private const val RESET_CHANNEL = "quota-reset"

    fun watching(context: Context, strings: AlertStrings, names: String): Notification {
        channel(context, WATCH_CHANNEL, strings.watchChannel, NotificationManager.IMPORTANCE_LOW)
        return NotificationCompat.Builder(context, WATCH_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_markas)
            .setContentTitle(String.format(strings.watching, names))
            .setOngoing(true)
            .build()
    }

    fun done(context: Context, slotId: String, name: String, strings: AlertStrings) {
        channel(context, DONE_CHANNEL, strings.doneChannel, NotificationManager.IMPORTANCE_DEFAULT)
        val open = Intent().apply {
            setClassName(context, "com.markas.app.SlotActivity")
            data = Uri.parse("markas://slot/$slotId")
            putExtra("slot_id", slotId)
            addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        post(
            context, DONE_CHANNEL, slotId.hashCode(),
            String.format(strings.doneTitle, name), strings.doneText, open
        )
    }

    fun reset(context: Context, names: String, strings: AlertStrings) {
        channel(context, RESET_CHANNEL, strings.resetChannel, NotificationManager.IMPORTANCE_DEFAULT)
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        post(context, RESET_CHANNEL, RESET_ID, strings.resetTitle, names, open)
    }

    private fun channel(context: Context, id: String, name: String, importance: Int) {
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(id, name, importance))
    }

    private fun post(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        text: String,
        open: Intent
    ) {
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_markas)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    notificationId,
                    open,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (e: SecurityException) {
            // Notifications are not allowed; the app works without them.
        }
    }
}
