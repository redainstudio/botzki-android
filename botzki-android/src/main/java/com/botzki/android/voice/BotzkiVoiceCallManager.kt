package com.botzki.android.voice

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log
import com.microsoft.signalr.HubConnection
import com.microsoft.signalr.HubConnectionBuilder
import com.microsoft.signalr.HubConnectionState
import com.microsoft.signalr.TransportEnum
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule

enum class VoiceCallStatus {
    IDLE,
    CALLING,
    RINGING,
    CONNECTING,
    CONNECTED,
    ENDED,
    ERROR
}

enum class VoiceCallDirection {
    INCOMING,
    OUTGOING
}

data class VoiceCallUiState(
    val status: VoiceCallStatus = VoiceCallStatus.IDLE,
    val direction: VoiceCallDirection? = null,
    val callerName: String? = null,
    val durationSeconds: Int = 0,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val peerMuted: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Manages SignalR LiveChatHub signaling and peer-to-peer WebRTC audio calls on Android.
 */
class BotzkiVoiceCallManager(
    context: Context,
    private val botId: String,
    private val apiHost: String,
    private val sessionId: String,
    private val visitorName: String? = null,
    private val visitorEmail: String? = null,
    private val enabled: Boolean = true,
    private val scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(VoiceCallUiState())
    val state: StateFlow<VoiceCallUiState> = _state.asStateFlow()

    private var hubConnection: HubConnection? = null
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var localAudioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null

    private var currentTicketId: String? = null
    private var incomingOfferSdpJson: String? = null
    private val pendingIceCandidates = mutableListOf<IceCandidate>()

    private var durationJob: Job? = null
    private var ringtoneJob: Job? = null
    private var toneGenerator: ToneGenerator? = null
    private var isDisposed = false

    init {
        if (enabled && botId.isNotBlank() && sessionId.isNotBlank()) {
            connectSignalR()
        }
    }

    fun updateTicketId(ticketId: String?) {
        if (ticketId.isNullOrBlank()) return
        currentTicketId = ticketId
        val conn = hubConnection
        if (enabled && conn != null && conn.connectionState == HubConnectionState.CONNECTED) {
            scope.launch(Dispatchers.IO) {
                try {
                    conn.invoke("JoinTicketGroup", ticketId).blockingAwait()
                } catch (_: Exception) {}
            }
        }
    }

    private fun connectSignalR() {
        val hubUrl = "${apiHost.trimEnd('/')}/hubs/livechat"
        try {
            val connection = HubConnectionBuilder.create(hubUrl)
                .withTransport(TransportEnum.ALL)
                .shouldSkipNegotiate(false)
                .build()

            connection.on("OnIncomingVoiceCall", { raw: Any? ->
                if (isDisposed || !enabled) return@on
                val obj = toJsonObject(raw) ?: return@on
                val tid = obj["ticketId"]?.jsonPrimitive?.content ?: ""
                val offer = obj["sdpOffer"]?.jsonPrimitive?.content ?: ""
                val cName = obj["initiatorName"]?.jsonPrimitive?.content
                    ?: obj["callerName"]?.jsonPrimitive?.content
                    ?: "Support Specialist"

                if (tid.isNotBlank()) currentTicketId = tid
                incomingOfferSdpJson = offer

                _state.value = VoiceCallUiState(
                    status = VoiceCallStatus.RINGING,
                    direction = VoiceCallDirection.INCOMING,
                    callerName = cName
                )
                startRingtone()
            }, Any::class.java)

            connection.on("OnVoiceCallAccepted", { raw: Any? ->
                if (isDisposed) return@on
                stopRingtone()
                val obj = toJsonObject(raw)
                val sdpAnswerJson = obj?.get("sdpAnswer")?.jsonPrimitive?.content ?: raw?.toString()
                val pc = peerConnection
                if (pc != null && !sdpAnswerJson.isNullOrBlank()) {
                    try {
                        val sdpObj = json.decodeFromString<JsonObject>(sdpAnswerJson)
                        val sdp = sdpObj["sdp"]?.jsonPrimitive?.content ?: ""
                        val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, sdp)
                        pc.setRemoteDescription(SimpleSdpObserver(
                            onSuccess = {
                                flushPendingIceCandidates(pc)
                                _state.update { it.copy(status = VoiceCallStatus.CONNECTED) }
                                startDurationTimer()
                            },
                            onFailure = { err ->
                                Log.w(TAG, "setRemoteDescription(ANSWER) failed: $err")
                            }
                        ), remoteDesc)
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to process remote answer", e)
                    }
                }
            }, Any::class.java)

            connection.on("OnIceCandidateReceived", { raw: Any? ->
                val obj = toJsonObject(raw)
                val candStr = obj?.get("candidate")?.jsonPrimitive?.content ?: return@on
                try {
                    val candObj = json.decodeFromString<JsonObject>(candStr)
                    val sdp = candObj["candidate"]?.jsonPrimitive?.content ?: return@on
                    val sdpMid = candObj["sdpMid"]?.jsonPrimitive?.content ?: "0"
                    val sdpMLineIndex = candObj["sdpMLineIndex"]?.jsonPrimitive?.intOrNull ?: 0
                    val candidate = IceCandidate(sdpMid, sdpMLineIndex, sdp)

                    val pc = peerConnection
                    if (pc != null && pc.remoteDescription != null) {
                        pc.addIceCandidate(candidate)
                    } else {
                        synchronized(pendingIceCandidates) {
                            pendingIceCandidates.add(candidate)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "ICE candidate parse error", e)
                }
            }, Any::class.java)

            connection.on("OnVoiceCallRejected", { raw: Any? ->
                val obj = toJsonObject(raw)
                val reason = obj?.get("reason")?.jsonPrimitive?.content ?: "Call was declined."
                stopRingtone()
                cleanupWebRTC()
                _state.update { it.copy(status = VoiceCallStatus.ENDED, errorMessage = reason) }
                scheduleIdleReset(2000L)
            }, Any::class.java)

            connection.on("OnVoiceCallEnded", { _: Any? ->
                stopRingtone()
                cleanupWebRTC()
                _state.update { it.copy(status = VoiceCallStatus.ENDED) }
                scheduleIdleReset(1500L)
            }, Any::class.java)

            connection.on("OnPeerVoiceCallMuted", { raw: Any? ->
                val obj = toJsonObject(raw)
                val muted = obj?.get("isMuted")?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
                _state.update { it.copy(peerMuted = muted) }
            }, Any::class.java)

            // Gracefully inform operator if Screen Assist (HTML DOM Co-Browsing) is requested on native Android
            connection.on("OnCoBrowseRequested", { raw: Any? ->
                val obj = toJsonObject(raw)
                val tid = obj?.get("ticketId")?.jsonPrimitive?.content ?: currentTicketId
                if (!tid.isNullOrBlank()) {
                    scope.launch(Dispatchers.IO) {
                        try {
                            connection.invoke(
                                "RespondToCoBrowse",
                                tid,
                                false,
                                "Screen Assist is only available on web browsers."
                            ).blockingAwait()
                        } catch (_: Exception) {}
                    }
                }
            }, Any::class.java)

            hubConnection = connection

            scope.launch(Dispatchers.IO) {
                try {
                    connection.start().blockingAwait()
                    Log.d(TAG, "SignalR connected to $hubUrl")

                    if (!currentTicketId.isNullOrBlank()) {
                        try {
                            connection.invoke("JoinTicketGroup", currentTicketId).blockingAwait()
                        } catch (_: Exception) {}
                    }

                    val joined = try {
                        connection.invoke(
                            Any::class.java,
                            "JoinConversation",
                            botId,
                            sessionId,
                            visitorName,
                            visitorEmail
                        ).blockingGet()
                    } catch (_: Exception) {
                        connection.invoke(
                            Any::class.java,
                            "JoinTicket",
                            botId,
                            sessionId,
                            visitorName,
                            visitorEmail
                        ).blockingGet()
                    }

                    val joinedObj = toJsonObject(joined)
                    val joinedId = joinedObj?.get("id")?.jsonPrimitive?.content
                    if (!joinedId.isNullOrBlank()) {
                        currentTicketId = joinedId
                        try {
                            connection.invoke("JoinTicketGroup", joinedId).blockingAwait()
                        } catch (_: Exception) {}
                        Log.d(TAG, "Joined ticket group: $joinedId")
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "SignalR start/join failed: ${e.message}")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "SignalR builder failed: ${e.message}")
        }
    }

    fun startCall() {
        if (!enabled) return
        val conn = hubConnection
        val tid = currentTicketId
        if (conn == null || conn.connectionState != HubConnectionState.CONNECTED || tid.isNullOrBlank()) {
            _state.update {
                it.copy(
                    status = VoiceCallStatus.ERROR,
                    errorMessage = "Connecting to support team. Please try again in a moment."
                )
            }
            scheduleIdleReset(2500L)
            return
        }

        scope.launch(Dispatchers.IO) {
            try {
                _state.value = VoiceCallUiState(
                    status = VoiceCallStatus.CALLING,
                    direction = VoiceCallDirection.OUTGOING,
                    callerName = "Support Specialist"
                )
                configureAudioForCall(speakerOn = false)
                val pc = createPeerConnection() ?: throw IllegalStateException("Unable to initialize WebRTC")
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                }
                pc.createOffer(SimpleSdpObserver(
                    onCreateSuccess = { offer ->
                        pc.setLocalDescription(SimpleSdpObserver(
                            onSuccess = {
                                val offerJson = buildJsonObject {
                                    put("type", "offer")
                                    put("sdp", offer.description)
                                }.toString()
                                scope.launch(Dispatchers.IO) {
                                    try {
                                        conn.invoke("InitiateVoiceCall", tid, offerJson, "Audio").blockingAwait()
                                        _state.update { it.copy(status = VoiceCallStatus.RINGING) }
                                        startRingtone()
                                    } catch (e: Exception) {
                                        cleanupWebRTC()
                                        _state.update {
                                            it.copy(
                                                status = VoiceCallStatus.ERROR,
                                                errorMessage = e.message ?: "Failed to initiate call."
                                            )
                                        }
                                        scheduleIdleReset(2500L)
                                    }
                                }
                            },
                            onFailure = { err ->
                                cleanupWebRTC()
                                _state.update { it.copy(status = VoiceCallStatus.ERROR, errorMessage = err) }
                            }
                        ), offer)
                    },
                    onFailure = { err ->
                        cleanupWebRTC()
                        _state.update { it.copy(status = VoiceCallStatus.ERROR, errorMessage = err) }
                    }
                ), constraints)
            } catch (e: Exception) {
                cleanupWebRTC()
                _state.update {
                    it.copy(status = VoiceCallStatus.ERROR, errorMessage = e.message ?: "Failed to start call.")
                }
            }
        }
    }

    fun answerCall() {
        if (!enabled) return
        val conn = hubConnection
        val tid = currentTicketId
        val offerJson = incomingOfferSdpJson
        if (conn == null || tid.isNullOrBlank() || offerJson.isNullOrBlank()) {
            return
        }

        stopRingtone()
        _state.update { it.copy(status = VoiceCallStatus.CONNECTING) }

        scope.launch(Dispatchers.IO) {
            try {
                configureAudioForCall(speakerOn = false)
                val pc = createPeerConnection() ?: throw IllegalStateException("Unable to initialize WebRTC")
                val offerObj = json.decodeFromString<JsonObject>(offerJson)
                val offerSdp = offerObj["sdp"]?.jsonPrimitive?.content ?: ""
                val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, offerSdp)

                pc.setRemoteDescription(SimpleSdpObserver(
                    onSuccess = {
                        flushPendingIceCandidates(pc)
                        val constraints = MediaConstraints()
                        pc.createAnswer(SimpleSdpObserver(
                            onCreateSuccess = { answer ->
                                pc.setLocalDescription(SimpleSdpObserver(
                                    onSuccess = {
                                        val answerJson = buildJsonObject {
                                            put("type", "answer")
                                            put("sdp", answer.description)
                                        }.toString()
                                        scope.launch(Dispatchers.IO) {
                                            try {
                                                conn.invoke("AcceptVoiceCall", tid, answerJson).blockingAwait()
                                                _state.update { it.copy(status = VoiceCallStatus.CONNECTED) }
                                                startDurationTimer()
                                            } catch (e: Exception) {
                                                cleanupWebRTC()
                                                _state.update {
                                                    it.copy(
                                                        status = VoiceCallStatus.ERROR,
                                                        errorMessage = e.message ?: "Failed to accept call."
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    onFailure = { err ->
                                        cleanupWebRTC()
                                        _state.update { it.copy(status = VoiceCallStatus.ERROR, errorMessage = err) }
                                    }
                                ), answer)
                            },
                            onFailure = { err ->
                                cleanupWebRTC()
                                _state.update { it.copy(status = VoiceCallStatus.ERROR, errorMessage = err) }
                            }
                        ), constraints)
                    },
                    onFailure = { err ->
                        cleanupWebRTC()
                        _state.update { it.copy(status = VoiceCallStatus.ERROR, errorMessage = err) }
                    }
                ), remoteDesc)
            } catch (e: Exception) {
                cleanupWebRTC()
                _state.update {
                    it.copy(status = VoiceCallStatus.ERROR, errorMessage = e.message ?: "Failed to answer call.")
                }
            }
        }
    }

    fun rejectCall() {
        stopRingtone()
        val conn = hubConnection
        val tid = currentTicketId
        cleanupWebRTC()
        _state.value = VoiceCallUiState(status = VoiceCallStatus.IDLE)

        if (conn != null && conn.connectionState == HubConnectionState.CONNECTED && !tid.isNullOrBlank()) {
            scope.launch(Dispatchers.IO) {
                try {
                    conn.invoke("RejectVoiceCall", tid, "Declined").blockingAwait()
                } catch (_: Exception) {}
            }
        }
    }

    fun endCall() {
        stopRingtone()
        val conn = hubConnection
        val tid = currentTicketId
        cleanupWebRTC()
        _state.update { it.copy(status = VoiceCallStatus.ENDED) }
        scheduleIdleReset(1000L)

        if (conn != null && conn.connectionState == HubConnectionState.CONNECTED && !tid.isNullOrBlank()) {
            scope.launch(Dispatchers.IO) {
                try {
                    conn.invoke("EndVoiceCall", tid, "Hangup").blockingAwait()
                } catch (_: Exception) {}
            }
        }
    }

    fun toggleMute() {
        val nextMuted = !_state.value.isMuted
        localAudioTrack?.setEnabled(!nextMuted)
        _state.update { it.copy(isMuted = nextMuted) }

        val conn = hubConnection
        val tid = currentTicketId
        if (conn != null && conn.connectionState == HubConnectionState.CONNECTED && !tid.isNullOrBlank()) {
            scope.launch(Dispatchers.IO) {
                try {
                    conn.invoke("ToggleVoiceCallMute", tid, nextMuted).blockingAwait()
                } catch (_: Exception) {}
            }
        }
    }

    fun toggleSpeaker() {
        val nextSpeaker = !_state.value.isSpeakerOn
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = nextSpeaker
        _state.update { it.copy(isSpeakerOn = nextSpeaker) }
    }

    private fun ensureFactory(): PeerConnectionFactory {
        peerConnectionFactory?.let { return it }
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(appContext)
                .createInitializationOptions()
        )
        val audioModule = JavaAudioDeviceModule.builder(appContext).createAudioDeviceModule()
        val factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioModule)
            .createPeerConnectionFactory()
        audioModule.release()
        peerConnectionFactory = factory
        return factory
    }

    private fun createPeerConnection(): PeerConnection? {
        peerConnection?.let { return it }
        val factory = ensureFactory()
        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers)

        val pc = factory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                val conn = hubConnection
                val tid = currentTicketId
                if (conn != null && conn.connectionState == HubConnectionState.CONNECTED && !tid.isNullOrBlank()) {
                    val candJson = buildJsonObject {
                        put("candidate", candidate.sdp)
                        put("sdpMid", candidate.sdpMid ?: "0")
                        put("sdpMLineIndex", candidate.sdpMLineIndex)
                    }.toString()
                    scope.launch(Dispatchers.IO) {
                        try {
                            conn.invoke("SendIceCandidate", tid, candJson).blockingAwait()
                        } catch (_: Exception) {}
                    }
                }
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
                when (newState) {
                    PeerConnection.PeerConnectionState.CONNECTED -> {
                        _state.update { it.copy(status = VoiceCallStatus.CONNECTED) }
                        startDurationTimer()
                    }
                    PeerConnection.PeerConnectionState.FAILED,
                    PeerConnection.PeerConnectionState.DISCONNECTED -> {
                        cleanupWebRTC()
                        _state.update { it.copy(status = VoiceCallStatus.ENDED) }
                        scheduleIdleReset(1500L)
                    }
                    else -> {}
                }
            }

            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(p0: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onAddStream(p0: MediaStream?) {}
            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onDataChannel(p0: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {}
        }) ?: return null

        val source = factory.createAudioSource(MediaConstraints())
        val track = factory.createAudioTrack("botzki_audio_track", source)
        track.setEnabled(true)
        pc.addTrack(track, listOf("botzki_stream"))

        localAudioSource = source
        localAudioTrack = track
        peerConnection = pc
        return pc
    }

    private fun flushPendingIceCandidates(pc: PeerConnection) {
        synchronized(pendingIceCandidates) {
            pendingIceCandidates.forEach { pc.addIceCandidate(it) }
            pendingIceCandidates.clear()
        }
    }

    private fun configureAudioForCall(speakerOn: Boolean) {
        try {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = speakerOn
        } catch (_: Exception) {}
    }

    private fun startRingtone() {
        ringtoneJob?.cancel()
        ringtoneJob = scope.launch(Dispatchers.Default) {
            try {
                toneGenerator = ToneGenerator(AudioManager.STREAM_RING, 60)
                while (isActive) {
                    toneGenerator?.startTone(ToneGenerator.TONE_SUP_RINGTONE, 800)
                    delay(2200L)
                }
            } catch (_: Exception) {}
        }
    }

    private fun stopRingtone() {
        ringtoneJob?.cancel()
        ringtoneJob = null
        try {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        } catch (_: Exception) {}
        toneGenerator = null
    }

    private fun startDurationTimer() {
        if (durationJob != null) return
        durationJob = scope.launch {
            while (isActive) {
                delay(1000L)
                _state.update { it.copy(durationSeconds = it.durationSeconds + 1) }
            }
        }
    }

    private fun scheduleIdleReset(delayMs: Long) {
        scope.launch {
            delay(delayMs)
            _state.value = VoiceCallUiState(status = VoiceCallStatus.IDLE)
        }
    }

    private fun cleanupWebRTC() {
        durationJob?.cancel()
        durationJob = null
        stopRingtone()
        try {
            localAudioTrack?.dispose()
            localAudioSource?.dispose()
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (_: Exception) {}
        localAudioTrack = null
        localAudioSource = null
        peerConnection = null
        synchronized(pendingIceCandidates) {
            pendingIceCandidates.clear()
        }
        try {
            audioManager.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {}
    }

    fun dispose() {
        isDisposed = true
        cleanupWebRTC()
        try {
            hubConnection?.stop()
        } catch (_: Exception) {}
        hubConnection = null
    }

    private fun toJsonObject(raw: Any?): JsonObject? {
        if (raw == null) return null
        if (raw is JsonObject) return raw
        if (raw is String) {
            return try {
                json.decodeFromString<JsonObject>(raw)
            } catch (_: Exception) {
                null
            }
        }
        return anyToJsonElement(raw) as? JsonObject
    }

    private fun anyToJsonElement(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is JsonElement -> value
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is String -> JsonPrimitive(value)
        is Map<*, *> -> JsonObject(
            value.entries.mapNotNull { (k, v) ->
                val key = k?.toString() ?: return@mapNotNull null
                key to anyToJsonElement(v)
            }.toMap()
        )
        is Iterable<*> -> JsonArray(value.map { anyToJsonElement(it) })
        else -> JsonPrimitive(value.toString())
    }

    private class SimpleSdpObserver(
        private val onCreateSuccess: (SessionDescription) -> Unit = {},
        private val onSuccess: () -> Unit = {},
        private val onFailure: (String) -> Unit = {}
    ) : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription) = onCreateSuccess.invoke(sdp)
        override fun onSetSuccess() = onSuccess.invoke()
        override fun onCreateFailure(error: String?) = onFailure.invoke(error ?: "SDP create failed")
        override fun onSetFailure(error: String?) = onFailure.invoke(error ?: "SDP set failed")
    }

    companion object {
        private const val TAG = "BotzkiVoice"
    }
}
