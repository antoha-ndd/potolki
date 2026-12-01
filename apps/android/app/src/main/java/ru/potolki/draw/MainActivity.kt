package ru.potolki.draw

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import ru.potolki.draw.ui.PotolkiApp
import ru.potolki.draw.ui.theme.PotolkiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The canvas is the product, so the app draws under the system bars instead of leaving a
        // dead band above it (spec §9).
        enableEdgeToEdge()
        setContent {
            PotolkiTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
                    PotolkiApp()
                }
            }
        }
    }
}
