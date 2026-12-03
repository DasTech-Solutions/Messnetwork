package com.example.mesh

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class InternetLinkState {
    OFFLINE,
    WIFI,
    CELLULAR,
    OTHER,
}

data class DiscoveredPeer(
    val endpointId: String,
    val deviceName: String,
    val meshIdHint: String,
    val transport: String, // WIFI_DIRECT, LOCAL_NSD, BLE, DIRECT_SOCKET
    val isConnected: Boolean,
    val signalStatus: String,
    val hostAddress: String? = null,
    val isRelayCapable: Boolean = true,
    val isGatewayCapable: Boolean = false,
)

data class HardwareRadioState(
    val internetState: InternetLinkState = InternetLinkState.OFFLINE,
    val isWifiEnabled: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val isBleActive: Boolean = false,
    val isWifiDirectSupported: Boolean = false,
    val isMeshRadioActive: Boolean = false,
    val isDiscovering: Boolean = false,
    val groupOwnerAddress: String? = null,
    val isGroupOwner: Boolean = false,
    val connectedSocketHosts: Int = 0,
    val statusMessage: String = "Mesh radio idle. Tap Start Mesh to scan nearby devices.",
    val missingPermissions: List<String> = emptyList(),
)

interface MeshTransport {
    val radioState: StateFlow<HardwareRadioState>
    val discoveredPeers: StateFlow<List<DiscoveredPeer>>
    val incomingPackets: SharedFlow<Pair<String, MeshPacket>>
    val peerLinkEstablished: SharedFlow<String>

    fun setLocalIdentity(meshId: String)
    fun refreshRadioCapabilities()
    fun startMeshDiscovery(): Result<Unit>
    fun stopMeshDiscovery()
    fun connectToPeer(endpointId: String): Result<Unit>
    fun disconnectAll()
    fun registerPeerMeshRoute(meshId: String, hostAddress: String, displayName: String, relay: Boolean, gateway: Boolean)
    fun resolveHostForPeer(meshId: String): String?
    fun activePeerHosts(): List<String>
    fun sendPacket(packet: MeshPacket, targetHost: String? = null): Boolean
    fun broadcastPacket(packet: MeshPacket, excludeHost: String? = null): Int
    fun release()
}

/**
 * Tri-transport Android local mesh transport:
 * 1. Bluetooth Low Energy (BLE) beacon advertising & scanning for low-power Mesh ID discovery.
 * 2. Wi-Fi Direct (WifiP2pManager) for off-grid device-to-device links without any AP/router.
 * 3. Local DNS-SD / mDNS (NsdManager `_meshconnect._tcp.`) + TCP socket server (port 8988)
 *    for zero-Internet local Wi-Fi / hotspot peer discovery & multi-hop encrypted packet transfer.
 */
