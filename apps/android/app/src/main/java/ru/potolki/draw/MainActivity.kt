package ru.potolki.draw

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay
import ru.potolki.draw.ui.PotolkiApp
import ru.potolki.draw.ui.theme.PotolkiTheme
import ru.potolki.draw.ui.theme.ThemeMode

private const val STARTUP_SPLASH_DURATION_MS = 2_000L

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_PotolkiDraw)
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { it.remove() }
        }
        // The canvas is the product, so the app draws under the system bars instead of leaving a
        // dead band above it (spec §9).
        enableEdgeToEdge()
        setContent {
            var showSplash by remember { mutableStateOf(savedInstanceState == null) }
            var prepareApp by remember { mutableStateOf(!showSplash) }
            val preferences = remember { getSharedPreferences("appearance", MODE_PRIVATE) }
            var mode by remember { mutableStateOf(ThemeMode.fromStorage(preferences.getString("theme", null))) }
            val darkTheme = mode.isDark(isSystemInDarkTheme())
            SideEffect {
                val bars = WindowCompat.getInsetsController(window, window.decorView)
                bars.isAppearanceLightStatusBars = !showSplash && !darkTheme
                bars.isAppearanceLightNavigationBars = !showSplash && !darkTheme
            }
            LaunchedEffect(Unit) {
                if (!showSplash) return@LaunchedEffect
                // Draw the splash before loading and measuring the main screen.
                withFrameNanos { }
                withFrameNanos { }
                prepareApp = true
                delay(STARTUP_SPLASH_DURATION_MS)
                showSplash = false
            }
            Box(Modifier.fillMaxSize()) {
                if (prepareApp) {
                    PotolkiTheme(darkTheme = darkTheme) {
                        Surface(
                            modifier = Modifier.fillMaxSize().layout { measurable, constraints ->
                                val screen = measurable.measure(constraints)
                                layout(screen.width, screen.height) {
                                    if (!showSplash) screen.placeRelative(0, 0)
                                }
                            },
                            color = MaterialTheme.colorScheme.background,
                        ) {
                            PotolkiApp(themeMode = mode, onThemeChange = { next ->
                                preferences.edit().putString("theme", next.storageKey).apply()
                                mode = next
                            })
                        }
                    }
                }
                if (showSplash) {
                    Image(
                        painter = painterResource(R.drawable.startup_logo),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().background(colorResource(R.color.apriori_brand_background)),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }
    }
}
