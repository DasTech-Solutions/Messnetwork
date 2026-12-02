package com.example.mesh

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.math.abs

enum class ActiveCallPhase {
    IDLE,
    OUTGOING,
    INCOMING,
    ACTIVE,
}

data class ActiveVoiceCallState(
    val phase: ActiveCallPhase = ActiveCallPhase.IDLE,
    val peerMeshId: String = "",
    val peerDisplayName: String = "",
    val remoteHost: String? = null,
    val modeLabel: String = "Direct Offline PCM Audio",
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val elapsedSeconds: Int = 0,
    val micLevel: Float = 0f,
    val packetsSent: Int = 0,
    val packetsReceived: Int = 0,
    val transportDetail: String = "",
    val audioCaptureActive: Boolean = false,
    val audioPlaybackActive: Boolean = false,
)

/**
 * Bidirectional Direct Offline Voice Engine:
 * - Captures 16kHz 16-bit mono PCM audio via AudioRecord
 * - Streams live audio frames over UDP port 8989 to the connected peer's IP
 * - Plays incoming remote PCM frames smoothly via AudioTrack (MODE_IN_COMMUNICATION)
 * - Supports full Incoming Call (OFFER -> ACCEPT/REJECT) and Outgoing Call signaling
 */
class OfflineVoiceEngine(private val context: Context) {
    companion object {
        const val VOICE_UDP_PORT = 8989
        private const val SAMPLE_RATE = 16000
        private const val FRAME_BYTES = 640 // 20ms @ 16kHz 16-bit mono
    }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _callState = MutableStateFlow(ActiveVoiceCallState())
    val callState: StateFlow<ActiveVoiceCallState> = _callState.asStateFlow()

    private var timerJob: Job? = null
    private var captureJob: Job? = null
    private var playbackJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var udpSocket: DatagramSocket? = null

    fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun startOutgoingCall(peerMeshId: String, peerName: String, remoteHost: String?) {
        stopJobs()
        val hasDirectLink = !remoteHost.isNullOrBlank()
        val detail = if (hasDirectLink) {
            "Ringing $peerName over direct local link ($remoteHost:$VOICE_UDP_PORT)..."
        } else {
            "No direct Wi-Fi P2P / LAN socket to $peerMeshId — local microphone test mode active."
        }
        _callState.value = ActiveVoiceCallState(
            phase = ActiveCallPhase.OUTGOING,
            peerMeshId = peerMeshId,
            peerDisplayName = peerName,
            remoteHost = remoteHost,
            modeLabel = if (hasDirectLink) "Direct Offline Mesh Call" else "Offline Voice (No Direct Peer Link)",
            transportDetail = detail,
        )

        // If no remote host is connected, transition to local mic check after 1.5s;
        // if remote host exists, wait for VOICE_ACCEPT (with 12s auto-fallback notice).
        if (!hasDirectLink) {
            timerJob = scope.launch {
                delay(1200)
                if (_callState.value.phase == ActiveCallPhase.OUTGOING) {
                    activateMediaPipeline(remoteHost = null)
                }
            }
        }
    }

    fun receiveIncomingOffer(peerMeshId: String, peerName: String, remoteHost: String?) {
        if (_callState.value.phase != ActiveCallPhase.IDLE) return
        stopJobs()
        _callState.value = ActiveVoiceCallState(
            phase = ActiveCallPhase.INCOMING,
            peerMeshId = peerMeshId,
            peerDisplayName = peerName,
            remoteHost = remoteHost,
            modeLabel = "Incoming Offline Mesh Voice Call",
            transportDetail = "Direct peer request from ${remoteHost ?: peerMeshId}",
        )
    }

    fun onRemoteAccepted(remoteHost: String?) {
        if (_callState.value.phase == ActiveCallPhase.OUTGOING) {
            val host = remoteHost ?: _callState.value.remoteHost
            activateMediaPipeline(host)
        }
    }

    fun acceptIncomingCall() {
        val current = _callState.value
        if (current.phase == ActiveCallPhase.INCOMING) {
            activateMediaPipeline(current.remoteHost)
        }
    }

