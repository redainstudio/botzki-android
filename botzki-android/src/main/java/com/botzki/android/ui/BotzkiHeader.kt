package com.botzki.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.botzki.android.BotzkiHeaderVariant

@Composable
fun BotzkiHeader(
    title: String,
    subtitle: String?,
    palette: BotzkiPalette,
    headerVariant: BotzkiHeaderVariant = BotzkiHeaderVariant.WAVE,
    isHandoffActive: Boolean = false,
    operatorName: String? = null,
    showSupportButton: Boolean = true,
    showNewChatButton: Boolean = true,
    showCloseButton: Boolean = true,
    onSupportClick: () -> Unit = {},
    onNewChatClick: () -> Unit = {},
    onCloseClick: () -> Unit = {}
) {
    val headerBg = palette.primary
    val headerFg = palette.onPrimary

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBg)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isHandoffActive) Icons.Rounded.HeadsetMic else Icons.Rounded.SmartToy,
                            contentDescription = null,
                            tint = headerFg,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (isHandoffActive && !operatorName.isNullOrBlank()) operatorName else title,
                                color = headerFg,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF22C55E))
                            )
                        }
                        if (!subtitle.isNullOrBlank() || isHandoffActive) {
                            Text(
                                text = if (isHandoffActive) "Live Support Active" else subtitle.orEmpty(),
                                color = headerFg.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showSupportButton && !isHandoffActive) {
                        IconButton(onClick = onSupportClick, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.HeadsetMic,
                                contentDescription = "Talk to human support",
                                tint = headerFg,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (showNewChatButton) {
                        IconButton(onClick = onNewChatClick, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Start new chat",
                                tint = headerFg,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    if (showCloseButton) {
                        IconButton(onClick = onCloseClick, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close chat",
                                tint = headerFg,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        if (headerVariant != BotzkiHeaderVariant.NONE && headerVariant != BotzkiHeaderVariant.STRAIGHT) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .background(palette.background)
            ) {
                val w = size.width
                val h = size.height
                val path = Path().apply {
                    moveTo(0f, 0f)
                    when (headerVariant) {
                        BotzkiHeaderVariant.WAVE -> {
                            cubicTo(w * 0.25f, h * 1.1f, w * 0.65f, -h * 0.2f, w, h * 0.7f)
                            lineTo(w, 0f)
                        }
                        BotzkiHeaderVariant.CURVE -> {
                            quadraticTo(w * 0.5f, h * 1.4f, w, 0f)
                        }
                        BotzkiHeaderVariant.SLANT -> {
                            lineTo(0f, h)
                            lineTo(w, 0f)
                        }
                        else -> {}
                    }
                    close()
                }
                drawPath(path = path, color = headerBg)
            }
        }
    }
}
