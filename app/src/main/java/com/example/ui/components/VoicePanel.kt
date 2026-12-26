package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.ObsidianSurfaceHighest
import com.example.ui.theme.TextMuted
import com.example.voice.SttPhase
import com.example.voice.SttState
import com.example.voice.TtsReadiness
import com.example.voice.TtsState
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

@Composable
fun VoiceDiagnosticsPanel(
    ttsState: TtsState,
    sttState: SttState,
    microphoneGranted: Boolean,
    onSpeak: (String) -> Unit,
    onStopSpeak: () -> Unit,
    onRateChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onStartStt: () -> Unit,
    onStopStt: () -> Unit,
    onRequestMic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val defaultSample = stringResource(R.string.tts_default_sample)
    var ttsPrompt by rememberSaveable { mutableStateOf(defaultSample) }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            NexaPanelCard(accentBorder = ttsState.isSpeaking) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        IconBadge(
                            icon = Icons.Rounded.RecordVoiceOver,
                            tint = CyanElectric,
                            contentDescription = "Text-to-Speech",
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.tts_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${ttsState.engineName} · ${ttsState.activeLocale}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                    StatusPill(
                        label = if (ttsState.isSpeaking) "Speaking" else ttsState.readiness.label,
                        toneColor = when {
                            ttsState.isSpeaking -> CyanElectric
                            ttsState.readiness == TtsReadiness.READY -> EmeraldOnline
                            ttsState.readiness == TtsReadiness.INITIALIZING -> AmberWarning
                            else -> CoralError
                        },
                    )
                }

                OutlinedTextField(
                    value = ttsPrompt,
                    onValueChange = { if (it.length <= 400) ttsPrompt = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tts_prompt_input"),
                    label = { Text("Sample utterance") },
                    supportingText = {
                        Text(
                            text = "${ttsPrompt.length}/400 chars",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanElectric,
                        unfocusedBorderColor = HairlineBorder,
                        focusedContainerColor = ObsidianSurfaceHigh,
                        unfocusedContainerColor = ObsidianSurfaceHigh,
                    ),
                )

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Speech Rate", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            String.format("%.2fx", ttsState.speechRate),
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanElectric,
                        )
                    }
                    Slider(
                        value = ttsState.speechRate,
                        onValueChange = onRateChange,
                        valueRange = 0.5f..2.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = CyanElectric,
                            activeTrackColor = CyanElectric,
                            inactiveTrackColor = ObsidianSurfaceHighest,
                        ),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Pitch", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            String.format("%.2f", ttsState.pitch),
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanElectric,
                        )
                    }
                    Slider(
                        value = ttsState.pitch,
                        onValueChange = onPitchChange,
                        valueRange = 0.5f..1.5f,
                        colors = SliderDefaults.colors(
                            thumbColor = CyanElectric,
                            activeTrackColor = CyanElectric,
                            inactiveTrackColor = ObsidianSurfaceHighest,
                        ),
                    )
                }

                if (!ttsState.lastError.isNullOrBlank()) {
                    Text(
                        text = ttsState.lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = CoralError,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { onSpeak(ttsPrompt) },
                        enabled = ttsPrompt.isNotBlank() && ttsState.readiness == TtsReadiness.READY,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("tts_speak_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.tts_speak))
                    }
                    OutlinedButton(
                        onClick = onStopSpeak,
                        enabled = ttsState.isSpeaking,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("tts_stop_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.tts_stop))
                    }
                }
            }
        }

        item {
            val isListening = sttState.phase == SttPhase.LISTENING || sttState.phase == SttPhase.STARTING
            NexaPanelCard(accentBorder = isListening) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        IconBadge(
                            icon = if (microphoneGranted) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                            tint = if (microphoneGranted) EmeraldOnline else AmberWarning,
                            contentDescription = "Speech Recognizer",
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.stt_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (sttState.isAvailableOnDevice) {
                                    "On-device recognition service detected"
                                } else {
                                    "Recognition service unavailable"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    StatusPill(
                        label = sttState.phase.label,
                        toneColor = when (sttState.phase) {
                            SttPhase.LISTENING -> EmeraldOnline
                            SttPhase.STARTING, SttPhase.PROCESSING -> CyanElectric
                            SttPhase.ERROR, SttPhase.UNAVAILABLE -> CoralError
                            SttPhase.IDLE -> TextMuted
                        },
                    )
                }

                // Live RMS waveform bar driven by real SpeechRecognizer.onRmsChanged
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianSurfaceHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = if (isListening) CyanElectric else TextMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Input Signal Meter",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = String.format("%.1f dB", sttState.rmsDb),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isListening) CyanElectric else TextMuted,
                            )
                        }
                        RmsMeterCanvas(
                            rmsDb = sttState.rmsDb,
                            active = isListening,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp),
                        )
                    }
                }

                if (sttState.partialTranscript.isNotBlank() || sttState.finalTranscript.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianSurfaceHighest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (sttState.partialTranscript.isNotBlank()) "Live Partial" else "Recognized Transcript",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanElectric,
                            )
                            Text(
                                text = sttState.partialTranscript.ifBlank { sttState.finalTranscript },
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val confidence = sttState.confidence
                            if (sttState.partialTranscript.isBlank() && confidence != null) {
                                Text(
                                    text = "Confidence: ${(confidence * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldOnline,
                                )
                            }
                        }
                    }
                }

                if (!sttState.lastError.isNullOrBlank()) {
                    Text(
                        text = sttState.lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = CoralError,
                    )
                }

                if (!microphoneGranted) {
                    Button(
                        onClick = onRequestMic,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("stt_grant_mic_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberWarning,
                            contentColor = MaterialTheme.colorScheme.background,
                        ),
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.stt_grant_mic))
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onStartStt,
                            enabled = !isListening && sttState.isAvailableOnDevice,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("stt_start_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.stt_start))
                        }
                        OutlinedButton(
                            onClick = onStopStt,
                            enabled = isListening,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("stt_stop_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.stt_stop))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RmsMeterCanvas(
    rmsDb: Float,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val normalized by animateFloatAsState(
        targetValue = if (active) ((rmsDb + 2f) / 12f).coerceIn(0.08f, 1f) else 0.06f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f),
        label = "rms_level",
    )
    Canvas(modifier = modifier) {
        val barCount = 24
        val gap = 6.dp.toPx()
        val barWidth = (size.width - gap * (barCount - 1)) / barCount
        for (i in 0 until barCount) {
            val wave = if (active) {
                0.35f + 0.65f * abs(sin((i * 0.55f) + (rmsDb * 0.6f)))
            } else {
                0.3f
            }
            val heightRatio = max(0.14f, normalized * wave)
            val barHeight = size.height * heightRatio
            val top = (size.height - barHeight) / 2f
            drawRoundRect(
                color = if (active) CyanElectric.copy(alpha = 0.35f + 0.65f * heightRatio) else TextMuted.copy(alpha = 0.25f),
                topLeft = Offset(x = i * (barWidth + gap), y = top),
                size = Size(width = barWidth, height = barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}
