package com.botzki.android.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.botzki.android.BotzkiThemeMode

@Immutable
data class BotzkiPalette(
    val isDark: Boolean,
    val primary: Color,
    val onPrimary: Color,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val border: Color,
    val userBubble: Color,
    val userText: Color,
    val assistantBubble: Color,
    val assistantText: Color,
    val danger: Color,
    val success: Color
)

fun parseHexColor(hex: String?, fallback: Color = Color(0xFF0EA5E9)): Color {
    if (hex.isNullOrBlank()) return fallback
    return try {
        val clean = hex.trim().removePrefix("#")
        val parsed = when (clean.length) {
            6 -> (0xFF000000L or clean.toLong(16))
            8 -> clean.toLong(16)
            else -> return fallback
        }
        Color(parsed)
    } catch (_: Exception) {
        fallback
    }
}

@Composable
fun rememberBotzkiPalette(
    themeMode: BotzkiThemeMode = BotzkiThemeMode.AUTO,
    primaryColorHex: String? = null,
    primaryColor: Color = parseHexColor(primaryColorHex),
    userBubbleColorHex: String? = null,
    userTextColorHex: String? = null,
    assistantBubbleColorHex: String? = null,
    assistantTextColorHex: String? = null
): BotzkiPalette {
    val isDark = when (themeMode) {
        BotzkiThemeMode.LIGHT -> false
        BotzkiThemeMode.DARK -> true
        BotzkiThemeMode.AUTO -> isSystemInDarkTheme()
    }

    val resolvedUserBubble = parseHexColor(userBubbleColorHex, primaryColor)
    val resolvedUserText = parseHexColor(userTextColorHex, Color.White)

    return if (isDark) {
        BotzkiPalette(
            isDark = true,
            primary = primaryColor,
            onPrimary = Color.White,
            background = Color(0xFF0B1120),
            surface = Color(0xFF111827),
            surfaceVariant = Color(0xFF1E293B),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFF94A3B8),
            border = Color(0xFF1F2937),
            userBubble = resolvedUserBubble,
            userText = resolvedUserText,
            assistantBubble = parseHexColor(assistantBubbleColorHex, Color(0xFF1E293B)),
            assistantText = parseHexColor(assistantTextColorHex, Color(0xFFF1F5F9)),
            danger = Color(0xFFEF4444),
            success = Color(0xFF10B981)
        )
    } else {
        BotzkiPalette(
            isDark = false,
            primary = primaryColor,
            onPrimary = Color.White,
            background = Color(0xFFFFFFFF),
            surface = Color(0xFFF8FAFC),
            surfaceVariant = Color(0xFFF1F5F9),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF64748B),
            border = Color(0xFFE2E8F0),
            userBubble = resolvedUserBubble,
            userText = resolvedUserText,
            assistantBubble = parseHexColor(assistantBubbleColorHex, Color(0xFFF1F5F9)),
            assistantText = parseHexColor(assistantTextColorHex, Color(0xFF0F172A)),
            danger = Color(0xFFDC2626),
            success = Color(0xFF059669)
        )
    }
}
