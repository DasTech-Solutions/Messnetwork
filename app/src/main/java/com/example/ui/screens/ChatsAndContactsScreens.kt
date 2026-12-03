package com.example.ui.screens

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ContactEntity
import com.example.data.local.MessageEntity
import com.example.mesh.LocationSharePayload
import com.example.security.MeshIdentityCrypto
import com.example.ui.MeshUiState
import com.example.ui.components.MeshEmptyState
import com.example.ui.components.MeshPanelCard
import com.example.ui.components.StatusSignalPill
import com.example.ui.theme.AmberRelay
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldLink
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.RoseAlert
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ConversationSummary(
    val peerMeshId: String,
    val displayName: String,
    val lastMessage: String,
    val lastStatus: String,
    val lastTimestamp: Long,
    val messageCount: Int,
)

@Composable
fun ChatListScreen(
    uiState: MeshUiState,
    onOpenChat: (String) -> Unit,
    onOpenContacts: () -> Unit,
    onAddContact: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val conversations = remember(uiState.allMessages, uiState.contacts, searchQuery) {
        val contactMap = uiState.contacts.associateBy { it.meshId }
        val grouped = uiState.allMessages.groupBy { it.peerMeshId }
        grouped.entries.map { (peerId, msgs) ->
            val latest = msgs.maxByOrNull { it.timestamp }
            ConversationSummary(
                peerMeshId = peerId,
                displayName = contactMap[peerId]?.displayName ?: peerId,
                lastMessage = latest?.body ?: "",
                lastStatus = latest?.status ?: "QUEUED",
                lastTimestamp = latest?.timestamp ?: 0L,
                messageCount = msgs.size,
            )
        }.filter {
            searchQuery.isBlank() ||
                it.displayName.contains(searchQuery, ignoreCase = true) ||
                it.peerMeshId.contains(searchQuery, ignoreCase = true) ||
                it.lastMessage.contains(searchQuery, ignoreCase = true)
        }.sortedByDescending { it.lastTimestamp }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Encrypted Mesh Chats",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "ECDH + AES-256-GCM • Local Room + Store-and-Forward",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenContacts,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("chats_contacts_button"),
                    ) {
                        Text("Contacts")
                    }
                }
            }

            if (uiState.allMessages.isNotEmpty()) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search chats or Mesh ID...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chats_search_input"),
                    )
                }
            }

            if (conversations.isEmpty()) {
                item {
                    MeshEmptyState(
                        icon = Icons.AutoMirrored.Filled.Chat,
                        title = if (searchQuery.isBlank()) "No Offline Conversations Yet" else "No Matching Chats",
                        subtitle = if (searchQuery.isBlank()) {
                            "Add a nearby user's Mesh ID (e.g. MESH-8F21A9) to start an end-to-end encrypted chat. Messages sent while offline are queued in Room and delivered automatically once a link appears."
                        } else {
                            "Try searching for a different contact name or Mesh ID."
                        },
                        actionLabel = if (searchQuery.isBlank()) "Add Contact by Mesh ID" else null,
                        actionTag = "chats_empty_add_contact",
                        onAction = { showAddDialog = true },
                    )
                }

                if (searchQuery.isBlank() && uiState.contacts.isNotEmpty()) {
                    item {
                        Text(
                            text = "Start a Chat with Saved Contacts",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    items(uiState.contacts.filter { !it.isBlocked }, key = { it.meshId }) { contact ->
                        ContactQuickRow(
                            contact = contact,
                            onClick = { onOpenChat(contact.meshId) },
                        )
                    }
                }
            } else {
                items(conversations, key = { it.peerMeshId }) { convo ->
                    MeshPanelCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_item_${convo.peerMeshId}"),
                        onClick = { onOpenChat(convo.peerMeshId) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PeerAvatarBadge(name = convo.displayName)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = convo.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = formatShortTime(convo.lastTimestamp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = convo.lastMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    StatusSignalPill(
                                        label = convo.lastStatus,
                                        color = when (convo.lastStatus) {
                                            "DELIVERED" -> EmeraldLink
                                            "SENT" -> ElectricCyan
                                            else -> AmberRelay
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = ElectricCyan,
            contentColor = NavyAbyss,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("chats_add_contact_fab"),
        ) {
            Icon(Icons.Default.PersonAdd, contentDescription = "Add Contact by Mesh ID")
        }
    }

    if (showAddDialog) {
        AddContactDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { meshId, name ->
                onAddContact(meshId, name)
                showAddDialog = false
            },
        )
    }
}

@Composable
fun IndividualChatScreen(
    peerMeshId: String,
    peerDisplayName: String,
    hasEcdhKey: Boolean,
    messages: List<MessageEntity>,
    isDirectPeerConnected: Boolean,
    onBack: () -> Unit,
    onSendMessage: (String) -> Unit,
    onSendLocationPin: (preferExact: Boolean, label: String) -> Unit,
    onRetryMessage: (String) -> Unit,
    onClearConversation: () -> Unit,
    onStartVoiceCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by rememberSaveable { mutableStateOf("") }
    var inspectedMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var showClearConfirm by rememberSaveable { mutableStateOf(false) }
    var showLocationDialog by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        // Chat Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("chat_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                PeerAvatarBadge(name = peerDisplayName, sizeDp = 40)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = peerDisplayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = peerMeshId,
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                        )
                        Text(
                            text = if (isDirectPeerConnected) "• Direct Link" else "• Store & Forward",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isDirectPeerConnected) EmeraldLink else AmberRelay,
                        )
                    }
                }
                if (messages.isNotEmpty()) {
                    IconButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier.testTag("chat_clear_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Clear conversation",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = onStartVoiceCall,
                    modifier = Modifier.testTag("chat_start_call_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Call,
                        contentDescription = "Start offline voice call",
                        tint = ElectricCyan,
                    )
                }
            }
        }

        // E2EE Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = EmeraldLink,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (hasEcdhKey) {
                    "ECDH Verified + AES-256-GCM • Tap bubble to inspect or retry"
                } else {
                    "AES-256-GCM Encrypted • Key exchange updates on first HELLO/QR"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Messages List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (messages.isEmpty()) {
                item {
                    MeshEmptyState(
                        icon = Icons.Default.Lock,
                        title = "Encrypted Session Ready",
                        subtitle = "Send your first offline message to $peerMeshId. It will be encrypted with AES-256-GCM and stored in the Store-and-Forward queue until a direct or multi-hop relay path is available.",
                    )
                }
            } else {
                items(messages, key = { it.messageId }) { msg ->
                    MessageBubble(
                        message = msg,
                        onInspect = { inspectedMessage = msg },
                        onRetry = { onRetryMessage(msg.messageId) },
                    )
                }
            }
        }

        // Message Composer
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { showLocationDialog = true },
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("chat_share_location_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = "Share encrypted location pin",
                        tint = EmeraldLink,
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Type encrypted mesh message...") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input"),
                    shape = RoundedCornerShape(22.dp),
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    ),
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (draft.isNotBlank()) {
                            onSendMessage(draft)
                            draft = ""
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (draft.isNotBlank()) ElectricCyan else MaterialTheme.colorScheme.surfaceVariant)
                        .testTag("chat_send_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send message",
                        tint = if (draft.isNotBlank()) NavyAbyss else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showLocationDialog) {
        var preferExact by rememberSaveable { mutableStateOf(false) }
        var pinLabel by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showLocationDialog = false },
            title = { Text("Share Encrypted Location Pin") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Coordinates are encrypted end-to-end (ECDH + AES-256-GCM). Relay and Gateway nodes cannot see your location. No background tracking is ever used.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (preferExact) "Exact GPS Pin" else "Coarse Privacy Grid (~1.1 km)",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (preferExact) AmberRelay else EmeraldLink,
                            )
                            Text(
                                text = if (preferExact) "Precise coordinates for emergency/meetup"
                                else "Recommended: hides exact street address",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = preferExact,
                            onCheckedChange = { preferExact = it },
                            modifier = Modifier.testTag("location_exact_switch"),
                        )
                    }
                    OutlinedTextField(
                        value = pinLabel,
                        onValueChange = { pinLabel = it },
                        label = { Text("Optional Landmark Label") },
                        placeholder = { Text("e.g. Village North Gate / Relay Point") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSendLocationPin(preferExact, pinLabel)
                        showLocationDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldLink,
                        contentColor = NavyAbyss,
                    ),
                    modifier = Modifier.testTag("location_confirm_send_button"),
                ) {
                    Text("Encrypt & Send Pin")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLocationDialog = false }) { Text("Cancel") }
            },
        )
    }

    inspectedMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { inspectedMessage = null },
            title = { Text("Mesh Packet Envelope") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Packet ID: ${msg.messageId.take(16)}...", style = MaterialTheme.typography.labelSmall)
                    Text("Status: ${msg.status}", style = MaterialTheme.typography.bodySmall)
                    Text("TTL: ${msg.ttl} • Hops: ${msg.hopCount}", style = MaterialTheme.typography.bodySmall)
                    Text("Route: ${msg.routeTrace.ifBlank { "Local Store-and-Forward" }}", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("AES-256-GCM Ciphertext (Relay View):", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                    Text(
                        text = msg.encryptedCiphertext.take(96) + if (msg.encryptedCiphertext.length > 96) "..." else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                if (!msg.isIncoming && msg.status != "DELIVERED") {
                    TextButton(
                        onClick = {
                            onRetryMessage(msg.messageId)
                            inspectedMessage = null
                        },
                    ) { Text("Retry Now") }
                } else {
                    TextButton(onClick = { inspectedMessage = null }) { Text("Close") }
                }
            },
            dismissButton = {
                if (!msg.isIncoming && msg.status != "DELIVERED") {
                    TextButton(onClick = { inspectedMessage = null }) { Text("Close") }
                }
            },
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Local Chat?") },
            text = { Text("Deletes all local encrypted messages with $peerDisplayName from Room on this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearConversation()
                        showClearConfirm = false
                    },
                ) { Text("Clear", color = RoseAlert) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun MessageBubble(
    message: MessageEntity,
    onInspect: () -> Unit,
    onRetry: () -> Unit,
) {
    val isOutgoing = !message.isIncoming
    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isOutgoing) 18.dp else 4.dp,
        bottomEnd = if (isOutgoing) 4.dp else 18.dp,
    )
    val bgColor = if (isOutgoing) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (isOutgoing && (message.status == "QUEUED" || message.status == "FAILED")) {
            IconButton(
                onClick = onRetry,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Retry message transmission",
                    tint = AmberRelay,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Column(
            modifier = Modifier
                .widthIn(max = 290.dp)
                .clip(bubbleShape)
                .background(bgColor)
                .border(
                    1.dp,
                    if (isOutgoing) ElectricCyan.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant,
                    bubbleShape,
                )
                .clickable(onClick = onInspect)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            val locationPin = remember(message.body) { LocationSharePayload.tryParseBody(message.body) }
            if (locationPin != null) {
                val context = LocalContext.current
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = EmeraldLink,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (locationPin.precision == "EXACT") "Encrypted GPS Pin" else "Encrypted Area (~1.1 km)",
                        style = MaterialTheme.typography.titleSmall,
                        color = EmeraldLink,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (locationPin.label.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = locationPin.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${"%.4f".format(locationPin.latitude)}, ${"%.4f".format(locationPin.longitude)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = ElectricCyan,
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        val geoUri = Uri.parse(
                            "geo:${locationPin.latitude},${locationPin.longitude}?q=${locationPin.latitude},${locationPin.longitude}(${Uri.encode(locationPin.label.ifBlank { "Mesh Location Pin" })})",
                        )
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, geoUri)) }
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Open in Maps", style = MaterialTheme.typography.labelSmall)
                }
            } else {
                Text(
                    text = message.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = formatShortTime(message.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (message.hopCount > 0) {
                    Text(
                        text = "${message.hopCount}h",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                    )
                }
                if (isOutgoing) {
                    val (icon, tint) = when (message.status) {
                        "DELIVERED" -> Icons.Default.DoneAll to EmeraldLink
                        "SENT" -> Icons.Default.Check to ElectricCyan
                        else -> Icons.Default.Schedule to AmberRelay
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = message.status,
                        tint = tint,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = message.status,
                        style = MaterialTheme.typography.labelSmall,
                        color = tint,
                    )
                }
            }
        }
    }
}

@Composable
fun ContactsScreen(
    uiState: MeshUiState,
    onBack: () -> Unit,
    onAddContact: (String, String) -> Unit,
    onOpenChat: (String) -> Unit,
    onStartCall: (String, String) -> Unit,
    onToggleVerified: (String, Boolean) -> Unit,
    onToggleBlocked: (String, Boolean) -> Unit,
    onDeleteContact: (String) -> Unit,
    onShowMyQr: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val filteredContacts = remember(uiState.contacts, searchQuery) {
        if (searchQuery.isBlank()) uiState.contacts
        else uiState.contacts.filter {
            it.displayName.contains(searchQuery, ignoreCase = true) ||
                it.meshId.contains(searchQuery, ignoreCase = true)
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("contacts_back_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Column {
                            Text(
                                text = "Mesh Contacts",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "Local Room Directory • ECDH Key Exchange",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(
                        onClick = onShowMyQr,
                        modifier = Modifier.testTag("contacts_show_qr_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCode2,
                            contentDescription = "Share my Mesh QR code",
                            tint = ElectricCyan,
                        )
                    }
                }
            }

            if (uiState.contacts.isNotEmpty()) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search contacts by name or Mesh ID...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("contacts_search_input"),
                    )
                }
            }

            if (filteredContacts.isEmpty()) {
                item {
                    MeshEmptyState(
                        icon = Icons.Default.PersonAdd,
                        title = if (searchQuery.isBlank()) "Your Local Contact List Is Empty" else "No Contacts Found",
                        subtitle = if (searchQuery.isBlank()) {
                            "Exchange Mesh IDs or MESHCONNECT| tokens with nearby peers to message or place direct offline calls without a mobile number."
                        } else {
                            "No saved contact matches \"$searchQuery\"."
                        },
                        actionLabel = if (searchQuery.isBlank()) "Add Peer by Mesh ID" else null,
                        actionTag = "contacts_empty_add_button",
                        onAction = { showAddDialog = true },
                    )
                }
            } else {
                items(filteredContacts, key = { it.meshId }) { contact ->
                    MeshPanelCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentColor = when {
                            contact.isBlocked -> RoseAlert.copy(alpha = 0.4f)
                            contact.isVerified -> EmeraldLink.copy(alpha = 0.45f)
                            else -> MaterialTheme.colorScheme.outlineVariant
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PeerAvatarBadge(name = contact.displayName)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = contact.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (contact.isVerified) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Default.Verified,
                                            contentDescription = "Verified peer",
                                            tint = EmeraldLink,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = "${contact.meshId} • ${if (contact.publicKeyBase64.isNotBlank()) "ECDH Key Ready" else contact.lastReachableMode}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan,
                                )
                                if (contact.isBlocked) {
                                    Text(
                                        text = "BLOCKED LOCALLY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RoseAlert,
                                    )
                                }
                            }
                            if (!contact.isBlocked) {
                                IconButton(
                                    onClick = { onOpenChat(contact.meshId) },
                                    modifier = Modifier.testTag("contact_chat_${contact.meshId}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Chat,
                                        contentDescription = "Chat with ${contact.displayName}",
                                        tint = ElectricCyan,
                                    )
                                }
                                IconButton(
                                    onClick = { onStartCall(contact.meshId, contact.displayName) },
                                    modifier = Modifier.testTag("contact_call_${contact.meshId}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Call,
                                        contentDescription = "Call ${contact.displayName}",
                                        tint = EmeraldLink,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onToggleVerified(contact.meshId, !contact.isVerified) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(
                                    if (contact.isVerified) "Unverify" else "Verify Key",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                            OutlinedButton(
                                onClick = { onToggleBlocked(contact.meshId, !contact.isBlocked) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    if (contact.isBlocked) "Unblock" else "Block",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                            IconButton(onClick = { onDeleteContact(contact.meshId) }) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete contact",
                                    tint = RoseAlert,
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = ElectricCyan,
            contentColor = NavyAbyss,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("contacts_add_fab"),
        ) {
            Icon(Icons.Default.Add, contentDescription = "Add Contact")
        }
    }

    if (showAddDialog) {
        AddContactDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { meshId, name ->
                onAddContact(meshId, name)
                showAddDialog = false
            },
        )
    }
}

@Composable
private fun ContactQuickRow(contact: ContactEntity, onClick: () -> Unit) {
    MeshPanelCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PeerAvatarBadge(name = contact.displayName, sizeDp = 40)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = contact.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = contact.meshId,
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                )
            }
            Text("Message", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
        }
    }
}

@Composable
fun AddContactDialog(
    onDismiss: () -> Unit,
    onConfirm: (meshId: String, displayName: String) -> Unit,
) {
    var meshIdOrToken by rememberSaveable { mutableStateOf("MESH-") }
    var name by rememberSaveable { mutableStateOf("") }
    val parsed = remember(meshIdOrToken) { MeshIdentityCrypto.parseShareIdentityToken(meshIdOrToken) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Offline Mesh Peer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Enter a Peer Mesh ID (MESH-XXXXXX) or paste a shared MESHCONNECT| identity bundle for instant ECDH key verification.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = meshIdOrToken,
                    onValueChange = { meshIdOrToken = it },
                    label = { Text("Mesh ID or Shared Token") },
                    placeholder = { Text("MESH-8F21A9 or MESHCONNECT|...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_mesh_id_input"),
                )
                if (parsed != null) {
                    StatusSignalPill(
                        label = "ECDH KEY PARSED: ${parsed.meshId} (${parsed.displayName})",
                        color = EmeraldLink,
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display Name (Optional if token)") },
                    placeholder = { Text(parsed?.displayName ?: "e.g. Rohan / Relay Node B") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_contact_name_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(meshIdOrToken, name) },
                modifier = Modifier.testTag("dialog_add_contact_confirm"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = NavyAbyss,
                ),
            ) {
                Text("Save Peer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun PeerAvatarBadge(
    name: String,
    sizeDp: Int = 44,
    photoUri: String? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val avatarBitmap by produceState<ImageBitmap?>(initialValue = null, photoUri) {
        value = if (photoUri.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val uri = Uri.parse(photoUri)
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        }
    }

    val initials = remember(name) {
        name.trim()
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "MN" }
    }

    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(ElectricCyan.copy(alpha = 0.16f))
            .border(1.dp, ElectricCyan.copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (avatarBitmap != null) {
            Image(
                bitmap = avatarBitmap!!,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = ElectricCyan,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private fun formatShortTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
}
