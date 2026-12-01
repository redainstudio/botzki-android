package com.botzki.android.state

import com.botzki.android.BotzkiEmailRequiredException
import com.botzki.android.model.AssignedOperator
import com.botzki.android.model.BotInfoResponse
import com.botzki.android.model.BotzkiMessage
import com.botzki.android.model.MessageRole
import com.botzki.android.model.ProposedBotAction
import com.botzki.android.network.BotzkiClient
import com.botzki.android.storage.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Immutable UI state snapshot exposed by [BotzkiChatController].
 */
data class BotzkiChatUiState(
    val sessionId: String = "",
    val messages: List<BotzkiMessage> = emptyList(),
    val isLoading: Boolean = false,
    val isStreaming: Boolean = false,
    val error: String? = null,
    val botInfo: BotInfoResponse? = null,
    val isHandoffActive: Boolean = false,
    val isWaitingForHuman: Boolean = false,
    val activeTicketId: String? = null,
    val assignedOperator: AssignedOperator? = null,
    val requiresEmailForHandoff: Boolean = false,
    val pendingHandoffReason: String? = null,
    val pendingCsatTicketId: String? = null,
    val csatSubmitted: Boolean = false
)

/**
 * Callbacks for observing lifecycle events in host apps.
 */
interface BotzkiChatListener {
    fun onSendMessage(message: BotzkiMessage) {}
    fun onFinishMessage(message: BotzkiMessage) {}
    fun onError(error: Throwable) {}
    fun onOperatorJoined(operator: AssignedOperator) {}
    fun onTicketResolved(ticketId: String) {}
    fun onCsatSubmitted(rating: Int, feedback: String?) {}
}

/**
 * Stateful, coroutine-powered controller managing AI chat streaming, session persistence,
 * human handoff polling, 2-step autonomous actions, and CSAT ratings.
 */
