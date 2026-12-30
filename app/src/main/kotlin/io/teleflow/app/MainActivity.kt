package io.teleflow.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import io.teleflow.app.navigation.TeleFlowRoot
import io.teleflow.app.ui.theme.TeleFlowTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (application as TeleFlowApplication).container
        setContent {
            val viewModel: MainViewModel = viewModel(
                factory = MainViewModel.Factory(appContainer)
            )
            val settings by viewModel.settings.collectAsState()
            TeleFlowTheme(preference = settings.darkThemePreference) {
                TeleFlowRoot(viewModel = viewModel)
            }
        }
    }
}
