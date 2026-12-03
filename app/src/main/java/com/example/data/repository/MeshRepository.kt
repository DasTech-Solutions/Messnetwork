package com.example.data.repository

import android.content.Context
import com.example.data.local.CallHistoryEntity
import com.example.data.local.ContactEntity
import com.example.data.local.MeshDatabase
import com.example.data.local.MeshNodeEntity
import com.example.data.local.MessageEntity
import com.example.data.local.PendingPacketEntity
import com.example.data.local.UserProfileEntity
import com.example.data.local.WalletTransactionEntity
import com.example.mesh.MeshPacket
import com.example.mesh.MeshPacketType
import com.example.mesh.MeshRouter
import com.example.mesh.PeerHelloPayload
import com.example.mesh.RoutingDecision
import com.example.mesh.VoiceSignalPayload
import com.example.security.MeshIdentityCrypto
import kotlinx.coroutines.flow.Flow
import java.util.UUID

data class LoopbackDiagnosticResult(
    val packetId: String,
    val encryptionVerified: Boolean,
    val ttlBefore: Int,
    val ttlAfterRelay: Int,
    val duplicateRejected: Boolean,
    val summary: String,
)

sealed class IncomingWireEvent {
    data class PeerHandshake(
        val hostAddress: String,
        val payload: PeerHelloPayload,
    ) : IncomingWireEvent()

    data class VoiceSignal(
        val fromMeshId: String,
        val fromHost: String,
        val signal: VoiceSignalPayload,
    ) : IncomingWireEvent()

    data class GatewayBridgeCandidate(
        val packet: MeshPacket,
    ) : IncomingWireEvent()

    data object None : IncomingWireEvent()
}

