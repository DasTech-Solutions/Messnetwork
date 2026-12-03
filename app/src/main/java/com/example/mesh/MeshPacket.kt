package com.example.mesh

import android.util.Base64
import java.util.Locale
import java.util.UUID

/**
 * Three-tier Hybrid Mesh Network node role:
 * - GATEWAY (Green): Has Internet uplink + Gateway Mode enabled -> bridges offline mesh to Cloud Server.
 * - RELAY (Amber): No Internet (or Gateway off) + Relay Mode enabled -> forwards multi-hop packets.
 * - OFFLINE (Blue): Edge node entering the network through nearby Relay/Gateway hops.
 */
enum class HybridNodeRole(
    val title: String,
    val shortBadge: String,
    val summary: String,
) {
    GATEWAY(
        title = "Gateway User",
        shortBadge = "GATEWAY",
        summary = "Internet uplink active — bridges encrypted mesh traffic to Cloud Server",
    ),
    RELAY(
        title = "Relay User",
        shortBadge = "RELAY",
        summary = "Offline intermediate node — forwards encrypted multi-hop packets",
    ),
    OFFLINE(
        title = "Offline User",
        shortBadge = "OFFLINE",
        summary = "No Internet — communicates via nearby Relay/Gateway hops & local queue",
    );

    companion object {
        fun resolve(hasInternet: Boolean, gatewayEnabled: Boolean, relayEnabled: Boolean): HybridNodeRole {
            return when {
                hasInternet && gatewayEnabled -> GATEWAY
                relayEnabled -> RELAY
                else -> OFFLINE
            }
        }
    }
}

enum class MeshPacketType {
    HELLO,
    TEXT,
    LOCATION,
    ACK,
    ROUTE_REQ,
    ROUTE_REP,
    GATEWAY_SYNC,
    VOICE_SIGNAL,
}

/**
 * Privacy-first encrypted location payload carried inside AES-256-GCM envelopes.
 * Relays and Gateway nodes never read coordinates.
 */
data class LocationSharePayload(
    val precision: String, // COARSE (~1.1km privacy grid) or EXACT (GPS pin)
    val latitude: Double,
    val longitude: Double,
    val label: String = "",
    val capturedAt: Long = System.currentTimeMillis(),
) {
    fun encodeBody(): String {
        val safeLabel = label.replace("|", " ").replace("\n", " ").trim().take(60)
        val latStr = String.format(Locale.US, "%.5f", latitude)
        val lngStr = String.format(Locale.US, "%.5f", longitude)
        return "$PREFIX|$precision|$latStr|$lngStr|$safeLabel|$capturedAt"
    }

    companion object {
        const val PREFIX = "MESH_LOC"

        fun tryParseBody(body: String): LocationSharePayload? {
            if (!body.startsWith("$PREFIX|")) return null
            val parts = body.split("|")
            if (parts.size < 5) return null
            val lat = parts[2].toDoubleOrNull() ?: return null
            val lng = parts[3].toDoubleOrNull() ?: return null
            return LocationSharePayload(
                precision = if (parts[1] == "EXACT") "EXACT" else "COARSE",
                latitude = lat,
                longitude = lng,
                label = parts.getOrNull(4).orEmpty(),
                capturedAt = parts.getOrNull(5)?.toLongOrNull() ?: System.currentTimeMillis(),
            )
        }
    }
}

data class PeerHelloPayload(
    val meshId: String,
    val displayName: String,
    val publicKeyBase64: String,
    val relayEnabled: Boolean,
    val gatewayEnabled: Boolean,
    val username: String = "",
    val villageArea: String = "",
) {
    fun encode(): String {
        val raw = listOf(
            meshId,
            displayName.replace("\n", " "),
            publicKeyBase64,
            relayEnabled.toString(),
            gatewayEnabled.toString(),
            username.replace("\n", " "),
            villageArea.replace("\n", " "),
        ).joinToString("\n")
        return Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    companion object {
        fun decode(encoded: String): PeerHelloPayload? {
            return try {
                val raw = String(Base64.decode(encoded, Base64.NO_WRAP), Charsets.UTF_8)
                val lines = raw.split("\n")
                if (lines.size < 5) return null
                PeerHelloPayload(
                    meshId = lines[0],
                    displayName = lines[1],
                    publicKeyBase64 = lines[2],
                    relayEnabled = lines[3].toBooleanStrictOrNull() ?: true,
                    gatewayEnabled = lines[4].toBooleanStrictOrNull() ?: false,
                    username = lines.getOrNull(5).orEmpty(),
                    villageArea = lines.getOrNull(6).orEmpty(),
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

data class VoiceSignalPayload(
    val action: String, // OFFER, ACCEPT, REJECT, HANGUP
    val callerName: String,
    val udpPort: Int = 8989,
) {
    fun encode(): String {
        val raw = "$action\n${callerName.replace("\n", " ")}\n$udpPort"
        return Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    companion object {
        fun decode(encoded: String): VoiceSignalPayload? {
            return try {
                val raw = String(Base64.decode(encoded, Base64.NO_WRAP), Charsets.UTF_8)
                val lines = raw.split("\n")
                if (lines.size < 3) return null
                VoiceSignalPayload(
                    action = lines[0],
                    callerName = lines[1],
                    udpPort = lines[2].toIntOrNull() ?: 8989,
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

/**
 * Wire-level Mesh Connect packet schema supporting store-and-forward multi-hop routing.
 * Intermediate relay nodes inspect routing headers (TTL, hopCount, destination, visitedNodes)
 * but NEVER possess the keys to decrypt encryptedPayload.
 */
data class MeshPacket(
    val messageId: String = UUID.randomUUID().toString(),
    val senderId: String,
    val receiverId: String,
    val messageType: MeshPacketType,
    val encryptedPayload: String,
    val timestamp: Long = System.currentTimeMillis(),
    val ttl: Int = 5,
    val hopCount: Int = 0,
    val priority: Int = 1,
    val visitedNodes: List<String> = emptyList(),
    val macTag: String = "",
) {
    fun serialize(): String {
        val visited = visitedNodes.joinToString(",")
        return listOf(
            messageId,
            senderId,
            receiverId,
            messageType.name,
            encryptedPayload.replace("|", "_"),
            timestamp.toString(),
            ttl.toString(),
            hopCount.toString(),
            priority.toString(),
            visited,
            macTag,
        ).joinToString("|")
    }

    companion object {
        fun deserialize(raw: String): MeshPacket? {
            val parts = raw.split("|")
            if (parts.size < 11) return null
            val type = runCatching { MeshPacketType.valueOf(parts[3]) }.getOrNull() ?: return null
            return MeshPacket(
                messageId = parts[0],
                senderId = parts[1],
                receiverId = parts[2],
                messageType = type,
                encryptedPayload = parts[4],
                timestamp = parts[5].toLongOrNull() ?: return null,
                ttl = parts[6].toIntOrNull() ?: return null,
                hopCount = parts[7].toIntOrNull() ?: return null,
                priority = parts[8].toIntOrNull() ?: 1,
                visitedNodes = if (parts[9].isBlank()) emptyList() else parts[9].split(","),
                macTag = parts[10],
            )
        }
    }
}
