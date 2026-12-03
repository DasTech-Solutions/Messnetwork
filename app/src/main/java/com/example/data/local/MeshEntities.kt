package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1,
    val meshId: String,
    val displayName: String,
    val username: String = "",
    val villageArea: String = "",
    val publicKeyBase64: String,
    val publicKeyFingerprint: String,
    val hardwareBackedKey: Boolean,
    val deviceLabel: String,
    val photoUri: String? = null,
    val isRelayEnabled: Boolean = true,
    val isGatewayEnabled: Boolean = true,
    val gatewayDailyLimitMb: Int = 100,
    val gatewayUsedKb: Long = 0L,
    val maxHopTtl: Int = 5,
    val useDarkTheme: Boolean = true,
    val hasCompletedOnboarding: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "contacts")
data class ContactEntity(
    @PrimaryKey val meshId: String,
    val displayName: String,
    val username: String = "",
    val villageArea: String = "",
    val publicKeyBase64: String = "",
    val publicKeyFingerprint: String = "KEY-EXCHANGE-PENDING",
    val isVerified: Boolean = false,
    val isBlocked: Boolean = false,
    val lastReachableMode: String = "OFFLINE",
    val lastSeenAt: Long = 0L,
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey val messageId: String,
    val peerMeshId: String,
    val senderMeshId: String,
    val receiverMeshId: String,
    val body: String,
    val encryptedCiphertext: String,
    val timestamp: Long = System.currentTimeMillis(),
    val status: String = "QUEUED", // QUEUED, SENDING, SENT, DELIVERED, FAILED
    val hopCount: Int = 0,
    val ttl: Int = 5,
    val routeTrace: String = "",
    val isIncoming: Boolean = false,
)

@Entity(tableName = "mesh_nodes")
data class MeshNodeEntity(
    @PrimaryKey val endpointId: String,
    val meshId: String,
    val deviceName: String,
    val transportType: String, // WIFI_DIRECT, LOCAL_NSD, BLE
    val signalRssi: Int = -65,
    val hopDistance: Int = 1,
    val isConnected: Boolean = false,
    val isRelayCapable: Boolean = true,
    val isGatewayCapable: Boolean = false,
    val lastSeenAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "pending_packets")
data class PendingPacketEntity(
    @PrimaryKey val packetId: String,
    val originMeshId: String,
    val destinationMeshId: String,
    val messageType: String,
    val encryptedPayload: String,
    val ttl: Int,
    val hopCount: Int,
    val priority: Int = 1,
    val visitedNodes: String = "",
    val retryCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "call_history")
data class CallHistoryEntity(
    @PrimaryKey val callId: String,
    val peerMeshId: String,
    val peerName: String,
    val callMode: String, // OFFLINE_DIRECT, ONLINE_WEBRTC
    val direction: String, // OUTGOING, INCOMING, MISSED
    val durationSeconds: Int = 0,
    val qualityNote: String = "Direct Local Audio",
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "wallet_transactions")
data class WalletTransactionEntity(
    @PrimaryKey val txId: String,
    val type: String, // RELAY_REWARD, GATEWAY_REWARD, CALL_CHARGE
    val amount: Double,
    val description: String,
    val status: String = "PENDING_SERVER_VERIFY", // Never client-authoritative
    val timestamp: Long = System.currentTimeMillis(),
)
