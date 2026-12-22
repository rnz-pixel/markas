package id.mamin.markas

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import id.mamin.markas.data.MarkasStore
import id.mamin.markas.ui.MarkasApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = MarkasStore(applicationContext)
        setContent {
            MarkasApp(store = store)
        }
    }
}
