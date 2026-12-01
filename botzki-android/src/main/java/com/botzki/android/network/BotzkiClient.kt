package com.botzki.android.network

import com.botzki.android.BotzkiConfig
import com.botzki.android.BotzkiEmailRequiredException
import com.botzki.android.BotzkiException
import com.botzki.android.BotzkiNetworkException
import com.botzki.android.BotzkiVisitorBlockedException
import com.botzki.android.BuildConfig
import com.botzki.android.model.ActionExecutionResult
import com.botzki.android.model.BotInfoResponse
import com.botzki.android.model.BotzkiUser
import com.botzki.android.model.ChatResponse
import com.botzki.android.model.Citation
import com.botzki.android.model.HandoffRequestResponse
import com.botzki.android.model.HandoffStatusResponse
import com.botzki.android.model.LeadCaptureData
import com.botzki.android.model.MediaUploadResult
import com.botzki.android.model.MicroWidgetData
import com.botzki.android.model.ProposedBotAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Thread-safe HTTP & SSE client for communicating with the Botzki public API.
 */
class BotzkiClient(
    val config: BotzkiConfig,
    httpClient: OkHttpClient? = null
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val client: OkHttpClient = httpClient ?: OkHttpClient.Builder()
        .connectTimeout(config.timeoutMs, TimeUnit.MILLISECONDS)
        .readTimeout(maxOf(config.timeoutMs, 60_000L), TimeUnit.MILLISECONDS)
        .writeTimeout(config.timeoutMs, TimeUnit.MILLISECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val baseUrl = config.normalizedApiHost

    private fun Request.Builder.addBotzkiHeaders(): Request.Builder = this
        .header("Authorization", "Bearer ${config.publishableKey}")
        .header("X-Publishable-Key", config.publishableKey)
        .header("X-Botzki-Client", "@botzki/android@${BuildConfig.SDK_VERSION}")
        .header("ngrok-skip-browser-warning", "true")

    /**
     * Fetches public bot branding, title, subtitle, and starter prompts.
     */
    suspend fun getBotInfo(): BotInfoResponse = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/v1/public/chat/${config.botId}")
            .get()
            .addBotzkiHeaders()
            .build()
        executeJson(req)
    }

    /**
     * Sends a chat message and awaits the full response (non-streaming).
     */
    suspend fun chat(
        message: String,
        sessionId: String,
        language: String? = null,
        imageBase64: String? = null,
        imageMimeType: String? = null,
        visitorUser: BotzkiUser? = config.user,
        visitorData: Map<String, String> = config.visitorData,
        tags: List<String> = config.tags
    ): ChatResponse = withContext(Dispatchers.IO) {
        if (message.isBlank() && imageBase64.isNullOrBlank()) {
            throw BotzkiException("Message cannot be empty.", code = "VALIDATION_ERROR")
        }
        val payload = ChatRequestPayload(
            message = message.ifBlank { "Please analyze this attached image." },
            query = message.ifBlank { "Please analyze this attached image." },
            sessionId = sessionId,
            language = language,
            imageBase64 = imageBase64,
            imageMimeType = imageMimeType,
            visitorUser = visitorUser,
            visitorData = visitorData.ifEmpty { null },
            tags = tags.ifEmpty { null }
        )
        val req = Request.Builder()
            .url("$baseUrl/api/v1/public/chat/${config.botId}")
            .post(json.encodeToString(payload).toRequestBody(jsonMediaType))
            .addBotzkiHeaders()
            .build()
        executeJson(req)
    }

    /**
     * Streams AI assistant tokens in real-time using Server-Sent Events (SSE).
     */
    suspend fun streamChat(
        message: String,
        sessionId: String,
        language: String? = null,
        imageBase64: String? = null,
        imageMimeType: String? = null,
        visitorUser: BotzkiUser? = config.user,
        visitorData: Map<String, String> = config.visitorData,
        tags: List<String> = config.tags,
        onDelta: (String) -> Unit
    ): ChatResponse = withContext(Dispatchers.IO) {
        if (message.isBlank() && imageBase64.isNullOrBlank()) {
            throw BotzkiException("Message cannot be empty.", code = "VALIDATION_ERROR")
        }

        val payload = ChatRequestPayload(
            message = message.ifBlank { "Please analyze this attached image." },
            query = message.ifBlank { "Please analyze this attached image." },
            sessionId = sessionId,
            language = language,
            imageBase64 = imageBase64,
            imageMimeType = imageMimeType,
            visitorUser = visitorUser,
            visitorData = visitorData.ifEmpty { null },
            tags = tags.ifEmpty { null }
        )

        val req = Request.Builder()
            .url("$baseUrl/api/v1/public/chat/${config.botId}/stream")
            .post(json.encodeToString(payload).toRequestBody(jsonMediaType))
            .header("Accept", "text/event-stream")
            .addBotzkiHeaders()
            .build()

        val call = client.newCall(req)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw parseHttpError(response.code, response.message, response.body?.string())
                }
                val source = response.body?.source()
                    ?: throw BotzkiException("Empty streaming response body.", response.code, "STREAM_ERROR")

                val accumulated = StringBuilder()
                var citations: List<Citation> = emptyList()
                var proposedAction: ProposedBotAction? = null
                var microWidget: MicroWidgetData? = null
                var leadCapture: LeadCaptureData? = null
                var insufficientEvidence = false

                while (!source.exhausted()) {
                    coroutineContext.ensureActive()
                    val line = source.readUtf8Line() ?: break
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith(":")) continue

                    if (trimmed.startsWith("data:")) {
                        val dataStr = trimmed.removePrefix("data:").trim()
                        if (dataStr == "[DONE]") break

                        try {
                            val chunk = json.decodeFromString<SseChunkPayload>(dataStr)
                            val delta = chunk.delta ?: chunk.token ?: chunk.text ?: chunk.content ?: ""
                            if (delta.isNotEmpty()) {
                                accumulated.append(delta)
                                onDelta(delta)
                            }
                            if (!chunk.answer.isNullOrEmpty()) {
                                accumulated.clear()
                                accumulated.append(chunk.answer)
                            }
                            if (!chunk.citations.isNullOrEmpty()) {
                                citations = chunk.citations
                            }
                            val resolvedAction = chunk.proposedAction ?: chunk.proposed_action
                            if (resolvedAction != null) {
                                proposedAction = resolvedAction
                            }
                            val resolvedMicro = chunk.microWidget ?: chunk.micro_widget
                            if (resolvedMicro != null) {
                                microWidget = resolvedMicro
                            }
                            val resolvedLead = chunk.leadCapture ?: chunk.lead_capture
                            if (resolvedLead != null) {
                                leadCapture = resolvedLead
                            }
                            val resolvedInsufficient = chunk.insufficientEvidence ?: chunk.insufficient_evidence
                            if (resolvedInsufficient != null) {
                                insufficientEvidence = resolvedInsufficient
                            }
                        } catch (_: Exception) {
                            if (dataStr.isNotEmpty()) {
                                accumulated.append(dataStr)
                                onDelta(dataStr)
                            }
                        }
                    }
                }

                val finalText = accumulated.toString()
                ChatResponse(
                    reply = finalText,
                    answer = finalText,
                    insufficientEvidence = insufficientEvidence,
                    sessionId = sessionId,
                    citations = citations,
                    proposedAction = proposedAction,
                    microWidget = microWidget,
                    leadCapture = leadCapture
                )
            }
        } catch (e: BotzkiException) {
            throw e
        } catch (e: IOException) {
            throw BotzkiNetworkException("Network error while streaming chat: ${e.message ?: "Connection failed"}", e)
        }
    }

    /**
     * Submits thumbs-up (+1) or thumbs-down (-1) feedback on an assistant message.
     */
    suspend fun submitFeedback(
        rating: Int,
        messageId: String? = null,
        query: String? = null,
        comment: String? = null,
        sessionId: String? = null
    ) = withContext(Dispatchers.IO) {
        val body = FeedbackPayload(
            query = query ?: comment ?: "Feedback",
            rating = if (rating >= 0) 1 else -1,
            comment = comment,
            sessionId = sessionId,
            messageId = messageId,
            feedbackCategory = "General"
        )
        val req = Request.Builder()
            .url("$baseUrl/api/v1/public/chat/${config.botId}/feedback")
            .post(json.encodeToString(body).toRequestBody(jsonMediaType))
            .addBotzkiHeaders()
            .build()
        executeUnit(req)
    }

    /**
     * Submits a visitor like/dislike reaction (`"up"` or `"down"`) on a specific AI or operator message.
     */
    suspend fun reactToMessage(
        messageId: String,
        reaction: String,
        sessionId: String? = null
    ) = withContext(Dispatchers.IO) {
        val body = MessageReactionPayload(
            rating = reaction,
            reaction = reaction,
            sessionId = sessionId
        )
        val req = Request.Builder()
            .url("$baseUrl/api/v1/public/chat/${config.botId}/messages/${encode(messageId)}/reaction")
            .post(json.encodeToString(body).toRequestBody(jsonMediaType))
            .addBotzkiHeaders()
            .build()
        executeUnit(req)
    }

    /**
     * Captures visitor lead details into the Botzki Leads CRM.
     */
    suspend fun captureLead(
        email: String,
        name: String? = null,
        phone: String? = null,
        company: String? = null,
        notes: String? = null,
        sessionId: String? = null
    ) = withContext(Dispatchers.IO) {
        val body = LeadPayload(
            email = email,
            name = name,
            phone = phone,
            company = company,
            notes = notes,
            sessionId = sessionId
        )
        val req = Request.Builder()
            .url("$baseUrl/api/v1/public/chat/${config.botId}/leads")
            .post(json.encodeToString(body).toRequestBody(jsonMediaType))
            .addBotzkiHeaders()
            .build()
        executeUnit(req)
    }

    /**
     * Clears server-side conversation history for the given session ID.
     */
    suspend fun clearSession(sessionId: String) = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/v1/public/chat/${config.botId}/session/${encode(sessionId)}")
            .delete()
            .addBotzkiHeaders()
            .build()
        executeUnit(req)
    }

    /**
     * Executes a proposed autonomous action after 2-step user confirmation.
     */
    suspend fun executeAction(
        actionToken: String,
        visitorSessionId: String? = null,
        parameters: Map<String, JsonElement>? = null
    ): ActionExecutionResult = withContext(Dispatchers.IO) {
        val body = ExecuteActionPayload(
            actionToken = actionToken,
            confirmedParameters = parameters,
            visitorSessionId = visitorSessionId
        )
        val req = Request.Builder()
            .url("$baseUrl/api/v1/public/chat/${config.botId}/actions/execute")
            .post(json.encodeToString(body).toRequestBody(jsonMediaType))
            .addBotzkiHeaders()
            .build()
        executeJson(req)
    }

    /**
     * Cancels a proposed autonomous action.
     */
    suspend fun cancelAction(
        actionToken: String,
        reason: String? = "Cancelled by user"
    ) = withContext(Dispatchers.IO) {
        val body = CancelActionPayload(actionToken = actionToken, reason = reason)
        val req = Request.Builder()
            .url("$baseUrl/api/v1/public/chat/${config.botId}/actions/cancel")
            .post(json.encodeToString(body).toRequestBody(jsonMediaType))
            .addBotzkiHeaders()
            .build()
        executeUnit(req)
    }

    /**
     * Escalates the conversation to a human support operator.
     */
    suspend fun requestHandoff(
        sessionId: String,
        reason: String? = null,
        visitorName: String? = null,
        visitorEmail: String? = null,
        visitorAvatar: String? = null,
        transcript: List<TranscriptItem> = emptyList()
    ): HandoffRequestResponse = withContext(Dispatchers.IO) {
        val resolvedUser = config.user
        val body = HandoffRequestPayload(
            sessionId = sessionId,
            reason = reason,
            visitorId = config.userId ?: resolvedUser?.userId,
            visitorName = visitorName ?: resolvedUser?.name,
            visitorEmail = visitorEmail ?: resolvedUser?.email,
            visitorAvatar = visitorAvatar ?: resolvedUser?.avatar ?: resolvedUser?.avatarUrl,
            browser = "Android App (@botzki/android)",
            os = "Android ${android.os.Build.VERSION.RELEASE ?: ""}".trim(),
            deviceType = "Mobile",
            customData = config.visitorData.ifEmpty { null },
            tags = config.tags.ifEmpty { null },
            transcript = transcript.ifEmpty { null }
        )
        val req = Request.Builder()
            .url("$baseUrl/api/v1/public/chat/${config.botId}/handoff/request")
            .post(json.encodeToString(body).toRequestBody(jsonMediaType))
            .addBotzkiHeaders()
            .build()
        executeJson(req)
    }

    /**
     * Polls live human handoff ticket status, assigned operator, and incoming operator messages.
     */
    suspend fun getHandoffStatus(sessionId: String): HandoffStatusResponse = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/v1/public/chat/${config.botId}/handoff/status?sessionId=${encode(sessionId)}")
            .get()
            .addBotzkiHeaders()
            .build()
        executeJson(req)
    }

    /**
     * Sends a visitor message into an active human support ticket.
     */
    suspend fun sendHandoffMessage(
        sessionId: String,
        content: String,
        imageUrl: String? = null
    ) = withContext(Dispatchers.IO) {
        val resolvedUser = config.user
        val body = HandoffMessagePayload(
            sessionId = sessionId,
            content = content,
            imageUrl = imageUrl,
            visitorName = resolvedUser?.name,
            visitorEmail = resolvedUser?.email,
            visitorAvatar = resolvedUser?.avatar ?: resolvedUser?.avatarUrl
        )
        val req = Request.Builder()
            .url("$baseUrl/api/v1/public/chat/${config.botId}/handoff/message")
            .post(json.encodeToString(body).toRequestBody(jsonMediaType))
            .addBotzkiHeaders()
            .build()
        executeUnit(req)
    }

    /**
     * Cancels human escalation and returns the visitor to autonomous AI mode.
     */
    suspend fun cancelHandoff(sessionId: String) = withContext(Dispatchers.IO) {
        val body = CancelHandoffPayload(sessionId = sessionId)
        val req = Request.Builder()
            .url("$baseUrl/api/v1/public/chat/${config.botId}/handoff/cancel")
            .post(json.encodeToString(body).toRequestBody(jsonMediaType))
            .addBotzkiHeaders()
            .build()
        executeUnit(req)
    }

    /**
     * Submits a 1–5 star CSAT rating and optional comment for a resolved ticket.
     */
    suspend fun submitHandoffFeedback(
        ticketId: String,
        rating: Int,
        feedback: String? = null
    ) = withContext(Dispatchers.IO) {
        val body = HandoffFeedbackPayload(
            ticketId = ticketId,
            rating = rating.coerceIn(1, 5),
            feedback = feedback
        )
        val req = Request.Builder()
            .url("$baseUrl/api/v1/public/chat/${config.botId}/handoff/feedback")
            .post(json.encodeToString(body).toRequestBody(jsonMediaType))
            .addBotzkiHeaders()
            .build()
        executeUnit(req)
    }

    /**
     * Uploads an image or file attachment to an active live support ticket.
     */
    suspend fun uploadHandoffMedia(
        sessionId: String,
        bytes: ByteArray,
        fileName: String = "attachment.jpg",
        mimeType: String = "image/jpeg"
    ): MediaUploadResult = withContext(Dispatchers.IO) {
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("sessionId", sessionId)
            .addFormDataPart("file", fileName, bytes.toRequestBody(mimeType.toMediaType()))
            .build()

        val req = Request.Builder()
            .url("$baseUrl/api/v1/public/chat/${config.botId}/handoff/upload")
            .post(multipart)
            .addBotzkiHeaders()
            .build()
        executeJson(req)
    }

    private inline fun <reified T> executeJson(request: Request): T {
        try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string()
                if (!response.isSuccessful) {
                    throw parseHttpError(response.code, response.message, rawBody)
                }
                if (rawBody.isNullOrBlank()) {
                    throw BotzkiException("Empty response body from server.", response.code, "EMPTY_RESPONSE")
                }
                return json.decodeFromString(rawBody)
            }
        } catch (e: BotzkiException) {
            throw e
        } catch (e: IOException) {
            throw BotzkiNetworkException("Network error: ${e.message ?: "Unable to reach Botzki API"}", e)
        } catch (e: Exception) {
            throw BotzkiException("Failed to parse server response: ${e.message}", cause = e)
        }
    }

    private fun executeUnit(request: Request) {
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw parseHttpError(response.code, response.message, response.body?.string())
                }
            }
        } catch (e: BotzkiException) {
            throw e
        } catch (e: IOException) {
            throw BotzkiNetworkException("Network error: ${e.message ?: "Unable to reach Botzki API"}", e)
        }
    }

    private fun parseHttpError(code: Int, statusMessage: String, rawBody: String?): BotzkiException {
        var parsedMessage = "HTTP $code: $statusMessage"
        var parsedCode: String? = null

        if (!rawBody.isNullOrBlank()) {
            try {
                val obj = json.decodeFromString<JsonObject>(rawBody)
                parsedCode = obj["code"]?.jsonPrimitive?.content ?: obj["error"]?.jsonPrimitive?.content
                parsedMessage = obj["message"]?.jsonPrimitive?.content ?: parsedMessage
            } catch (_: Exception) {
                // Ignore non-JSON error payloads
            }
        }

        return when {
            parsedCode == "EMAIL_REQUIRED" -> BotzkiEmailRequiredException(parsedMessage)
            parsedCode == "VISITOR_BLOCKED" || code == 403 -> BotzkiVisitorBlockedException(parsedMessage)
            else -> BotzkiException(parsedMessage, statusCode = code, code = parsedCode)
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    @Serializable
    private data class ChatRequestPayload(
        val message: String,
        val query: String,
        val sessionId: String,
        val language: String? = null,
        val imageBase64: String? = null,
        val imageMimeType: String? = null,
        val visitorUser: BotzkiUser? = null,
        val visitorData: Map<String, String>? = null,
        val tags: List<String>? = null
    )

    @Serializable
    private data class SseChunkPayload(
        val delta: String? = null,
        val token: String? = null,
        val text: String? = null,
        val content: String? = null,
        val answer: String? = null,
        val citations: List<Citation>? = null,
        val proposedAction: ProposedBotAction? = null,
        val proposed_action: ProposedBotAction? = null,
        val microWidget: MicroWidgetData? = null,
        val micro_widget: MicroWidgetData? = null,
        val leadCapture: LeadCaptureData? = null,
        val lead_capture: LeadCaptureData? = null,
        val insufficientEvidence: Boolean? = null,
        val insufficient_evidence: Boolean? = null
    )

    @Serializable
    private data class FeedbackPayload(
        val query: String,
        val rating: Int,
        val comment: String? = null,
        val sessionId: String? = null,
        val messageId: String? = null,
        val feedbackCategory: String = "General"
    )

    @Serializable
    private data class MessageReactionPayload(
        val rating: String,
        val reaction: String,
        val sessionId: String? = null
    )

    @Serializable
    private data class LeadPayload(
        val email: String,
        val name: String? = null,
        val phone: String? = null,
        val company: String? = null,
        val notes: String? = null,
        val sessionId: String? = null
    )

    @Serializable
    private data class ExecuteActionPayload(
        val actionToken: String,
        val confirmedParameters: Map<String, JsonElement>? = null,
        val visitorSessionId: String? = null
    )

    @Serializable
    private data class CancelActionPayload(
        val actionToken: String,
        val reason: String? = null
    )

    @Serializable
    data class TranscriptItem(
        val role: String,
        val content: String
    )

    @Serializable
    private data class HandoffRequestPayload(
        val sessionId: String,
        val reason: String? = null,
        val visitorId: String? = null,
        val visitorName: String? = null,
        val visitorEmail: String? = null,
        val visitorAvatar: String? = null,
        val browser: String? = null,
        val os: String? = null,
        val deviceType: String? = null,
        val customData: Map<String, String>? = null,
        val tags: List<String>? = null,
        val transcript: List<TranscriptItem>? = null
    )

    @Serializable
    private data class HandoffMessagePayload(
        val sessionId: String,
        val content: String,
        val imageUrl: String? = null,
        val visitorName: String? = null,
        val visitorEmail: String? = null,
        val visitorAvatar: String? = null
    )

    @Serializable
    private data class CancelHandoffPayload(
        val sessionId: String
    )

    @Serializable
    private data class HandoffFeedbackPayload(
        val ticketId: String,
        val rating: Int,
        val feedback: String? = null
    )
}
