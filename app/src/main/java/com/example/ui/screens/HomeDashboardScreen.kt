package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.mesh.InternetLinkState
import com.example.ui.MeshUiState
import com.example.ui.components.MeshPanelCard
import com.example.ui.components.StatusSignalPill
import com.example.ui.components.TelemetryMetricTile
import com.example.ui.theme.AmberRelay
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldLink
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.SkyPulse

@Composable
fun HomeDashboardScreen(
    uiState: MeshUiState,
    onToggleMeshRadio: () -> Unit,
    onOpenMeshNetwork: () -> Unit,
    onOpenGateway: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenChats: () -> Unit,
    onOpenCalls: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenProfile: () -> Unit,
    onShowQr: () -> Unit,
    onScanQr: () -> Unit,
    onCopyMeshId: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val profile = uiState.profile
    val meshId = profile?.meshId ?: "MESH-INIT"
    val radio = uiState.radioState

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top Brand Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.img_mesh_icon_1796230434368),
                            contentDescription = "Mesh Connect emblem",
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .border(1.dp, ElectricCyan.copy(alpha = 0.5f), RoundedCornerShape(11.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "MESH CONNECT",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "DAS TECH SOLUTIONS • COMMUNITY MESH",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onOpenContacts,
                            modifier = Modifier.testTag("home_contacts_icon_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.People,
                                contentDescription = "Contacts",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        IconButton(
                            onClick = onOpenProfile,
                            modifier = Modifier.testTag("home_settings_icon_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Profile and Settings",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }
            }

            // Hero Node Identity Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .border(1.dp, ElectricCyan.copy(alpha = 0.38f), RoundedCornerShape(24.dp)),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_mesh_hero_bg_1796230406537),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                        alpha = 0.32f,
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        NavyAbyss.copy(alpha = 0.92f),
                                        Color(0xFF0A243C).copy(alpha = 0.85f),
                                    ),
                                ),
                            ),
                    )
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatusSignalPill(
                                label = when (radio.internetState) {
                                    InternetLinkState.WIFI -> "INTERNET: WI-FI"
                                    InternetLinkState.CELLULAR -> "INTERNET: MOBILE"
                                    InternetLinkState.OTHER -> "INTERNET: ONLINE"
                                    InternetLinkState.OFFLINE -> "INTERNET: OFFLINE"
                                },
                                color = if (uiState.hasInternet) SkyPulse else AmberRelay,
                            )
                            StatusSignalPill(
                                label = when {
                                    uiState.connectedPeerCount > 0 -> "MESH: ${uiState.connectedPeerCount} LINKED"
                                    radio.isDiscovering -> "MESH: SCANNING"
                                    radio.isMeshRadioActive -> "MESH: STANDBY"
                                    else -> "MESH: IDLE"
                                },
                                color = when {
                                    uiState.connectedPeerCount > 0 -> EmeraldLink
                                    radio.isMeshRadioActive -> ElectricCyan
                                    else -> Color(0xFF94A3B8)
                                },
                                pulsing = radio.isDiscovering,
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        val handleText = buildString {
                            val handle = profile?.username?.takeIf { it.isNotBlank() }
                            if (handle != null) append("@$handle")
                            val area = profile?.villageArea?.takeIf { it.isNotBlank() }
                            if (area != null) {
                                if (isNotEmpty()) append(" • ")
                                append(area)
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile?.displayName ?: "Local User",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (handleText.isNotBlank()) {
                                    Text(
                                        text = handleText,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = ElectricCyan,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Text(
                                    text = "Internal Node: $meshId",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                    ),
                                    color = Color(0xFF94A3B8),
                                )
                            }
                            IconButton(
                                onClick = {
                                    val copyLabel = if (!profile?.username.isNullOrBlank()) {
                                        "@${profile?.username}"
                                    } else {
                                        meshId
                                    }
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Mesh Handle", copyLabel))
                                    onCopyMeshId(copyLabel)
                                },
                                modifier = Modifier.testTag("home_copy_mesh_id"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy @username",
                                    tint = ElectricCyan,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onScanQr,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_scan_qr_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QrCodeScanner,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Scan Friend QR", color = Color.White, style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = onShowQr,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_show_qr_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldLink.copy(alpha = 0.6f)),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QrCode2,
                                    contentDescription = null,
                                    tint = EmeraldLink,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("My QR Card", color = Color.White, style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Master Mesh Radio Control
                        Button(
                            onClick = onToggleMeshRadio,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("home_toggle_mesh_radio_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (radio.isMeshRadioActive) RoseAlert.copy(alpha = 0.2f) else ElectricCyan,
                                contentColor = if (radio.isMeshRadioActive) RoseAlert else NavyAbyss,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Default.PowerSettingsNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (radio.isMeshRadioActive) "Stop Local Mesh Radio" else "Start Local Mesh Radio",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = radio.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8),
                        )
                    }
                }
            }

            // 3-Tier Hybrid Mesh Role & Path Banner
            item {
                val role = uiState.hybridRole
                val roleColor = when (role) {
                    com.example.mesh.HybridNodeRole.GATEWAY -> EmeraldLink
                    com.example.mesh.HybridNodeRole.RELAY -> AmberRelay
                    com.example.mesh.HybridNodeRole.OFFLINE -> SkyPulse
                }
                MeshPanelCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_hybrid_role_card"),
                    accentColor = roleColor.copy(alpha = 0.5f),
                    onClick = onOpenGateway,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Active Node Role: ${role.title}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = role.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusSignalPill(
                            label = role.shortBadge,
                            color = roleColor,
                            pulsing = role == com.example.mesh.HybridNodeRole.GATEWAY,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Offline → Relay → Gateway → Cloud Server",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = ElectricCyan,
                        )
                        Text(
                            text = "${uiState.cloudSync.cloudPackets.size} bridged",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldLink,
                        )
                    }
                }
            }

            // 2x2 Telemetry Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TelemetryMetricTile(
                            title = "Nearby Devices",
                            value = uiState.discoveredPeers.size.toString(),
                            subtitle = if (radio.isDiscovering) "Wi-Fi Direct active" else "Tap to scan",
                            icon = Icons.Default.Devices,
                            accent = ElectricCyan,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tile_nearby_devices"),
                            onClick = onOpenMeshNetwork,
                        )
                        TelemetryMetricTile(
                            title = "Connected Peers",
                            value = uiState.connectedPeerCount.toString(),
                            subtitle = "${uiState.pendingPackets.size} queued packets",
                            icon = Icons.Default.Hub,
                            accent = EmeraldLink,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tile_connected_peers"),
                            onClick = onOpenMeshNetwork,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TelemetryMetricTile(
                            title = "Relay Node",
                            value = if (profile?.isRelayEnabled == true) "ON" else "OFF",
                            subtitle = "TTL max ${profile?.maxHopTtl ?: 5} hops",
                            icon = Icons.Default.Router,
                            accent = if (profile?.isRelayEnabled == true) AmberRelay else Color(0xFF64748B),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tile_relay_status"),
                            onClick = onOpenMeshNetwork,
                        )
                        TelemetryMetricTile(
                            title = "Internet Gateway",
                            value = if (profile?.isGatewayEnabled == true && uiState.hasInternet) "ACTIVE" else "IDLE",
                            subtitle = if (uiState.hasInternet) "Internet ready" else "No Internet",
                            icon = if (uiState.hasInternet) Icons.Default.Wifi else Icons.Default.WifiOff,
                            accent = if (profile?.isGatewayEnabled == true && uiState.hasInternet) SkyPulse else Color(0xFF64748B),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tile_gateway_status"),
                            onClick = onOpenGateway,
                        )
                    }
                }
            }

            // Token Wallet Summary Card
            item {
                MeshPanelCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_wallet_card"),
                    accentColor = AmberRelay.copy(alpha = 0.32f),
                    onClick = onOpenWallet,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(AmberRelay.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalanceWallet,
                                    contentDescription = "Token Wallet",
                                    tint = AmberRelay,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Internal Token Wallet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Pending claims: ${"%.2f".format(uiState.pendingTokenClaims)} MESH (unverified)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${"%.2f".format(uiState.verifiedTokenBalance)}",
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = AmberRelay,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "VERIFIED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Quick Actions Strip
            item {
                Text(
                    text = "Quick Operations",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickActionButton(
                        icon = Icons.AutoMirrored.Filled.Chat,
                        label = "Chats (${uiState.allMessages.map { it.peerMeshId }.distinct().size})",
                        onClick = onOpenChats,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_action_chats"),
                    )
                    QuickActionButton(
                        icon = Icons.Default.Call,
                        label = "Direct Voice",
                        onClick = onOpenCalls,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_action_calls"),
                    )
                    QuickActionButton(
                        icon = Icons.Default.CloudQueue,
                        label = "Gateway",
                        onClick = onOpenGateway,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_action_gateway"),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(74.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}
