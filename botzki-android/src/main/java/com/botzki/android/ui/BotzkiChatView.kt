package com.botzki.android.ui

import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.botzki.android.Botzki
import com.botzki.android.BotzkiHeaderVariant
import com.botzki.android.BotzkiThemeMode
import com.botzki.android.model.BotzkiTemplateMessage
import com.botzki.android.state.BotzkiChatController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-featured, embedded Jetpack Compose chat interface powered by [BotzkiChatController].
 */
@Composable
fun BotzkiChatView(
    modifier: Modifier = Modifier,
    controller: BotzkiChatController = remember { Botzki.createChatController() },
    title: String? = null,
    subtitle: String? = null,
    themeMode: BotzkiThemeMode = BotzkiThemeMode.AUTO,
    primaryColor: String? = null,
    headerVariant: BotzkiHeaderVariant = BotzkiHeaderVariant.WAVE,
    greetingTitle: String = "Hello! How can I help you today?",
    greeting: String = "Ask me anything or pick a topic below to get started.",
    templateTitle: String = "POPULAR QUESTIONS",
    templateMessages: List<BotzkiTemplateMessage> = emptyList(),
    placeholder: String = "Compose your message...",
    enableImageUpload: Boolean = true,
    showSupportButton: Boolean = true,
    showNewChatButton: Boolean = true,
    showCloseButton: Boolean = false,
    showHandoffBanner: Boolean = true,
    showBackToBotButton: Boolean = true,
    showFeedback: Boolean = true,
    showCitations: Boolean = false,
    showCopyButton: Boolean = true,
    showBranding: Boolean = true,
    onClose: () -> Unit = {}
) {
    val uiState by controller.uiState.collectAsState()
    val resolvedPrimary = primaryColor ?: uiState.botInfo?.primaryColor
    val palette = rememberBotzkiPalette(themeMode = themeMode, primaryColorHex = resolvedPrimary)

    val displayTitle = title ?: uiState.botInfo?.widgetTitle ?: uiState.botInfo?.name ?: "AI Assistant"
    val displaySubtitle = subtitle ?: uiState.botInfo?.widgetSubtitle
    val templates = remember(templateMessages, uiState.botInfo?.starterPrompts) {
        if (templateMessages.isNotEmpty()) {
            templateMessages
        } else {
            (uiState.botInfo?.starterPrompts ?: emptyList()).map { BotzkiTemplateMessage(title = it) }
        }
    }

    var inputText by remember { mutableStateOf("") }
    var pendingImageBase64 by remember { mutableStateOf<String?>(null) }
    var pendingImageMime by remember { mutableStateOf<String?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val encoded = withContext(Dispatchers.IO) {
                try {
                    val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    if (bytes == null || bytes.size > 5 * 1024 * 1024) {
                        Pair<String?, String?>(null, "Image must be smaller than 5 MB.")
                    } else {
                        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        Pair("data:$mime;base64,$b64", mime)
                    }
                } catch (e: Exception) {
                    Pair<String?, String?>(null, e.message ?: "Failed to read image.")
                }
            }
            if (encoded.first != null) {
                pendingImageBase64 = encoded.first
                pendingImageMime = encoded.second
                localError = null
            } else {
                localError = encoded.second
            }
        }
    }

    LaunchedEffect(uiState.messages.size, uiState.messages.lastOrNull()?.content) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    // Email-required dialog during human handoff
    if (uiState.requiresEmailForHandoff) {
        var emailInput by remember { mutableStateOf("") }
        var nameInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { controller.dismissEmailPrompt() },
            title = { Text("Connect with Support") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Please enter your email address so our support team can follow up with you.",
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        label = { Text("Email address *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (emailInput.isNotBlank()) {
                            controller.requestHumanHandoff(
                                reason = uiState.pendingHandoffReason,
                                visitorName = nameInput.ifBlank { null },
                                visitorEmail = emailInput.trim()
                            )
                        }
                    },
                    enabled = emailInput.contains("@")
                ) {
                    Text("Connect")
                }
            },
            dismissButton = {
                TextButton(onClick = { controller.dismissEmailPrompt() }) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .imePadding()
            .navigationBarsPadding()
    ) {
        BotzkiHeader(
            title = displayTitle,
            subtitle = displaySubtitle,
            palette = palette,
            headerVariant = headerVariant,
            isHandoffActive = uiState.isHandoffActive,
            operatorName = uiState.assignedOperator?.name,
            showSupportButton = showSupportButton,
            showNewChatButton = showNewChatButton,
            showCloseButton = showCloseButton,
            onSupportClick = { controller.requestHumanHandoff(reason = "User requested from header") },
            onNewChatClick = { controller.newChat() },
            onCloseClick = onClose
        )

        // Live Human Handoff Status Banner
        if (showHandoffBanner && (uiState.isHandoffActive || uiState.isWaitingForHuman)) {
            Surface(
                color = if (uiState.isWaitingForHuman) Color(0xFFFEF3C7) else Color(0xFFDCFCE7),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (uiState.isWaitingForHuman) {
                            "Connecting with support..."
                        } else {
                            "Connected with ${uiState.assignedOperator?.name ?: "Support Specialist"}"
                        },
                        color = Color(0xFF0F172A),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    if (showBackToBotButton) {
                        Text(
                            text = "Back to Bot",
                            color = palette.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { controller.cancelHumanHandoff() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Messages or Welcome Screen
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (uiState.messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = greetingTitle,
                        color = palette.textPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = greeting,
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )

                    if (templates.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(22.dp))
                        Text(
                            text = templateTitle,
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            templates.chunked(2).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowItems.forEach { item ->
                                        Surface(
                                            color = palette.surface,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, palette.border),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { controller.sendMessage(item.prompt) }
                                        ) {
                                            Text(
                                                text = item.title,
                                                color = palette.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
                                            )
                                        }
                                    }
                                    if (rowItems.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(uiState.messages, key = { it.id }) { msg ->
                        BotzkiMessageBubble(
                            message = msg,
                            palette = palette,
                            showFeedback = showFeedback,
                            showCitations = showCitations,
                            showCopyButton = showCopyButton,
                            onFeedback = { id, rating -> controller.submitFeedback(id, rating) },
                            onExecuteAction = { controller.executeAction(it) },
                            onCancelAction = { controller.cancelAction(it) }
                        )
                    }

                    // Inline CSAT Card when ticket resolves
                    if (!uiState.pendingCsatTicketId.isNullOrBlank()) {
                        item(key = "csat_card") {
                            CsatRatingCard(
                                palette = palette,
                                submitted = uiState.csatSubmitted,
                                onSubmit = { rating, comment -> controller.submitCsat(rating, comment) }
                            )
                        }
                    }
                }
            }
        }

        // Error Banner with Retry
        val activeError = localError ?: uiState.error
        if (!activeError.isNullOrBlank()) {
            Surface(
                color = palette.danger.copy(alpha = 0.12f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = activeError,
                        color = palette.danger,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (uiState.error != null) {
                        IconButton(onClick = { controller.retryLastMessage() }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = palette.danger, modifier = Modifier.size(16.dp))
                        }
                    }
                    IconButton(
                        onClick = {
                            localError = null
                            controller.dismissError()
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = palette.danger, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Composer Card
        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (!pendingImageBase64.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        Surface(
                            color = palette.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("Image attached", color = palette.textPrimary, fontSize = 11.sp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove attachment",
                                    tint = palette.textSecondary,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable {
                                            pendingImageBase64 = null
                                            pendingImageMime = null
                                        }
                                )
                            }
                        }
                    }
                }

                BasicTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    textStyle = TextStyle(
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    ),
                    cursorBrush = SolidColor(palette.primary),
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    decorationBox = { inner ->
                        if (inputText.isEmpty()) {
                            Text(placeholder, color = palette.textSecondary, fontSize = 14.sp)
                        }
                        inner()
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (enableImageUpload) {
                            IconButton(
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AttachFile,
                                    contentDescription = "Attach image",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    val canSend = inputText.isNotBlank() || !pendingImageBase64.isNullOrBlank()
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    uiState.isStreaming -> palette.danger
                                    canSend -> palette.primary
                                    else -> palette.surfaceVariant
                                }
                            )
                            .clickable(enabled = uiState.isStreaming || canSend) {
                                if (uiState.isStreaming) {
                                    controller.stopStreaming()
                                } else {
                                    val msg = inputText
                                    val img = pendingImageBase64
                                    val mime = pendingImageMime
                                    inputText = ""
                                    pendingImageBase64 = null
                                    pendingImageMime = null
                                    controller.sendMessage(msg, img, mime)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (uiState.isStreaming) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.Send,
                            contentDescription = if (uiState.isStreaming) "Stop" else "Send",
                            tint = if (uiState.isStreaming || canSend) Color.White else palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (showBranding) {
            Text(
                text = "Powered by ⚡ Botzki",
                color = palette.textSecondary,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            )
        }
    }
}

@Composable
private fun CsatRatingCard(
    palette: BotzkiPalette,
    submitted: Boolean,
    onSubmit: (Int, String?) -> Unit
) {
    var selectedStars by remember { mutableIntStateOf(0) }
    var comment by remember { mutableStateOf("") }

    Surface(
        color = palette.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (submitted) {
                Text(
                    text = "Thank you for your feedback!",
                    color = palette.success,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                Text(
                    text = "How was your support experience?",
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { star ->
                        Icon(
                            imageVector = if (star <= selectedStars) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = "$star stars",
                            tint = if (star <= selectedStars) Color(0xFFF59E0B) else palette.textSecondary,
                            modifier = Modifier
                                .size(28.dp)
                                .clickable { selectedStars = star }
                        )
                    }
                }
                if (selectedStars > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        placeholder = { Text("Optional feedback...", fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { onSubmit(selectedStars, comment.ifBlank { null }) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                    ) {
                        Text("Submit Rating", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
