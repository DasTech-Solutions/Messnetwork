package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CallHistoryEntity
import com.example.data.local.ContactEntity
import com.example.data.local.MeshDatabase
import com.example.data.local.MeshNodeEntity
import com.example.data.local.MessageEntity
import com.example.data.local.PendingPacketEntity
import com.example.data.local.UserProfileEntity
import com.example.data.local.WalletTransactionEntity
import com.example.data.repository.IncomingWireEvent
import com.example.data.repository.LoopbackDiagnosticResult
import com.example.data.repository.MeshRepository
import com.example.mesh.ActiveVoiceCallState
import com.example.mesh.AndroidWirelessTransport
import com.example.mesh.DiscoveredPeer
import com.example.mesh.HardwareRadioState
import com.example.mesh.InternetLinkState
import com.example.mesh.MeshPacket
import com.example.mesh.MeshPacketType
import com.example.mesh.OfflineVoiceEngine
import com.example.mesh.RouteEntry
import com.example.mesh.RouterStats
import com.example.mesh.VoiceSignalPayload
import com.example.security.MeshIdentityCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class MeshUiState(
    val isInitialized: Boolean = false,
    val profile: UserProfileEntity? = null,
    val contacts: List<ContactEntity> = emptyList(),
    val allMessages: List<MessageEntity> = emptyList(),
    val savedNodes: List<MeshNodeEntity> = emptyList(),
    val pendingPackets: List<PendingPacketEntity> = emptyList(),
    val callHistory: List<CallHistoryEntity> = emptyList(),
    val walletTransactions: List<WalletTransactionEntity> = emptyList(),
    val radioState: HardwareRadioState = HardwareRadioState(),
    val discoveredPeers: List<DiscoveredPeer> = emptyList(),
    val activeCall: ActiveVoiceCallState = ActiveVoiceCallState(),
    val routerStats: RouterStats = RouterStats(),
    val activeRoutes: List<RouteEntry> = emptyList(),
    val lastDiagnostic: LoopbackDiagnosticResult? = null,
    val bannerMessage: String? = null,
) {
    val connectedPeerCount: Int
        get() = discoveredPeers.count { it.isConnected }
            .coerceAtLeast(radioState.connectedSocketHosts)

    val hasInternet: Boolean
        get() = radioState.internetState != InternetLinkState.OFFLINE

    val verifiedTokenBalance: Double
        get() = walletTransactions
            .filter { it.status == "VERIFIED" }
            .sumOf { if (it.type == "CALL_CHARGE") -it.amount else it.amount }

    val pendingTokenClaims: Double
        get() = walletTransactions
            .filter { it.status != "VERIFIED" && it.type != "CALL_CHARGE" }
            .sumOf { it.amount }
}

private data class LocalExtrasState(
    val isInitialized: Boolean = false,
    val routerStats: RouterStats = RouterStats(),
    val activeRoutes: List<RouteEntry> = emptyList(),
    val lastDiagnostic: LoopbackDiagnosticResult? = null,
    val bannerMessage: String? = null,
)

class MeshViewModel(application: Application) : AndroidViewModel(application) {
    private val database = MeshDatabase.getInstance(application)
    private val repository = MeshRepository(database, application)
    val wirelessTransport = AndroidWirelessTransport(application)
    val voiceEngine = OfflineVoiceEngine(application)

    private val extras = MutableStateFlow(LocalExtrasState())

    private val dbCoreFlow = combine(
        repository.profileFlow,
        repository.contactsFlow,
        repository.allMessagesFlow,
        repository.pendingPacketsFlow,
        repository.callHistoryFlow,
    ) { profile, contacts, messages, pending, calls ->
        DbCoreBundle(profile, contacts, messages, pending, calls)
    }

    private val dbAuxFlow = combine(
        repository.nodesFlow,
        repository.walletTransactionsFlow,
        extras,
    ) { nodes, txs, extra ->
        DbAuxBundle(nodes, txs, extra)
    }

    private val hardwareFlow = combine(
        wirelessTransport.radioState,
        wirelessTransport.discoveredPeers,
        voiceEngine.callState,
    ) { radio, peers, call ->
        HardwareBundle(radio, peers, call)
    }

