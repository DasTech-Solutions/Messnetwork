package com.example

import com.example.mesh.MeshPacket
import com.example.mesh.MeshPacketType
import com.example.mesh.MeshRouter
import com.example.mesh.PeerHelloPayload
import com.example.mesh.RoutingDecision
import com.example.mesh.VoiceSignalPayload
import com.example.security.MeshIdentityCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import android.util.Base64

class MeshProtocolUnitTest {

    @Test
    fun packetSerializationRoundTripPreservesRoutingHeaders() {
        val original = MeshPacket(
            messageId = "pkt-123456",
            senderId = "MESH-111111",
            receiverId = "MESH-222222",
            messageType = MeshPacketType.TEXT,
            encryptedPayload = "ZW5jcnlwdGVk",
            timestamp = 1764680000000L,
            ttl = 4,
            hopCount = 1,
            priority = 2,
            visitedNodes = listOf("MESH-111111", "MESH-RELAYB"),
            macTag = "a1b2c3d4",
        )
        val wire = original.serialize()
        val decoded = MeshPacket.deserialize(wire)
        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun routerForwardsDecrementsTtlAndRejectsDuplicates() {
        val router = MeshRouter()
        val mac = MeshIdentityCrypto.computePacketMac("pkt-relay-1", "MESH-AAAAAA", "MESH-CCCCCC", "opaque_cipher")
        val packet = MeshPacket(
            messageId = "pkt-relay-1",
            senderId = "MESH-AAAAAA",
            receiverId = "MESH-CCCCCC",
            messageType = MeshPacketType.TEXT,
            encryptedPayload = "opaque_cipher",
            ttl = 5,
            hopCount = 0,
            visitedNodes = listOf("MESH-AAAAAA"),
            macTag = mac,
        )

        val first = router.routeIncomingPacket(
            packet = packet,
            localMeshId = "MESH-BBBBBB",
            sourceEndpointId = "ep-a",
            relayEnabled = true,
            connectedPeerCount = 1,
        )
        assertTrue(first is RoutingDecision.ForwardToPeers)
        val forwarded = (first as RoutingDecision.ForwardToPeers).forwardedPacket
        assertEquals(4, forwarded.ttl)
        assertEquals(1, forwarded.hopCount)
        assertTrue(forwarded.visitedNodes.contains("MESH-BBBBBB"))

        // Second arrival of identical packet ID must be dropped
        val second = router.routeIncomingPacket(
            packet = packet,
            localMeshId = "MESH-BBBBBB",
            sourceEndpointId = "ep-a",
            relayEnabled = true,
            connectedPeerCount = 1,
        )
        assertTrue(second is RoutingDecision.Dropped)
        assertEquals(1, router.stats.duplicatesRejected)
    }

    @Test
    fun routerRejectsRoutingLoopAndExpiredTtl() {
        val router = MeshRouter()
        val loopMac = MeshIdentityCrypto.computePacketMac("pkt-loop", "MESH-AAAAAA", "MESH-CCCCCC", "cipher")
        val loopPacket = MeshPacket(
            messageId = "pkt-loop",
            senderId = "MESH-AAAAAA",
            receiverId = "MESH-CCCCCC",
            messageType = MeshPacketType.TEXT,
            encryptedPayload = "cipher",
            ttl = 4,
            visitedNodes = listOf("MESH-AAAAAA", "MESH-BBBBBB"),
            macTag = loopMac,
        )
        val loopDecision = router.routeIncomingPacket(
            packet = loopPacket,
            localMeshId = "MESH-BBBBBB",
            sourceEndpointId = "ep-1",
            relayEnabled = true,
            connectedPeerCount = 1,
        )
        assertTrue(loopDecision is RoutingDecision.Dropped)

        val ttlMac = MeshIdentityCrypto.computePacketMac("pkt-ttl1", "MESH-AAAAAA", "MESH-CCCCCC", "cipher")
        val ttlPacket = MeshPacket(
            messageId = "pkt-ttl1",
            senderId = "MESH-AAAAAA",
            receiverId = "MESH-CCCCCC",
            messageType = MeshPacketType.TEXT,
            encryptedPayload = "cipher",
            ttl = 1,
            visitedNodes = listOf("MESH-AAAAAA"),
            macTag = ttlMac,
        )
        val ttlDecision = router.routeIncomingPacket(
            packet = ttlPacket,
            localMeshId = "MESH-BBBBBB",
            sourceEndpointId = "ep-1",
            relayEnabled = true,
            connectedPeerCount = 1,
        )
        assertTrue(ttlDecision is RoutingDecision.Dropped)
        assertEquals(1, router.stats.ttlExpiredDropped)
    }

    @Test
    fun routerDeliversLocallyWithAckAndHonorsRelayOptOut() {
        val router = MeshRouter()
        val mac1 = MeshIdentityCrypto.computePacketMac("pkt-local-1", "MESH-AAAAAA", "MESH-TARGET", "payload")
        val localPacket = MeshPacket(
            messageId = "pkt-local-1",
            senderId = "MESH-AAAAAA",
            receiverId = "MESH-TARGET",
            messageType = MeshPacketType.TEXT,
            encryptedPayload = "payload",
            ttl = 3,
            macTag = mac1,
        )

        val delivered = router.routeIncomingPacket(
            packet = localPacket,
            localMeshId = "MESH-TARGET",
            sourceEndpointId = "ep-1",
            relayEnabled = false,
            connectedPeerCount = 1,
        )
        assertTrue(delivered is RoutingDecision.DeliverLocal)
        val ack = (delivered as RoutingDecision.DeliverLocal).ackPacket
        assertEquals(MeshPacketType.ACK, ack.messageType)
        assertEquals("MESH-AAAAAA", ack.receiverId)

        val mac2 = MeshIdentityCrypto.computePacketMac("pkt-optout", "MESH-AAAAAA", "MESH-OTHER1", "payload")
        val thirdPartyPacket = MeshPacket(
            messageId = "pkt-optout",
            senderId = "MESH-AAAAAA",
            receiverId = "MESH-OTHER1",
            messageType = MeshPacketType.TEXT,
            encryptedPayload = "payload",
            ttl = 3,
            macTag = mac2,
        )
        val dropped = router.routeIncomingPacket(
            packet = thirdPartyPacket,
            localMeshId = "MESH-TARGET",
            sourceEndpointId = "ep-1",
            relayEnabled = false,
            connectedPeerCount = 2,
        )
        assertTrue(dropped is RoutingDecision.Dropped)
        assertNotEquals(0, router.stats.packetsProcessed)
    }

    @Test
    fun ecdhSharedKeyAgreementMatchesAcrossBothPeers() {
        val kpg = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }
        val alice = kpg.generateKeyPair()
        val bob = kpg.generateKeyPair()

        val alicePubB64 = java.util.Base64.getEncoder().encodeToString(alice.public.encoded)
        val bobPubB64 = java.util.Base64.getEncoder().encodeToString(bob.public.encoded)

        val aliceKey = MeshIdentityCrypto.derivePairwiseKey(
            localMeshId = "MESH-ALICE1",
            remoteMeshId = "MESH-BOB222",
            peerPublicKeyBase64 = bobPubB64,
            localPrivateKey = alice.private,
        )
        val bobKey = MeshIdentityCrypto.derivePairwiseKey(
            localMeshId = "MESH-BOB222",
            remoteMeshId = "MESH-ALICE1",
            peerPublicKeyBase64 = alicePubB64,
            localPrivateKey = bob.private,
        )

        assertTrue(aliceKey.encoded.contentEquals(bobKey.encoded))
    }

