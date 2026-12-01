package com.botzki.android.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.botzki.android.Botzki
import com.botzki.android.R
import com.botzki.android.model.BotzkiMessage
import com.botzki.android.model.MessageRole
import com.botzki.android.model.ProposedBotAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BotzkiMessageBubble(
    message: BotzkiMessage,
    palette: BotzkiPalette,
    showAvatars: Boolean = true,
    showUserAvatar: Boolean = false,
    userLabel: String? = null,
    showFeedback: Boolean = true,
    showCitations: Boolean = false,
    showCopyButton: Boolean = true,
    enableVoiceOutput: Boolean = true,
    enableActionEngine: Boolean = true,
    onFeedback: (String, String) -> Unit = { _, _ -> },
    onExecuteAction: (ProposedBotAction) -> Unit = {},
    onCancelAction: (ProposedBotAction) -> Unit = {},
    onSpeakText: (String) -> Unit = {},
    onSendActionMessage: (String) -> Unit = {},
    onSubmitLead: (messageId: String, email: String, name: String?, phone: String?) -> Unit = { _, _, _, _ -> },
    onImageClick: (Bitmap) -> Unit = {}
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }

    if (message.role == MessageRole.SYSTEM) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = palette.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.border)
            ) {
                Text(
                    text = message.content,
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
        return
    }

    val isUser = message.role == MessageRole.USER
    val isOperator = message.senderType?.equals("operator", ignoreCase = true) == true
    val timeLabel = remember(message.createdAt) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.createdAt))
    }

    val loadedBitmap by produceState<Bitmap?>(initialValue = null, message.imageBase64, message.imageUrl) {
        value = withContext(Dispatchers.IO) {
            try {
                if (!message.imageBase64.isNullOrBlank()) {
                    val clean = message.imageBase64.substringAfter("base64,", message.imageBase64)
                    val bytes = Base64.decode(clean, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                } else if (!message.imageUrl.isNullOrBlank()) {
                    val host = if (Botzki.isInitialized) Botzki.config.normalizedApiHost else "https://api.botzki.com"
                    val resolved = if (message.imageUrl.startsWith("/")) "$host${message.imageUrl}" else message.imageUrl
                    URL(resolved).openStream().use { BitmapFactory.decodeStream(it) }
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!isUser && showAvatars) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp, end = 8.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(palette.primary.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center
            ) {
                if (isOperator) {
                    val initials = (message.senderName ?: "SS")
                        .split(" ")
                        .take(2)
                        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                        .joinToString("")
                        .ifBlank { "SS" }
                    Text(
                        text = initials,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.botzki_logo_white),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Column(
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            if (isUser && !userLabel.isNullOrBlank()) {
                Text(
                    text = userLabel,
                    color = palette.textSecondary,
                    fontSize = 10.5.sp,
                    modifier = Modifier.padding(end = 4.dp, bottom = 2.dp)
                )
            }

            Surface(
                color = if (isUser) palette.userBubble else if (palette.isDark) palette.assistantBubble else Color.White,
                shape = RoundedCornerShape(
                    topStart = 14.dp,
                    topEnd = 14.dp,
                    bottomStart = if (isUser) 14.dp else 4.dp,
                    bottomEnd = if (isUser) 4.dp else 14.dp
                ),
                border = if (isUser) null else BorderStroke(1.dp, palette.border),
                shadowElevation = if (isUser || palette.isDark) 0.dp else 1.dp,
                modifier = Modifier.widthIn(max = 280.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)) {
                    loadedBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Attached image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onImageClick(bmp) }
                        )
                        if (message.content.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }

                    if (message.content.isBlank() && message.isStreaming) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = palette.primary
                            )
                            Text(
                                text = "Thinking...",
                                color = palette.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                    } else if (message.content.isNotBlank()) {
                        Text(
                            text = message.content,
                            color = if (isUser) palette.userText else palette.assistantText,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp
                        )
                        if (!message.isStreaming) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .padding(top = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = timeLabel,
                                    color = if (isUser) Color.White.copy(alpha = 0.75f) else palette.textSecondary.copy(alpha = 0.75f),
                                    fontSize = 10.sp
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = if (isUser) Color.White.copy(alpha = 0.75f) else palette.textSecondary.copy(alpha = 0.75f),
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }

                    if (!isUser && showCitations && message.citations.isNotEmpty() && !message.isStreaming) {
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            message.citations.forEach { citation ->
                                Surface(
                                    color = palette.surfaceVariant,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, palette.border)
                                ) {
                                    Text(
                                        text = citation.displayTitle,
                                        color = palette.textSecondary,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (!isUser && !message.isStreaming && message.microWidget != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        BotzkiMicroWidgetView(
                            widget = message.microWidget,
                            palette = palette,
                            onActionMessage = onSendActionMessage,
                            onFeedbackRating = { rating -> onFeedback(message.id, if (rating >= 4) "up" else "down") }
                        )
                    }

                    if (!isUser && !message.isStreaming && message.leadCapture != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        BotzkiLeadCaptureWidget(
                            leadCapture = message.leadCapture,
                            palette = palette,
                            onSubmit = { email, name, phone -> onSubmitLead(message.id, email, name, phone) }
                        )
                    }

                    if (enableActionEngine) {
                        message.proposedAction?.let { action ->
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                color = palette.surface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, palette.border)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = action.displayName ?: action.actionName,
                                        color = palette.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val desc = action.confirmationPrompt ?: action.description
                                    if (!desc.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = desc,
                                            color = palette.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    when (action.status) {
                                        "executing" -> {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("Executing...", color = palette.textSecondary, fontSize = 12.sp)
                                            }
                                        }
                                        "completed" -> {
                                            Text(
                                                text = action.successMessage ?: "Action completed",
                                                color = palette.success,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        "cancelled" -> {
                                            Text("Cancelled", color = palette.textSecondary, fontSize = 12.sp)
                                        }
                                        "failed" -> {
                                            Text(action.error ?: "Action failed", color = palette.danger, fontSize = 12.sp)
                                        }
                                        else -> {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = { onExecuteAction(action) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                                                    modifier = Modifier.height(34.dp)
                                                ) {
                                                    Text("Confirm", fontSize = 12.sp)
                                                }
                                                OutlinedButton(
                                                    onClick = { onCancelAction(action) },
                                                    modifier = Modifier.height(34.dp)
                                                ) {
                                                    Text("Cancel", fontSize = 12.sp, color = palette.textPrimary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!isUser && !message.isStreaming && message.content.isNotBlank()) {
                Row(
                    modifier = Modifier.padding(top = 5.dp, start = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (showCopyButton) {
                        Icon(
                            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = "Copy message",
                            tint = if (copied) palette.success else palette.textSecondary.copy(alpha = 0.7f),
                            modifier = Modifier
                                .size(14.dp)
                                .clickable {
                                    clipboard.setText(AnnotatedString(message.content))
                                    copied = true
                                }
                        )
                    }
                    if (enableVoiceOutput) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Read aloud",
                            tint = palette.textSecondary.copy(alpha = 0.7f),
                            modifier = Modifier
                                .size(15.dp)
                                .clickable { onSpeakText(message.content) }
                        )
                    }
                    if (showFeedback) {
                        Icon(
                            imageVector = Icons.Rounded.ThumbUp,
                            contentDescription = "Helpful",
                            tint = if (message.feedback == "up") palette.primary else palette.textSecondary.copy(alpha = 0.7f),
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { onFeedback(message.id, "up") }
                        )
                        Icon(
                            imageVector = Icons.Rounded.ThumbDown,
                            contentDescription = "Not helpful",
                            tint = if (message.feedback == "down") palette.danger else palette.textSecondary.copy(alpha = 0.7f),
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { onFeedback(message.id, "down") }
                        )
                    }
                }
            }
        }

        if (isUser && showUserAvatar) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp, start = 8.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = (userLabel ?: "Y").first().uppercaseChar().toString(),
                    color = palette.textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
