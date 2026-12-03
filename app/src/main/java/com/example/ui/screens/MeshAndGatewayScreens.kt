package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mesh.InternetLinkState
import com.example.ui.MeshUiState
import com.example.ui.components.MeshEmptyState
import com.example.ui.components.MeshPanelCard
import com.example.ui.components.MeshTopologyRadar
import com.example.ui.components.StatusSignalPill
import com.example.ui.theme.AmberRelay
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldLink
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.SkyPulse
import kotlin.math.roundToInt

@Composable
fun MeshNetworkScreen(
    uiState: MeshUiState,
    onToggleMeshRadio: () -> Unit,
    onConnectPeer: (String) -> Unit,
    onDisconnectAllPeers: () -> Unit,
    onToggleRelay: (Boolean) -> Unit,
    onFlushQueue: () -> Unit,
    onDeletePendingPacket: (String) -> Unit,
    onRunProtocolSelfTest: () -> Unit,
    onOpenGateway: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val profile = uiState.profile
    val radio = uiState.radioState

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Mesh Network & Nearby",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "BLE + Wi-Fi Direct + Local NSD • Multi-Hop Router • Queue",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenGateway,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("mesh_open_gateway_button"),
                    ) {
                        Text("Gateway", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Live Topology Radar
            item {
                MeshTopologyRadar(
                    localMeshId = profile?.meshId ?: "MESH-LOCAL",
                    isRadioActive = radio.isMeshRadioActive,
                    isDiscovering = radio.isDiscovering,
                    peers = uiState.discoveredPeers,
                )
            }

            // Wireless Hardware Readiness & Scan Toggle
            item {
                MeshPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Wireless Transport Status",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusSignalPill(
                                label = when {
                                    radio.isBleActive -> "BLE SCAN"
                                    radio.isBluetoothEnabled -> "BLE ON"
                                    else -> "BLE OFF"
                                },
                                color = when {
                                    radio.isBleActive -> ElectricCyan
                                    radio.isBluetoothEnabled -> EmeraldLink
                                    else -> RoseAlert
                                },
                            )
                            StatusSignalPill(
                                label = if (radio.isWifiEnabled) "WI-FI ON" else "WI-FI OFF",
                                color = if (radio.isWifiEnabled) EmeraldLink else RoseAlert,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = radio.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onToggleMeshRadio,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mesh_scan_toggle_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (radio.isMeshRadioActive) RoseAlert else ElectricCyan,
                                contentColor = if (radio.isMeshRadioActive) MaterialTheme.colorScheme.onError else NavyAbyss,
                            ),
                        ) {
                            Icon(Icons.Default.Sensors, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (radio.isMeshRadioActive) "Stop Radio" else "Start Mesh")
                        }
                        OutlinedButton(
                            onClick = onFlushQueue,
                            modifier = Modifier.testTag("mesh_flush_queue_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Flush")
                        }
                        if (uiState.connectedPeerCount > 0) {
                            IconButton(
                                onClick = onDisconnectAllPeers,
                                modifier = Modifier.testTag("mesh_disconnect_all_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LinkOff,
                                    contentDescription = "Disconnect active peer links",
                                    tint = RoseAlert,
                                )
                            }
                        }
                    }
                    if (!radio.isWifiEnabled) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Device Wi-Fi Settings")
                        }
                    }
                }
            }

            // Discovered Physical Peers
            item {
                Text(
                    text = "Nearby Physical Peers (${uiState.discoveredPeers.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            if (uiState.discoveredPeers.isEmpty()) {
                item {
                    MeshEmptyState(
                        icon = Icons.Default.Sensors,
                        title = "No Nearby Devices Detected Yet",
                        subtitle = "Install Mesh Connect on 2–3 physical Android phones (no SIM needed), turn on Wi-Fi + Bluetooth, and tap Start Mesh on each device. Emulators cannot detect physical RF peers.",
                        actionLabel = if (radio.isMeshRadioActive) "Rescan Now" else "Start Mesh Radio",
                        actionTag = "mesh_empty_scan_cta",
                        onAction = onToggleMeshRadio,
                    )
                }
            } else {
                items(uiState.discoveredPeers, key = { it.endpointId }) { peer ->
                    MeshPanelCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentColor = if (peer.isConnected) EmeraldLink.copy(alpha = 0.5f) else SkyPulse.copy(alpha = 0.3f),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = peer.deviceName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${peer.meshIdHint} • ${peer.transport} • ${peer.signalStatus}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Button(
                                onClick = { onConnectPeer(peer.endpointId) },
                                enabled = !peer.isConnected,
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (peer.isConnected) "Linked" else "Connect")
                            }
                        }
                    }
                }
            }

            // Multi-Hop Relay Control & Router Telemetry
            item {
                MeshPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = AmberRelay.copy(alpha = 0.35f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Router, contentDescription = null, tint = AmberRelay)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Multi-Hop Relay Forwarding",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Forwards encrypted packets (relays never read payload)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = profile?.isRelayEnabled == true,
                            onCheckedChange = onToggleRelay,
                            modifier = Modifier.testTag("mesh_relay_switch"),
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        MiniRouterStat("Processed", uiState.routerStats.packetsProcessed.toString())
                        MiniRouterStat("Relayed", uiState.routerStats.packetsRelayed.toString())
                        MiniRouterStat("Dup Dropped", uiState.routerStats.duplicatesRejected.toString())
                        MiniRouterStat("Routes", uiState.activeRoutes.size.toString())
                    }

                    if (uiState.activeRoutes.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Learned Route Table:",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                        )
                        uiState.activeRoutes.take(4).forEach { route ->
                            Text(
                                text = "• ${route.destinationMeshId} via ${route.nextHopEndpointId} (${route.hopCount} hop)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onRunProtocolSelfTest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mesh_loopback_selftest_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Default.BugReport, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Run Local E2EE & Multi-Hop Loopback Self-Test")
                    }

                    uiState.lastDiagnostic?.let { diag ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Self-Test [${diag.packetId}]: ${diag.summary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldLink,
                        )
                    }
                }
            }

            // 3-Phone Field Test Guide
            item {
                MeshPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = SkyPulse.copy(alpha = 0.35f),
                ) {
                    Text(
                        text = "3-Phone Multi-Hop Prototype Guide (A → B → C)",
                        style = MaterialTheme.typography.titleSmall,
                        color = SkyPulse,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "1. Phone A (Offline Edge): Turn off mobile data, add Phone C's Mesh ID, tap Start Mesh.\n2. Phone B (Middle Relay): Keep Relay Mode ON and stay in Wi-Fi/BLE range of A & C.\n3. Phone C (Online Gateway): Keep Internet + Gateway ON to receive relayed messages or bridge packets to Cloud Server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 3-Phone Field Test Guide
            item {
                MeshPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = SkyPulse.copy(alpha = 0.35f),
                ) {
                    Text(
                        text = "3-Phone Multi-Hop Prototype Guide (A → B → C)",
                        style = MaterialTheme.typography.titleSmall,
                        color = SkyPulse,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "1. Phone A (Offline Edge): Turn off mobile data, add Phone C's Mesh ID, tap Start Mesh.\n2. Phone B (Middle Relay): Keep Relay Mode ON and stay in Wi-Fi/BLE range of A & C.\n3. Phone C (Online Gateway): Keep Internet + Gateway ON to receive relayed messages or bridge packets to Cloud Server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Store-and-Forward Queue
            item {
                Text(
                    text = "Store-and-Forward Queue (${uiState.pendingPackets.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            if (uiState.pendingPackets.isEmpty()) {
                item {
                    MeshPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No queued outbound or relay packets waiting in Room storage. Messages sent while offline are encrypted and persisted here automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(uiState.pendingPackets, key = { it.packetId }) { pkt ->
                    MeshPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "To ${pkt.destinationMeshId} • ${pkt.messageType}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "TTL: ${pkt.ttl} • Hops: ${pkt.hopCount} • Retries: ${pkt.retryCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberRelay,
                                )
                            }
                            IconButton(onClick = { onDeletePendingPacket(pkt.packetId) }) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Discard queued packet",
                                    tint = RoseAlert,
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
private fun MiniRouterStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
            color = ElectricCyan,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun GatewayDashboardScreen(
    uiState: MeshUiState,
    onBack: () -> Unit,
    onToggleGateway: (Boolean) -> Unit,
    onLimitChanged: (Int) -> Unit,
    onSyncCloudGateway: () -> Unit,
    onLinkGoogleAccount: () -> Unit,
    onMarkCloudPacketDelivered: (packetId: String, hopCount: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val profile = uiState.profile
    val internet = uiState.radioState.internetState
    val limitMb = profile?.gatewayDailyLimitMb ?: 100
    val usedMb = (profile?.gatewayUsedKb ?: 0L) / 1024f
    val progress = (usedMb / limitMb.coerceAtLeast(1)).coerceIn(0f, 1f)
    val cloud = uiState.cloudSync

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("gateway_back_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = "Internet Gateway Console",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Hybrid Mesh ↔ Cloud Server Bridge (${uiState.hybridRole.title})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                MeshPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = if (uiState.hasInternet) SkyPulse.copy(alpha = 0.45f) else RoseAlert.copy(alpha = 0.4f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (uiState.hasInternet) Icons.Default.Wifi else Icons.Default.WifiOff,
                                contentDescription = null,
                                tint = if (uiState.hasInternet) SkyPulse else RoseAlert,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Device Internet Uplink",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = when (internet) {
                                        InternetLinkState.WIFI -> "Connected via Wi-Fi (Ready to bridge to Cloud Server)"
                                        InternetLinkState.CELLULAR -> "Connected via Mobile Data (Watch daily cap)"
                                        InternetLinkState.OTHER -> "Active Internet Uplink"
                                        InternetLinkState.OFFLINE -> "No Internet — Acting as ${uiState.hybridRole.title}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        StatusSignalPill(
                            label = if (uiState.hasInternet) "UPLINK OK" else "OFFLINE",
                            color = if (uiState.hasInternet) EmeraldLink else RoseAlert,
                        )
                    }
                }
            }

            item {
                MeshPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Enable Gateway User Mode",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Forwards ONLY AES-256-GCM encrypted Mesh Connect app packets to Cloud Server. Never opens general tethering.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = profile?.isGatewayEnabled == true,
                            onCheckedChange = onToggleGateway,
                            modifier = Modifier.testTag("gateway_consent_switch"),
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Daily Data Allowance",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "$limitMb MB / day",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = ElectricCyan,
                        )
                    }
                    Slider(
                        value = limitMb.toFloat(),
                        onValueChange = { onLimitChanged((it / 10f).roundToInt() * 10) },
                        valueRange = 10f..500f,
                        modifier = Modifier.testTag("gateway_limit_slider"),
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),
                        color = ElectricCyan,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Forwarded today: ${"%.2f".format(usedMb)} MB of $limitMb MB • Local queue: ${uiState.pendingPackets.size} • Cloud bridged: ${cloud.cloudPackets.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Live Cloud Server Bridge Card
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
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, tint = SkyPulse)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Cloud Server Bridge (Firestore)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (cloud.isSignedIn) {
                                        cloud.userEmail.ifBlank { "Authenticated Gateway Session" }
                                    } else {
                                        "Optional: Link Google Account to upload offline mesh envelopes"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (cloud.isSignedIn) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        StatusSignalPill(
                            label = when {
                                !cloud.isSignedIn -> "UNLINKED"
                                cloud.cloudProfile != null -> "CONNECTED"
                                else -> "READY"
                            },
                            color = when {
                                !cloud.isSignedIn -> AmberRelay
                                cloud.cloudProfile != null -> EmeraldLink
                                else -> SkyPulse
                            },
                        )
                    }
                    if (!cloud.cloudError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Sync notice: ${cloud.cloudError}",
                            style = MaterialTheme.typography.labelSmall,
                            color = RoseAlert,
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    if (cloud.isSignedIn) {
                        Button(
                            onClick = onSyncCloudGateway,
                            enabled = !cloud.isSyncing && uiState.hasInternet,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = NavyAbyss,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gateway_sync_cloud_button"),
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (cloud.isSyncing) "Syncing Encrypted Envelopes..."
                                else "Bridge Queued Packets & Sync Cloud Server",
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
                                .testTag("gateway_link_google_button"),
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sign in with Google to Connect Cloud Server")
                        }
                    }
                }
            }

            if (cloud.cloudPackets.isNotEmpty()) {
                item {
                    Text(
                        text = "Cloud-Bridged Encrypted Packets (${cloud.cloudPackets.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                items(cloud.cloudPackets, key = { it.id }) { pkt ->
                    MeshPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${pkt.senderMeshId} → ${pkt.receiverMeshId}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${pkt.packetType} • ${pkt.status} • Hops: ${pkt.hopCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (pkt.status == "DELIVERED_MESH") EmeraldLink else AmberRelay,
                                )
                            }
                            if (pkt.status == "QUEUED_CLOUD") {
                                OutlinedButton(
                                    onClick = { onMarkCloudPacketDelivered(pkt.id, (pkt.hopCount + 1L).toInt()) },
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text("Mark Delivered", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }

            item {
                MeshPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = EmeraldLink.copy(alpha = 0.35f),
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = EmeraldLink,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Honest RF Range & Zero-Knowledge Forwarding",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "A phone's Bluetooth/Wi-Fi Direct cannot directly reach 10–100 km alone. Long-distance village coverage works through intermediate Relay phones or dedicated relay nodes forming a hop chain to a Gateway User with Internet. All payloads remain AES-256-GCM encrypted end-to-end.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
