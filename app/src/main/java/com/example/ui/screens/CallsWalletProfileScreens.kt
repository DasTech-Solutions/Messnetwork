package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mesh.ActiveCallPhase
import com.example.mesh.ActiveVoiceCallState
import com.example.security.MeshIdentityCrypto
import com.example.ui.MeshUiState
import com.example.ui.components.MeshEmptyState
import com.example.ui.components.MeshPanelCard
import com.example.ui.components.MeshQrCodeCard
import com.example.ui.components.StatusSignalPill
import com.example.ui.theme.AmberRelay
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldLink
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.SkyPulse
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun CallsScreen(
    uiState: MeshUiState,
    onStartOfflineCall: (peerMeshId: String, peerName: String) -> Unit,
    onAcceptCall: () -> Unit,
    onRejectCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEndCall: () -> Unit,
    onClearCallHistory: () -> Unit,
    onOpenContacts: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (uiState.activeCall.phase == ActiveCallPhase.INCOMING) {
        IncomingCallFullView(
            callState = uiState.activeCall,
            onAccept = onAcceptCall,
            onReject = onRejectCall,
            modifier = modifier,
        )
        return
    }

    if (uiState.activeCall.phase != ActiveCallPhase.IDLE) {
        ActiveCallFullView(
            callState = uiState.activeCall,
            onToggleMute = onToggleMute,
            onToggleSpeaker = onToggleSpeaker,
            onEndCall = onEndCall,
            modifier = modifier,
        )
        return
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column {
                    Text(
                        text = "Voice Calling",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Direct Offline Bidirectional PCM Audio (16kHz UDP)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                MeshPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = ElectricCyan.copy(alpha = 0.35f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "1. Local Mesh Call (Active)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        StatusSignalPill(label = "NO SIM • FREE", color = EmeraldLink)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Phone A ↔ Phone B direct bidirectional 16kHz PCM audio (UDP port 8989) over Wi-Fi Direct or LAN without Internet or SIM.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "2. Long-Range Gateway Call",
                            style = MaterialTheme.typography.titleSmall,
                            color = AmberRelay,
                        )
                        StatusSignalPill(label = "2.00 MESH/MIN", color = AmberRelay)
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "A → B → Gateway 🌐 → Server voice bridging requires dedicated low-latency WebRTC media relays; text & location already bridge via Gateway.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Quick Dial Contacts
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Direct Call Contacts",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    TextButton(onClick = onOpenContacts) { Text("Manage") }
                }
            }

            val callableContacts = uiState.contacts.filter { !it.isBlocked }
            if (callableContacts.isEmpty()) {
                item {
                    MeshEmptyState(
                        icon = Icons.Default.Call,
                        title = "Add a Mesh Peer to Place Offline Calls",
                        subtitle = "Once you add a nearby user's Mesh ID, you can launch a direct offline voice call using your device's microphone.",
                        actionLabel = "Open Contacts",
                        actionTag = "calls_empty_contacts_cta",
                        onAction = onOpenContacts,
                    )
                }
            } else {
                items(callableContacts, key = { it.meshId }) { contact ->
                    MeshPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PeerAvatarBadge(name = contact.displayName, sizeDp = 42)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = contact.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = formatPeerSubtitle(
                                        username = contact.username,
                                        villageArea = contact.villageArea,
                                        fallbackMeshId = contact.meshId,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan,
                                )
                            }
                            Button(
                                onClick = { onStartOfflineCall(contact.meshId, contact.displayName) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldLink,
                                    contentColor = NavyAbyss,
                                ),
                                modifier = Modifier.testTag("call_contact_${contact.meshId}"),
                            ) {
                                Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Call")
                            }
                        }
                    }
                }
            }

            // Call History
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Call History (${uiState.callHistory.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    if (uiState.callHistory.isNotEmpty()) {
                        TextButton(onClick = onClearCallHistory) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear")
                        }
                    }
                }
            }

            if (uiState.callHistory.isEmpty()) {
                item {
                    MeshPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "No calls recorded yet. Completed offline calls are logged locally in Room.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(uiState.callHistory, key = { it.callId }) { call ->
                    MeshPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    Icons.Default.CallMade,
                                    contentDescription = null,
                                    tint = if (call.direction == "MISSED") RoseAlert else EmeraldLink,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = call.peerName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${call.peerMeshId} • ${formatDuration(call.durationSeconds)} • ${call.qualityNote}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(
                                text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(call.timestamp)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun IncomingCallFullView(
    callState: ActiveVoiceCallState,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NavyAbyss, NavyDeep, NavyAbyss))),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StatusSignalPill(
                label = "INCOMING OFFLINE VOICE CALL",
                color = EmeraldLink,
                pulsing = true,
            )
            Spacer(modifier = Modifier.height(30.dp))
            PeerAvatarBadge(name = callState.peerDisplayName, sizeDp = 104)
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = callState.peerDisplayName,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
            )
            Text(
                text = callState.peerMeshId,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = ElectricCyan,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = callState.transportDetail,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF94A3B8),
            )
            Spacer(modifier = Modifier.height(48.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CallControlCircle(
                    icon = Icons.Default.CallEnd,
                    label = "Decline",
                    active = true,
                    activeColor = RoseAlert,
                    sizeDp = 70,
                    testTag = "incoming_call_reject_button",
                    onClick = onReject,
                )
                CallControlCircle(
                    icon = Icons.Default.Call,
                    label = "Accept",
                    active = true,
                    activeColor = EmeraldLink,
                    sizeDp = 70,
                    testTag = "incoming_call_accept_button",
                    onClick = onAccept,
                )
            }
        }
    }
}

