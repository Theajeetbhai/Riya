package com.museai.assistant.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.museai.assistant.ui.viewmodel.MuseViewModel

@Composable
fun SettingsScreen(
    viewModel: MuseViewModel,
    onBack: () -> Unit
) {
    val settings by viewModel.settings.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text("MUSE AI Settings", style = MaterialTheme.typography.titleLarge)
        }

        OutlinedTextField(
            value = settings.backendUrl,
            onValueChange = { url -> viewModel.updateSettings { it.copy(backendUrl = url) } },
            label = { Text("Backend Proxy URL") },
            supportingText = { Text("Emulator: http://10.0.2.2:8787 · Real phone: http://<LAN-IP>:8787") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = settings.clientToken,
            onValueChange = { tok -> viewModel.updateSettings { it.copy(clientToken = tok) } },
            label = { Text("Client Auth Token (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = settings.userName,
            onValueChange = { name -> viewModel.updateSettings { it.copy(userName = name) } },
            label = { Text("What should Muse call you?") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        ToggleRow(
            title = "Hey Muse Wake Word Service",
            subtitle = "On-device foreground listener with persistent privacy notification",
            checked = settings.wakeWordEnabled,
            onCheckedChange = { viewModel.toggleWakeWord(it) }
        )

        ToggleRow(
            title = "Encrypted Conversation Memory",
            subtitle = "AES256-GCM local storage on device",
            checked = settings.memoryEnabled,
            onCheckedChange = { enabled -> viewModel.updateSettings { it.copy(memoryEnabled = enabled) } }
        )

        ToggleRow(
            title = "Dark Futuristic Theme",
            subtitle = "Switch between Dark and Light mode",
            checked = settings.darkTheme,
            onCheckedChange = { dark -> viewModel.updateSettings { it.copy(darkTheme = dark) } }
        )

        Column {
            Text("Voice Pitch: ${"%.2f".format(settings.voicePitch)}")
            Slider(
                value = settings.voicePitch,
                onValueChange = { p -> viewModel.updateSettings { it.copy(voicePitch = p) } },
                valueRange = 0.75f..1.35f
            )
        }

        Column {
            Text("Voice Speed: ${"%.2f".format(settings.voiceRate)}")
            Slider(
                value = settings.voiceRate,
                onValueChange = { r -> viewModel.updateSettings { it.copy(voiceRate = r) } },
                valueRange = 0.75f..1.35f
            )
        }

        Column {
            Text("Wake Word Sensitivity: ${(settings.wakeSensitivity * 100).toInt()}%")
            Slider(
                value = settings.wakeSensitivity,
                onValueChange = { s -> viewModel.updateSettings { it.copy(wakeSensitivity = s) } },
                valueRange = 0.2f..0.95f
            )
        }

        Button(
            onClick = { viewModel.clearAllMemory() },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Clear Encrypted Memory")
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
