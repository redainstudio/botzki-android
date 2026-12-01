package com.botzki.android.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.botzki.android.voice.VoiceCallDirection
import com.botzki.android.voice.VoiceCallStatus
import com.botzki.android.voice.VoiceCallUiState

/**
 * Full-screen overlay displayed inside the chat view during incoming, ringing, or active WebRTC voice calls.
 */
@Composable
fun BotzkiVoiceCallOverlay(
    callState: VoiceCallUiState,
    palette: BotzkiPalette,
    onAnswer: () -> Unit,
    onReject: () -> Unit,
    onEndCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit
) {
    if (callState.status == VoiceCallStatus.IDLE) return

    val context = LocalContext.current
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingAction?.invoke()
        } else {
            onReject()
        }
        pendingAction = null
    }

    fun runWithMicPermission(action: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            action()
        } else {
            pendingAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "callPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val overlayBg = if (palette.isDark) Color(0xF50F172A) else Color(0xF5F8FAFC)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(overlayBg)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                color = when (callState.status) {
                    VoiceCallStatus.CONNECTED -> Color(0xFF10B981).copy(alpha = 0.15f)
                    VoiceCallStatus.ERROR -> palette.danger.copy(alpha = 0.15f)
                    else -> palette.primary.copy(alpha = 0.15f)
                },
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = when (callState.status) {
                        VoiceCallStatus.RINGING -> if (callState.direction == VoiceCallDirection.INCOMING) "INCOMING VOICE CALL" else "RINGING..."
                        VoiceCallStatus.CALLING -> "CALLING..."
                        VoiceCallStatus.CONNECTING -> "CONNECTING AUDIO..."
                        VoiceCallStatus.CONNECTED -> "LIVE AUDIO CALL"
                        VoiceCallStatus.ENDED -> "CALL ENDED"
                        VoiceCallStatus.ERROR -> "CALL ERROR"
                        else -> ""
                    },
                    color = when (callState.status) {
                        VoiceCallStatus.CONNECTED -> Color(0xFF10B981)
                        VoiceCallStatus.ERROR -> palette.danger
                        else -> palette.primary
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Box(contentAlignment = Alignment.Center) {
                if (callState.status == VoiceCallStatus.RINGING || callState.status == VoiceCallStatus.CONNECTED) {
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(palette.primary.copy(alpha = 0.16f))
                    )
                }
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(palette.primary.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = palette.primary,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = callState.callerName ?: "Support Specialist",
                color = palette.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(6.dp))

            val statusSubtitle = when (callState.status) {
                VoiceCallStatus.CONNECTED -> formatCallDuration(callState.durationSeconds)
                VoiceCallStatus.ERROR -> callState.errorMessage ?: "Unable to connect call"
                VoiceCallStatus.ENDED -> callState.errorMessage ?: "Call disconnected"
                VoiceCallStatus.RINGING -> if (callState.direction == VoiceCallDirection.INCOMING) "Tap Answer to talk with support" else "Waiting for answer..."
                else -> "Establishing secure WebRTC audio..."
            }
            Text(
                text = statusSubtitle,
                color = palette.textSecondary,
                fontSize = 14.sp
            )

            if (callState.peerMuted && callState.status == VoiceCallStatus.CONNECTED) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = Color(0xFFF59E0B).copy(alpha = 0.15f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "Specialist muted",
                        color = Color(0xFFD97706),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(42.dp))

            if (callState.status == VoiceCallStatus.RINGING && callState.direction == VoiceCallDirection.INCOMING) {
                Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = onReject,
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEF4444))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = "Decline call",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Decline", color = palette.textSecondary, fontSize = 12.sp)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = { runWithMicPermission(onAnswer) },
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = "Answer call",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Answer", color = palette.textSecondary, fontSize = 12.sp)
                    }
                }
            } else if (callState.status != VoiceCallStatus.ENDED && callState.status != VoiceCallStatus.ERROR) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (callState.isMuted) palette.danger.copy(alpha = 0.2f) else palette.surfaceVariant)
                    ) {
                        Icon(
                            imageVector = if (callState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = "Mute microphone",
                            tint = if (callState.isMuted) palette.danger else palette.textPrimary
                        )
                    }

                    IconButton(
                        onClick = onEndCall,
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "End call",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    IconButton(
                        onClick = onToggleSpeaker,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (callState.isSpeakerOn) palette.primary.copy(alpha = 0.2f) else palette.surfaceVariant)
                    ) {
                        Icon(
                            imageVector = if (callState.isSpeakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                            contentDescription = "Toggle speaker",
                            tint = if (callState.isSpeakerOn) palette.primary else palette.textPrimary
                        )
                    }
                }
            }
        }
    }
}

private fun formatCallDuration(totalSeconds: Int): String {
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return "%02d:%02d".format(mins, secs)
}
