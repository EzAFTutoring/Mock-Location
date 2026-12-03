package com.gpssimlab

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gpssimlab.data.AppPreferences
import com.gpssimlab.ui.AppRoot
import com.gpssimlab.ui.theme.GpsSimTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as GpsSimApp).container
        setContent {
            val prefs by container.settingsRepository.appPreferences
                .collectAsStateWithLifecycle(initialValue = AppPreferences())
            GpsSimTheme(themeMode = prefs.themeMode, dynamicColor = prefs.dynamicColor) {
                AppRoot()
            }
        }
    }
}
