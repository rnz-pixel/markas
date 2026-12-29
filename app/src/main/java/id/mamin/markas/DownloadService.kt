package com.markas.app

import android.app.DownloadManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.markas.app.ui.AlertStrings
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** One download; [total] is -1 while the size is unknown. */
class Transfer(
    val id: Int,
    val texts: AlertStrings,
    @Volatile var name: String
) {
    @Volatile var done = 0L
    @Volatile var total = -1L
}

/**
 * Shows the progress bar in the notification shade and keeps the app running
 * until downloads finish, so switching to a file manager does not freeze them.
 */
class DownloadService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            val active = running.values.toList()
            if (active.isEmpty()) {
                stopSelf()
                return
            }
            post(this@DownloadService, SERVICE_ID, progress(this@DownloadService, active))
            handler.postDelayed(this, 500L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(
            this,
            SERVICE_ID,
            progress(this, running.values.toList()),
            if (Build.VERSION.SDK_INT >= 29) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
        )
        handler.removeCallbacks(tick)
        handler.post(tick)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    companion object {
        private const val SERVICE_ID = 6100
        private const val PROGRESS_CHANNEL = "download"
        private const val RESULT_CHANNEL = "download-done"
        private val running = ConcurrentHashMap<Int, Transfer>()
        private val ids =
            AtomicInteger(10_000 + (System.currentTimeMillis() % 100_000).toInt())

        fun begin(context: Context, texts: AlertStrings, name: String): Transfer {
            val transfer = Transfer(ids.getAndIncrement(), texts, name)
            running[transfer.id] = transfer
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, DownloadService::class.java)
                )
            } catch (e: IllegalStateException) {
                // Background start refused: download on without the bar.
            }
            return transfer
        }

        /** Swaps the progress bar for a notification that opens the file. */
        fun finished(context: Context, transfer: Transfer, uri: Uri?, mime: String) {
            running.remove(transfer.id)
            val open = if (uri != null) {
                val type = if (mime == "application/octet-stream") "*/*" else mime
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, type)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)
            }
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            result(context, transfer, transfer.texts.downloadOpen, open)
        }

        /** Stays in the shade with the reason, so it can be read later. */
        fun failed(context: Context, transfer: Transfer, reason: String) {
            running.remove(transfer.id)
            result(context, transfer, transfer.texts.downloadFailed.format(reason), null)
        }

        /** A transfer with no progress bar, for results that are instant. */
        fun instant(texts: AlertStrings, name: String) =
            Transfer(ids.getAndIncrement(), texts, name)

        private fun result(
            context: Context,
            transfer: Transfer,
            text: String,
            open: Intent?
        ) {
            channel(
                context, RESULT_CHANNEL, transfer.texts.downloadChannel,
                NotificationManager.IMPORTANCE_DEFAULT
            )
            val builder = NotificationCompat.Builder(context, RESULT_CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(transfer.name)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
            if (open != null) {
                builder.setContentIntent(
                    PendingIntent.getActivity(
                        context, transfer.id, open,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
            }
            post(context, transfer.id, builder.build())
        }

        private fun progress(context: Context, active: List<Transfer>): Notification {
            val first = active.firstOrNull()
            channel(
                context, PROGRESS_CHANNEL,
                first?.texts?.downloadChannel ?: "Markas",
                NotificationManager.IMPORTANCE_LOW
            )
            val total = first?.total ?: -1L
            val done = first?.done ?: 0L
            val percent = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
            val amount = if (total > 0) "$percent%" else "${done / 1024} KB"
            val more = if (active.size > 1) " (+${active.size - 1})" else ""
            return NotificationCompat.Builder(context, PROGRESS_CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle((first?.name ?: "Markas") + more)
                .setContentText((first?.texts?.downloading ?: "") + " " + amount)
                .setProgress(100, percent, total <= 0)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build()
        }

        private fun channel(context: Context, id: String, name: String, importance: Int) {
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(id, name, importance))
        }

        private fun post(context: Context, id: Int, notification: Notification) {
            runCatching {
                context.getSystemService(NotificationManager::class.java)
                    .notify(id, notification)
            }
        }
    }
}
