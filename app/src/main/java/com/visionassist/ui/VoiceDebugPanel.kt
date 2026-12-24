package com.visionassist.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.visionassist.voice.VoiceState
import com.visionassist.voice.WakeWordListeningMode

/**
 * Minimal temporary high-contrast Jetpack Compose debug panel for verifying the complete
 * hands-free voice flow ("Hey Vision" -> destination -> "Yes"/"No"/"Cancel" -> "Stop navigation")
 * and audio priority/haptic fallback directly on Samsung Galaxy M52 (TECH_SPEC Item 2).
 */
@Composable
fun VoiceDebugPanel(
    voiceState: VoiceState,
    hasMicPermission: Boolean,
    isVoskLoaded: Boolean,
    isVoskListening: Boolean,
    voskMode: WakeWordListeningMode,
    isTtsSpeaking: Boolean,
    isHighPriorityActive: Boolean,
    lastTranscript: String?,
    eventLog: List<String>,
    onRequestMicPermission: () -> Unit,
    onStartVoiceEngine: () -> Unit,
    onStopVoiceEngine: () -> Unit,
    onSimulateWakeWord: () -> Unit,
    onSimulateStopViaStt: () -> Unit,
    onTestPreemption: () -> Unit,
    onTestHapticFallback: () -> Unit
) {
    val bgColor = Color(0xFF0B0E14)
    val cardColor = Color(0xFF151B26)
    val accentYellow = Color(0xFFFFD600)
    val statusColor = stateBadgeColor(voiceState)

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
        color = bgColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "VisionAssist — Voice & Audio Debug",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )

            // High-Contrast Current State Banner
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = "Current state: ${formatVoiceState(voiceState)}"
                    },
                colors = CardDefaults.cardColors(containerColor = statusColor.copy(alpha = 0.2f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "SESSION STATE",
                        color = statusColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatVoiceState(voiceState),
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (!lastTranscript.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Last transcript: \"$lastTranscript\"",
                            color = accentYellow,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            // Pipeline Telemetry (Transient In-Memory Only)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = cardColor),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatusRow("Mic Permission", if (hasMicPermission) "GRANTED" else "DENIED")
                    StatusRow("Vosk Offline Model", if (isVoskLoaded) "LOADED (model-en-us)" else "NOT LOADED")
                    StatusRow(
                        "Vosk Microphone",
                        if (isVoskListening) "LISTENING (${voskMode.name})" else "PAUSED / RELEASED"
                    )
                    StatusRow("TTS Speaking", if (isTtsSpeaking) "ACTIVE (HALF-DUPLEX)" else "IDLE")
                    StatusRow("High-Priority Alert", if (isHighPriorityActive) "ACTIVE" else "NONE")
                }
            }

            // Primary Controls
            if (!hasMicPermission) {
                Button(
                    onClick = onRequestMicPermission,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentYellow,
                        contentColor = Color.Black
                    )
                ) {
                    Text("Grant Microphone Permission", fontWeight = FontWeight.Bold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onStartVoiceEngine,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF00C853),
                        contentColor = Color.Black
                    )
                ) {
                    Text("Start Listening", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onStopVoiceEngine,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Stop Engine", color = Color.White)
                }
            }

            // Temporary Debug Triggers for Verification on Device
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSimulateWakeWord,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Trigger \"Hey Vision\"", color = accentYellow, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onSimulateStopViaStt,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Stop via STT", color = Color(0xFFFF8A65), fontSize = 12.sp)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onTestPreemption,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Test Preemption", color = Color(0xFF40C4FF), fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onTestHapticFallback,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Test Haptics", color = Color(0xFFFF5252), fontSize = 12.sp)
                }
            }

            Text(
                text = "TRANSIENT EVENT LOG (IN-MEMORY ONLY)",
                color = Color(0xFF90A4AE),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                colors = CardDefaults.cardColors(containerColor = cardColor),
                shape = RoundedCornerShape(12.dp)
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(eventLog) { entry ->
                        Text(
                            text = entry,
                            color = Color(0xFFE0E0E0),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = Color(0xFFB0BEC5), fontSize = 13.sp)
        Text(
            text = value,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun formatVoiceState(state: VoiceState): String = when (state) {
    is VoiceState.Idle -> "Idle"
    is VoiceState.Initializing -> "Initializing Voice & Audio..."
    is VoiceState.ListeningForWakeWord -> "Listening for \"Hey Vision\""
    is VoiceState.Activating -> "Activating (Speaking Prompts)"
    is VoiceState.ListeningForDestination ->
        "Listening for Destination (${state.attempt}/${state.maxAttempts})"
    is VoiceState.ResolvingDestination -> "Resolving \"${state.query}\"..."
    is VoiceState.ConfirmingDestination ->
        "Confirm \"${state.destinationLabel}\" (${state.attempt}/${state.maxAttempts})"
    is VoiceState.ActiveNavigation -> "Active Navigation: ${state.destinationLabel}"
    is VoiceState.ConfirmingStop ->
        "Confirm Stop (${state.attempt}/${state.maxAttempts})"
    is VoiceState.Fault -> "Fault: ${state.reason}"
}

private fun stateBadgeColor(state: VoiceState): Color = when (state) {
    is VoiceState.Idle -> Color(0xFF78909C)
    is VoiceState.Initializing -> Color(0xFF42A5F5)
    is VoiceState.ListeningForWakeWord -> Color(0xFF00E676)
    is VoiceState.Activating,
    is VoiceState.ListeningForDestination,
    is VoiceState.ResolvingDestination -> Color(0xFFFFD600)
    is VoiceState.ConfirmingDestination,
    is VoiceState.ConfirmingStop -> Color(0xFFFF9100)
    is VoiceState.ActiveNavigation -> Color(0xFF00B0FF)
    is VoiceState.Fault -> Color(0xFFFF5252)
}
