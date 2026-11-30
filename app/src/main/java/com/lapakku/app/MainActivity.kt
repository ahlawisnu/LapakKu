package com.lapakku.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.lapakku.app.data.local.SettingsDataStore
import com.lapakku.app.domain.model.AppSettings
import com.lapakku.app.ui.navigation.AppNavigation
import com.lapakku.app.ui.theme.LapakKuTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsDataStore: SettingsDataStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by settingsDataStore.settingsFlow.collectAsState(initial = AppSettings())
            val darkTheme = when (settings.tema) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            LapakKuTheme(darkTheme = darkTheme) {
                AppNavigation()
            }
        }
    }
}
