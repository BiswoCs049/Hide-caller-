package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ActiveCallPhase
import com.example.data.ActiveCallSession
import com.example.data.CallDirection
import com.example.data.formatDuration
import com.example.ui.theme.CallActiveGreen
import com.example.ui.theme.CallEndRed
import com.example.ui.theme.CallHoldAmber
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun ActiveCallOverlay(
    session: ActiveCallSession,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleHold: () -> Unit,
    onSendDtmf: (Char) -> Unit,
    onEndCall: () -> Unit,
    onAnswerIncoming: () -> Unit,
    onDeclineIncoming: (block: Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSaveNote: (callId: String, note: String) -> Unit,
) {
    var showKeypad by remember { mutableStateOf(false) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var noteDraft by remember { mutableStateOf("") }

    val pulseTransition = rememberInfiniteTransition(label = "call_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_value",
    )

    val ringColor = when (session.phase) {
        ActiveCallPhase.CONNECTED -> CallActiveGreen
        ActiveCallPhase.ON_HOLD -> CallHoldAmber
        ActiveCallPhase.FAILED, ActiveCallPhase.ENDED -> CallEndRed
        else -> MaterialTheme.colorScheme.primary
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceContainer,
                        MaterialTheme.colorScheme.background,
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 500.dp)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top Privacy Banner
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(50),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (session.direction == CallDirection.INCOMING) {
                                "INCOMING VIA ${session.virtualNumber?.maskedDisplay() ?: "VIRTUAL LINE"}"
                            } else {
                                "CALLER ID: ${session.callerIdMode.displayPreview.uppercase()}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = session.routeType.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Center Identity & Pulse Rings
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier.size(168.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (session.phase != ActiveCallPhase.ENDED && session.phase != ActiveCallPhase.FAILED) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val r1 = (size.minDimension / 2f) * (0.58f + pulse * 0.42f)
                            val r2 = (size.minDimension / 2f) * (0.58f + ((pulse + 0.5f) % 1f) * 0.42f)
                            drawCircle(
                                color = ringColor.copy(alpha = (1f - pulse) * 0.35f),
                                radius = r1,
                                style = Stroke(width = 3f),
                            )
                            drawCircle(
                                color = ringColor.copy(alpha = (1f - ((pulse + 0.5f) % 1f)) * 0.35f),
                                radius = r2,
                                style = Stroke(width = 3f),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(100.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(2.dp, ringColor.copy(alpha = 0.7f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = "Protected call",
                            tint = ringColor,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    text = session.remoteDisplayName?.takeIf { it.isNotBlank() } ?: session.remoteNumber,
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
                if (!session.remoteDisplayName.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = session.remoteNumber,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = when (session.phase) {
                        ActiveCallPhase.CONNECTED -> formatDuration(session.durationSeconds)
                        ActiveCallPhase.ON_HOLD -> "ON HOLD • ${formatDuration(session.durationSeconds)}"
                        ActiveCallPhase.INCOMING_RINGING -> "Incoming Private Call"
                        ActiveCallPhase.ENDED -> "Ended • ${formatDuration(session.durationSeconds)}"
                        ActiveCallPhase.FAILED -> "Call Failed"
                        else -> session.statusDetail
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = ringColor,
                    modifier = Modifier.testTag("active_call_timer"),
                )

                Spacer(Modifier.height(6.dp))
                Text(
                    text = session.errorReason ?: session.statusDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (session.errorReason != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )

                if (session.dtmfHistory.isNotEmpty() && showKeypad) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "DTMF: ${session.dtmfHistory}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // Bottom Controls
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (session.phase) {
                    ActiveCallPhase.INCOMING_RINGING -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CallRoundAction(
                                icon = Icons.Filled.CallEnd,
                                label = "Decline",
                                containerColor = CallEndRed,
                                contentColor = MaterialTheme.colorScheme.onError,
                                onClick = { onDeclineIncoming(false) },
                                tag = "decline_call_button",
                            )
                            CallRoundAction(
                                icon = Icons.Filled.Block,
                                label = "Block",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.error,
                                onClick = { onDeclineIncoming(true) },
                                tag = "decline_block_button",
                            )
                            CallRoundAction(
                                icon = Icons.Filled.Call,
                                label = "Answer",
                                containerColor = CallActiveGreen,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                onClick = onAnswerIncoming,
                                tag = "answer_call_button",
                            )
                        }
                    }

                    ActiveCallPhase.ENDED, ActiveCallPhase.FAILED -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (session.persistedCallId != null) {
                                TextButton(onClick = { showNoteDialog = true }) {
                                    Icon(Icons.Outlined.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Encrypted Call Note")
                                }
                            }
                            Button(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("dismiss_call_button"),
                            ) {
                                Text("Return to Dialer", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }

                    else -> {
                        AnimatedVisibility(visible = showKeypad) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(bottom = 16.dp),
                            ) {
                                listOf(
                                    listOf('1', '2', '3'),
                                    listOf('4', '5', '6'),
                                    listOf('7', '8', '9'),
                                    listOf('*', '0', '#'),
                                ).forEach { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                    ) {
                                        row.forEach { d ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                shape = CircleShape,
                                                modifier = Modifier
                                                    .size(58.dp)
                                                    .clip(CircleShape)
                                                    .clickable { onSendDtmf(d) },
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = d.toString(),
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 20.sp,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            InCallToggle(
                                icon = if (session.muted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                label = "Mute",
                                active = session.muted,
                                onClick = onToggleMute,
                                tag = "mute_button",
                            )
                            InCallToggle(
                                icon = Icons.Filled.Dialpad,
                                label = "Keypad",
                                active = showKeypad,
                                onClick = { showKeypad = !showKeypad },
                                tag = "in_call_keypad_button",
                            )
                            InCallToggle(
                                icon = if (session.speakerOn) Icons.Filled.VolumeUp else Icons.Outlined.VolumeUp,
                                label = "Speaker",
                                active = session.speakerOn,
                                onClick = onToggleSpeaker,
                                tag = "speaker_button",
                            )
                            InCallToggle(
                                icon = if (session.onHold) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                label = if (session.onHold) "Resume" else "Hold",
                                active = session.onHold,
                                onClick = onToggleHold,
                                tag = "hold_button",
                            )
                        }

                        Spacer(Modifier.height(28.dp))

                        Surface(
                            color = CallEndRed,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(74.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onEndCall)
                                .testTag("end_call_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.CallEnd,
                                    contentDescription = "End call",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNoteDialog && session.persistedCallId != null) {
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text("Encrypted Call Note") },
            text = {
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it.take(400) },
                    label = { Text("Note (AES-256-GCM encrypted)") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSaveNote(session.persistedCallId, noteDraft)
                    noteDraft = ""
                    showNoteDialog = false
                }) {
                    Text("Encrypt & Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun InCallToggle(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = CircleShape,
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .testTag(tag),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CallRoundAction(
    icon: ImageVector,
    label: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    tag: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            color = containerColor,
            shape = CircleShape,
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .testTag(tag),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
