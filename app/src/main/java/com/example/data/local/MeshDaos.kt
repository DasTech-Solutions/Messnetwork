package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    suspend fun getProfileOnce(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: UserProfileEntity)

    @Update
    suspend fun updateProfile(profile: UserProfileEntity)
}

@Dao
interface ContactDao {
    @Query("SELECT * FROM contacts ORDER BY isBlocked ASC, displayName COLLATE NOCASE ASC")
    fun observeContacts(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts WHERE meshId = :meshId LIMIT 1")
    suspend fun getContactById(meshId: String): ContactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContact(contact: ContactEntity)

    @Query("DELETE FROM contacts WHERE meshId = :meshId")
    suspend fun deleteContact(meshId: String)

    @Query("UPDATE contacts SET isBlocked = :blocked WHERE meshId = :meshId")
    suspend fun setBlocked(meshId: String, blocked: Boolean)

    @Query("UPDATE contacts SET isVerified = :verified WHERE meshId = :meshId")
    suspend fun setVerified(meshId: String, verified: Boolean)

    @Query("UPDATE contacts SET lastReachableMode = :mode, lastSeenAt = :timestamp WHERE meshId = :meshId")
    suspend fun updateReachability(meshId: String, mode: String, timestamp: Long)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE peerMeshId = :peerMeshId ORDER BY timestamp ASC")
    fun observeMessagesForPeer(peerMeshId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages ORDER BY timestamp DESC")
    fun observeAllMessages(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE messageId = :messageId LIMIT 1")
    suspend fun getMessageById(messageId: String): MessageEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMessage(message: MessageEntity): Long

    @Query("UPDATE messages SET status = :status, hopCount = :hopCount, routeTrace = :routeTrace WHERE messageId = :messageId")
    suspend fun updateMessageStatus(messageId: String, status: String, hopCount: Int, routeTrace: String)

    @Query("DELETE FROM messages WHERE peerMeshId = :peerMeshId")
    suspend fun clearConversation(peerMeshId: String)
}

@Dao
interface MeshNodeDao {
    @Query("SELECT * FROM mesh_nodes ORDER BY isConnected DESC, hopDistance ASC, lastSeenAt DESC")
    fun observeNodes(): Flow<List<MeshNodeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNode(node: MeshNodeEntity)

    @Query("UPDATE mesh_nodes SET isConnected = :connected, lastSeenAt = :timestamp WHERE endpointId = :endpointId")
    suspend fun updateConnection(endpointId: String, connected: Boolean, timestamp: Long)

    @Query("DELETE FROM mesh_nodes")
    suspend fun clearNodes()
}

@Dao
interface PendingPacketDao {
    @Query("SELECT * FROM pending_packets ORDER BY priority DESC, createdAt ASC")
    fun observePendingPackets(): Flow<List<PendingPacketEntity>>

    @Query("SELECT * FROM pending_packets ORDER BY priority DESC, createdAt ASC")
    suspend fun getPendingPacketsOnce(): List<PendingPacketEntity>

    @Query("SELECT * FROM pending_packets WHERE packetId = :packetId LIMIT 1")
    suspend fun getPacketById(packetId: String): PendingPacketEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueuePacket(packet: PendingPacketEntity)

    @Query("DELETE FROM pending_packets WHERE packetId = :packetId")
    suspend fun deletePacket(packetId: String)

    @Query("UPDATE pending_packets SET retryCount = retryCount + 1 WHERE packetId = :packetId")
    suspend fun incrementRetry(packetId: String)
}

@Dao
interface CallHistoryDao {
    @Query("SELECT * FROM call_history ORDER BY timestamp DESC")
    fun observeCalls(): Flow<List<CallHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCall(call: CallHistoryEntity)

    @Query("DELETE FROM call_history")
    suspend fun clearHistory()
}

@Dao
interface WalletDao {
    @Query("SELECT * FROM wallet_transactions ORDER BY timestamp DESC")
    fun observeTransactions(): Flow<List<WalletTransactionEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransaction(tx: WalletTransactionEntity)
}
