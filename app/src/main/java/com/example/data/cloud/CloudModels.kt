package com.example.data.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudUserNodeProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val meshId: String = "",
    val displayName: String = "",
    val publicKeyBase64: String = "",
    val nodeRole: String = "OFFLINE",
    val relayEnabled: Boolean = true,
    val gatewayEnabled: Boolean = false,
    val gatewayDailyLimitMb: Long = 100L,
    val verifiedTokenBalance: Double = 0.0,
    val deviceLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudContactRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val meshId: String = "",
    val displayName: String = "",
    val publicKeyBase64: String = "",
    val verified: Boolean = false,
    val blocked: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudRelayPacketRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val senderMeshId: String = "",
    val receiverMeshId: String = "",
    val packetType: String = "TEXT",
    val encryptedPayload: String = "",
    val hopCount: Long = 0L,
    val ttl: Long = 5L,
    val gatewayMeshId: String = "",
    val status: String = "QUEUED_CLOUD",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudRelayClaimRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val meshId: String = "",
    val claimType: String = "RELAY_REWARD",
    val packetId: String = "",
    val hopCount: Long = 0L,
    val bytesRelayed: Long = 0L,
    val requestedAmount: Double = 0.25,
    val status: String = "PENDING_SERVER_VERIFY",
    val description: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudDirectoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val displayNameLower: String = "",
    val villageArea: String = "",
    val meshId: String = "",
    val publicKeyBase64: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