class AndroidWirelessTransport(
    private val context: Context,
) : MeshTransport {

    companion object {
        const val MESH_SOCKET_PORT = 8988
        const val NSD_SERVICE_TYPE = "_meshconnect._tcp."
        val MESH_BLE_SERVICE_UUID: ParcelUuid = ParcelUuid(
            UUID.fromString("8F3A4B2C-9E11-4A7D-B2C1-00000000C0DE"),
        )
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val wifiManager =
        appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val bluetoothManager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val wifiP2pManager =
        appContext.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private val nsdManager =
        appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private var wifiP2pChannel: WifiP2pManager.Channel? = null

    private val _radioState = MutableStateFlow(HardwareRadioState())
    override val radioState: StateFlow<HardwareRadioState> = _radioState.asStateFlow()

    private val _discoveredPeers = MutableStateFlow<List<DiscoveredPeer>>(emptyList())
    override val discoveredPeers: StateFlow<List<DiscoveredPeer>> = _discoveredPeers.asStateFlow()

    private val _incomingPackets = MutableSharedFlow<Pair<String, MeshPacket>>(extraBufferCapacity = 64)
    override val incomingPackets: SharedFlow<Pair<String, MeshPacket>> = _incomingPackets.asSharedFlow()

    private val _peerLinkEstablished = MutableSharedFlow<String>(extraBufferCapacity = 16)
    override val peerLinkEstablished: SharedFlow<String> = _peerLinkEstablished.asSharedFlow()

    private var localMeshId: String = "MESH-LOCAL"
    private var receiverRegistered = false
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null

    private var nsdRegisteredName: String? = null
    private var nsdDiscoveryRunning = false

    private var bleScanner: BluetoothLeScanner? = null
    private var bleAdvertiser: BluetoothLeAdvertiser? = null
    private var bleScanning = false
    private var bleAdvertising = false

    private val p2pPeers = ConcurrentHashMap<String, DiscoveredPeer>()
    private val nsdPeers = ConcurrentHashMap<String, DiscoveredPeer>()
    private val blePeers = ConcurrentHashMap<String, DiscoveredPeer>()
    private val meshIdToHost = ConcurrentHashMap<String, String>()
    private val activeHosts = ConcurrentHashMap.newKeySet<String>()

    private val bleAdvertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            bleAdvertising = true
            _radioState.update { it.copy(isBleActive = true) }
        }

        override fun onStartFailure(errorCode: Int) {
            bleAdvertising = false
            _radioState.update { it.copy(isBleActive = bleScanning) }
        }
    }

    private val bleScanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            val scanResult = result ?: return
            val record = scanResult.scanRecord ?: return
            val rawBytes = record.getServiceData(MESH_BLE_SERVICE_UUID)
            val idSuffix = rawBytes?.toString(StandardCharsets.UTF_8)?.trim().orEmpty()
            val candidateMeshId = when {
                idSuffix.startsWith("MESH-") -> idSuffix
                idSuffix.isNotBlank() -> "MESH-$idSuffix"
                else -> "BLE-${scanResult.device?.address?.takeLast(5)?.replace(":", "")?.uppercase() ?: "NODE"}"
            }
            if (candidateMeshId.equals(localMeshId, ignoreCase = true)) return

            val endpointKey = "ble-${scanResult.device?.address ?: candidateMeshId}"
            val knownHost = meshIdToHost[candidateMeshId.uppercase()]
            blePeers[endpointKey] = DiscoveredPeer(
                endpointId = endpointKey,
                deviceName = record.deviceName?.takeIf { it.isNotBlank() } ?: "Mesh BLE Node",
                meshIdHint = candidateMeshId,
                transport = "BLE",
                isConnected = knownHost != null,
                signalStatus = "BLE Beacon (${scanResult.rssi} dBm)",
                hostAddress = knownHost,
            )
            publishMergedPeers()
        }

        override fun onScanFailed(errorCode: Int) {
            bleScanning = false
            _radioState.update { it.copy(isBleActive = bleAdvertising) }
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = updateInternetState()
        override fun onLost(network: Network) = updateInternetState()
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) =
            updateInternetState()
    }

    private val p2pReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                    val enabled = state == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                    _radioState.update {
                        it.copy(
                            isWifiEnabled = enabled,
                            statusMessage = if (enabled) {
                                "Wi-Fi Direct & Local NSD ready"
                            } else {
                                "Wi-Fi disabled — enable Wi-Fi to scan nearby nodes"
                            },
                        )
                    }
                }

                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    val channel = wifiP2pChannel ?: return
                    if (!hasDiscoveryPermissions()) return
                    runCatching {
                        wifiP2pManager?.requestPeers(channel) { peerList ->
                            p2pPeers.clear()
                            peerList.deviceList.forEach { device ->
                                p2pPeers[device.deviceAddress] = DiscoveredPeer(
                                    endpointId = device.deviceAddress,
                                    deviceName = device.deviceName.ifBlank { "Android Node" },
                                    meshIdHint = "P2P-${device.deviceAddress.takeLast(5).replace(":", "").uppercase()}",
                                    transport = "WIFI_DIRECT",
                                    isConnected = device.status == WifiP2pDevice.CONNECTED,
                                    signalStatus = mapP2pStatus(device.status),
                                )
                            }
                            publishMergedPeers()
                        }
                    }
                }

                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    val channel = wifiP2pChannel ?: return
                    runCatching {
                        wifiP2pManager?.requestConnectionInfo(channel) { info ->
                            if (info != null && info.groupFormed) {
                                val host = info.groupOwnerAddress?.hostAddress
                                if (!info.isGroupOwner && !host.isNullOrBlank()) {
                                    activeHosts.add(host)
                                    _peerLinkEstablished.tryEmit(host)
                                }
                                _radioState.update {
                                    it.copy(
                                        groupOwnerAddress = host,
                                        isGroupOwner = info.isGroupOwner,
                                        connectedSocketHosts = activeHosts.size,
                                        statusMessage = if (info.isGroupOwner) {
                                            "Wi-Fi Direct Group Owner ready ($host) — awaiting peer HELLO"
                                        } else {
                                            "Connected to peer Group Owner ($host)"
                                        },
                                    )
                                }
                                startPacketServerIfNeeded()
                            } else {
                                _radioState.update {
                                    it.copy(groupOwnerAddress = null, isGroupOwner = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private val registrationListener = object : NsdManager.RegistrationListener {
        override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
            nsdRegisteredName = serviceInfo.serviceName
        }

        override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
            nsdRegisteredName = null
        }

        override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
    }

    private val discoveryListener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(regType: String) {
            nsdDiscoveryRunning = true
        }

        override fun onServiceFound(service: NsdServiceInfo) {
            if (!service.serviceType.contains("meshconnect")) return
            val expectedLocal = "MeshNode-${localMeshId.takeLast(6)}"
            if (service.serviceName == expectedLocal || service.serviceName == nsdRegisteredName) return
            runCatching {
                @Suppress("DEPRECATION")
                nsdManager?.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        val host = serviceInfo.host?.hostAddress ?: return
                        if (isLocalDeviceIp(host)) return
                        activeHosts.add(host)
                        val peerId = "nsd-$host"
                        val meshHint = serviceInfo.serviceName.removePrefix("MeshNode-")
                        nsdPeers[peerId] = DiscoveredPeer(
                            endpointId = peerId,
                            deviceName = serviceInfo.serviceName,
                            meshIdHint = if (meshHint.startsWith("MESH-")) meshHint else "MESH-$meshHint",
                            transport = "LOCAL_NSD",
                            isConnected = true,
                            signalStatus = "Reachable ($host)",
                            hostAddress = host,
                        )
                        publishMergedPeers()
                        _peerLinkEstablished.tryEmit(host)
                    }
                })
            }
        }

        override fun onServiceLost(service: NsdServiceInfo) {
            val iterator = nsdPeers.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (entry.value.deviceName == service.serviceName) {
                    entry.value.hostAddress?.let { activeHosts.remove(it) }
                    iterator.remove()
                }
            }
            publishMergedPeers()
        }

        override fun onDiscoveryStopped(serviceType: String) {
            nsdDiscoveryRunning = false
        }

        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            nsdDiscoveryRunning = false
        }

        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
            nsdDiscoveryRunning = false
        }
    }

    init {
        wifiP2pChannel = runCatching {
            wifiP2pManager?.initialize(appContext, Looper.getMainLooper(), null)
        }.getOrNull()
        registerNetworkMonitor()
        refreshRadioCapabilities()
    }

    override fun setLocalIdentity(meshId: String) {
        localMeshId = meshId
    }

    private fun registerNetworkMonitor() {
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager?.registerNetworkCallback(request, networkCallback)
        }
        updateInternetState()
    }

    private fun updateInternetState() {
        val state = runCatching {
            val active = connectivityManager?.activeNetwork ?: return@runCatching InternetLinkState.OFFLINE
            val caps = connectivityManager.getNetworkCapabilities(active) ?: return@runCatching InternetLinkState.OFFLINE
            val hasNet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (!hasNet) {
                InternetLinkState.OFFLINE
            } else when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> InternetLinkState.WIFI
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> InternetLinkState.CELLULAR
                else -> InternetLinkState.OTHER
            }
        }.getOrDefault(InternetLinkState.OFFLINE)

        _radioState.update { it.copy(internetState = state) }
    }

    fun getRequiredRuntimePermissions(): List<String> {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.NEARBY_WIFI_DEVICES)
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            perms.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_SCAN)
            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
            perms.add(Manifest.permission.BLUETOOTH_ADVERTISE)
        }
        return perms
    }

    private fun getMissingRuntimePermissions(): List<String> {
        return getRequiredRuntimePermissions().filter { perm ->
            ContextCompat.checkSelfPermission(appContext, perm) != PackageManager.PERMISSION_GRANTED
        }
    }

    private fun hasDiscoveryPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.NEARBY_WIFI_DEVICES,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun hasBleScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_SCAN,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun hasBleAdvertisePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_ADVERTISE,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    override fun refreshRadioCapabilities() {
        updateInternetState()
        val wifiEnabled = runCatching { wifiManager?.isWifiEnabled == true }.getOrDefault(false)
        val btEnabled = runCatching { bluetoothManager?.adapter?.isEnabled == true }.getOrDefault(false)
        val p2pSupported = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT) &&
            wifiP2pManager != null
        val missing = getMissingRuntimePermissions()
        _radioState.update {
            it.copy(
                isWifiEnabled = wifiEnabled,
                isBluetoothEnabled = btEnabled,
                isBleActive = bleScanning || bleAdvertising,
                isWifiDirectSupported = p2pSupported,
                missingPermissions = missing,
                connectedSocketHosts = activeHosts.size,
            )
        }
    }

    @SuppressLint("MissingPermission")
    override fun startMeshDiscovery(): Result<Unit> {
        refreshRadioCapabilities()
        if (!hasDiscoveryPermissions() && !hasBleScanPermission()) {
            val missing = getMissingRuntimePermissions()
            val msg = "Nearby wireless permissions required before scanning."
            _radioState.update { it.copy(statusMessage = msg, missingPermissions = missing) }
            return Result.failure(SecurityException(msg))
        }

        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            }
            runCatching {
                ContextCompat.registerReceiver(
                    appContext,
                    p2pReceiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
                receiverRegistered = true
            }
        }

        startPacketServerIfNeeded()
        startNsdAdvertisingAndDiscovery()
        startBleBeaconAndScan()
        MeshForegroundService.startOrUpdate(
            appContext,
            localMeshId,
            "Scanning BLE, Wi-Fi Direct & Local NSD peers",
        )

        val manager = wifiP2pManager
        val channel = wifiP2pChannel
        if (manager == null || channel == null || !hasDiscoveryPermissions()) {
            _radioState.update {
                it.copy(
                    isMeshRadioActive = true,
                    isDiscovering = nsdDiscoveryRunning || bleScanning,
                    isBleActive = bleScanning || bleAdvertising,
                    statusMessage = if (bleScanning || bleAdvertising) {
                        "BLE Beacon + Local NSD & socket listener active."
                    } else {
                        "Local NSD & socket listener active (Wi-Fi Direct unavailable)."
                    },
                )
            }
            return Result.success(Unit)
        }

        _radioState.update {
            it.copy(
                isMeshRadioActive = true,
                isDiscovering = true,
                isBleActive = bleScanning || bleAdvertising,
                statusMessage = "Scanning BLE, Wi-Fi Direct & Local LAN peers...",
            )
        }

        runCatching {
            manager.discoverPeers(
                channel,
                object : WifiP2pManager.ActionListener {
                    override fun onSuccess() {
                        _radioState.update {
                            it.copy(
                                isDiscovering = true,
                                isBleActive = bleScanning || bleAdvertising,
                                statusMessage = "Mesh radio active — BLE + Wi-Fi Direct + Local NSD listening",
                            )
                        }
                    }

                    override fun onFailure(reasonCode: Int) {
                        val reason = when (reasonCode) {
                            WifiP2pManager.P2P_UNSUPPORTED -> "BLE & Local NSD active (Wi-Fi Direct unsupported)"
                            WifiP2pManager.BUSY -> "Radio busy — BLE & Local NSD listening"
                            else -> "BLE/NSD active • Enable Wi-Fi for P2P peers (code $reasonCode)"
                        }
                        _radioState.update {
                            it.copy(
                                isDiscovering = nsdDiscoveryRunning || bleScanning,
                                isBleActive = bleScanning || bleAdvertising,
                                statusMessage = reason,
                            )
                        }
                    }
                },
            )
        }
        return Result.success(Unit)
    }

    override fun stopMeshDiscovery() {
        val manager = wifiP2pManager
        val channel = wifiP2pChannel
        if (manager != null && channel != null) {
            runCatching { manager.stopPeerDiscovery(channel, null) }
        }
        stopBleBeaconAndScan()
        stopNsd()
        stopPacketServer()
        MeshForegroundService.stop(appContext)
        _radioState.update {
            it.copy(
                isMeshRadioActive = false,
                isDiscovering = false,
                isBleActive = false,
                statusMessage = "Mesh radio stopped by user.",
            )
        }
    }

    @SuppressLint("MissingPermission")
    override fun connectToPeer(endpointId: String): Result<Unit> {
        val nsdPeer = nsdPeers[endpointId]
        if (nsdPeer?.hostAddress != null) {
            activeHosts.add(nsdPeer.hostAddress)
            _peerLinkEstablished.tryEmit(nsdPeer.hostAddress)
            return Result.success(Unit)
        }

        val blePeer = blePeers[endpointId]
        if (blePeer != null) {
            val resolvedHost = blePeer.hostAddress ?: meshIdToHost[blePeer.meshIdHint.uppercase()]
            if (!resolvedHost.isNullOrBlank()) {
                activeHosts.add(resolvedHost)
                _peerLinkEstablished.tryEmit(resolvedHost)
                return Result.success(Unit)
            }
            _radioState.update {
                it.copy(statusMessage = "BLE peer ${blePeer.meshIdHint} detected — keep Wi-Fi Direct or LAN active to open data link.")
            }
            return Result.success(Unit)
        }

        val manager = wifiP2pManager
        val channel = wifiP2pChannel
        if (manager == null || channel == null || !hasDiscoveryPermissions()) {
            return Result.failure(IllegalStateException("Wi-Fi Direct unavailable or permissions missing"))
        }
        val config = WifiP2pConfig().apply {
            deviceAddress = endpointId
        }
        _radioState.update { it.copy(statusMessage = "Requesting Wi-Fi Direct handshake with $endpointId...") }
        manager.connect(
            channel,
            config,
            object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    _radioState.update { it.copy(statusMessage = "Connection invitation sent to peer") }
                }

                override fun onFailure(reason: Int) {
                    _radioState.update { it.copy(statusMessage = "Peer connection failed (code $reason)") }
                }
            },
        )
        return Result.success(Unit)
    }

    override fun disconnectAll() {
        val manager = wifiP2pManager
        val channel = wifiP2pChannel
        if (manager != null && channel != null) {
            runCatching { manager.removeGroup(channel, null) }
        }
        activeHosts.clear()
        meshIdToHost.clear()
        p2pPeers.clear()
        nsdPeers.clear()
        blePeers.clear()
        publishMergedPeers()
        _radioState.update {
            it.copy(groupOwnerAddress = null, isGroupOwner = false, connectedSocketHosts = 0)
        }
    }

    override fun registerPeerMeshRoute(
        meshId: String,
        hostAddress: String,
        displayName: String,
        relay: Boolean,
        gateway: Boolean,
    ) {
        if (hostAddress.isBlank() || isLocalDeviceIp(hostAddress)) return
        meshIdToHost[meshId.uppercase()] = hostAddress
        activeHosts.add(hostAddress)
        val key = "peer-$meshId"
        nsdPeers[key] = DiscoveredPeer(
            endpointId = key,
            deviceName = displayName,
            meshIdHint = meshId,
            transport = "DIRECT_SOCKET",
            isConnected = true,
            signalStatus = "Handshake Verified ($hostAddress)",
            hostAddress = hostAddress,
            isRelayCapable = relay,
            isGatewayCapable = gateway,
        )
        publishMergedPeers()
    }

    override fun resolveHostForPeer(meshId: String): String? =
        meshIdToHost[meshId.uppercase()]

    override fun activePeerHosts(): List<String> =
        activeHosts.filter { !isLocalDeviceIp(it) }

    override fun sendPacket(packet: MeshPacket, targetHost: String?): Boolean {
        val resolvedHost = targetHost
            ?: meshIdToHost[packet.receiverId.uppercase()]
            ?: activePeerHosts().firstOrNull()
            ?: _radioState.value.groupOwnerAddress?.takeUnless { _radioState.value.isGroupOwner }
            ?: return false

        return sendRawPacketToHost(packet, resolvedHost)
    }

    override fun broadcastPacket(packet: MeshPacket, excludeHost: String?): Int {
        val targets = activePeerHosts().filter { it != excludeHost }.toMutableSet()
        val goHost = _radioState.value.groupOwnerAddress
        if (!_radioState.value.isGroupOwner && !goHost.isNullOrBlank() && goHost != excludeHost) {
            targets.add(goHost)
        }
        var sentCount = 0
        for (host in targets) {
            if (sendRawPacketToHost(packet, host)) {
                sentCount++
            }
        }
        return sentCount
    }

    private fun sendRawPacketToHost(packet: MeshPacket, host: String): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, MESH_SOCKET_PORT), 3500)
                val writer = PrintWriter(socket.getOutputStream(), true)
                writer.println(packet.serialize())
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun startBleBeaconAndScan() {
        val adapter = bluetoothManager?.adapter ?: return
        if (!adapter.isEnabled) return

        if (hasBleAdvertisePermission()) {
            runCatching {
                val advertiser = adapter.bluetoothLeAdvertiser
                if (advertiser != null && !bleAdvertising) {
                    bleAdvertiser = advertiser
                    val settings = AdvertiseSettings.Builder()
                        .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
                        .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
                        .setConnectable(false)
                        .build()
                    val shortIdBytes = localMeshId.takeLast(6).toByteArray(StandardCharsets.UTF_8)
                    val data = AdvertiseData.Builder()
                        .setIncludeDeviceName(false)
                        .addServiceUuid(MESH_BLE_SERVICE_UUID)
                        .addServiceData(MESH_BLE_SERVICE_UUID, shortIdBytes)
                        .build()
                    advertiser.startAdvertising(settings, data, bleAdvertiseCallback)
                }
            }
        }

        if (hasBleScanPermission()) {
            runCatching {
                val scanner = adapter.bluetoothLeScanner
                if (scanner != null && !bleScanning) {
                    bleScanner = scanner
                    val filter = ScanFilter.Builder()
                        .setServiceUuid(MESH_BLE_SERVICE_UUID)
                        .build()
                    val settings = ScanSettings.Builder()
                        .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
                        .build()
                    scanner.startScan(listOf(filter), settings, bleScanCallback)
                    bleScanning = true
                    _radioState.update { it.copy(isBleActive = true) }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopBleBeaconAndScan() {
        if (bleScanning) {
            runCatching { bleScanner?.stopScan(bleScanCallback) }
            bleScanning = false
        }
        if (bleAdvertising) {
            runCatching { bleAdvertiser?.stopAdvertising(bleAdvertiseCallback) }
            bleAdvertising = false
        }
        _radioState.update { it.copy(isBleActive = false) }
    }

    private fun startNsdAdvertisingAndDiscovery() {
        val manager = nsdManager ?: return
        runCatching {
            val serviceInfo = NsdServiceInfo().apply {
                serviceName = "MeshNode-${localMeshId.takeLast(6)}"
                serviceType = NSD_SERVICE_TYPE
                port = MESH_SOCKET_PORT
            }
            manager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registrationListener)
        }
        if (!nsdDiscoveryRunning) {
            runCatching {
                manager.discoverServices(NSD_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
            }
        }
    }

    private fun stopNsd() {
        val manager = nsdManager ?: return
        if (nsdRegisteredName != null) {
            runCatching { manager.unregisterService(registrationListener) }
        }
        if (nsdDiscoveryRunning) {
            runCatching { manager.stopServiceDiscovery(discoveryListener) }
        }
    }

    private fun startPacketServerIfNeeded() {
        if (serverJob?.isActive == true) return
        serverJob = scope.launch {
            runCatching {
                val ss = ServerSocket(MESH_SOCKET_PORT)
                serverSocket = ss
                while (isActive && !ss.isClosed) {
                    val client = ss.accept()
                    val remoteHost = client.inetAddress?.hostAddress ?: "peer"
                    if (!isLocalDeviceIp(remoteHost)) {
                        val isNewHost = activeHosts.add(remoteHost)
                        _radioState.update { it.copy(connectedSocketHosts = activeHosts.size) }
                        if (isNewHost) {
                            _peerLinkEstablished.tryEmit(remoteHost)
                        }
                    }
                    launch {
                        runCatching {
                            BufferedReader(InputStreamReader(client.getInputStream())).use { reader ->
                                val line = reader.readLine()
                                if (!line.isNullOrBlank()) {
                                    MeshPacket.deserialize(line)?.let { pkt ->
                                        _incomingPackets.emit(remoteHost to pkt)
                                    }
                                }
                            }
                            client.close()
                        }
                    }
                }
            }
        }
    }

    private fun stopPacketServer() {
        serverJob?.cancel()
        serverJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun publishMergedPeers() {
        val merged = (nsdPeers.values + p2pPeers.values + blePeers.values)
            .sortedByDescending { it.isConnected }
            .distinctBy { it.hostAddress ?: it.meshIdHint.uppercase() }
        _discoveredPeers.value = merged
        _radioState.update {
            it.copy(
                connectedSocketHosts = activeHosts.size,
                isBleActive = bleScanning || bleAdvertising,
                statusMessage = if (merged.isEmpty()) {
                    if (it.isDiscovering) "Scanning BLE, Wi-Fi Direct & LAN nodes (0 found)" else it.statusMessage
                } else {
                    "Discovered ${merged.size} peer(s) • ${activeHosts.size} direct socket link(s)"
                },
            )
        }
        if (_radioState.value.isMeshRadioActive) {
            MeshForegroundService.startOrUpdate(
                appContext,
                localMeshId,
                "${merged.size} peer(s) in range • ${activeHosts.size} active link(s)",
            )
        }
    }

    private fun isLocalDeviceIp(ip: String): Boolean {
        if (ip == "127.0.0.1" || ip == "::1") return true
        return runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList()?.any { iface ->
                iface.inetAddresses.toList().any { addr ->
                    addr is Inet4Address && addr.hostAddress == ip
                }
            } == true
        }.getOrDefault(false)
    }

    override fun release() {
        stopMeshDiscovery()
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(p2pReceiver) }
            receiverRegistered = false
        }
        runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
    }

    private fun mapP2pStatus(status: Int): String = when (status) {
        WifiP2pDevice.CONNECTED -> "Connected"
        WifiP2pDevice.INVITED -> "Invited"
        WifiP2pDevice.AVAILABLE -> "Available"
        WifiP2pDevice.FAILED -> "Failed"
        else -> "Unavailable"
    }
}
