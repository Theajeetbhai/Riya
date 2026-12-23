package com.museai.assistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.museai.assistant.service.HeyMuseForegroundService
import com.museai.assistant.ui.screens.AssistantScreen
import com.museai.assistant.ui.screens.PermissionsScreen
import com.museai.assistant.ui.screens.SettingsScreen
import com.museai.assistant.ui.theme.MuseTheme
import com.museai.assistant.ui.viewmodel.MuseViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: MuseViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleWakeIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val navController = rememberNavController()

            MuseTheme(darkTheme = settings.darkTheme) {
                NavHost(navController = navController, startDestination = "assistant") {
                    composable("assistant") {
                        AssistantScreen(
                            viewModel = viewModel,
                            onOpenSettings = { navController.navigate("settings") },
                            onOpenPermissions = { navController.navigate("permissions") }
                        )
                    }
                    composable("settings") {
                        SettingsScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable("permissions") {
                        PermissionsScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleWakeIntent(intent)
    }

    private fun handleWakeIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(HeyMuseForegroundService.EXTRA_WAKE_TRIGGERED, false) == true) {
            viewModel.startVoiceInput()
        }
    }
}