class MeshRepository(
    private val db: MeshDatabase,
    private val appContext: Context? = null,
    val router: MeshRouter = MeshRouter(),
) {
    val profileFlow: Flow<UserProfileEntity?> = db.userProfileDao().observeProfile()
    val contactsFlow: Flow<List<ContactEntity>> = db.contactDao().observeContacts()
    val allMessagesFlow: Flow<List<MessageEntity>> = db.messageDao().observeAllMessages()
    val nodesFlow: Flow<List<MeshNodeEntity>> = db.meshNodeDao().observeNodes()
    val pendingPacketsFlow: Flow<List<PendingPacketEntity>> = db.pendingPacketDao().observePendingPackets()
    val callHistoryFlow: Flow<List<CallHistoryEntity>> = db.callHistoryDao().observeCalls()
    val walletTransactionsFlow: Flow<List<WalletTransactionEntity>> = db.walletDao().observeTransactions()

    fun observeMessagesForPeer(peerMeshId: String): Flow<List<MessageEntity>> =
        db.messageDao().observeMessagesForPeer(peerMeshId)

    suspend fun ensureLocalIdentity(defaultDisplayName: String = "Local Node"): UserProfileEntity {
        val crypto = MeshIdentityCrypto.ensureDeviceIdentity(appContext)
        val existing = db.userProfileDao().getProfileOnce()
        if (existing != null) return existing

        val profile = UserProfileEntity(
            id = 1,
            meshId = crypto.meshId,
            displayName = defaultDisplayName,
            username = MeshIdentityCrypto.normalizeUsername("", defaultDisplayName, crypto.meshId),
            villageArea = "",
            publicKeyBase64 = crypto.publicKeyBase64,
            publicKeyFingerprint = crypto.publicKeyFingerprint,
            hardwareBackedKey = crypto.hardwareBacked,
            deviceLabel = MeshIdentityCrypto.getDeviceModelLabel(),
            isGatewayEnabled = true,
            isRelayEnabled = true,
        )
        db.userProfileDao().upsertProfile(profile)
        return profile
    }

    suspend fun completeOnboardingAndRegister(
        displayName: String,
        username: String = "",
        villageArea: String = "",
    ) {
        val current = ensureLocalIdentity()
        val cleanName = displayName.trim().ifBlank { current.displayName }
        val cleanUser = MeshIdentityCrypto.normalizeUsername(username, cleanName, current.meshId)
        val cleanArea = villageArea.trim().take(60)
        db.userProfileDao().updateProfile(
            current.copy(
                displayName = cleanName,
                username = cleanUser,
                villageArea = cleanArea,
                hasCompletedOnboarding = true,
            ),
        )
    }

    suspend fun updateProfile(transform: (UserProfileEntity) -> UserProfileEntity) {
        val current = ensureLocalIdentity()
        db.userProfileDao().updateProfile(transform(current))
    }

    suspend fun buildHelloPacket(): MeshPacket {
        val profile = ensureLocalIdentity()
        val hello = PeerHelloPayload(
            meshId = profile.meshId,
            displayName = profile.displayName,
            publicKeyBase64 = profile.publicKeyBase64,
            relayEnabled = profile.isRelayEnabled,
            gatewayEnabled = profile.isGatewayEnabled,
            username = profile.username.ifBlank {
                MeshIdentityCrypto.normalizeUsername("", profile.displayName, profile.meshId)
            },
            villageArea = profile.villageArea,
        ).encode()
        val id = "hello-${UUID.randomUUID().toString().take(8)}"
        return MeshPacket(
            messageId = id,
            senderId = profile.meshId,
            receiverId = "BROADCAST",
            messageType = MeshPacketType.HELLO,
            encryptedPayload = hello,
            ttl = 1,
            hopCount = 0,
            visitedNodes = listOf(profile.meshId),
            macTag = MeshIdentityCrypto.computePacketMac(id, profile.meshId, "BROADCAST", hello),
        )
    }

    suspend fun addOrUpdateContact(
        meshIdRaw: String,
        displayName: String,
        publicKeyBase64: String = "",
        fingerprint: String = "",
        username: String = "",
        villageArea: String = "",
    ): Result<ContactEntity> {
        val parsedToken = MeshIdentityCrypto.parseShareIdentityToken(meshIdRaw)
        val normalized = normalizeMeshId(parsedToken?.meshId ?: meshIdRaw)
        if (!normalized.startsWith("MESH-") || normalized.length < 8) {
            return Result.failure(IllegalArgumentException("Scan a QR code, search by @username, or paste a valid invite token."))
        }
        val current = ensureLocalIdentity()
        if (normalized.equals(current.meshId, ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Cannot add your own device as a contact."))
        }
        val resolvedPub = parsedToken?.publicKeyBase64 ?: publicKeyBase64
        val resolvedName = displayName.trim()
            .ifBlank { parsedToken?.displayName ?: normalized }
        val resolvedUser = username.trim().removePrefix("@").lowercase()
            .ifBlank { parsedToken?.username.orEmpty() }
        val resolvedArea = villageArea.trim()
            .ifBlank { parsedToken?.villageArea.orEmpty() }
        val resolvedFp = fingerprint.ifBlank {
            if (resolvedPub.isNotBlank()) MeshIdentityCrypto.fingerprintFromPublicKey(resolvedPub)
            else "KEY-EXCHANGE-PENDING"
        }

        val existing = db.contactDao().getContactById(normalized)
        val contact = ContactEntity(
            meshId = normalized,
            displayName = resolvedName,
            username = resolvedUser.ifBlank { existing?.username.orEmpty() },
            villageArea = resolvedArea.ifBlank { existing?.villageArea.orEmpty() },
            publicKeyBase64 = resolvedPub.ifBlank { existing?.publicKeyBase64.orEmpty() },
            publicKeyFingerprint = if (resolvedPub.isNotBlank()) resolvedFp else (existing?.publicKeyFingerprint ?: resolvedFp),
            isVerified = existing?.isVerified ?: (resolvedPub.isNotBlank()),
            isBlocked = existing?.isBlocked ?: false,
            lastReachableMode = existing?.lastReachableMode ?: "OFFLINE",
            lastSeenAt = existing?.lastSeenAt ?: 0L,
        )
        db.contactDao().upsertContact(contact)
        return Result.success(contact)
    }

    suspend fun toggleContactBlock(meshId: String, blocked: Boolean) {
        db.contactDao().setBlocked(meshId, blocked)
    }

    suspend fun toggleContactVerified(meshId: String, verified: Boolean) {
        db.contactDao().setVerified(meshId, verified)
    }

    suspend fun deleteContact(meshId: String) {
        db.contactDao().deleteContact(meshId)
    }

    suspend fun clearConversation(peerMeshId: String) {
        db.messageDao().clearConversation(peerMeshId)
    }

    suspend fun clearCallHistory() {
        db.callHistoryDao().clearHistory()
    }

    /**
     * Encrypts plaintext with ECDH + AES-256-GCM, persists locally to Room, and queues
     * a wire MeshPacket for direct transmission or opportunistic store-and-forward relay.
     */
    suspend fun createOutgoingEncryptedMessage(
        peerMeshId: String,
        plaintext: String,
        packetType: MeshPacketType = MeshPacketType.TEXT,
        sendDirectly: (MeshPacket) -> Boolean,
    ): MessageEntity {
        val profile = ensureLocalIdentity()
        val peerContact = db.contactDao().getContactById(peerMeshId)
        val key = MeshIdentityCrypto.derivePairwiseKey(
            localMeshId = profile.meshId,
            remoteMeshId = peerMeshId,
            peerPublicKeyBase64 = peerContact?.publicKeyBase64,
        )
        val encrypted = MeshIdentityCrypto.encryptAesGcm(plaintext, key)
        val messageId = UUID.randomUUID().toString()
        val mac = MeshIdentityCrypto.computePacketMac(messageId, profile.meshId, peerMeshId, encrypted)

        val packet = MeshPacket(
            messageId = messageId,
            senderId = profile.meshId,
            receiverId = peerMeshId,
            messageType = packetType,
            encryptedPayload = encrypted,
            ttl = profile.maxHopTtl,
            hopCount = 0,
            visitedNodes = listOf(profile.meshId),
            macTag = mac,
        )

        val transmittedNow = sendDirectly(packet)
        val status = if (transmittedNow) "SENT" else "QUEUED"

        val entity = MessageEntity(
            messageId = messageId,
            peerMeshId = peerMeshId,
            senderMeshId = profile.meshId,
            receiverMeshId = peerMeshId,
            body = plaintext,
            encryptedCiphertext = encrypted,
            status = status,
            hopCount = 0,
            ttl = profile.maxHopTtl,
            routeTrace = if (transmittedNow) "${profile.meshId} -> Direct Peer" else "Queued (Store & Forward)",
            isIncoming = false,
        )
        db.messageDao().insertMessage(entity)

        if (!transmittedNow) {
            enqueuePending(packet)
        }
        return entity
    }

    suspend fun getPendingPacketsOnce(): List<PendingPacketEntity> =
        db.pendingPacketDao().getPendingPacketsOnce()

    suspend fun markPacketBridgedToCloud(packetId: String, gatewayMeshId: String) {
        db.messageDao().updateMessageStatus(
            messageId = packetId,
            status = "SENT",
            hopCount = 1,
            routeTrace = "$gatewayMeshId -> Cloud Server Bridge",
        )
        db.pendingPacketDao().deletePacket(packetId)
    }

    suspend fun importCloudContactIfMissing(
        meshId: String,
        displayName: String,
        publicKeyBase64: String,
        verified: Boolean,
        blocked: Boolean,
        username: String = "",
        villageArea: String = "",
    ) {
        val existing = db.contactDao().getContactById(meshId)
        if (existing == null) {
            val fp = if (publicKeyBase64.isNotBlank()) {
                MeshIdentityCrypto.fingerprintFromPublicKey(publicKeyBase64)
            } else {
                "KEY-EXCHANGE-PENDING"
            }
            db.contactDao().upsertContact(
                ContactEntity(
                    meshId = meshId,
                    displayName = displayName.ifBlank { meshId },
                    username = username,
                    villageArea = villageArea,
                    publicKeyBase64 = publicKeyBase64,
                    publicKeyFingerprint = fp,
                    isVerified = verified,
                    isBlocked = blocked,
                    lastReachableMode = "CLOUD_SYNC",
                ),
            )
        }
    }

    suspend fun retryMessage(messageId: String, sendDirectly: (MeshPacket) -> Boolean): Boolean {
        val msg = db.messageDao().getMessageById(messageId) ?: return false
        val profile = ensureLocalIdentity()
        val mac = MeshIdentityCrypto.computePacketMac(msg.messageId, msg.senderMeshId, msg.receiverMeshId, msg.encryptedCiphertext)
        val packet = MeshPacket(
            messageId = msg.messageId,
            senderId = msg.senderMeshId,
            receiverId = msg.receiverMeshId,
            messageType = MeshPacketType.TEXT,
            encryptedPayload = msg.encryptedCiphertext,
            ttl = msg.ttl,
            hopCount = 0,
            visitedNodes = listOf(profile.meshId),
            macTag = mac,
        )
        val sent = sendDirectly(packet)
        if (sent) {
            db.messageDao().updateMessageStatus(
                messageId = msg.messageId,
                status = "SENT",
                hopCount = 0,
                routeTrace = "${profile.meshId} -> Retried Direct",
            )
            db.pendingPacketDao().deletePacket(msg.messageId)
        } else {
            db.pendingPacketDao().incrementRetry(msg.messageId)
        }
        return sent
    }

    suspend fun handleIncomingWirePacket(
        sourceEndpointId: String,
        packet: MeshPacket,
        connectedPeerCount: Int,
        forwardCallback: (MeshPacket) -> Boolean,
    ): IncomingWireEvent {
        val profile = ensureLocalIdentity()

        // Direct 1-hop HELLO handshake (not forwarded)
        if (packet.messageType == MeshPacketType.HELLO) {
            val hello = PeerHelloPayload.decode(packet.encryptedPayload) ?: return IncomingWireEvent.None
            if (hello.meshId.equals(profile.meshId, ignoreCase = true)) return IncomingWireEvent.None

            val fp = MeshIdentityCrypto.fingerprintFromPublicKey(hello.publicKeyBase64)
            val existing = db.contactDao().getContactById(hello.meshId)
            db.contactDao().upsertContact(
                ContactEntity(
                    meshId = hello.meshId,
                    displayName = existing?.displayName?.takeIf { it != hello.meshId } ?: hello.displayName,
                    username = hello.username.ifBlank { existing?.username.orEmpty() },
                    villageArea = hello.villageArea.ifBlank { existing?.villageArea.orEmpty() },
                    publicKeyBase64 = hello.publicKeyBase64,
                    publicKeyFingerprint = fp,
                    isVerified = existing?.isVerified ?: true,
                    isBlocked = existing?.isBlocked ?: false,
                    lastReachableMode = "DIRECT",
                    lastSeenAt = System.currentTimeMillis(),
                ),
            )
            db.meshNodeDao().upsertNode(
                MeshNodeEntity(
                    endpointId = sourceEndpointId,
                    meshId = hello.meshId,
                    deviceName = hello.displayName,
                    transportType = "DIRECT_SOCKET",
                    hopDistance = 1,
                    isConnected = true,
                    isRelayCapable = hello.relayEnabled,
                    isGatewayCapable = hello.gatewayEnabled,
                    lastSeenAt = System.currentTimeMillis(),
                ),
            )
            return IncomingWireEvent.PeerHandshake(sourceEndpointId, hello)
        }

        // Check local blocklist before delivering
        val senderContact = db.contactDao().getContactById(packet.senderId)
        if (senderContact?.isBlocked == true && packet.receiverId.equals(profile.meshId, ignoreCase = true)) {
            return IncomingWireEvent.None
        }

        when (
            val decision = router.routeIncomingPacket(
                packet = packet,
                localMeshId = profile.meshId,
                sourceEndpointId = sourceEndpointId,
                relayEnabled = profile.isRelayEnabled,
                connectedPeerCount = connectedPeerCount,
            )
        ) {
            is RoutingDecision.DeliverLocal -> {
                when (packet.messageType) {
                    MeshPacketType.ACK -> {
                        val ackedId = packet.encryptedPayload.removePrefix("ACK:")
                        db.messageDao().updateMessageStatus(
                            messageId = ackedId,
                            status = "DELIVERED",
                            hopCount = packet.hopCount,
                            routeTrace = packet.visitedNodes.joinToString(" -> "),
                        )
                        db.pendingPacketDao().deletePacket(ackedId)
                    }

                    MeshPacketType.TEXT, MeshPacketType.LOCATION -> {
                        val key = MeshIdentityCrypto.derivePairwiseKey(
                            localMeshId = profile.meshId,
                            remoteMeshId = packet.senderId,
                            peerPublicKeyBase64 = senderContact?.publicKeyBase64,
                        )
                        val decrypted = MeshIdentityCrypto.decryptAesGcm(packet.encryptedPayload, key)
                            ?: "[Encrypted payload — exchange QR/HELLO key to decrypt]"

                        if (senderContact == null) {
                            db.contactDao().upsertContact(
                                ContactEntity(
                                    meshId = packet.senderId,
                                    displayName = packet.senderId,
                                    lastReachableMode = "MESH",
                                    lastSeenAt = System.currentTimeMillis(),
                                ),
                            )
                        } else {
                            db.contactDao().updateReachability(
                                meshId = packet.senderId,
                                mode = if (packet.hopCount == 0) "DIRECT" else "MESH (${packet.hopCount}h)",
                                timestamp = System.currentTimeMillis(),
                            )
                        }

                        db.messageDao().insertMessage(
                            MessageEntity(
                                messageId = packet.messageId,
                                peerMeshId = packet.senderId,
                                senderMeshId = packet.senderId,
                                receiverMeshId = profile.meshId,
                                body = decrypted,
                                encryptedCiphertext = packet.encryptedPayload,
                                timestamp = packet.timestamp,
                                status = "DELIVERED",
                                hopCount = packet.hopCount,
                                ttl = packet.ttl,
                                routeTrace = (packet.visitedNodes + profile.meshId).joinToString(" -> "),
                                isIncoming = true,
                            ),
                        )
                        forwardCallback(decision.ackPacket)
                    }

                    MeshPacketType.VOICE_SIGNAL -> {
                        val sig = VoiceSignalPayload.decode(packet.encryptedPayload) ?: return IncomingWireEvent.None
                        return IncomingWireEvent.VoiceSignal(
                            fromMeshId = packet.senderId,
                            fromHost = sourceEndpointId,
                            signal = sig,
                        )
                    }

                    MeshPacketType.GATEWAY_SYNC -> {
                        if (profile.isGatewayEnabled) {
                            val packetKb = ((packet.encryptedPayload.length + 128) / 1024L).coerceAtLeast(1L)
                            db.userProfileDao().updateProfile(
                                profile.copy(gatewayUsedKb = profile.gatewayUsedKb + packetKb),
                            )
                            db.walletDao().insertTransaction(
                                WalletTransactionEntity(
                                    txId = "gw-${packet.messageId.take(10)}",
                                    type = "GATEWAY_REWARD",
                                    amount = 0.50,
                                    description = "Gateway packet queued for cloud bridge — awaiting server verify",
                                    status = "PENDING_SERVER_VERIFY",
                                ),
                            )
                            return IncomingWireEvent.GatewayBridgeCandidate(packet)
                        }
                    }

                    else -> Unit
                }
            }

            is RoutingDecision.ForwardToPeers -> {
                val sent = forwardCallback(decision.forwardedPacket)
                if (sent) {
                    db.walletDao().insertTransaction(
                        WalletTransactionEntity(
                            txId = "relay-${packet.messageId.take(10)}",
                            type = "RELAY_REWARD",
                            amount = 0.25,
                            description = "Relayed encrypted packet (${packet.hopCount + 1} hop) — awaiting server proof",
                            status = "PENDING_SERVER_VERIFY",
                        ),
                    )
                } else {
                    enqueuePending(decision.forwardedPacket)
                }
            }

            is RoutingDecision.QueueStoreAndForward -> {
                enqueuePending(decision.queuedPacket)
            }

            is RoutingDecision.Dropped -> Unit
        }
        return IncomingWireEvent.None
    }

    private suspend fun enqueuePending(packet: MeshPacket) {
        db.pendingPacketDao().enqueuePacket(
            PendingPacketEntity(
                packetId = packet.messageId,
                originMeshId = packet.senderId,
                destinationMeshId = packet.receiverId,
                messageType = packet.messageType.name,
                encryptedPayload = packet.encryptedPayload,
                ttl = packet.ttl,
                hopCount = packet.hopCount,
                priority = packet.priority,
                visitedNodes = packet.visitedNodes.joinToString(","),
            ),
        )
    }

    suspend fun flushPendingQueue(sendDirectly: (MeshPacket) -> Boolean): Int {
        val pending = db.pendingPacketDao().getPendingPacketsOnce()
        var flushed = 0
        for (item in pending) {
            val mac = MeshIdentityCrypto.computePacketMac(
                item.packetId,
                item.originMeshId,
                item.destinationMeshId,
                item.encryptedPayload,
            )
            val packet = MeshPacket(
                messageId = item.packetId,
                senderId = item.originMeshId,
                receiverId = item.destinationMeshId,
                messageType = runCatching { MeshPacketType.valueOf(item.messageType) }.getOrDefault(MeshPacketType.TEXT),
                encryptedPayload = item.encryptedPayload,
                ttl = item.ttl,
                hopCount = item.hopCount,
                priority = item.priority,
                visitedNodes = if (item.visitedNodes.isBlank()) emptyList() else item.visitedNodes.split(","),
                macTag = mac,
            )
            if (sendDirectly(packet)) {
                db.pendingPacketDao().deletePacket(item.packetId)
                db.messageDao().updateMessageStatus(
                    messageId = item.packetId,
                    status = "SENT",
                    hopCount = item.hopCount,
                    routeTrace = "Flushed over Direct Link",
                )
                flushed++
            } else {
                db.pendingPacketDao().incrementRetry(item.packetId)
            }
        }
        return flushed
    }

    suspend fun removePendingPacket(packetId: String) {
        db.pendingPacketDao().deletePacket(packetId)
    }

    suspend fun recordCall(call: CallHistoryEntity) {
        db.callHistoryDao().insertCall(call)
    }

    suspend fun runProtocolLoopbackSelfTest(): LoopbackDiagnosticResult {
        val profile = ensureLocalIdentity()
        val testPeer = "MESH-DIAG01"
        val key = MeshIdentityCrypto.derivePairwiseKey(profile.meshId, testPeer)
        val probeText = "MESH_LOOPBACK_PROBE_${System.currentTimeMillis()}"
        val cipherText = MeshIdentityCrypto.encryptAesGcm(probeText, key)
        val decrypted = MeshIdentityCrypto.decryptAesGcm(cipherText, key)
        val encOk = decrypted == probeText

        val packetId = "diag-${UUID.randomUUID().toString().take(8)}"
        val mac = MeshIdentityCrypto.computePacketMac(packetId, profile.meshId, testPeer, cipherText)
        val packet = MeshPacket(
            messageId = packetId,
            senderId = profile.meshId,
            receiverId = testPeer,
            messageType = MeshPacketType.TEXT,
            encryptedPayload = cipherText,
            ttl = profile.maxHopTtl,
            hopCount = 0,
            visitedNodes = listOf("MESH-ORIGIN"),
            macTag = mac,
        )

        val firstDecision = router.routeIncomingPacket(
            packet = packet,
            localMeshId = profile.meshId,
            sourceEndpointId = "local-loopback",
            relayEnabled = true,
            connectedPeerCount = 1,
        )
        val ttlAfter = when (firstDecision) {
            is RoutingDecision.ForwardToPeers -> firstDecision.forwardedPacket.ttl
            else -> packet.ttl
        }

        val duplicateDecision = router.routeIncomingPacket(
            packet = packet,
            localMeshId = profile.meshId,
            sourceEndpointId = "local-loopback",
            relayEnabled = true,
            connectedPeerCount = 1,
        )
        val dupRejected = duplicateDecision is RoutingDecision.Dropped

        return LoopbackDiagnosticResult(
            packetId = packetId,
            encryptionVerified = encOk,
            ttlBefore = packet.ttl,
            ttlAfterRelay = ttlAfter,
            duplicateRejected = dupRejected,
            summary = "AES-256-GCM: ${if (encOk) "PASS" else "FAIL"} • TTL ${packet.ttl}→$ttlAfter • Dup Reject: ${if (dupRejected) "PASS" else "FAIL"}",
        )
    }

    companion object {
        fun normalizeMeshId(raw: String): String {
            val cleaned = raw.trim().uppercase().replace(" ", "")
            return if (cleaned.startsWith("MESH-")) cleaned else "MESH-$cleaned"
        }
    }
}
