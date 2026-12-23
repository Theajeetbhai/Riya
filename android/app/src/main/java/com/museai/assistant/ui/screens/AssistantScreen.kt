package com.museai.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.museai.assistant.ui.components.ActionConfirmationDialog
import com.museai.assistant.ui.components.ConversationFeed
import com.museai.assistant.ui.components.MuseOrb
import com.museai.assistant.ui.components.PrivacyBadge
import com.museai.assistant.ui.components.SiriEdgeGlowOverlay
import com.museai.assistant.ui.viewmodel.MuseViewModel

@Composable
fun AssistantScreen(
    viewModel: MuseViewModel,
    onOpenSettings: () -> Unit,
    onOpenPermissions: () -> Unit
) {
    val messages by viewModel.messages.collectAsState()
    val orbState by viewModel.orbState.collectAsState()
    val audioLevel by viewModel.audioLevel.collectAsState()
    val partial by viewModel.partialTranscript.collectAsState()
    val micListening by viewModel.isMicListening.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val confirmation by viewModel.pendingConfirmation.collectAsState()

    var textInput by remember { mutableStateOf("") }

    confirmation?.let { pending ->
        ActionConfirmationDialog(
            confirmation = pending,
            onConfirm = { viewModel.confirmPendingAction() },
            onDismiss = { viewModel.dismissPendingAction() }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(top = 12.dp)
        ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "MUSE AI",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Hindi · Hinglish · English",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                PrivacyBadge(
                    micActive = micListening,
                    wakeWordActive = settings.wakeWordEnabled,
                    onToggleMute = { viewModel.stopAllListeningImmediately() }
                )
                IconButton(onClick = onOpenPermissions) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = "Permissions",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        // Animated AI Orb + live waveform
        MuseOrb(
            state = orbState,
            audioLevel = audioLevel,
            onTap = { viewModel.onOrbTapped() },
            modifier = Modifier.padding(vertical = 8.dp)
        )

        // Conversation feed
        ConversationFeed(
            messages = messages,
            partialTranscript = partial,
            modifier = Modifier.weight(1f)
        )

        // Quick action chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "YouTube kholo",
                "Torch ON karo",
                "Battery kitni hai?",
                "Weather in Delhi",
                "Volume up"
            ).forEach { prompt ->
                AssistChip(
                    onClick = { viewModel.sendMessage(prompt) },
                    label = { Text(prompt) }
                )
            }
        }

        // Input composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = textInput,
                onValueChange = { textInput = it },
                placeholder = { Text("Ask Muse anything…") },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(1f)
            )
            if (textInput.isBlank()) {
                IconButton(
                    onClick = { viewModel.onOrbTapped() },
                    modifier = Modifier
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(24.dp))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Speak to Muse",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            } else {
                IconButton(
                    onClick = {
                        viewModel.sendMessage(textInput)
                        textInput = ""
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(24.dp))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        }
        // Full-screen Siri-style glowing edge border overlay
        SiriEdgeGlowOverlay(state = orbState, audioLevel = audioLevel)
    }
}
