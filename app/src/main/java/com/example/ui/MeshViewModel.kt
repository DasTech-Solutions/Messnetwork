package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.cloud.CloudContactRecord
import com.example.data.cloud.CloudDirectoryEntry
import com.example.data.cloud.CloudMeshRepository
import com.example.data.cloud.CloudRelayClaimRecord
import com.example.data.cloud.CloudRelayPacketRecord
import com.example.data.cloud.CloudUserNodeProfile
import com.example.data.local.CallHistoryEntity
import com.example.data.local.ContactEntity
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
import com.example.mesh.HybridNodeRole
import com.example.mesh.InternetLinkState
import com.example.mesh.LocationPrivacyHelper
import com.example.mesh.MeshPacket
import com.example.mesh.MeshPacketType
import com.example.mesh.OfflineVoiceEngine
import com.example.mesh.RouteEntry
import com.example.mesh.RouterStats
import com.example.mesh.VoiceSignalPayload
import com.example.security.MeshIdentityCrypto
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class CloudSyncSnapshot(
    val isSignedIn: Boolean = false,
    val userEmail: String = "",
    val cloudProfile: CloudUserNodeProfile? = null,
    val cloudContacts: List<CloudContactRecord> = emptyList(),
    val cloudPackets: List<CloudRelayPacketRecord> = emptyList(),
    val cloudClaims: List<CloudRelayClaimRecord> = emptyList(),
    val isSyncing: Boolean = false,
    val cloudError: String? = null,
)

data class MeshUiState(
    val isInitialized: Boolean = false,
    val currentUserId: String? = null,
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
    val cloudSync: CloudSyncSnapshot = CloudSyncSnapshot(),
    val directoryResults: List<CloudDirectoryEntry> = emptyList(),
    val isSearchingDirectory: Boolean = false,
    val directoryQuery: String = "",
    val bannerMessage: String? = null,
) {
    val connectedPeerCount: Int
        get() = discoveredPeers.count { it.isConnected }
            .coerceAtLeast(radioState.connectedSocketHosts)

    val hasInternet: Boolean
        get() = radioState.internetState != InternetLinkState.OFFLINE

    val hybridRole: HybridNodeRole
        get() = HybridNodeRole.resolve(
            hasInternet = hasInternet,
            gatewayEnabled = profile?.isGatewayEnabled == true,
            relayEnabled = profile?.isRelayEnabled == true,
        )

    /**
     * Authoritative verified balance comes exclusively from the server-protected
     * Firestore user node profile (immutable to client writes) when linked.
     */
    val verifiedTokenBalance: Double
        get() = cloudSync.cloudProfile?.verifiedTokenBalance ?: 0.0

    /**
     * Device-ID anchored local ledger points earned from offline Mesh Relay & Gateway work.
     * Available immediately with zero login.
     */
    val localDeviceTokenPoints: Double
        get() = walletTransactions
            .sumOf { if (it.type == "CALL_CHARGE") -it.amount else it.amount }
            .coerceAtLeast(0.0)

    val pendingTokenClaims: Double
        get() {
            val cloudPending = cloudSync.cloudClaims
                .filter { it.status == "PENDING_SERVER_VERIFY" && it.claimType != "CALL_CHARGE" }
                .sumOf { it.requestedAmount }
            val cloudClaimIds = cloudSync.cloudClaims.map { it.id }.toSet()
            val localOnlyPending = walletTransactions
                .filter { it.status != "VERIFIED" && it.type != "CALL_CHARGE" && it.txId !in cloudClaimIds }
                .sumOf { it.amount }
            return cloudPending + localOnlyPending
        }
}

private data class LocalExtrasState(
    val isInitialized: Boolean = false,
    val routerStats: RouterStats = RouterStats(),
    val activeRoutes: List<RouteEntry> = emptyList(),
    val lastDiagnostic: LoopbackDiagnosticResult? = null,
    val isCloudSyncing: Boolean = false,
    val cloudError: String? = null,
    val directoryResults: List<CloudDirectoryEntry> = emptyList(),
    val isSearchingDirectory: Boolean = false,
    val directoryQuery: String = "",
    val bannerMessage: String? = null,
)

