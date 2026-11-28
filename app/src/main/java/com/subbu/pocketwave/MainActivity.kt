package com.subbu.pocketwave

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.subbu.pocketwave.data.ThemeChoice
import com.subbu.pocketwave.ui.AppRoot
import com.subbu.pocketwave.ui.MainViewModel
import com.subbu.pocketwave.ui.theme.PocketWaveTheme

// AppCompatActivity (a FragmentActivity) is required by the Cast device chooser.
class MainActivity : AppCompatActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val light = settings.theme != ThemeChoice.AMOLED && Color(settings.bgColor).luminance() > 0.45f
            SideEffect {
                // Dark status-bar icons on a light background, light icons on a dark one.
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
            PocketWaveTheme(settings.theme, settings.bgColor) {
                AppRoot(vm)
            }
        }
    }
}
