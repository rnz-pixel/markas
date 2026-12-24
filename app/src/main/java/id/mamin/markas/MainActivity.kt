package com.markas.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.markas.app.data.MarkasStore
import com.markas.app.ui.MarkasApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = MarkasStore(applicationContext)
        // Delete profiles of removed slots before any slot can open:
        // deleteProfile() is only safe this early in the process.
        kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.Dispatchers.Main
        ).launch {
            val pending = store.pendingProfileDeletions.first()
            if (pending.isNotEmpty()) {
                pending.forEach { slotId ->
                    com.markas.app.data.WebProfiles.deleteProfile(slotId)
                }
                store.clearPendingProfileDeletions()
            }
        }
        setContent {
            MarkasApp(store = store)
        }
    }
}