    @Test
    fun hybridNodeRoleResolvesGatewayRelayAndOfflineProperly() {
        assertEquals(
            com.example.mesh.HybridNodeRole.GATEWAY,
            com.example.mesh.HybridNodeRole.resolve(hasInternet = true, gatewayEnabled = true, relayEnabled = true),
        )
        assertEquals(
            com.example.mesh.HybridNodeRole.RELAY,
            com.example.mesh.HybridNodeRole.resolve(hasInternet = false, gatewayEnabled = true, relayEnabled = true),
        )
        assertEquals(
            com.example.mesh.HybridNodeRole.RELAY,
            com.example.mesh.HybridNodeRole.resolve(hasInternet = true, gatewayEnabled = false, relayEnabled = true),
        )
        assertEquals(
            com.example.mesh.HybridNodeRole.OFFLINE,
            com.example.mesh.HybridNodeRole.resolve(hasInternet = false, gatewayEnabled = false, relayEnabled = false),
        )
    }

    @Test
    fun locationSharePayloadEncodesParsesAndRespectsCoarseRounding() {
        val coarseLat = com.example.mesh.LocationPrivacyHelper.roundTo(22.572646, 2)
        val coarseLng = com.example.mesh.LocationPrivacyHelper.roundTo(88.363895, 2)
        assertEquals(22.57, coarseLat, 0.0001)
        assertEquals(88.36, coarseLng, 0.0001)

        val payload = com.example.mesh.LocationSharePayload(
            precision = "COARSE",
            latitude = coarseLat,
            longitude = coarseLng,
            label = "Village North Gate",
            capturedAt = 1764681234000L,
        )
        val encoded = payload.encodeBody()
        val parsed = com.example.mesh.LocationSharePayload.tryParseBody(encoded)
        assertNotNull(parsed)
        assertEquals("COARSE", parsed?.precision)
        assertEquals(22.57, parsed?.latitude ?: 0.0, 0.0001)
        assertEquals(88.36, parsed?.longitude ?: 0.0, 0.0001)
        assertEquals("Village North Gate", parsed?.label)
    }
}

