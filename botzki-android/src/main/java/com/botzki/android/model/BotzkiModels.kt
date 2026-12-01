package com.botzki.android.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import java.util.UUID

/**
 * Authenticated or identified visitor profile attached to chat sessions and support tickets.
 */
@Serializable
data class BotzkiUser(
    val userId: String? = null,
    val name: String? = null,
    val email: String? = null,
    val avatar: String? = null,
    val avatarUrl: String? = null,
    val plan: String? = null,
    val metadata: Map<String, String> = emptyMap()
)

/**
 * Grounded knowledge-base citation returned alongside an assistant answer.
 */
@Serializable
data class Citation(
    val documentName: String? = null,
    val title: String? = null,
    val source: String? = null,
    val url: String? = null,
    val snippet: String? = null,
    val score: Double? = null
) {
    val displayTitle: String
        get() = documentName ?: title ?: source ?: "Source"
}

/**
 * Autonomous AI action proposed to the visitor for 2-step confirmation.
 */
@Serializable
data class ProposedBotAction(
    val actionId: String = "",
    val actionName: String = "",
    val displayName: String? = null,
    val description: String? = null,
    val executionType: String? = null,
    val parameters: Map<String, JsonElement> = emptyMap(),
    val requiresConfirmation: Boolean = true,
    val confirmationPrompt: String? = null,
    val successMessage: String? = null,
    val token: String = "",
    val status: String = "pending",
    val result: JsonElement? = null,
    val error: String? = null
)

/**
 * Result returned after confirming and executing a proposed bot action.
 */
@Serializable
data class ActionExecutionResult(
    val success: Boolean = false,
    val message: String? = null,
    val result: JsonElement? = null
)

/**
 * Message role inside the conversation stream.
 */
@Serializable
enum class MessageRole {
    @SerialName("user") USER,
    @SerialName("assistant") ASSISTANT,
    @SerialName("system") SYSTEM
}

/**
 * Representation of a single message in the Botzki Android chat UI.
 */
@Serializable
data class BotzkiMessage(
    val id: String = "msg_${UUID.randomUUID()}",
    val role: MessageRole,
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false,
    val citations: List<Citation> = emptyList(),
    val proposedAction: ProposedBotAction? = null,
    val actionResult: ActionExecutionResult? = null,
    val imageBase64: String? = null,
    val imageUrl: String? = null,
    val senderType: String? = null,
    val senderName: String? = null,
    val senderAvatar: String? = null,
    val feedback: String? = null,
    val error: String? = null
)

/**
 * Standard non-streaming chat completion response.
 */
@Serializable
data class ChatResponse(
    val reply: String? = null,
    val answer: String? = null,
    val content: String? = null,
    val message: String? = null,
    val insufficientEvidence: Boolean = false,
    val sessionId: String? = null,
    val citations: List<Citation> = emptyList(),
    val proposedAction: ProposedBotAction? = null
) {
    val resolvedText: String
        get() = reply ?: answer ?: content ?: message ?: ""
}

/**
 * Public bot configuration & branding metadata fetched from `GET /api/v1/public/chat/{botId}`.
 */
@Serializable
data class BotInfoResponse(
    val id: String? = null,
    val name: String? = null,
    val widgetTitle: String? = null,
    val widgetSubtitle: String? = null,
    val primaryColor: String? = null,
    val customFallbackMessage: String? = null,
    val starterPrompts: List<String> = emptyList(),
    val humanHandoffEnabled: Boolean = false,
    val visitorImageUploadEnabled: Boolean = true
)

/**
 * Response from `POST /api/v1/public/chat/{botId}/handoff/request`.
 */
@Serializable
data class HandoffRequestResponse(
    val success: Boolean = false,
    val isOnline: Boolean = true,
    val ticketId: String? = null,
    val id: String? = null,
    val status: String? = null,
    val behavior: String? = null,
    val offlineMessage: String? = null,
    val message: String? = null,
    val code: String? = null
) {
    val resolvedTicketId: String?
        get() = ticketId ?: id
}

/**
 * Human support operator profile assigned to a live chat ticket.
 */
@Serializable
data class AssignedOperator(
    val id: String? = null,
    val name: String = "Support Specialist",
    val avatarUrl: String? = null
)

/**
 * Server message returned during live human handoff status polling.
 */
@Serializable
data class HandoffServerMessage(
    val id: String = "",
    val senderType: String = "",
    val senderName: String? = null,
    val content: String = "",
    val imageUrl: String? = null,
    val reaction: String? = null,
    val createdAtUtc: String? = null
)

/**
 * Response from `GET /api/v1/public/chat/{botId}/handoff/status`.
 */
@Serializable
data class HandoffStatusResponse(
    val status: String = "BotHandling",
    val ticketId: String? = null,
    val assignedOperator: AssignedOperator? = null,
    val messages: List<HandoffServerMessage> = emptyList()
)

/**
 * Result of uploading a file or image attachment to a live handoff ticket.
 */
@Serializable
data class MediaUploadResult(
    val mediaUrl: String = "",
    val url: String = "",
    val fileName: String? = null,
    val fileSize: Long? = null
) {
    val resolvedUrl: String
        get() = mediaUrl.ifBlank { url }
}

/**
 * Quick starter prompt card shown on the empty welcome screen.
 */
data class BotzkiTemplateMessage(
    val title: String,
    val prompt: String = title,
    val description: String? = null
)
