package com.example.data.cloud

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Cloud Gateway & Hybrid Mesh Server Repository backed by the provisioned named Firestore database.
 * Strictly enforces authenticated ownership, server timestamps, and crash-safe Result<T> mutations.
 */
class CloudMeshRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Cloud Server.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user cloud operation." }
        return uid
    }

    fun observeUserNodeProfile(userId: String): Flow<CloudUserNodeProfile?> {
        val path = "users/$userId"
        return db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(
                    CloudUserNodeProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            }
            .catch { error ->
                logIfStillSignedIn(error, OperationType.GET, path, userId)
                throw error
            }
    }

    fun observeCloudContacts(userId: String): Flow<List<CloudContactRecord>> {
        val path = "users/$userId/cloud_contacts"
        return db.collection("users").document(userId).collection("cloud_contacts")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudContactRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            }
            .catch { error ->
                logIfStillSignedIn(error, OperationType.LIST, path, userId)
                throw error
            }
    }

    fun observeCloudPackets(userId: String): Flow<List<CloudRelayPacketRecord>> {
        val path = "users/$userId/cloud_packets"
        return db.collection("users").document(userId).collection("cloud_packets")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudRelayPacketRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ).sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                logIfStillSignedIn(error, OperationType.LIST, path, userId)
                throw error
            }
    }

    fun observeRelayClaims(userId: String): Flow<List<CloudRelayClaimRecord>> {
        val path = "users/$userId/relay_claims"
        return db.collection("users").document(userId).collection("relay_claims")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudRelayClaimRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ).sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                logIfStillSignedIn(error, OperationType.LIST, path, userId)
                throw error
            }
    }

    suspend fun upsertUserNodeProfile(
        userId: String,
        meshId: String,
        displayName: String,
        publicKeyBase64: String,
        nodeRole: String,
        relayEnabled: Boolean,
        gatewayEnabled: Boolean,
        gatewayDailyLimitMb: Int,
        deviceLabel: String,
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val cleanRole = if (nodeRole in listOf("GATEWAY", "RELAY", "OFFLINE")) nodeRole else "OFFLINE"
            val safeName = displayName.trim().ifBlank { "Local Node" }.take(60)
            val safeMeshId = meshId.trim().take(32)
            val safeKey = publicKeyBase64.take(512)
            val safeLimit = gatewayDailyLimitMb.coerceIn(10, 1000)
            val safeDevice = deviceLabel.trim().take(120)

            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mapOf(
                    "meshId" to safeMeshId,
                    "displayName" to safeName,
                    "publicKeyBase64" to safeKey,
                    "nodeRole" to cleanRole,
                    "relayEnabled" to relayEnabled,
                    "gatewayEnabled" to gatewayEnabled,
                    "gatewayDailyLimitMb" to safeLimit,
                    "deviceLabel" to safeDevice,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.update(updates).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "meshId" to safeMeshId,
                    "displayName" to safeName,
                    "publicKeyBase64" to safeKey,
                    "nodeRole" to cleanRole,
                    "relayEnabled" to relayEnabled,
                    "gatewayEnabled" to gatewayEnabled,
                    "gatewayDailyLimitMb" to safeLimit,
                    "verifiedTokenBalance" to 0.0,
                    "deviceLabel" to safeDevice,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun syncContactToCloud(
        userId: String,
        meshId: String,
        displayName: String,
        publicKeyBase64: String,
        verified: Boolean,
        blocked: Boolean,
    ): Result<Unit> {
        val safeContactId = sanitizeDocId(meshId)
        val path = "users/$userId/cloud_contacts/$safeContactId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid)
                .collection("cloud_contacts").document(safeContactId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to displayName.trim().ifBlank { safeContactId }.take(60),
                        "publicKeyBase64" to publicKeyBase64.take(512),
                        "verified" to verified,
                        "blocked" to blocked,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "meshId" to safeContactId,
                        "displayName" to displayName.trim().ifBlank { safeContactId }.take(60),
                        "publicKeyBase64" to publicKeyBase64.take(512),
                        "verified" to verified,
                        "blocked" to blocked,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudContact(userId: String, meshId: String): Result<Unit> {
        val safeContactId = sanitizeDocId(meshId)
        val path = "users/$userId/cloud_contacts/$safeContactId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid)
                .collection("cloud_contacts").document(safeContactId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun bridgeEncryptedPacketToCloud(
        userId: String,
        packetId: String,
        senderMeshId: String,
        receiverMeshId: String,
        packetType: String,
        encryptedPayload: String,
        hopCount: Int,
        ttl: Int,
        gatewayMeshId: String,
    ): Result<Unit> {
        val safeId = sanitizeDocId(packetId)
        val path = "users/$userId/cloud_packets/$safeId"
        return try {
            val uid = requireUserId(userId)
            val safeType = if (packetType in listOf("TEXT", "LOCATION", "GATEWAY_SYNC")) packetType else "TEXT"
            val docRef = db.collection("users").document(uid)
                .collection("cloud_packets").document(safeId)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "senderMeshId" to senderMeshId.take(32),
                        "receiverMeshId" to receiverMeshId.take(32),
                        "packetType" to safeType,
                        "encryptedPayload" to encryptedPayload.take(4096),
                        "hopCount" to hopCount.coerceIn(0, 10),
                        "ttl" to ttl.coerceIn(0, 10),
                        "gatewayMeshId" to gatewayMeshId.take(32),
                        "status" to "QUEUED_CLOUD",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markCloudPacketDelivered(
        userId: String,
        packetId: String,
        hopCount: Int,
    ): Result<Unit> {
        val safeId = sanitizeDocId(packetId)
        val path = "users/$userId/cloud_packets/$safeId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid)
                .collection("cloud_packets").document(safeId)
                .update(
                    mapOf(
                        "status" to "DELIVERED_MESH",
                        "hopCount" to hopCount.coerceIn(0, 10),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitRelayClaim(
        userId: String,
        claimId: String,
        meshId: String,
        claimType: String,
        packetId: String,
        hopCount: Int,
        bytesRelayed: Int,
        requestedAmount: Double,
        description: String,
    ): Result<Unit> {
        val safeId = sanitizeDocId(claimId)
        val path = "users/$userId/relay_claims/$safeId"
        return try {
            val uid = requireUserId(userId)
            val safeType = if (claimType in listOf("RELAY_REWARD", "GATEWAY_REWARD", "CALL_CHARGE")) {
                claimType
            } else {
                "RELAY_REWARD"
            }
            val docRef = db.collection("users").document(uid)
                .collection("relay_claims").document(safeId)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "meshId" to meshId.take(32),
                        "claimType" to safeType,
                        "packetId" to packetId.take(128).padEnd(4, '0'),
                        "hopCount" to hopCount.coerceIn(0, 10),
                        "bytesRelayed" to bytesRelayed.coerceIn(0, 1_048_576),
                        "requestedAmount" to requestedAmount.coerceIn(0.01, 10.0),
                        "status" to "PENDING_SERVER_VERIFY",
                        "description" to description.trim().ifBlank { "Mesh relay proof" }.take(240),
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun logIfStillSignedIn(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    companion object {
        fun sanitizeDocId(raw: String): String {
            val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            return cleaned.take(128).ifBlank { "doc_default" }
        }
    }
}
