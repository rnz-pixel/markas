package com.markas.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.markas.app.data.MarkasStore
import com.markas.app.ui.MarkasApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = MarkasStore(applicationContext)
        setContent {
            MarkasApp(store = store)
        }
    }
}
