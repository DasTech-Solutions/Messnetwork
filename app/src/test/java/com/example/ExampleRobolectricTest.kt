package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.MeshDatabase
import com.example.data.repository.MeshRepository
import com.example.mesh.PeerHelloPayload
import com.example.mesh.VoiceSignalPayload
import com.example.security.MeshIdentityCrypto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Mesh Connect", appName)
    }

    @Test
    fun `hello voice payloads and identity token round-trip cleanly`() {
        val hello = PeerHelloPayload(
            meshId = "MESH-1A2B3C",
            displayName = "Relay Node | North",
            publicKeyBase64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE",
            relayEnabled = true,
            gatewayEnabled = false,
        )
        val decodedHello = PeerHelloPayload.decode(hello.encode())
        assertEquals(hello, decodedHello)

        val voiceSig = VoiceSignalPayload(action = "OFFER", callerName = "Arjun Das", udpPort = 8989)
        val decodedVoice = VoiceSignalPayload.decode(voiceSig.encode())
        assertEquals(voiceSig, decodedVoice)

        val token = MeshIdentityCrypto.buildShareIdentityToken("MESH-1A2B3C", "PUBKEY123", "Arjun Das")
        val parsed = MeshIdentityCrypto.parseShareIdentityToken(token)
        assertNotNull(parsed)
        assertEquals("MESH-1A2B3C", parsed?.meshId)
        assertEquals("PUBKEY123", parsed?.publicKeyBase64)
        assertEquals("Arjun Das", parsed?.displayName)
    }

    @Test
    fun `offline repository creates identity queues encrypted message and passes loopback test`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MeshDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = MeshRepository(db, context)

        val identity = repo.ensureLocalIdentity("Field Node 1")
        assertTrue(identity.meshId.startsWith("MESH-"))

        val contactResult = repo.addOrUpdateContact("MESH-9K32B1", "Relay Peer B")
        assertTrue(contactResult.isSuccess)

        val msg = repo.createOutgoingEncryptedMessage("MESH-9K32B1", "Emergency offline check") { false }
        assertEquals("QUEUED", msg.status)
        assertTrue(msg.encryptedCiphertext.isNotBlank())

        val diag = repo.runProtocolLoopbackSelfTest()
        assertTrue(diag.encryptionVerified)
        assertTrue(diag.duplicateRejected)
        assertEquals(diag.ttlBefore - 1, diag.ttlAfterRelay)

        db.close()
    }
}