class MeshViewModel(
    appContext: Context,
    private val repository: MeshRepository,
    private val cloudRepository: CloudMeshRepository?,
    private val currentUserId: String?,
    private val currentUserEmail: String,
) : ViewModel() {

    val wirelessTransport = AndroidWirelessTransport(appContext)
    val voiceEngine = OfflineVoiceEngine(appContext)
    val locationHelper = LocationPrivacyHelper(appContext)

    private val extras = MutableStateFlow(LocalExtrasState())
    private val signedInUid: String? = currentUserId?.takeIf { it.isNotBlank() }

    private val cloudProfileFlow: Flow<CloudUserNodeProfile?> =
        if (signedInUid != null && cloudRepository != null) {
            cloudRepository.observeUserNodeProfile(signedInUid)
                .catch { error ->
                    val firestoreError = unwrapFirestoreErrorOrRethrow(error)
                    Log.w(TAG, "Error observing cloud node profile", firestoreError)
                    extras.update { it.copy(cloudError = firestoreError.message ?: "Cloud profile sync paused") }
                    emit(null)
                }
        } else {
            kotlinx.coroutines.flow.flowOf(null)
        }

    private val cloudContactsFlow: Flow<List<CloudContactRecord>> =
        if (signedInUid != null && cloudRepository != null) {
            cloudRepository.observeCloudContacts(signedInUid)
                .catch { error ->
                    val firestoreError = unwrapFirestoreErrorOrRethrow(error)
                    Log.w(TAG, "Error observing cloud contacts", firestoreError)
                    extras.update { it.copy(cloudError = firestoreError.message ?: "Cloud contacts sync paused") }
                    emit(emptyList())
                }
        } else {
            kotlinx.coroutines.flow.flowOf(emptyList())
        }

    private val cloudPacketsFlow: Flow<List<CloudRelayPacketRecord>> =
        if (signedInUid != null && cloudRepository != null) {
            cloudRepository.observeCloudPackets(signedInUid)
                .catch { error ->
                    val firestoreError = unwrapFirestoreErrorOrRethrow(error)
                    Log.w(TAG, "Error observing cloud packets", firestoreError)
                    extras.update { it.copy(cloudError = firestoreError.message ?: "Cloud bridge stream paused") }
                    emit(emptyList())
                }
        } else {
            kotlinx.coroutines.flow.flowOf(emptyList())
        }

    private val cloudClaimsFlow: Flow<List<CloudRelayClaimRecord>> =
        if (signedInUid != null && cloudRepository != null) {
            cloudRepository.observeRelayClaims(signedInUid)
                .catch { error ->
                    val firestoreError = unwrapFirestoreErrorOrRethrow(error)
                    Log.w(TAG, "Error observing cloud relay claims", firestoreError)
                    extras.update { it.copy(cloudError = firestoreError.message ?: "Cloud ledger stream paused") }
                    emit(emptyList())
                }
        } else {
            kotlinx.coroutines.flow.flowOf(emptyList())
        }

    private val cloudBundleFlow = combine(
        cloudProfileFlow,
        cloudContactsFlow,
        cloudPacketsFlow,
        cloudClaimsFlow,
    ) { profile, contacts, packets, claims ->
        CloudBundle(profile, contacts, packets, claims)
    }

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

    val uiState: StateFlow<MeshUiState> = combine(
        dbCoreFlow,
        dbAuxFlow,
        hardwareFlow,
        cloudBundleFlow,
    ) { core, aux, hw, cloud ->
        MeshUiState(
            isInitialized = aux.extra.isInitialized,
            currentUserId = signedInUid,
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
            cloudSync = CloudSyncSnapshot(
                isSignedIn = signedInUid != null,
                userEmail = currentUserEmail,
                cloudProfile = cloud.profile,
                cloudContacts = cloud.contacts,
                cloudPackets = cloud.packets,
                cloudClaims = cloud.claims,
                isSyncing = aux.extra.isCloudSyncing,
                cloudError = aux.extra.cloudError,
            ),
            directoryResults = aux.extra.directoryResults,
            isSearchingDirectory = aux.extra.isSearchingDirectory,
            directoryQuery = aux.extra.directoryQuery,
            bannerMessage = aux.extra.bannerMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = MeshUiState(currentUserId = signedInUid),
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
            pushNodeProfileToCloud(profile)
        }

        // Restore any cloud-synced verified contacts into local Room automatically
        viewModelScope.launch(Dispatchers.IO) {
            cloudContactsFlow.collect { cloudContacts ->
                cloudContacts.forEach { contact ->
                    repository.importCloudContactIfMissing(
                        meshId = contact.meshId,
                        displayName = contact.displayName,
                        publicKeyBase64 = contact.publicKeyBase64,
                        verified = contact.verified,
                        blocked = contact.blocked,
                    )
                }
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
                val replyHello = repository.buildHelloPacket()
                wirelessTransport.sendPacket(replyHello, targetHost = event.hostAddress)
                val flushed = repository.flushPendingQueue { pkt -> wirelessTransport.sendPacket(pkt) }
                if (flushed > 0) {
                    showBanner("Synced with ${event.payload.displayName} — delivered $flushed queued packet(s).")
                }
            }

            is IncomingWireEvent.GatewayBridgeCandidate -> {
                val profile = uiState.value.profile ?: return
                val uid = signedInUid
                val cloud = cloudRepository
                if (profile.isGatewayEnabled && uiState.value.hasInternet && uid != null && cloud != null) {
                    val pkt = event.packet
                    cloud.bridgeEncryptedPacketToCloud(
                        userId = uid,
                        packetId = pkt.messageId,
                        senderMeshId = pkt.senderId,
                        receiverMeshId = pkt.receiverId,
                        packetType = pkt.messageType.name,
                        encryptedPayload = pkt.encryptedPayload,
                        hopCount = pkt.hopCount,
                        ttl = pkt.ttl,
                        gatewayMeshId = profile.meshId,
                    )
                    cloud.submitRelayClaim(
                        userId = uid,
                        claimId = "gw_${pkt.messageId.take(12)}",
                        meshId = profile.meshId,
                        claimType = "GATEWAY_REWARD",
                        packetId = pkt.messageId,
                        hopCount = pkt.hopCount,
                        bytesRelayed = pkt.encryptedPayload.length,
                        requestedAmount = 0.50,
                        description = "Gateway bridged encrypted packet to Cloud Server",
                    )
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

    fun completeOnboarding(
        displayName: String,
        username: String = "",
        villageArea: String = "",
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.completeOnboardingAndRegister(displayName, username, villageArea)
            val updated = repository.ensureLocalIdentity()
            pushNodeProfileToCloud(updated)
            showBanner(
                if (signedInUid != null) {
                    "Identity ready (@${updated.username}) — local mesh & cloud directory linked."
                } else {
                    "Identity ready (@${updated.username}) — offline mesh & local wallet active."
                },
            )
        }
    }

    fun updateIdentityProfile(
        displayName: String,
        username: String,
        villageArea: String,
    ) {
        val cleanName = displayName.trim()
        if (cleanName.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val previous = repository.ensureLocalIdentity()
            val normalizedHandle = MeshIdentityCrypto.normalizeUsername(
                raw = username,
                fallbackName = cleanName,
                meshId = previous.meshId,
            )
            val cleanArea = villageArea.trim().take(80)
            repository.updateProfile {
                it.copy(
                    displayName = cleanName,
                    username = normalizedHandle,
                    villageArea = cleanArea,
                )
            }
            val updated = repository.ensureLocalIdentity()
            val uid = signedInUid
            val cloud = cloudRepository
            pushNodeProfileToCloud(updated, previousUsername = previous.username)
            if (uid != null && cloud != null && uiState.value.hasInternet) {
                showBanner("Profile updated (@${updated.username}) & published to Cloud Directory.")
            } else {
                showBanner("Profile updated (@${updated.username}) on this device.")
            }
        }
    }

    fun updateDisplayName(name: String) {
        val profile = uiState.value.profile
        updateIdentityProfile(
            displayName = name,
            username = profile?.username.orEmpty(),
            villageArea = profile?.villageArea.orEmpty(),
        )
    }

    fun updatePhotoUri(uri: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateProfile { it.copy(photoUri = uri) }
        }
    }

    fun toggleRelay(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateProfile { it.copy(isRelayEnabled = enabled) }
            pushNodeProfileToCloud(repository.ensureLocalIdentity())
            showBanner(
                if (enabled) "Relay User Mode active — encrypted packets can hop through this device."
                else "Relay forwarding paused — operating as Offline Edge User.",
            )
        }
    }

    fun toggleGateway(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateProfile { it.copy(isGatewayEnabled = true) }
            val updated = repository.ensureLocalIdentity()
            pushNodeProfileToCloud(updated)
            showBanner("Mandatory Gateway Mode is always active to bridge mesh traffic.")
        }
    }

    fun setGatewayDailyLimitMb(limitMb: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateProfile { it.copy(gatewayDailyLimitMb = limitMb.coerceIn(10, 1000)) }
            pushNodeProfileToCloud(repository.ensureLocalIdentity())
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

    fun syncGatewayBridgeToCloud() {
        viewModelScope.launch(Dispatchers.IO) {
            val uid = signedInUid
            val cloud = cloudRepository
            if (uid == null || cloud == null) {
                showBanner("Sign in with Google to connect Cloud Server & verify token claims.")
                return@launch
            }
            if (!uiState.value.hasInternet) {
                showBanner("No Internet uplink — packets remain safely queued in local Room.")
                return@launch
            }
            val profile = repository.ensureLocalIdentity()
            extras.update { it.copy(isCloudSyncing = true, cloudError = null) }

            val nodeRes = pushNodeProfileToCloud(profile)
            var bridgedCount = 0
            var syncedClaims = 0

            val pendingPackets = repository.getPendingPacketsOnce()
            for (pkt in pendingPackets) {
                val res = cloud.bridgeEncryptedPacketToCloud(
                    userId = uid,
                    packetId = pkt.packetId,
                    senderMeshId = pkt.originMeshId,
                    receiverMeshId = pkt.destinationMeshId,
                    packetType = pkt.messageType,
                    encryptedPayload = pkt.encryptedPayload,
                    hopCount = pkt.hopCount,
                    ttl = pkt.ttl,
                    gatewayMeshId = profile.meshId,
                )
                if (res.isSuccess) {
                    repository.markPacketBridgedToCloud(pkt.packetId, profile.meshId)
                    val packetKb = ((pkt.encryptedPayload.length + 128) / 1024L).coerceAtLeast(1L)
                    repository.updateProfile { it.copy(gatewayUsedKb = it.gatewayUsedKb + packetKb) }
                    val claimRes = cloud.submitRelayClaim(
                        userId = uid,
                        claimId = "gw_${pkt.packetId.take(12)}",
                        meshId = profile.meshId,
                        claimType = "GATEWAY_REWARD",
                        packetId = pkt.packetId,
                        hopCount = pkt.hopCount,
                        bytesRelayed = pkt.encryptedPayload.length,
                        requestedAmount = 0.50,
                        description = "Bridged encrypted packet ${pkt.packetId.take(8)} to Cloud Server",
                    )
                    if (claimRes.isSuccess) syncedClaims++
                    bridgedCount++
                }
            }

            // Also sync any local unsynced relay claims
            val existingClaimIds = uiState.value.cloudSync.cloudClaims.map { it.id }.toSet()
            for (tx in uiState.value.walletTransactions) {
                if (tx.txId !in existingClaimIds && tx.amount > 0.0) {
                    val claimRes = cloud.submitRelayClaim(
                        userId = uid,
                        claimId = tx.txId,
                        meshId = profile.meshId,
                        claimType = tx.type,
                        packetId = tx.txId,
                        hopCount = 1,
                        bytesRelayed = 256,
                        requestedAmount = tx.amount,
                        description = tx.description,
                    )
                    if (claimRes.isSuccess) syncedClaims++
                }
            }

            extras.update { it.copy(isCloudSyncing = false) }
            if (nodeRes.isFailure) {
                showBanner("Cloud sync warning: ${nodeRes.exceptionOrNull()?.localizedMessage ?: "Retry when online"}")
            } else {
                showBanner("Cloud Server synced: $bridgedCount encrypted packet(s) bridged, $syncedClaims claim(s) logged.")
            }
        }
    }

    fun markCloudPacketDelivered(packetId: String, hopCount: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val uid = signedInUid ?: return@launch
            val cloud = cloudRepository ?: return@launch
            val res = cloud.markCloudPacketDelivered(uid, packetId, hopCount)
            if (res.isSuccess) {
                showBanner("Cloud packet marked DELIVERED_MESH (locked on server).")
            } else {
                showBanner(res.exceptionOrNull()?.localizedMessage ?: "Failed to update cloud packet.")
            }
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

    fun addContact(
        meshIdRaw: String,
        displayName: String,
        username: String = "",
        villageArea: String = "",
        onResult: (Result<ContactEntity>) -> Unit = {},
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = repository.addOrUpdateContact(
                meshIdRaw = meshIdRaw,
                displayName = displayName,
                username = username,
                villageArea = villageArea,
            )
            res.onSuccess { contact ->
                val uid = signedInUid
                val cloud = cloudRepository
                val handleSuffix = if (contact.username.isNotBlank()) " (@${contact.username})" else ""
                if (uiState.value.hasInternet && uid != null && cloud != null) {
                    cloud.syncContactToCloud(
                        userId = uid,
                        meshId = contact.meshId,
                        displayName = contact.displayName,
                        publicKeyBase64 = contact.publicKeyBase64,
                        verified = contact.isVerified,
                        blocked = contact.isBlocked,
                    )
                    showBanner("Added ${contact.displayName}$handleSuffix to local & cloud contacts.")
                } else {
                    showBanner("Added ${contact.displayName}$handleSuffix to offline contacts.")
                }
            }.onFailure {
                showBanner(it.message ?: "Invalid QR code or Mesh ID")
            }
            launch(Dispatchers.Main) { onResult(res) }
        }
    }

    fun addContactFromQrOrToken(
        rawToken: String,
        onAdded: (ContactEntity) -> Unit = {},
    ) {
        addContact(
            meshIdRaw = rawToken,
            displayName = "",
            onResult = { res ->
                res.onSuccess { onAdded(it) }
            },
        )
    }

    fun searchPeopleDirectory(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            clearDirectoryResults()
            return
        }
        val uid = signedInUid
        val cloud = cloudRepository
        if (uid == null || cloud == null) {
            showBanner("Link Google Account to search online people by @username or name.")
            return
        }
        if (!uiState.value.hasInternet) {
            showBanner("Offline now — scan friend's QR code or check Nearby People instead.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            extras.update { it.copy(isSearchingDirectory = true, directoryQuery = clean) }
            val result = cloud.searchDirectory(uid, clean)
            result.onSuccess { list ->
                val myMeshId = uiState.value.profile?.meshId
                val filtered = list.filterNot { it.meshId == myMeshId }
                extras.update {
                    it.copy(
                        isSearchingDirectory = false,
                        directoryResults = filtered,
                    )
                }
                if (filtered.isEmpty()) {
                    showBanner("No online user found matching \"$clean\". Try scanning their QR offline.")
                }
            }.onFailure { err ->
                extras.update { it.copy(isSearchingDirectory = false) }
                showBanner(err.localizedMessage ?: "Directory search failed.")
            }
        }
    }

    fun clearDirectoryResults() {
        extras.update { it.copy(directoryResults = emptyList(), directoryQuery = "", isSearchingDirectory = false) }
    }

    fun addContactFromDirectory(
        entry: CloudDirectoryEntry,
        onAdded: (ContactEntity) -> Unit = {},
    ) {
        val token = MeshIdentityCrypto.buildShareIdentityToken(
            meshId = entry.meshId,
            publicKeyBase64 = entry.publicKeyBase64,
            displayName = entry.displayName,
            username = entry.username,
            villageArea = entry.villageArea,
        )
        addContact(
            meshIdRaw = token,
            displayName = entry.displayName,
            username = entry.username,
            villageArea = entry.villageArea,
            onResult = { res ->
                res.onSuccess { contact -> onAdded(contact) }
            },
        )
    }

    fun connectOrChatNearbyPeer(
        peer: DiscoveredPeer,
        onOpenChat: (String) -> Unit,
    ) {
        if (!peer.isConnected) {
            connectToPeer(peer.endpointId)
        }
        val existingContact = uiState.value.contacts.firstOrNull {
            it.meshId.equals(peer.meshIdHint, ignoreCase = true) ||
                it.displayName.equals(peer.deviceName, ignoreCase = true)
        }
        if (existingContact != null) {
            onOpenChat(existingContact.meshId)
            return
        }
        val candidateMeshId = peer.meshIdHint.trim().uppercase()
        if (candidateMeshId.startsWith("MESH-") && candidateMeshId.length >= 9) {
            addContact(
                meshIdRaw = candidateMeshId,
                displayName = peer.deviceName,
                onResult = { res ->
                    res.onSuccess { onOpenChat(it.meshId) }
                },
            )
        } else {
            showBanner("Connecting to ${peer.deviceName}… Name & key will sync automatically upon link.")
        }
    }

    fun toggleContactVerified(meshId: String, verified: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.toggleContactVerified(meshId, verified)
            val contact = uiState.value.contacts.firstOrNull { it.meshId == meshId }
            val uid = signedInUid
            val cloud = cloudRepository
            if (contact != null && uiState.value.hasInternet && uid != null && cloud != null) {
                cloud.syncContactToCloud(
                    userId = uid,
                    meshId = contact.meshId,
                    displayName = contact.displayName,
                    publicKeyBase64 = contact.publicKeyBase64,
                    verified = verified,
                    blocked = contact.isBlocked,
                )
            }
        }
    }

    fun toggleContactBlocked(meshId: String, blocked: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.toggleContactBlock(meshId, blocked)
            val contact = uiState.value.contacts.firstOrNull { it.meshId == meshId }
            val uid = signedInUid
            val cloud = cloudRepository
            if (contact != null && uiState.value.hasInternet && uid != null && cloud != null) {
                cloud.syncContactToCloud(
                    userId = uid,
                    meshId = contact.meshId,
                    displayName = contact.displayName,
                    publicKeyBase64 = contact.publicKeyBase64,
                    verified = contact.isVerified,
                    blocked = blocked,
                )
            }
            showBanner(if (blocked) "Contact blocked." else "Contact unblocked.")
        }
    }

    fun deleteContact(meshId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteContact(meshId)
            val uid = signedInUid
            val cloud = cloudRepository
            if (uiState.value.hasInternet && uid != null && cloud != null) {
                cloud.deleteCloudContact(uid, meshId)
            }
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
                packetType = MeshPacketType.TEXT,
                sendDirectly = { pkt ->
                    val direct = wirelessTransport.sendPacket(pkt)
                    if (direct) true else wirelessTransport.broadcastPacket(pkt) > 0
                },
            )
            refreshRouterTelemetry()
            if (entity.status == "QUEUED") {
                val profile = uiState.value.profile
                val uid = signedInUid
                val cloud = cloudRepository
                if (profile?.isGatewayEnabled == true && uiState.value.hasInternet && uid != null && cloud != null) {
                    val res = cloud.bridgeEncryptedPacketToCloud(
                        userId = uid,
                        packetId = entity.messageId,
                        senderMeshId = entity.senderMeshId,
                        receiverMeshId = entity.receiverMeshId,
                        packetType = MeshPacketType.TEXT.name,
                        encryptedPayload = entity.encryptedCiphertext,
                        hopCount = entity.hopCount,
                        ttl = entity.ttl,
                        gatewayMeshId = profile.meshId,
                    )
                    if (res.isSuccess) {
                        repository.markPacketBridgedToCloud(entity.messageId, profile.meshId)
                        showBanner("No local peer — encrypted envelope bridged to Cloud Server via Gateway.")
                        return@launch
                    }
                }
                showBanner("Encrypted & queued for Store-and-Forward delivery.")
            }
        }
    }

    fun sendEncryptedLocationPin(peerMeshId: String, preferExact: Boolean, label: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val locResult = locationHelper.captureCurrentLocation(preferExact = preferExact, label = label)
            locResult.onFailure { err ->
                showBanner(err.message ?: "Unable to read device location.")
                return@launch
            }
            val pin = locResult.getOrThrow()
            val entity = repository.createOutgoingEncryptedMessage(
                peerMeshId = peerMeshId,
                plaintext = pin.encodeBody(),
                packetType = MeshPacketType.LOCATION,
                sendDirectly = { pkt ->
                    val direct = wirelessTransport.sendPacket(pkt)
                    if (direct) true else wirelessTransport.broadcastPacket(pkt) > 0
                },
            )
            refreshRouterTelemetry()
            val modeLabel = if (pin.precision == "EXACT") "Exact GPS" else "Coarse ~1.1km Privacy Grid"
            if (entity.status == "QUEUED") {
                val profile = uiState.value.profile
                val uid = signedInUid
                val cloud = cloudRepository
                if (profile?.isGatewayEnabled == true && uiState.value.hasInternet && uid != null && cloud != null) {
                    val res = cloud.bridgeEncryptedPacketToCloud(
                        userId = uid,
                        packetId = entity.messageId,
                        senderMeshId = entity.senderMeshId,
                        receiverMeshId = entity.receiverMeshId,
                        packetType = MeshPacketType.LOCATION.name,
                        encryptedPayload = entity.encryptedCiphertext,
                        hopCount = entity.hopCount,
                        ttl = entity.ttl,
                        gatewayMeshId = profile.meshId,
                    )
                    if (res.isSuccess) {
                        repository.markPacketBridgedToCloud(entity.messageId, profile.meshId)
                        showBanner("Encrypted $modeLabel pin bridged via Cloud Gateway.")
                        return@launch
                    }
                }
                showBanner("Encrypted $modeLabel pin queued for Store-and-Forward.")
            } else {
                showBanner("Encrypted $modeLabel pin sent over Mesh.")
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

    private suspend fun pushNodeProfileToCloud(
        profile: UserProfileEntity,
        previousUsername: String? = null,
    ): Result<Unit> {
        val uid = signedInUid
        val cloud = cloudRepository
        if (uid == null || cloud == null) return Result.success(Unit)
        val hasNet = wirelessTransport.radioState.value.internetState != InternetLinkState.OFFLINE
        val role = HybridNodeRole.resolve(
            hasInternet = hasNet,
            gatewayEnabled = profile.isGatewayEnabled,
            relayEnabled = profile.isRelayEnabled,
        )
        val res = cloud.upsertUserNodeProfile(
            userId = uid,
            meshId = profile.meshId,
            displayName = profile.displayName,
            publicKeyBase64 = profile.publicKeyBase64,
            nodeRole = role.name,
            relayEnabled = profile.isRelayEnabled,
            gatewayEnabled = profile.isGatewayEnabled,
            gatewayDailyLimitMb = profile.gatewayDailyLimitMb,
            deviceLabel = profile.deviceLabel,
        )
        if (hasNet && profile.hasCompletedOnboarding) {
            val handle = MeshIdentityCrypto.normalizeUsername(
                raw = profile.username,
                fallbackName = profile.displayName,
                meshId = profile.meshId,
            )
            cloud.publishDirectoryEntry(
                userId = uid,
                username = handle,
                displayName = profile.displayName,
                villageArea = profile.villageArea,
                meshId = profile.meshId,
                publicKeyBase64 = profile.publicKeyBase64,
                previousUsername = previousUsername,
            )
        }
        return res
    }

    private fun refreshRouterTelemetry() {
        extras.update {
            it.copy(
                routerStats = repository.router.stats,
                activeRoutes = repository.router.getActiveRoutes(),
            )
        }
    }

    private fun unwrapFirestoreErrorOrRethrow(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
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

    private data class CloudBundle(
        val profile: CloudUserNodeProfile?,
        val contacts: List<CloudContactRecord>,
        val packets: List<CloudRelayPacketRecord>,
        val claims: List<CloudRelayClaimRecord>,
    )

    private companion object {
        const val TAG = "MeshViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
