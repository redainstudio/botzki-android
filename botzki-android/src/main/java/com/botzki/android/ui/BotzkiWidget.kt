package com.botzki.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.botzki.android.Botzki
import com.botzki.android.BotzkiHeaderVariant
import com.botzki.android.BotzkiThemeMode
import com.botzki.android.R
import com.botzki.android.model.BotzkiTemplateMessage
import com.botzki.android.state.BotzkiChatController

/**
 * Drop-in floating launcher button + Material 3 bottom sheet chat widget for Jetpack Compose screens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BotzkiWidget(
    modifier: Modifier = Modifier,
    controller: BotzkiChatController = remember { Botzki.createChatController() },
    title: String? = null,
    subtitle: String? = null,
    themeMode: BotzkiThemeMode = BotzkiThemeMode.AUTO,
    primaryColor: String? = null,
    headerVariant: BotzkiHeaderVariant = BotzkiHeaderVariant.WAVE,
    headerBackground: String? = null,
    headerTextColor: String? = null,
    headerDivider: Boolean = true,
    userBubbleColor: String? = null,
    userTextColor: String? = null,
    assistantBubbleColor: String? = null,
    assistantTextColor: String? = null,
    greetingTitle: String = "Hello! How can I help you today?",
    greeting: String = "Ask me anything or pick a topic below to get started.",
    templateTitle: String = "POPULAR QUESTIONS",
    templateMessages: List<BotzkiTemplateMessage> = emptyList(),
    placeholder: String = "Compose your message...",
    launcherLogo: Painter? = null,
    proactiveMessage: String? = null,
    unreadCount: Int = 0,
    maxFileSizeMb: Int = 5,
    enableImageUpload: Boolean = true,
    enableEmoji: Boolean = true,
    enableVoiceInput: Boolean = false,
    enableVoiceOutput: Boolean = true,
    enableHumanHandoff: Boolean = true,
    enableActionEngine: Boolean = true,
    enableVoiceCall: Boolean? = null,
    showAvatars: Boolean = true,
    showUserAvatar: Boolean = false,
    userLabel: String? = null,
    showSupportButton: Boolean = true,
    showNewChatButton: Boolean = true,
    showClearButton: Boolean = true,
    showExportButton: Boolean = true,
    showHandoffBanner: Boolean = true,
    showBackToBotButton: Boolean = true,
    showFeedback: Boolean = true,
    showCitations: Boolean = false,
    showCopyButton: Boolean = true,
    showBranding: Boolean = true,
    defaultOpen: Boolean = false,
    onOpen: () -> Unit = {},
    onClose: () -> Unit = {}
) {
    var isOpen by remember { mutableStateOf(defaultOpen) }
    var proactiveDismissed by remember { mutableStateOf(false) }
    val palette = rememberBotzkiPalette(themeMode = themeMode, primaryColorHex = primaryColor)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val resolvedLauncherLogo = launcherLogo ?: painterResource(id = R.drawable.botzki_logo_dark)

    Box(modifier = modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            if (!isOpen && !proactiveMessage.isNullOrBlank() && !proactiveDismissed) {
                Surface(
                    color = palette.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, palette.border),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .widthIn(max = 220.dp)
                        .clickable {
                            isOpen = true
                            onOpen()
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = proactiveMessage,
                            color = palette.textPrimary,
                            fontSize = 12.5.sp,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss",
                            tint = palette.textSecondary,
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { proactiveDismissed = true }
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
            }

            Box {
                FloatingActionButton(
                    onClick = {
                        isOpen = true
                        onOpen()
                    },
                    shape = CircleShape,
                    containerColor = if (launcherLogo == null) Color.White else palette.primary,
                    contentColor = Color.Unspecified,
                    modifier = Modifier.size(58.dp)
                ) {
                    Image(
                        painter = resolvedLauncherLogo,
                        contentDescription = "Open AI Assistant",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(36.dp)
                    )
                }

                if (unreadCount > 0 && !isOpen) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (unreadCount > 9) "9+" else unreadCount.toString(),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (isOpen) {
            ModalBottomSheet(
                onDismissRequest = {
                    isOpen = false
                    onClose()
                },
                sheetState = sheetState,
                dragHandle = null,
                containerColor = palette.background
            ) {
                BotzkiChatView(
                    modifier = Modifier.fillMaxHeight(0.92f),
                    controller = controller,
                    title = title,
                    subtitle = subtitle,
                    themeMode = themeMode,
                    primaryColor = primaryColor,
                    headerVariant = headerVariant,
                    headerBackground = headerBackground,
                    headerTextColor = headerTextColor,
                    headerDivider = headerDivider,
                    userBubbleColor = userBubbleColor,
                    userTextColor = userTextColor,
                    assistantBubbleColor = assistantBubbleColor,
                    assistantTextColor = assistantTextColor,
                    greetingTitle = greetingTitle,
                    greeting = greeting,
                    templateTitle = templateTitle,
                    templateMessages = templateMessages,
                    placeholder = placeholder,
                    maxFileSizeMb = maxFileSizeMb,
                    enableImageUpload = enableImageUpload,
                    enableEmoji = enableEmoji,
                    enableVoiceInput = enableVoiceInput,
                    enableVoiceOutput = enableVoiceOutput,
                    enableHumanHandoff = enableHumanHandoff,
                    enableActionEngine = enableActionEngine,
                    enableVoiceCall = enableVoiceCall,
                    showAvatars = showAvatars,
                    showUserAvatar = showUserAvatar,
                    userLabel = userLabel,
                    showSupportButton = showSupportButton,
                    showNewChatButton = showNewChatButton,
                    showClearButton = showClearButton,
                    showExportButton = showExportButton,
                    showCloseButton = true,
                    showHandoffBanner = showHandoffBanner,
                    showBackToBotButton = showBackToBotButton,
                    showFeedback = showFeedback,
                    showCitations = showCitations,
                    showCopyButton = showCopyButton,
                    showBranding = showBranding,
                    onClose = {
                        isOpen = false
                        onClose()
                    }
                )
            }
        }
    }
}
