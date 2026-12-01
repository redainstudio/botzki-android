package com.botzki.android.ui

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.botzki.android.BotzkiHeaderVariant
import com.botzki.android.BotzkiThemeMode
import com.botzki.android.model.BotzkiTemplateMessage

/**
 * Traditional Android [FrameLayout] wrapper around [BotzkiWidget] for XML layouts and Java/View-based apps.
 *
 * Example XML usage:
 * ```xml
 * <com.botzki.android.ui.BotzkiWidgetView
 *     android:id="@+id/botzkiWidget"
 *     android:layout_width="match_parent"
 *     android:layout_height="match_parent" />
 * ```
 */
class BotzkiWidgetView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val composeView = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
    }

    init {
        addView(
            composeView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
        configure()
    }

    fun configure(
        title: String? = null,
        subtitle: String? = null,
        themeMode: BotzkiThemeMode = BotzkiThemeMode.AUTO,
        primaryColor: String? = null,
        headerVariant: BotzkiHeaderVariant = BotzkiHeaderVariant.WAVE,
        greetingTitle: String = "Hello! How can I help you today?",
        greeting: String = "Ask me anything or pick a topic below to get started.",
        templateMessages: List<BotzkiTemplateMessage> = emptyList(),
        proactiveMessage: String? = null,
        unreadCount: Int = 0,
        enableVoiceInput: Boolean = false,
        enableVoiceOutput: Boolean = true,
        enableHumanHandoff: Boolean = true,
        enableVoiceCall: Boolean? = null,
        showSupportButton: Boolean = true,
        showBranding: Boolean = true,
        defaultOpen: Boolean = false
    ) {
        composeView.setContent {
            BotzkiWidget(
                title = title,
                subtitle = subtitle,
                themeMode = themeMode,
                primaryColor = primaryColor,
                headerVariant = headerVariant,
                greetingTitle = greetingTitle,
                greeting = greeting,
                templateMessages = templateMessages,
                proactiveMessage = proactiveMessage,
                unreadCount = unreadCount,
                enableVoiceInput = enableVoiceInput,
                enableVoiceOutput = enableVoiceOutput,
                enableHumanHandoff = enableHumanHandoff,
                enableVoiceCall = enableVoiceCall,
                showSupportButton = showSupportButton,
                showBranding = showBranding,
                defaultOpen = defaultOpen
            )
        }
    }
}
