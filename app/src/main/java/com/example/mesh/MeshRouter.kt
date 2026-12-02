package com.example.mesh

import com.example.security.MeshIdentityCrypto
import java.util.concurrent.ConcurrentHashMap

data class RouteEntry(
    val destinationMeshId: String,
    val nextHopEndpointId: String,
    val hopCount: Int,
    val expiresAtMs: Long,
)

sealed class RoutingDecision {
    data class DeliverLocal(val packet: MeshPacket, val ackPacket: MeshPacket) : RoutingDecision()
    data class ForwardToPeers(val forwardedPacket: MeshPacket, val preferredNextHop: String?) : RoutingDecision()
    data class QueueStoreAndForward(val queuedPacket: MeshPacket, val reason: String) : RoutingDecision()
    data class Dropped(val packetId: String, val reason: String) : RoutingDecision()
}

data class RouterStats(
    val packetsProcessed: Int = 0,
    val packetsDeliveredLocally: Int = 0,
    val packetsRelayed: Int = 0,
    val duplicatesRejected: Int = 0,
    val ttlExpiredDropped: Int = 0,
    val activeRoutes: Int = 0,
)

/**
 * Application-layer Multi-Hop Mesh Routing Engine:
 * - DuplicatePacketCache prevents flooding and replay storms
 * - Visited-node loop check prevents routing loops
 * - TTL decrement & hopCount increment enforce bounded multi-hop radius
 * - Route table caches learned paths with expiry
 * - Relays NEVER decrypt message payloads
 */
class MeshRouter(
    private val routeExpiryMs: Long = 5 * 60 * 1000L,
    private val duplicateCacheMaxSize: Int = 1000,
) {
    private val seenPacketIds = LinkedHashMap<String, Long>(256, 0.75f, true)
    private val routeTable = ConcurrentHashMap<String, RouteEntry>()

    @Volatile
    var stats: RouterStats = RouterStats()
        private set

    @Synchronized
    fun isDuplicate(packetId: String): Boolean = seenPacketIds.containsKey(packetId)

    @Synchronized
    private fun markSeen(packetId: String) {
        if (seenPacketIds.size >= duplicateCacheMaxSize) {
            val eldestKey = seenPacketIds.keys.firstOrNull()
            if (eldestKey != null) seenPacketIds.remove(eldestKey)
        }
        seenPacketIds[packetId] = System.currentTimeMillis()
    }

    fun learnRoute(destinationMeshId: String, nextHopEndpointId: String, hopCount: Int) {
        val now = System.currentTimeMillis()
        val existing = routeTable[destinationMeshId]
        if (existing == null || existing.expiresAtMs < now || hopCount <= existing.hopCount) {
            routeTable[destinationMeshId] = RouteEntry(
                destinationMeshId = destinationMeshId,
                nextHopEndpointId = nextHopEndpointId,
                hopCount = hopCount,
                expiresAtMs = now + routeExpiryMs,
            )
            refreshRouteCount()
        }
    }

    fun getActiveRoutes(): List<RouteEntry> {
        val now = System.currentTimeMillis()
        routeTable.entries.removeIf { it.value.expiresAtMs < now }
        refreshRouteCount()
        return routeTable.values.sortedBy { it.hopCount }
    }

    fun routeIncomingPacket(
        packet: MeshPacket,
        localMeshId: String,
        sourceEndpointId: String?,
        relayEnabled: Boolean,
        connectedPeerCount: Int,
    ): RoutingDecision {
        stats = stats.copy(packetsProcessed = stats.packetsProcessed + 1)

        // 1. Validate integrity tag if provided
        if (packet.macTag.isNotBlank()) {
            val expected = MeshIdentityCrypto.computePacketMac(
                packet.messageId,
                packet.senderId,
                packet.receiverId,
                packet.encryptedPayload,
            )
            if (expected != packet.macTag) {
                return RoutingDecision.Dropped(packet.messageId, "Packet MAC validation failed")
            }
        }

        // 2. Duplicate / replay protection
        if (isDuplicate(packet.messageId)) {
            stats = stats.copy(duplicatesRejected = stats.duplicatesRejected + 1)
            return RoutingDecision.Dropped(packet.messageId, "Duplicate packet rejected")
        }
        markSeen(packet.messageId)

        // 3. Learn reverse path back to sender
        if (!sourceEndpointId.isNullOrBlank() && packet.senderId != localMeshId) {
            learnRoute(packet.senderId, sourceEndpointId, packet.hopCount + 1)
        }

        // 4. Local delivery if this device is the destination
        if (packet.receiverId.equals(localMeshId, ignoreCase = true)) {
            stats = stats.copy(packetsDeliveredLocally = stats.packetsDeliveredLocally + 1)
            val ackPayload = "ACK:${packet.messageId}"
            val ackId = "ack-${packet.messageId.take(12)}"
            val ack = MeshPacket(
                messageId = ackId,
                senderId = localMeshId,
                receiverId = packet.senderId,
                messageType = MeshPacketType.ACK,
                encryptedPayload = ackPayload,
                ttl = 5,
                hopCount = 0,
                visitedNodes = listOf(localMeshId),
                macTag = MeshIdentityCrypto.computePacketMac(ackId, localMeshId, packet.senderId, ackPayload),
            )
            return RoutingDecision.DeliverLocal(packet = packet, ackPacket = ack)
        }

        // 5. Loop detection
        if (packet.visitedNodes.any { it.equals(localMeshId, ignoreCase = true) }) {
            return RoutingDecision.Dropped(packet.messageId, "Routing loop detected")
        }

        // 6. TTL enforcement
        if (packet.ttl <= 1) {
            stats = stats.copy(ttlExpiredDropped = stats.ttlExpiredDropped + 1)
            return RoutingDecision.Dropped(packet.messageId, "TTL exhausted")
        }

        // 7. Explicit relay consent check
        if (!relayEnabled) {
            return RoutingDecision.Dropped(packet.messageId, "Relay mode disabled by user")
        }

        val nextPacket = packet.copy(
            ttl = packet.ttl - 1,
            hopCount = packet.hopCount + 1,
            visitedNodes = packet.visitedNodes + localMeshId,
        )

        // 8. Store-and-forward if no active peer links exist right now
        if (connectedPeerCount == 0) {
            return RoutingDecision.QueueStoreAndForward(
                queuedPacket = nextPacket,
                reason = "No active peer links — stored in persistent queue for opportunistic relay",
            )
        }

        stats = stats.copy(packetsRelayed = stats.packetsRelayed + 1)
        val preferred = getActiveRoutes()
            .firstOrNull { it.destinationMeshId.equals(packet.receiverId, ignoreCase = true) }
            ?.nextHopEndpointId
        return RoutingDecision.ForwardToPeers(
            forwardedPacket = nextPacket,
            preferredNextHop = preferred,
        )
    }

    private fun refreshRouteCount() {
        stats = stats.copy(activeRoutes = routeTable.size)
    }
}
