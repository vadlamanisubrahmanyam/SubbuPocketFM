package com.subbu.pocketwave

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
            PocketWaveTheme(settings.theme) {
                AppRoot(vm)
            }
        }
    }
}
