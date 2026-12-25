package de.dailydose

import android.content.Intent
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dailydose.data.Appearance
import de.dailydose.ui.DailyDoseRoot
import de.dailydose.ui.DailyDoseTheme
import de.dailydose.viewmodel.DoseViewModel
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val model: DoseViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        val configuration = Configuration(newBase.resources.configuration).apply { setLocale(Locale.GERMANY) }
        super.attachBaseContext(newBase.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readLaunchIntent(intent)
        setContent {
            val settings by model.settings.collectAsStateWithLifecycle()
            val dark = when (settings?.appearance) {
                Appearance.LIGHT -> false
                Appearance.DARK -> true
                else -> isSystemInDarkTheme()
            }
            SideEffect {
                val bars = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(bars, bars)
            }
            DailyDoseTheme(dark) { DailyDoseRoot(model, settings) }
        }
    }

    override fun onResume() {
        super.onResume()
        model.onResume()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readLaunchIntent(intent)
    }

    private fun readLaunchIntent(intent: Intent) {
        if (intent.getBooleanExtra("showToday", false)) {
            model.showToday.value = true
            intent.removeExtra("showToday")
        }
    }
}
