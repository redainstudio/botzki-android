package com.botzki.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.botzki.android.BotzkiHeaderVariant
import com.botzki.android.R

@Composable
fun BotzkiHeader(
    title: String,
    subtitle: String?,
    palette: BotzkiPalette,
    headerVariant: BotzkiHeaderVariant = BotzkiHeaderVariant.WAVE,
    headerBackground: String? = null,
    headerTextColor: String? = null,
    headerDivider: Boolean = true,
    applyStatusBarPadding: Boolean = false,
    isHandoffActive: Boolean = false,
    operatorName: String? = null,
    enableHumanHandoff: Boolean = true,
    enableVoiceCall: Boolean = true,
    showSupportButton: Boolean = true,
    showNewChatButton: Boolean = true,
    showClearButton: Boolean = true,
    showExportButton: Boolean = true,
    showCloseButton: Boolean = true,
    onSupportClick: () -> Unit = {},
    onCallClick: () -> Unit = {},
    onNewChatClick: () -> Unit = {},
    onClearChatClick: () -> Unit = {},
    onExportChatClick: () -> Unit = {},
    onCloseClick: () -> Unit = {}
) {
    val headerStart = parseHexColor(headerBackground, palette.primary)
    val headerEnd = Color(
        red = (headerStart.red * 0.72f).coerceIn(0f, 1f),
        green = (headerStart.green * 0.78f).coerceIn(0f, 1f),
        blue = (headerStart.blue * 1.05f).coerceIn(0f, 1f),
        alpha = 1f
    )
    val headerBrush = Brush.horizontalGradient(listOf(headerStart, headerEnd))
    val headerFg = parseHexColor(headerTextColor, palette.onPrimary)
    var menuExpanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBrush)
                .then(if (applyStatusBarPadding) Modifier.statusBarsPadding() else Modifier)
                .padding(horizontal = 14.dp, vertical = 12.dp)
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
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isHandoffActive) {
                            Icon(
                                imageVector = Icons.Rounded.HeadsetMic,
                                contentDescription = null,
                                tint = headerFg,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.botzki_logo_white),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = title,
                            color = headerFg,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF22C55E))
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showNewChatButton) {
                        IconButton(onClick = onNewChatClick, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Start new chat",
                                tint = headerFg,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    if (enableVoiceCall && isHandoffActive) {
                        IconButton(onClick = onCallClick, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = "Call support specialist",
                                tint = headerFg,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else if (enableHumanHandoff && showSupportButton && !isHandoffActive) {
                        IconButton(onClick = onSupportClick, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.HeadsetMic,
                                contentDescription = "Talk to human support",
                                tint = headerFg,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Box {
                        IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options",
                                tint = headerFg,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            if (showClearButton) {
                                DropdownMenuItem(
                                    text = { Text("Clear Chat") },
                                    onClick = {
                                        menuExpanded = false
                                        onClearChatClick()
                                    }
                                )
                            }
                            if (showExportButton) {
                                DropdownMenuItem(
                                    text = { Text("Export Transcript") },
                                    onClick = {
                                        menuExpanded = false
                                        onExportChatClick()
                                    }
                                )
                            }
                            if (enableHumanHandoff && showSupportButton && !isHandoffActive) {
                                DropdownMenuItem(
                                    text = { Text("Talk to Human Support") },
                                    onClick = {
                                        menuExpanded = false
                                        onSupportClick()
                                    }
                                )
                            }
                        }
                    }

                    if (showCloseButton) {
                        IconButton(onClick = onCloseClick, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close chat",
                                tint = headerFg,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        if (headerDivider && headerVariant != BotzkiHeaderVariant.NONE && headerVariant != BotzkiHeaderVariant.STRAIGHT) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .background(palette.background)
            ) {
                val w = size.width
                val h = size.height
                val path = Path().apply {
                    moveTo(0f, 0f)
                    when (headerVariant) {
                        BotzkiHeaderVariant.WAVE -> {
                            cubicTo(w * 0.25f, h * 1.15f, w * 0.65f, -h * 0.25f, w, h * 0.75f)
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
                drawPath(path = path, brush = headerBrush)
            }
        }
    }
}
