package com.markas.app.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.markas.app.ui.stringsFor
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

private const val KEY_RESET = "reset"

/** One reminder per announced reset date, shared by every account on it. */
object ResetReminder {
    fun schedule(context: Context, reset: String, checkedAt: Long) {
        val at = Usage.reminderAt(reset, checkedAt) ?: return
        val delay = at - System.currentTimeMillis()
        if (delay <= 0) return
        val request = OneTimeWorkRequestBuilder<ResetWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(KEY_RESET to reset))
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork("quota-reset-$reset", ExistingWorkPolicy.KEEP, request)
    }
}

class ResetWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val reset = inputData.getString(KEY_RESET) ?: return Result.success()
        val store = MarkasStore(applicationContext)
        // Signed-out or deleted accounts no longer carry this reading.
        val names = store.slots.first()
            .filter { it.usageReset == reset && it.usagePercent > 0 }
            .joinToString { it.name }
        if (names.isNotEmpty()) {
            val language = store.settings.first().language
            Alerts.reset(applicationContext, names, stringsFor(language).alert)
        }
        return Result.success()
    }
}