class BotzkiChatController(
    private val client: BotzkiClient,
    private val sessionManager: SessionManager,
    private val scope: CoroutineScope,
    private val defaultMessage: String? = null,
    var listener: BotzkiChatListener? = null
) {
    private val _uiState = MutableStateFlow(BotzkiChatUiState())
    val uiState: StateFlow<BotzkiChatUiState> = _uiState.asStateFlow()

    private var streamJob: Job? = null
    private var pollingJob: Job? = null
    private var lastFailedUserText: String? = null
    private var lastFailedImageBase64: String? = null
    private var lastFailedImageMimeType: String? = null

    init {
        val sessionId = sessionManager.getOrCreateSessionId()
        val restored = sessionManager.loadMessages(sessionId).toMutableList()
        if (restored.isEmpty() && !defaultMessage.isNullOrBlank()) {
            restored.add(
                BotzkiMessage(
                    id = "msg_default_${UUID.randomUUID()}",
                    role = MessageRole.ASSISTANT,
                    content = defaultMessage
                )
            )
        }
        _uiState.value = BotzkiChatUiState(
            sessionId = sessionId,
            messages = restored
        )
        fetchBotInfo()
    }

    fun fetchBotInfo() {
        scope.launch {
            try {
                val info = client.getBotInfo()
                _uiState.update { it.copy(botInfo = info) }
            } catch (_: Exception) {
                // Non-fatal: fallback to local defaults
            }
        }
    }

    /**
     * Sends a user message to either the AI stream or the active human support ticket.
     */
    fun sendMessage(
        text: String,
        imageBase64: String? = null,
        imageMimeType: String? = null,
        language: String? = null
    ) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() && imageBase64.isNullOrBlank()) return
        if (_uiState.value.isStreaming) return

        val state = _uiState.value
        val sessionId = state.sessionId

        // Route to live human support if handoff is active or waiting
        if (state.isHandoffActive || state.isWaitingForHuman) {
            val userMsg = BotzkiMessage(
                id = "msg_usr_${UUID.randomUUID()}",
                role = MessageRole.USER,
                content = trimmed,
                imageBase64 = imageBase64
            )
            updateMessages { it + userMsg }
            listener?.onSendMessage(userMsg)

            scope.launch {
                try {
                    var uploadedImageUrl: String? = null
                    if (!imageBase64.isNullOrBlank()) {
                        val rawB64 = imageBase64.substringAfter("base64,", imageBase64)
                        val bytes = android.util.Base64.decode(rawB64, android.util.Base64.DEFAULT)
                        val mime = imageMimeType ?: "image/jpeg"
                        val ext = when {
                            mime.contains("png", ignoreCase = true) -> "png"
                            mime.contains("webp", ignoreCase = true) -> "webp"
                            mime.contains("gif", ignoreCase = true) -> "gif"
                            else -> "jpg"
                        }
                        val uploadRes = client.uploadHandoffMedia(
                            sessionId = sessionId,
                            bytes = bytes,
                            fileName = "attachment_${System.currentTimeMillis()}.$ext",
                            mimeType = mime
                        )
                        uploadedImageUrl = uploadRes.resolvedUrl.ifBlank { null }
                    }
                    client.sendHandoffMessage(
                        sessionId = sessionId,
                        content = trimmed.ifEmpty { if (uploadedImageUrl != null) "📷 Image attachment" else "" },
                        imageUrl = uploadedImageUrl
                    )
                } catch (e: Exception) {
                    _uiState.update { it.copy(error = e.message ?: "Failed to deliver message to support.") }
                    listener?.onError(e)
                }
            }
            return
        }

        val userMsg = BotzkiMessage(
            id = "msg_usr_${UUID.randomUUID()}",
            role = MessageRole.USER,
            content = trimmed,
            imageBase64 = imageBase64
        )
        val assistantId = "msg_ast_${UUID.randomUUID()}"
        val placeholder = BotzkiMessage(
            id = assistantId,
            role = MessageRole.ASSISTANT,
            content = "",
            isStreaming = true
        )

        lastFailedUserText = trimmed
        lastFailedImageBase64 = imageBase64
        lastFailedImageMimeType = imageMimeType

        updateMessages { it + userMsg + placeholder }
        _uiState.update { it.copy(isLoading = true, isStreaming = true, error = null) }
        listener?.onSendMessage(userMsg)

        streamJob?.cancel()
        streamJob = scope.launch {
            val buffer = StringBuilder()
            try {
                val response = client.streamChat(
                    message = trimmed,
                    sessionId = sessionId,
                    language = language,
                    imageBase64 = imageBase64,
                    imageMimeType = imageMimeType
                ) { delta ->
                    buffer.append(delta)
                    val snapshot = buffer.toString()
                    _uiState.update { current ->
                        current.copy(
                            isLoading = false,
                            messages = current.messages.map { m ->
                                if (m.id == assistantId) m.copy(content = snapshot, isStreaming = true) else m
                            }
                        )
                    }
                }

                val finalText = response.resolvedText.ifBlank { buffer.toString().ifBlank { "I'm here to help!" } }
                var finishedMessage: BotzkiMessage? = null

                updateMessages { list ->
                    list.map { m ->
                        if (m.id == assistantId) {
                            m.copy(
                                content = finalText,
                                isStreaming = false,
                                citations = response.citations,
                                proposedAction = response.proposedAction,
                                microWidget = response.microWidget,
                                leadCapture = response.leadCapture
                            ).also { finishedMessage = it }
                        } else {
                            m
                        }
                    }
                }
                _uiState.update { it.copy(isLoading = false, isStreaming = false, error = null) }
                lastFailedUserText = null
                lastFailedImageBase64 = null
                lastFailedImageMimeType = null
                finishedMessage?.let { listener?.onFinishMessage(it) }
            } catch (_: CancellationException) {
                updateMessages { list ->
                    list.map { m ->
                        if (m.id == assistantId) {
                            m.copy(
                                content = buffer.toString().ifBlank { m.content },
                                isStreaming = false
                            )
                        } else {
                            m
                        }
                    }
                }
                _uiState.update { it.copy(isLoading = false, isStreaming = false) }
            } catch (e: Exception) {
                updateMessages { list ->
                    list.filterNot { it.id == assistantId && it.content.isBlank() }
                        .map { m -> if (m.id == assistantId) m.copy(isStreaming = false) else m }
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isStreaming = false,
                        error = e.message ?: "Unable to reach assistant. Please try again."
                    )
                }
                listener?.onError(e)
            }
        }
    }

    fun stopStreaming() {
        streamJob?.cancel()
        streamJob = null
        _uiState.update { it.copy(isLoading = false, isStreaming = false) }
    }

    fun retryLastMessage() {
        val text = lastFailedUserText ?: return
        val img = lastFailedImageBase64
        val mime = lastFailedImageMimeType
        // Remove duplicate failed user message before retrying
        updateMessages { list ->
            if (list.lastOrNull()?.role == MessageRole.USER && list.lastOrNull()?.content == text) {
                list.dropLast(1)
            } else {
                list
            }
        }
        sendMessage(text, img, mime)
    }

    fun dismissError() {
        _uiState.update { it.copy(error = null) }
    }

    fun submitFeedback(messageId: String, rating: String) {
        val targetMsg = _uiState.value.messages.find { it.id == messageId }
        val isOperator = targetMsg?.senderType?.equals("operator", ignoreCase = true) == true
        val numeric = if (rating == "up") 1 else -1
        updateMessages { list ->
            list.map { m -> if (m.id == messageId) m.copy(feedback = rating) else m }
        }
        scope.launch {
            try {
                client.reactToMessage(
                    messageId = messageId,
                    reaction = rating,
                    sessionId = _uiState.value.sessionId
                )
            } catch (_: Exception) {}

            if (!isOperator) {
                try {
                    client.submitFeedback(
                        rating = numeric,
                        messageId = messageId,
                        sessionId = _uiState.value.sessionId
                    )
                } catch (_: Exception) {}
            }
        }
    }

    fun executeAction(action: ProposedBotAction) {
        if (action.token.isBlank()) return
        updateActionStatus(action.actionId, "executing")
        scope.launch {
            try {
                val res = client.executeAction(
                    actionToken = action.token,
                    visitorSessionId = _uiState.value.sessionId,
                    parameters = action.parameters.ifEmpty { null }
                )
                updateMessages { list ->
                    list.map { m ->
                        if (m.proposedAction?.actionId == action.actionId) {
                            m.copy(
                                proposedAction = m.proposedAction.copy(
                                    status = if (res.success) "completed" else "failed",
                                    result = res.result,
                                    error = if (res.success) null else res.message
                                ),
                                actionResult = res
                            )
                        } else m
                    }
                }
            } catch (e: Exception) {
                updateActionStatus(action.actionId, "failed", e.message)
            }
        }
    }

    fun cancelAction(action: ProposedBotAction) {
        if (action.token.isBlank()) return
        updateActionStatus(action.actionId, "cancelled")
        scope.launch {
            try {
                client.cancelAction(action.token, "Cancelled by visitor")
            } catch (_: Exception) {}
        }
    }

    private fun updateActionStatus(actionId: String, status: String, error: String? = null) {
        updateMessages { list ->
            list.map { m ->
                if (m.proposedAction?.actionId == actionId) {
                    m.copy(proposedAction = m.proposedAction.copy(status = status, error = error))
                } else m
            }
        }
    }

    fun requestHumanHandoff(
        reason: String? = null,
        visitorName: String? = null,
        visitorEmail: String? = null
    ) {
        val state = _uiState.value
        val transcript = state.messages
            .filter { (it.role == MessageRole.USER || it.role == MessageRole.ASSISTANT) && it.content.isNotBlank() }
            .takeLast(50)
            .map {
                BotzkiClient.TranscriptItem(
                    role = if (it.role == MessageRole.USER) "user" else "assistant",
                    content = it.content.trim()
                )
            }

        _uiState.update { it.copy(requiresEmailForHandoff = false, error = null) }

        scope.launch {
            try {
                val resp = client.requestHandoff(
                    sessionId = state.sessionId,
                    reason = reason,
                    visitorName = visitorName,
                    visitorEmail = visitorEmail,
                    transcript = transcript
                )

                if (!resp.isOnline) {
                    val offlineMsg = BotzkiMessage(
                        id = "msg_sys_${UUID.randomUUID()}",
                        role = MessageRole.SYSTEM,
                        content = resp.offlineMessage ?: "Our support team is currently offline. We will reply as soon as possible!"
                    )
                    updateMessages { it + offlineMsg }
                    if (resp.behavior != "aiOnly") {
                        _uiState.update { it.copy(isWaitingForHuman = true) }
                        startHandoffPolling()
                    }
                    return@launch
                }

                val notice = BotzkiMessage(
                    id = "msg_sys_${UUID.randomUUID()}",
                    role = MessageRole.SYSTEM,
                    content = "Connecting you with our support team... You are in queue for a live specialist."
                )
                updateMessages { list ->
                    if (list.any { it.role == MessageRole.SYSTEM && it.content.contains("Connecting you with our support team") }) {
                        list
                    } else {
                        list + notice
                    }
                }
                _uiState.update {
                    it.copy(
                        isWaitingForHuman = true,
                        isHandoffActive = true,
                        activeTicketId = resp.resolvedTicketId ?: it.activeTicketId,
                        pendingHandoffReason = null
                    )
                }
                startHandoffPolling()
            } catch (e: BotzkiEmailRequiredException) {
                _uiState.update {
                    it.copy(
                        requiresEmailForHandoff = true,
                        pendingHandoffReason = reason
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.message ?: "Unable to connect with human support.") }
                listener?.onError(e)
            }
        }
    }

    fun dismissEmailPrompt() {
        _uiState.update { it.copy(requiresEmailForHandoff = false, pendingHandoffReason = null) }
    }

    fun cancelHumanHandoff() {
        val sessionId = _uiState.value.sessionId
        pollingJob?.cancel()
        pollingJob = null
        _uiState.update {
            it.copy(
                isHandoffActive = false,
                isWaitingForHuman = false,
                assignedOperator = null
            )
        }
        val notice = BotzkiMessage(
            id = "msg_sys_${UUID.randomUUID()}",
            role = MessageRole.SYSTEM,
            content = "Returned to autonomous AI Assistant."
        )
        updateMessages { it + notice }
        scope.launch {
            try {
                client.cancelHandoff(sessionId)
            } catch (_: Exception) {}
        }
    }

    fun submitCsat(rating: Int, feedback: String? = null) {
        val ticketId = _uiState.value.pendingCsatTicketId ?: return
        _uiState.update { it.copy(csatSubmitted = true) }
        scope.launch {
            try {
                client.submitHandoffFeedback(ticketId, rating, feedback)
                listener?.onCsatSubmitted(rating, feedback)
            } catch (_: Exception) {}
        }
    }

    fun submitLeadCapture(
        messageId: String,
        email: String,
        name: String? = null,
        phone: String? = null,
        company: String? = null,
        notes: String? = null
    ) {
        updateMessages { list ->
            list.map { m ->
                if (m.id == messageId && m.leadCapture != null) {
                    m.copy(leadCapture = m.leadCapture.copy(submitted = true))
                } else m
            }
        }
        scope.launch {
            try {
                client.captureLead(
                    email = email,
                    name = name,
                    phone = phone,
                    company = company,
                    notes = notes,
                    sessionId = _uiState.value.sessionId
                )
            } catch (_: Exception) {}
        }
    }

    fun exportTranscript(): String {
        val msgs = _uiState.value.messages
        if (msgs.isEmpty()) return "No messages in conversation."
        return msgs.joinToString("\n\n") { m ->
            val sender = when (m.role) {
                MessageRole.USER -> "You"
                MessageRole.SYSTEM -> "System"
                MessageRole.ASSISTANT -> m.senderName ?: "Assistant"
            }
            "[$sender]: ${m.content}"
        }
    }

    private fun startHandoffPolling() {
        pollingJob?.cancel()
        pollingJob = scope.launch {
            while (isActive) {
                val currentState = _uiState.value
                if (!currentState.isHandoffActive && !currentState.isWaitingForHuman) break

                try {
                    val statusResp = client.getHandoffStatus(currentState.sessionId)
                    when (statusResp.status) {
                        "OperatorActive" -> {
                            val prevOp = _uiState.value.assignedOperator
                            val nextOp = statusResp.assignedOperator
                            if (nextOp != null && prevOp?.name != nextOp.name) {
                                listener?.onOperatorJoined(nextOp)
                            }
                            _uiState.update {
                                it.copy(
                                    isHandoffActive = true,
                                    isWaitingForHuman = false,
                                    activeTicketId = statusResp.ticketId ?: it.activeTicketId,
                                    assignedOperator = nextOp ?: it.assignedOperator
                                )
                            }
                        }
                        "WaitingHuman" -> {
                            _uiState.update {
                                it.copy(
                                    isWaitingForHuman = true,
                                    isHandoffActive = true,
                                    activeTicketId = statusResp.ticketId ?: it.activeTicketId
                                )
                            }
                        }
                        "BotHandling", "Closed", "Resolved" -> {
                            _uiState.update {
                                it.copy(
                                    isWaitingForHuman = false,
                                    isHandoffActive = false,
                                    assignedOperator = null,
                                    pendingCsatTicketId = if (statusResp.status == "Resolved") statusResp.ticketId else it.pendingCsatTicketId
                                )
                            }
                            if (statusResp.status == "Resolved" && !statusResp.ticketId.isNullOrBlank()) {
                                listener?.onTicketResolved(statusResp.ticketId)
                            }
                            break
                        }
                    }

                    if (statusResp.messages.isNotEmpty()) {
                        updateMessages { existing ->
                            val knownIds = existing.map { it.id }.toHashSet()
                            val knownContents = existing.map { it.content }.toHashSet()
                            val next = existing.toMutableList()

                            for (srv in statusResp.messages) {
                                val sender = srv.senderType.lowercase()
                                if (sender == "operator") {
                                    if (srv.id !in knownIds && srv.content !in knownContents) {
                                        next.add(
                                            BotzkiMessage(
                                                id = srv.id.ifBlank { "msg_op_${UUID.randomUUID()}" },
                                                role = MessageRole.ASSISTANT,
                                                content = srv.content,
                                                imageUrl = srv.imageUrl,
                                                senderType = "operator",
                                                senderName = srv.senderName ?: "Support Specialist",
                                                feedback = srv.reaction
                                            )
                                        )
                                        knownIds.add(srv.id)
                                        knownContents.add(srv.content)
                                    }
                                }
                            }
                            next
                        }
                    }
                } catch (_: Exception) {
                    // Retry silently on next poll cycle
                }

                delay(3_500L)
            }
        }
    }

    fun clearMessages() {
        stopStreaming()
        val sid = _uiState.value.sessionId
        sessionManager.clearMessages(sid)
        val initial = if (!defaultMessage.isNullOrBlank()) {
            listOf(
                BotzkiMessage(
                    id = "msg_default_${UUID.randomUUID()}",
                    role = MessageRole.ASSISTANT,
                    content = defaultMessage
                )
            )
        } else {
            emptyList()
        }
        _uiState.update {
            it.copy(
                messages = initial,
                error = null,
                pendingCsatTicketId = null,
                csatSubmitted = false
            )
        }
        scope.launch {
            try {
                client.clearSession(sid)
            } catch (_: Exception) {}
        }
    }

    fun newChat() {
        stopStreaming()
        pollingJob?.cancel()
        pollingJob = null
        val nextSession = sessionManager.startNewSession()
        val initial = if (!defaultMessage.isNullOrBlank()) {
            listOf(
                BotzkiMessage(
                    id = "msg_default_${UUID.randomUUID()}",
                    role = MessageRole.ASSISTANT,
                    content = defaultMessage
                )
            )
        } else {
            emptyList()
        }
        _uiState.value = BotzkiChatUiState(
            sessionId = nextSession,
            messages = initial,
            botInfo = _uiState.value.botInfo
        )
    }

    fun dispose() {
        streamJob?.cancel()
        pollingJob?.cancel()
    }

    private fun updateMessages(transform: (List<BotzkiMessage>) -> List<BotzkiMessage>) {
        _uiState.update { current ->
            val updated = transform(current.messages)
            sessionManager.saveMessages(current.sessionId, updated)
            current.copy(messages = updated)
        }
    }
}
