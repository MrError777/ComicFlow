package com.example.comicflow

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.comicflow.data.preferences.ReaderUserPreferences
import com.example.comicflow.ui.ComicFlowAppShell
import com.example.comicflow.ui.theme.ComicFlowTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appContainer = (application as ComicFlowApp).container

        setContent {
            val prefs by appContainer.preferencesRepository.preferencesFlow
                .collectAsStateWithLifecycle(initialValue = ReaderUserPreferences())
            ComicFlowTheme(themeMode = prefs.themeMode) {
                ComicFlowAppShell(container = appContainer)
            }
        }
    }
}