@Composable
private fun ActiveCallFullView(
    callState: ActiveVoiceCallState,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NavyAbyss, NavyDeep, NavyAbyss))),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StatusSignalPill(
                label = if (callState.phase == ActiveCallPhase.OUTGOING) "RINGING PEER..." else "ACTIVE VOICE PIPELINE",
                color = if (callState.phase == ActiveCallPhase.ACTIVE) EmeraldLink else ElectricCyan,
                pulsing = true,
            )
            Spacer(modifier = Modifier.height(26.dp))
            PeerAvatarBadge(name = callState.peerDisplayName, sizeDp = 96)
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = callState.peerDisplayName,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
            )
            Text(
                text = callState.peerMeshId,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = ElectricCyan,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (callState.phase == ActiveCallPhase.ACTIVE) formatDuration(callState.elapsedSeconds) else "Connecting...",
                style = MaterialTheme.typography.displaySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = Color.White,
            )
            Spacer(modifier = Modifier.height(16.dp))

            // Real AudioRecord + AudioTrack Telemetry
            MeshPanelCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (callState.audioCaptureActive) "LIVE MIC + SPEAKER" else "AUDIO STANDBY",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (callState.audioCaptureActive) EmeraldLink else AmberRelay,
                    )
                    Text(
                        text = "TX ${callState.packetsSent} • RX ${callState.packetsReceived}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { callState.micLevel.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                    color = if (callState.isMuted) RoseAlert else ElectricCyan,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = callState.transportDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8),
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CallControlCircle(
                    icon = if (callState.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                    label = if (callState.isMuted) "Unmute" else "Mute",
                    active = callState.isMuted,
                    activeColor = AmberRelay,
                    testTag = "active_call_mute_button",
                    onClick = onToggleMute,
                )
                CallControlCircle(
                    icon = Icons.Default.CallEnd,
                    label = "End",
                    active = true,
                    activeColor = RoseAlert,
                    sizeDp = 68,
                    testTag = "active_call_end_button",
                    onClick = onEndCall,
                )
                CallControlCircle(
                    icon = Icons.Default.VolumeUp,
                    label = "Speaker",
                    active = callState.isSpeakerOn,
                    activeColor = ElectricCyan,
                    testTag = "active_call_speaker_button",
                    onClick = onToggleSpeaker,
                )
            }
        }
    }
}

@Composable
private fun CallControlCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    sizeDp: Int = 58,
    testTag: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(if (active) activeColor else Color(0xFF172B4A))
                .testTag(testTag),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active && activeColor != RoseAlert) NavyAbyss else Color.White,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
    }
}

