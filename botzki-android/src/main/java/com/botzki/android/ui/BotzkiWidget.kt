package com.botzki.android.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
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
    greetingTitle: String = "Hello! How can I help you today?",
    greeting: String = "Ask me anything or pick a topic below to get started.",
    templateTitle: String = "POPULAR QUESTIONS",
    templateMessages: List<BotzkiTemplateMessage> = emptyList(),
    launcherLogo: Painter? = null,
    enableVoiceCall: Boolean? = null,
    showSupportButton: Boolean = true,
    showBranding: Boolean = true,
    defaultOpen: Boolean = false
) {
    var isOpen by remember { mutableStateOf(defaultOpen) }
    val palette = rememberBotzkiPalette(themeMode = themeMode, primaryColorHex = primaryColor)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val resolvedLauncherLogo = launcherLogo ?: painterResource(id = R.drawable.botzki_logo_dark)

    Box(modifier = modifier.fillMaxSize()) {
        FloatingActionButton(
            onClick = { isOpen = true },
            shape = CircleShape,
            containerColor = if (launcherLogo == null) Color.White else palette.primary,
            contentColor = Color.Unspecified,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .size(58.dp)
        ) {
            Image(
                painter = resolvedLauncherLogo,
                contentDescription = "Open AI Assistant",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(36.dp)
            )
        }

        if (isOpen) {
            ModalBottomSheet(
                onDismissRequest = { isOpen = false },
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
                    greetingTitle = greetingTitle,
                    greeting = greeting,
                    templateTitle = templateTitle,
                    templateMessages = templateMessages,
                    enableVoiceCall = enableVoiceCall,
                    showSupportButton = showSupportButton,
                    showCloseButton = true,
                    showBranding = showBranding,
                    onClose = { isOpen = false }
                )
            }
        }
    }
}