    val uiState: StateFlow<MeshUiState> = combine(dbCoreFlow, dbAuxFlow, hardwareFlow) { core, aux, hw ->
        MeshUiState(
            isInitialized = aux.extra.isInitialized,
            profile = core.profile,
            contacts = core.contacts,
            allMessages = core.messages,
            savedNodes = aux.nodes,
            pendingPackets = core.pending,
            callHistory = core.calls,
            walletTransactions = aux.transactions,
            radioState = hw.radioState,
            discoveredPeers = hw.discoveredPeers,
            activeCall = hw.activeCall,
            routerStats = aux.extra.routerStats,
            activeRoutes = aux.extra.activeRoutes,
            lastDiagnostic = aux.extra.lastDiagnostic,
            bannerMessage = aux.extra.bannerMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MeshUiState(),
    )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val profile = repository.ensureLocalIdentity()
            wirelessTransport.setLocalIdentity(profile.meshId)
            extras.update {
                it.copy(
                    isInitialized = true,
                    routerStats = repository.router.stats,
                    activeRoutes = repository.router.getActiveRoutes(),
                )
            }
        }

        // Automatically exchange HELLO & flush store-and-forward queue when a peer link opens
        viewModelScope.launch(Dispatchers.IO) {
            wirelessTransport.peerLinkEstablished.collect { host ->
                val hello = repository.buildHelloPacket()
                wirelessTransport.sendPacket(hello, targetHost = host)
                val flushed = repository.flushPendingQueue { pkt -> wirelessTransport.sendPacket(pkt) }
                if (flushed > 0) {
                    showBanner("Peer linked ($host) — flushed $flushed queued message(s).")
                }
            }
        }