@Composable
fun WalletScreen(
    uiState: MeshUiState,
    onSyncCloudClaims: () -> Unit,
    onLinkGoogleAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val meshId = uiState.profile?.meshId ?: "MESH-LOCAL"
    val isLinked = uiState.cloudSync.isSignedIn

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column {
                    Text(
                        text = "Mesh Token Wallet",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Device-ID Offline Ledger + Optional Server Verification",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Primary Device-ID Wallet Card (zero login required)
            item {
                MeshPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = ElectricCyan.copy(alpha = 0.45f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "DEVICE-ID LOCAL LEDGER",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                        )
                        StatusSignalPill(label = meshId, color = EmeraldLink)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "${"%.2f".format(uiState.localDeviceTokenPoints)} MESH",
                        style = MaterialTheme.typography.displaySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Anchored to your hardware Keystore Device ID — works immediately offline with zero login. Pending claims: ${"%.2f".format(uiState.pendingTokenClaims)} MESH.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Server-Verified Cloud Balance Card
            item {
                MeshPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = AmberRelay.copy(alpha = 0.45f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "SERVER-VERIFIED BALANCE",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberRelay,
                        )
                        StatusSignalPill(
                            label = if (isLinked) "CLOUD LINKED" else "OFFLINE ONLY",
                            color = if (isLinked) SkyPulse else AmberRelay,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "${"%.2f".format(uiState.verifiedTokenBalance)} MESH",
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isLinked) {
                            "Synced with ${uiState.cloudSync.userEmail.ifBlank { "Cloud Server" }} • ${uiState.cloudSync.cloudClaims.size} cloud claim(s) logged."
                        } else {
                            "Link a Google account whenever you have Internet to settle offline relay proofs against the trusted backend ledger."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    if (isLinked) {
                        OutlinedButton(
                            onClick = onSyncCloudClaims,
                            enabled = uiState.hasInternet && !uiState.cloudSync.isSyncing,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallet_sync_claims_button"),
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (uiState.hasInternet) "Sync Relay & Gateway Proofs to Server"
                                else "Connect Internet to Sync Proofs",
                            )
                        }
                    } else {
                        Button(
                            onClick = onLinkGoogleAccount,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = NavyAbyss,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallet_link_google_button"),
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign in with Google to Verify & Sync Balance")
                        }
                    }
                }
            }

            item {
                MeshPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = EmeraldLink.copy(alpha = 0.3f),
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Default.GppGood, contentDescription = null, tint = EmeraldLink)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Anti-Fraud Token Policy",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Device-ID local points track offline relay/gateway proofs transparently, while client devices can never self-edit their server-verified balance. Final settlement happens only on the trusted backend.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                MeshPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Community Economy Rates (Planned)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    EconomyRow("Verified Packet Relay", "+0.25 MESH / hop")
                    EconomyRow("Verified Gateway Bridge", "+1.00 MESH / MB")
                    EconomyRow("Relayed Voice Call", "-2.00 MESH / min")
                    EconomyRow("Platform Commission", "10% ledger fee")
                }
            }

            item {
                Text(
                    text = "Local Transaction Ledger (${uiState.walletTransactions.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            if (uiState.walletTransactions.isEmpty()) {
                item {
                    MeshEmptyState(
                        icon = Icons.Default.AccountBalanceWallet,
                        title = "No Verified Ledger Entries Yet",
                        subtitle = "When this device relays verified encrypted packets for nearby peers or forwards authorized gateway traffic, pending entries appear here awaiting backend audit.",
                    )
                }
            } else {
                items(uiState.walletTransactions, key = { it.txId }) { tx ->
                    MeshPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tx.type.replace("_", " "),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = tx.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "+${"%.2f".format(tx.amount)}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = AmberRelay,
                                )
                                Text(
                                    text = "PENDING",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EconomyRow(label: String, rate: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = rate,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
            color = ElectricCyan,
        )
    }
}

@Composable
fun ProfileAndSettingsScreen(
    uiState: MeshUiState,
    onUpdateIdentityProfile: (displayName: String, username: String, villageArea: String) -> Unit,
    onPhotoSelected: (Uri) -> Unit,
    onToggleRelay: (Boolean) -> Unit,
    onSetMaxTtl: (Int) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onOpenGateway: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenPermissionsSetup: () -> Unit,
    onLinkGoogleAccount: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val profile = uiState.profile
    var showEditName by rememberSaveable { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) onPhotoSelected(uri) },
    )

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text(
                    text = "Node Identity & Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            // Profile Identity + QR Share Card
            item {
                MeshPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = ElectricCyan.copy(alpha = 0.4f),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PeerAvatarBadge(
                                name = profile?.displayName ?: "Local Node",
                                sizeDp = 56,
                                photoUri = profile?.photoUri,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile?.displayName ?: "Local User",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = formatPeerSubtitle(
                                        username = profile?.username.orEmpty(),
                                        villageArea = profile?.villageArea.orEmpty(),
                                        fallbackMeshId = profile?.deviceLabel ?: "Android Node",
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricCyan,
                                )
                                Text(
                                    text = profile?.deviceLabel ?: "Android Node",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { showEditName = true },
                                modifier = Modifier.testTag("profile_edit_name_button"),
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit profile identity", tint = ElectricCyan)
                            }
                            IconButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                modifier = Modifier.testTag("profile_pick_photo_button"),
                            ) {
                                Icon(Icons.Default.PhotoCamera, contentDescription = "Pick profile photo", tint = SkyPulse)
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        val shareToken = MeshIdentityCrypto.buildShareIdentityToken(
                            meshId = profile?.meshId ?: "MESH-LOCAL",
                            publicKeyBase64 = profile?.publicKeyBase64.orEmpty(),
                            displayName = profile?.displayName ?: "Local User",
                            username = profile?.username.orEmpty(),
                            villageArea = profile?.villageArea.orEmpty(),
                        )
                        MeshQrCodeCard(
                            meshId = profile?.meshId ?: "MESH-LOCAL",
                            fingerprint = profile?.publicKeyFingerprint ?: "KEY-PENDING",
                            qrPayload = shareToken,
                            displayName = profile?.displayName ?: "Local User",
                            username = profile?.username.orEmpty(),
                            villageArea = profile?.villageArea.orEmpty(),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        StatusSignalPill(
                            label = if (profile?.hardwareBackedKey == true) {
                                "KEYSTORE WRAPPED EC-256 + ECDH"
                            } else {
                                "LOCAL EC-256 + ECDH"
                            },
                            color = EmeraldLink,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareToken)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Mesh Identity Token"))
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_share_identity_button"),
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Share Profile & Invite Token")
                        }
                    }
                }
            }

            // Mesh & App Controls
            item {
                MeshPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Mesh Routing Parameters",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Relay Forwarding Permission", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Allow this phone to forward encrypted mesh packets",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = profile?.isRelayEnabled == true,
                            onCheckedChange = onToggleRelay,
                            modifier = Modifier.testTag("settings_relay_switch"),
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    val ttl = profile?.maxHopTtl ?: 5
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Default Packet TTL (Hop Limit)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "$ttl hops",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = ElectricCyan,
                        )
                    }
                    Slider(
                        value = ttl.toFloat(),
                        onValueChange = { onSetMaxTtl(it.roundToInt()) },
                        valueRange = 1f..8f,
                        steps = 6,
                        modifier = Modifier.testTag("settings_ttl_slider"),
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.DarkMode, contentDescription = null, tint = ElectricCyan)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Dark Navy Theme", style = MaterialTheme.typography.titleSmall)
                        }
                        Switch(
                            checked = profile?.useDarkTheme != false,
                            onCheckedChange = onToggleDarkTheme,
                            modifier = Modifier.testTag("settings_theme_switch"),
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onOpenContacts,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Contacts")
                        }
                        OutlinedButton(
                            onClick = onOpenGateway,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Gateway")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOpenPermissionsSetup,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_open_permissions_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Permissions & Radio Setup")
                    }
                }
            }

            // Optional Cloud Account Link / Sign Out
            item {
                MeshPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cloud Gateway & Backup Account",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (uiState.cloudSync.isSignedIn) {
                                    uiState.cloudSync.userEmail.ifBlank { "Google Account Linked" }
                                } else {
                                    "Offline Device-ID Mode (No login required)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (uiState.cloudSync.isSignedIn) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        if (uiState.cloudSync.isSignedIn) {
                            OutlinedButton(
                                onClick = onSignOut,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("profile_sign_out_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sign Out", color = RoseAlert)
                            }
                        } else {
                            Button(
                                onClick = onLinkGoogleAccount,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = NavyAbyss,
                                ),
                                modifier = Modifier.testTag("profile_link_google_button"),
                            ) {
                                Text("Link Google")
                            }
                        }
                    }
                }
            }

            // Honest Engineering & Security Notice
            item {
                MeshPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = SkyPulse)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Mesh Connect • DAS TECH SOLUTIONS",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Hybrid Community Mesh active: Zero-login Device-ID Keystore ECDH + AES-256-GCM, Room local DB, BLE + Wi-Fi Direct + LAN NSD discovery, Foreground Relay Service, privacy-first Encrypted Location Pins, UDP PCM direct voice, and optional Firestore Cloud Gateway Bridge.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditName) {
        var newName by rememberSaveable(profile?.displayName) { mutableStateOf(profile?.displayName ?: "") }
        var newHandle by rememberSaveable(profile?.username) { mutableStateOf(profile?.username ?: "") }
        var newArea by rememberSaveable(profile?.villageArea) { mutableStateOf(profile?.villageArea ?: "") }
        AlertDialog(
            onDismissRequest = { showEditName = false },
            title = { Text("Edit Your Mesh Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Your Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newHandle,
                        onValueChange = { next ->
                            newHandle = next.removePrefix("@").lowercase()
                                .replace(Regex("[^a-z0-9._\\-]"), "")
                                .take(24)
                        },
                        label = { Text("@username") },
                        prefix = { Text("@") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newArea,
                        onValueChange = { newArea = it.take(80) },
                        label = { Text("Village / Area") },
                        placeholder = { Text("e.g., Mirpur, Dhaka") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateIdentityProfile(newName, newHandle, newArea)
                        showEditName = false
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditName = false }) { Text("Cancel") }
            },
        )
    }
}

private fun formatDuration(totalSeconds: Int): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%02d:%02d".format(m, s)
}