    private fun activateMediaPipeline(remoteHost: String?) {
        _callState.update {
            it.copy(
                phase = ActiveCallPhase.ACTIVE,
                remoteHost = remoteHost,
                transportDetail = if (!remoteHost.isNullOrBlank()) {
                    "Bidirectional 16kHz PCM UDP stream ($remoteHost:$VOICE_UDP_PORT)"
                } else {
                    "Local AudioRecord monitor active — connect a physical peer for two-way voice."
                },
            )
        }
        runCatching { audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION }
        startUdpAndAudioPipelines(remoteHost)
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && _callState.value.phase == ActiveCallPhase.ACTIVE) {
                delay(1000)
                _callState.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
            }
        }
    }

    fun toggleMute() {
        _callState.update { it.copy(isMuted = !it.isMuted) }
    }

    fun toggleSpeaker() {
        val next = !_callState.value.isSpeakerOn
        runCatching {
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = next
        }
        _callState.update { it.copy(isSpeakerOn = next) }
    }

    fun endCall(): ActiveVoiceCallState {
        val snapshot = _callState.value
        stopJobs()
        runCatching {
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = false
            audioManager?.mode = AudioManager.MODE_NORMAL
        }
        _callState.value = ActiveVoiceCallState()
        return snapshot
    }

    @SuppressLint("MissingPermission")
    private fun startUdpAndAudioPipelines(remoteHost: String?) {
        val socket = runCatching { DatagramSocket(VOICE_UDP_PORT) }.getOrNull()
        udpSocket = socket

        // 1. Incoming UDP PCM playback loop
        if (socket != null) {
            playbackJob = scope.launch {
                val minOutBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(FRAME_BYTES * 4)

                val track = runCatching {
                    AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build(),
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build(),
                        )
                        .setBufferSizeInBytes(minOutBuf)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build()
                }.getOrNull()

                if (track != null && track.state == AudioTrack.STATE_INITIALIZED) {
                    audioTrack = track
                    track.play()
                    _callState.update { it.copy(audioPlaybackActive = true) }
                }

                val recvBuf = ByteArray(FRAME_BYTES * 2)
                while (isActive && _callState.value.phase == ActiveCallPhase.ACTIVE && !socket.isClosed) {
                    val packet = DatagramPacket(recvBuf, recvBuf.size)
                    val ok = runCatching {
                        socket.receive(packet)
                        true
                    }.getOrDefault(false)
                    if (!ok) break
                    if (packet.length > 0) {
                        audioTrack?.write(packet.data, 0, packet.length)
                        _callState.update { it.copy(packetsReceived = it.packetsReceived + 1) }
                    }
                }
            }
        }

        // 2. Outgoing AudioRecord capture & UDP transmit loop
        if (!hasRecordAudioPermission()) {
            _callState.update {
                it.copy(
                    audioCaptureActive = false,
                    transportDetail = "Microphone permission not granted. Audio capture paused.",
                )
            }
            return
        }

        captureJob = scope.launch {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(FRAME_BYTES * 2)
            if (minBuf <= 0) return@launch

            val targetAddr = remoteHost?.let { runCatching { InetAddress.getByName(it) }.getOrNull() }

            try {
                val recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf,
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    recorder.release()
                    return@launch
                }
                audioRecord = recorder
                recorder.startRecording()
                _callState.update { it.copy(audioCaptureActive = true) }

                val byteBuf = ByteArray(FRAME_BYTES)
                while (isActive && _callState.value.phase == ActiveCallPhase.ACTIVE) {
                    val read = recorder.read(byteBuf, 0, byteBuf.size)
                    if (read > 0) {
                        val muted = _callState.value.isMuted
                        val level = if (muted) {
                            0f
                        } else {
                            var peak = 0
                            var i = 0
                            while (i + 1 < read) {
                                val sample = ((byteBuf[i + 1].toInt() shl 8) or (byteBuf[i].toInt() and 0xFF)).toShort()
                                val a = abs(sample.toInt())
                                if (a > peak) peak = a
                                i += 2
                            }
                            (peak / 12000f).coerceIn(0f, 1f)
                        }
                        if (!muted && targetAddr != null && socket != null && !socket.isClosed) {
                            runCatching {
                                socket.send(DatagramPacket(byteBuf, read, targetAddr, VOICE_UDP_PORT))
                            }
                            _callState.update {
                                it.copy(micLevel = level, packetsSent = it.packetsSent + 1)
                            }
                        } else {
                            _callState.update { it.copy(micLevel = level) }
                        }
                    }
                }
            } catch (_: Exception) {
                _callState.update { it.copy(audioCaptureActive = false, micLevel = 0f) }
            } finally {
                runCatching {
                    audioRecord?.stop()
                    audioRecord?.release()
                }
                audioRecord = null
            }
        }
    }

    private fun stopJobs() {
        timerJob?.cancel()
        timerJob = null
        captureJob?.cancel()
        captureJob = null
        playbackJob?.cancel()
        playbackJob = null
        runCatching { udpSocket?.close() }
        udpSocket = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
        runCatching {
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
    }

    fun release() {
        stopJobs()
    }
}