        // Observe incoming packets from Wi-Fi Direct / LAN NSD TCP server
        viewModelScope.launch(Dispatchers.IO) {
            wirelessTransport.incomingPackets.collect { (endpoint, packet) ->
                val connectedCount = uiState.value.connectedPeerCount
                val event = repository.handleIncomingWirePacket(
                    sourceEndpointId = endpoint,
                    packet = packet,
                    connectedPeerCount = connectedCount,
                    forwardCallback = { outPacket ->
                        wirelessTransport.broadcastPacket(outPacket, excludeHost = endpoint) > 0
                    },
                )
                handleIncomingWireEvent(event)
                refreshRouterTelemetry()
            }
        }
    }

    private suspend fun handleIncomingWireEvent(event: IncomingWireEvent) {
        when (event) {
            is IncomingWireEvent.PeerHandshake -> {
                wirelessTransport.registerPeerMeshRoute(
                    meshId = event.payload.meshId,
                    hostAddress = event.hostAddress,
                    displayName = event.payload.displayName,
                    relay = event.payload.relayEnabled,
                    gateway = event.payload.gatewayEnabled,
                )
                // Reply with our own HELLO so bidirectional routing table is symmetric
                val replyHello = repository.buildHelloPacket()
                wirelessTransport.sendPacket(replyHello, targetHost = event.hostAddress)
                val flushed = repository.flushPendingQueue { pkt -> wirelessTransport.sendPacket(pkt) }
                if (flushed > 0) {
                    showBanner("Synced with ${event.payload.displayName} — delivered $flushed queued packet(s).")
                }
            }

            is IncomingWireEvent.VoiceSignal -> {
                when (event.signal.action) {
                    "OFFER" -> {
                        voiceEngine.receiveIncomingOffer(
                            peerMeshId = event.fromMeshId,
                            peerName = event.signal.callerName,
                            remoteHost = event.fromHost,
                        )
                    }

                    "ACCEPT" -> {
                        voiceEngine.onRemoteAccepted(event.fromHost)
                    }

                    "REJECT", "HANGUP" -> {
                        val snap = voiceEngine.endCall()
                        if (snap.peerMeshId.isNotBlank()) {
                            repository.recordCall(
                                CallHistoryEntity(
                                    callId = UUID.randomUUID().toString(),
                                    peerMeshId = snap.peerMeshId,
                                    peerName = snap.peerDisplayName.ifBlank { snap.peerMeshId },
                                    callMode = "OFFLINE_DIRECT",
                                    direction = if (event.signal.action == "REJECT") "MISSED" else "INCOMING",
                                    durationSeconds = snap.elapsedSeconds,
                                    qualityNote = "Ended by remote peer (${snap.packetsReceived} rx / ${snap.packetsSent} tx)",
                                ),
                            )
                        }
                        showBanner("Call ended by ${event.fromMeshId}")
                    }
                }
            }

            IncomingWireEvent.None -> Unit
        }
    }

    fun observeMessagesForPeer(peerMeshId: String): Flow<List<MessageEntity>> =
        repository.observeMessagesForPeer(peerMeshId)

    fun completeOnboarding(displayName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.completeOnboardingAndRegister(displayName)
            showBanner("Offline Mesh Identity ready — no SIM or Internet required.")
        }
    }

    fun updateDisplayName(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateProfile { it.copy(displayName = clean) }
            showBanner("Display name updated locally.")
        }
    }

    fun updatePhotoUri(uri: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateProfile { it.copy(photoUri = uri) }
        }
    }

    fun toggleRelay(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateProfile { it.copy(isRelayEnabled = enabled) }
            showBanner(
                if (enabled) "Relay Mode enabled — encrypted packets may hop through this node."
                else "Relay Mode paused — this phone will not forward third-party packets.",
            )
        }
    }

    fun toggleGateway(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (enabled && !uiState.value.hasInternet) {
                showBanner("Gateway Mode requires an active Wi-Fi or cellular Internet link.")
                return@launch
            }
            repository.updateProfile { it.copy(isGatewayEnabled = enabled) }
            showBanner(
                if (enabled) "Gateway Mode consented & active (App-level packets only)."
                else "Gateway Mode disabled.",
            )
        }
    }

    fun setGatewayDailyLimitMb(limitMb: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateProfile { it.copy(gatewayDailyLimitMb = limitMb.coerceIn(10, 1000)) }
        }
    }

    fun setMaxHopTtl(ttl: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateProfile { it.copy(maxHopTtl = ttl.coerceIn(1, 8)) }
        }
    }

    fun toggleDarkTheme(useDark: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateProfile { it.copy(useDarkTheme = useDark) }
        }
    }

    fun startMeshRadio() {
        val result = wirelessTransport.startMeshDiscovery()
        if (result.isFailure) {
            showBanner(result.exceptionOrNull()?.message ?: "Unable to start discovery")
        }
    }

    fun stopMeshRadio() {
        wirelessTransport.stopMeshDiscovery()
    }

    fun refreshRadioCapabilities() {
        wirelessTransport.refreshRadioCapabilities()
    }

    fun connectToPeer(endpointId: String) {
        val result = wirelessTransport.connectToPeer(endpointId)
        if (result.isFailure) {
            showBanner(result.exceptionOrNull()?.message ?: "Connection failed")
        }
    }

    fun disconnectAllPeers() {
        wirelessTransport.disconnectAll()
        showBanner("Disconnected active peer links.")
    }

    fun addContact(meshIdRaw: String, displayName: String, onResult: (Result<ContactEntity>) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = repository.addOrUpdateContact(meshIdRaw, displayName)
            res.onSuccess {
                showBanner("Added ${it.displayName} (${it.meshId}) to local contacts.")
            }.onFailure {
                showBanner(it.message ?: "Invalid Mesh ID")
            }
            launch(Dispatchers.Main) { onResult(res) }
        }
    }

    fun toggleContactVerified(meshId: String, verified: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.toggleContactVerified(meshId, verified)
        }
    }

    fun toggleContactBlocked(meshId: String, blocked: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.toggleContactBlock(meshId, blocked)
            showBanner(if (blocked) "Contact blocked locally." else "Contact unblocked.")
        }
    }

    fun deleteContact(meshId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteContact(meshId)
            showBanner("Contact removed.")
        }
    }

    fun sendEncryptedMessage(peerMeshId: String, body: String) {
        val clean = body.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val entity = repository.createOutgoingEncryptedMessage(
                peerMeshId = peerMeshId,
                plaintext = clean,
                sendDirectly = { pkt ->
                    val direct = wirelessTransport.sendPacket(pkt)
                    if (direct) true else wirelessTransport.broadcastPacket(pkt) > 0
                },
            )
            refreshRouterTelemetry()
            if (entity.status == "QUEUED") {
                showBanner("Encrypted & queued for Store-and-Forward delivery (no live peer link yet).")
            }
        }
    }

    fun retryMessage(messageId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val sent = repository.retryMessage(messageId) { pkt ->
                wirelessTransport.sendPacket(pkt) || wirelessTransport.broadcastPacket(pkt) > 0
            }
            showBanner(
                if (sent) "Message transmitted over active mesh link."
                else "Peer still unreachable — message stays safely queued in Room.",
            )
        }
    }

    fun clearConversation(peerMeshId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearConversation(peerMeshId)
            showBanner("Conversation cleared from local storage.")
        }
    }

    fun clearCallHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearCallHistory()
            showBanner("Call history cleared.")
        }
    }

    fun flushPendingQueue() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = repository.flushPendingQueue { pkt ->
                wirelessTransport.sendPacket(pkt) || wirelessTransport.broadcastPacket(pkt) > 0
            }
            showBanner(
                if (count > 0) "Forwarded $count queued packet(s) over active peer link."
                else "No active peer socket reachable — queued packets retained safely in Room.",
            )
        }
    }

    fun deletePendingPacket(packetId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.removePendingPacket(packetId)
        }
    }

    fun startOfflineVoiceCall(peerMeshId: String, peerName: String) {
        val remoteHost = wirelessTransport.resolveHostForPeer(peerMeshId)
            ?: wirelessTransport.activePeerHosts().firstOrNull()
        voiceEngine.startOutgoingCall(peerMeshId, peerName, remoteHost)

        if (!remoteHost.isNullOrBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                val myName = uiState.value.profile?.displayName ?: "Mesh Peer"
                val myId = uiState.value.profile?.meshId ?: "MESH-LOCAL"
                val payload = VoiceSignalPayload(action = "OFFER", callerName = myName).encode()
                val pktId = "vsig-${UUID.randomUUID().toString().take(8)}"
                wirelessTransport.sendPacket(
                    MeshPacket(
                        messageId = pktId,
                        senderId = myId,
                        receiverId = peerMeshId,
                        messageType = MeshPacketType.VOICE_SIGNAL,
                        encryptedPayload = payload,
                        ttl = 1,
                        macTag = MeshIdentityCrypto.computePacketMac(pktId, myId, peerMeshId, payload),
                    ),
                    targetHost = remoteHost,
                )
            }
        }
    }

    fun acceptIncomingCall() {
        val active = uiState.value.activeCall
        voiceEngine.acceptIncomingCall()
        viewModelScope.launch(Dispatchers.IO) {
            val myName = uiState.value.profile?.displayName ?: "Mesh Peer"
            val myId = uiState.value.profile?.meshId ?: "MESH-LOCAL"
            val payload = VoiceSignalPayload(action = "ACCEPT", callerName = myName).encode()
            val pktId = "vsig-${UUID.randomUUID().toString().take(8)}"
            wirelessTransport.sendPacket(
                MeshPacket(
                    messageId = pktId,
                    senderId = myId,
                    receiverId = active.peerMeshId,
                    messageType = MeshPacketType.VOICE_SIGNAL,
                    encryptedPayload = payload,
                    ttl = 1,
                    macTag = MeshIdentityCrypto.computePacketMac(pktId, myId, active.peerMeshId, payload),
                ),
                targetHost = active.remoteHost,
            )
        }
    }

    fun rejectIncomingCall() {
        val active = voiceEngine.endCall()
        if (active.peerMeshId.isNotBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                val myName = uiState.value.profile?.displayName ?: "Mesh Peer"
                val myId = uiState.value.profile?.meshId ?: "MESH-LOCAL"
                val payload = VoiceSignalPayload(action = "REJECT", callerName = myName).encode()
                val pktId = "vsig-${UUID.randomUUID().toString().take(8)}"
                wirelessTransport.sendPacket(
                    MeshPacket(
                        messageId = pktId,
                        senderId = myId,
                        receiverId = active.peerMeshId,
                        messageType = MeshPacketType.VOICE_SIGNAL,
                        encryptedPayload = payload,
                        ttl = 1,
                        macTag = MeshIdentityCrypto.computePacketMac(pktId, myId, active.peerMeshId, payload),
                    ),
                    targetHost = active.remoteHost,
                )
                repository.recordCall(
                    CallHistoryEntity(
                        callId = UUID.randomUUID().toString(),
                        peerMeshId = active.peerMeshId,
                        peerName = active.peerDisplayName.ifBlank { active.peerMeshId },
                        callMode = "OFFLINE_DIRECT",
                        direction = "MISSED",
                        durationSeconds = 0,
                        qualityNote = "Declined locally",
                    ),
                )
            }
        }
    }

    fun toggleCallMute() = voiceEngine.toggleMute()
    fun toggleCallSpeaker() = voiceEngine.toggleSpeaker()

    fun endActiveVoiceCall() {
        val snapshot = voiceEngine.endCall()
        if (snapshot.peerMeshId.isNotBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                val myName = uiState.value.profile?.displayName ?: "Mesh Peer"
                val myId = uiState.value.profile?.meshId ?: "MESH-LOCAL"
                if (!snapshot.remoteHost.isNullOrBlank()) {
                    val payload = VoiceSignalPayload(action = "HANGUP", callerName = myName).encode()
                    val pktId = "vsig-${UUID.randomUUID().toString().take(8)}"
                    wirelessTransport.sendPacket(
                        MeshPacket(
                            messageId = pktId,
                            senderId = myId,
                            receiverId = snapshot.peerMeshId,
                            messageType = MeshPacketType.VOICE_SIGNAL,
                            encryptedPayload = payload,
                            ttl = 1,
                            macTag = MeshIdentityCrypto.computePacketMac(pktId, myId, snapshot.peerMeshId, payload),
                        ),
                        targetHost = snapshot.remoteHost,
                    )
                }
                repository.recordCall(
                    CallHistoryEntity(
                        callId = UUID.randomUUID().toString(),
                        peerMeshId = snapshot.peerMeshId,
                        peerName = snapshot.peerDisplayName.ifBlank { snapshot.peerMeshId },
                        callMode = "OFFLINE_DIRECT",
                        direction = "OUTGOING",
                        durationSeconds = snapshot.elapsedSeconds,
                        qualityNote = if (snapshot.audioCaptureActive) {
                            "PCM Audio (${snapshot.packetsSent} tx / ${snapshot.packetsReceived} rx)"
                        } else {
                            "No Mic / Peer Standby"
                        },
                    ),
                )
            }
        }
    }

    fun runProtocolSelfTest() {
        viewModelScope.launch(Dispatchers.IO) {
            val result = repository.runProtocolLoopbackSelfTest()
            extras.update {
                it.copy(
                    lastDiagnostic = result,
                    routerStats = repository.router.stats,
                    activeRoutes = repository.router.getActiveRoutes(),
                    bannerMessage = "Loopback Diagnostic: ${result.summary}",
                )
            }
        }
    }

    fun showBanner(message: String) {
        extras.update { it.copy(bannerMessage = message) }
    }

    fun clearBanner() {
        extras.update { it.copy(bannerMessage = null) }
    }

    private fun refreshRouterTelemetry() {
        extras.update {
            it.copy(
                routerStats = repository.router.stats,
                activeRoutes = repository.router.getActiveRoutes(),
            )
        }
    }

    override fun onCleared() {
        wirelessTransport.release()
        voiceEngine.release()
        super.onCleared()
    }

    private data class DbCoreBundle(
        val profile: UserProfileEntity?,
        val contacts: List<ContactEntity>,
        val messages: List<MessageEntity>,
        val pending: List<PendingPacketEntity>,
        val calls: List<CallHistoryEntity>,
    )

    private data class DbAuxBundle(
        val nodes: List<MeshNodeEntity>,
        val transactions: List<WalletTransactionEntity>,
        val extra: LocalExtrasState,
    )

    private data class HardwareBundle(
        val radioState: HardwareRadioState,
        val discoveredPeers: List<DiscoveredPeer>,
        val activeCall: ActiveVoiceCallState,
    )
}
