package ru.potolki.draw

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import ru.potolki.draw.ui.PotolkiApp
import ru.potolki.draw.ui.theme.PotolkiTheme
import ru.potolki.draw.ui.theme.ThemeMode

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The canvas is the product, so the app draws under the system bars instead of leaving a
        // dead band above it (spec §9).
        enableEdgeToEdge()
        setContent {
            val preferences = remember { getSharedPreferences("appearance", MODE_PRIVATE) }
            var mode by remember { mutableStateOf(ThemeMode.fromStorage(preferences.getString("theme", null))) }
            val darkTheme = mode.isDark(isSystemInDarkTheme())
            SideEffect {
                val bars = WindowCompat.getInsetsController(window, window.decorView)
                bars.isAppearanceLightStatusBars = !darkTheme
                bars.isAppearanceLightNavigationBars = !darkTheme
            }
            PotolkiTheme(darkTheme = darkTheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
                    PotolkiApp(themeMode = mode, onThemeChange = { next ->
                        preferences.edit().putString("theme", next.storageKey).apply()
                        mode = next
                    })
                }
            }
        }
    }
}
