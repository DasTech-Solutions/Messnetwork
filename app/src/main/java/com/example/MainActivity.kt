package com.example

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.cloud.CloudMeshRepository
import com.example.data.local.MeshDatabase
import com.example.data.repository.MeshRepository
import com.example.mesh.ActiveCallPhase
import com.example.security.MeshIdentityCrypto
import com.example.ui.MeshViewModel
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.auth.signOutGoogle
import com.example.ui.components.MeshQrCodeCard
import com.example.ui.screens.CallsScreen
import com.example.ui.screens.ChatListScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.GatewayDashboardScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.IncomingCallFullView
import com.example.ui.screens.IndividualChatScreen
import com.example.ui.screens.MeshNetworkScreen
import com.example.ui.screens.OnboardingIdentityScreen
import com.example.ui.screens.ProfileAndSettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.WalletScreen
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MeshConnectTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object MeshRoutes {
    const val HOME = "home"
    const val MESH = "mesh"
    const val CHATS = "chats"
    const val CALLS = "calls"
    const val WALLET = "wallet"
    const val PROFILE = "profile"
    const val CONTACTS = "contacts"
    const val GATEWAY = "gateway"
    const val CHAT_DETAIL = "chat/{peerMeshId}"

    fun chatDetail(peerMeshId: String): String = "chat/$peerMeshId"
}

private data class TopNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String,
)

private val primaryNavItems = listOf(
    TopNavItem(MeshRoutes.HOME, "Home", Icons.Default.Home, "nav_home"),
    TopNavItem(MeshRoutes.MESH, "Mesh", Icons.Default.Hub, "nav_mesh"),
    TopNavItem(MeshRoutes.CHATS, "Chats", Icons.AutoMirrored.Filled.Chat, "nav_chats"),
    TopNavItem(MeshRoutes.CALLS, "Calls", Icons.Default.Call, "nav_calls"),
    TopNavItem(MeshRoutes.WALLET, "Wallet", Icons.Default.AccountBalanceWallet, "nav_wallet"),
    TopNavItem(MeshRoutes.PROFILE, "Profile", Icons.Default.Person, "nav_profile"),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MeshConnectAuthGate()
        }
    }
}

@Composable
fun MeshConnectAuthGate() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    // Silently restore an already-authorized Google session if online, without ever blocking offline Device-ID usage
    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope,
            )
        }
    }

    val sessionKey = user?.uid ?: "local_device_session"
    key(sessionKey) {
        val viewModel: MeshViewModel = viewModel(
            key = sessionKey,
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY]) {
                        "APPLICATION_KEY missing from CreationExtras"
                    }
                    val localDb = MeshDatabase.getInstance(app)
                    val cloudRepo = if (user != null) {
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val firestore = FirebaseFirestore.getInstance(databaseId)
                        CloudMeshRepository(firestore)
                    } else {
                        null
                    }
                    MeshViewModel(
                        appContext = app.applicationContext,
                        repository = MeshRepository(localDb, app.applicationContext),
                        cloudRepository = cloudRepo,
                        currentUserId = user?.uid,
                        currentUserEmail = user?.email.orEmpty(),
                    )
                }
            },
        )
        MeshConnectRootApp(viewModel = viewModel)
    }
}

@Composable
fun MeshConnectRootApp(viewModel: MeshViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val useDarkTheme = uiState.profile?.useDarkTheme != false

    MeshConnectTheme(darkTheme = useDarkTheme) {
        if (!uiState.isInitialized) {
            SplashScreen()
            return@MeshConnectTheme
        }

        if (uiState.profile?.hasCompletedOnboarding != true) {
            OnboardingIdentityScreen(
                profile = uiState.profile,
                onCompleteSetup = { name -> viewModel.completeOnboarding(name) },
            )
            return@MeshConnectTheme
        }

        MeshMainScaffold(viewModel = viewModel)
    }
}

@Composable
private fun MeshMainScaffold(viewModel: MeshViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: MeshRoutes.HOME
    val snackbarHostState = remember { SnackbarHostState() }

    var showQrDialog by rememberSaveable { mutableStateOf(false) }
    var pendingCallTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingLocationShare by remember { mutableStateOf<Triple<String, Boolean, String>?>(null) }

    val wirelessPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = {
            viewModel.refreshRadioCapabilities()
            viewModel.startMeshRadio()
        },
    )

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            val target = pendingCallTarget
            pendingCallTarget = null
            if (target != null) {
                if (!granted) {
                    viewModel.showBanner("Microphone permission denied — call running without live mic capture.")
                }
                viewModel.startOfflineVoiceCall(target.first, target.second)
                navController.navigate(MeshRoutes.CALLS) { launchSingleTop = true }
            }
        },
    )

    val locationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { results ->
            val pending = pendingLocationShare
            pendingLocationShare = null
            if (pending != null) {
                val anyGranted = results.values.any { it }
                if (anyGranted) {
                    viewModel.sendEncryptedLocationPin(
                        peerMeshId = pending.first,
                        preferExact = pending.second && (results[Manifest.permission.ACCESS_FINE_LOCATION] == true),
                        label = pending.third,
                    )
                } else {
                    viewModel.showBanner("Location permission denied — no coordinates were accessed or shared.")
                }
            }
        },
    )

    fun toggleMeshWithPermissionCheck() {
        if (uiState.radioState.isMeshRadioActive) {
            viewModel.stopMeshRadio()
        } else {
            val missing = uiState.radioState.missingPermissions
            if (missing.isNotEmpty()) {
                wirelessPermLauncher.launch(missing.toTypedArray())
            } else {
                viewModel.startMeshRadio()
            }
        }
    }

    fun launchOfflineCallWithPermission(peerMeshId: String, peerName: String) {
        if (viewModel.voiceEngine.hasRecordAudioPermission()) {
            viewModel.startOfflineVoiceCall(peerMeshId, peerName)
            navController.navigate(MeshRoutes.CALLS) { launchSingleTop = true }
        } else {
            pendingCallTarget = peerMeshId to peerName
            audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun triggerOptionalGoogleSignIn() {
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                viewModel.showBanner("Google Account linked — Cloud Gateway & Server Wallet active.")
            },
            onAuthError = { msg ->
                viewModel.showBanner(msg)
            },
            scope = scope,
            onAuthCancelled = {
                viewModel.showBanner("Continuing in offline Device-ID mode.")
            },
        )
    }

    fun triggerOptionalGoogleSignIn() {
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                viewModel.showBanner("Google Account linked — Cloud Gateway & Server Wallet active.")
            },
            onAuthError = { msg ->
                viewModel.showBanner(msg)
            },
            scope = scope,
            onAuthCancelled = {
                viewModel.showBanner("Continuing in offline Device-ID mode.")
            },
        )
    }

    fun launchEncryptedLocationShare(peerMeshId: String, preferExact: Boolean, label: String) {
        val hasPerm = if (preferExact) {
            viewModel.locationHelper.hasFinePermission()
        } else {
            viewModel.locationHelper.hasCoarsePermission() || viewModel.locationHelper.hasFinePermission()
        }
        if (hasPerm) {
            viewModel.sendEncryptedLocationPin(peerMeshId, preferExact, label)
        } else {
            pendingLocationShare = Triple(peerMeshId, preferExact, label)
            val perms = if (preferExact) {
                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
            } else {
                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            locationPermLauncher.launch(perms)
        }
    }

    // Global Incoming Call Screen whenever a remote peer sends VOICE_SIGNAL OFFER
    if (uiState.activeCall.phase == ActiveCallPhase.INCOMING) {
        IncomingCallFullView(
            callState = uiState.activeCall,
            onAccept = {
                viewModel.acceptIncomingCall()
                navController.navigate(MeshRoutes.CALLS) { launchSingleTop = true }
            },
            onReject = { viewModel.rejectIncomingCall() },
        )
        return
    }

    LaunchedEffect(uiState.bannerMessage) {
        val msg = uiState.bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val isTopLevelRoute = primaryNavItems.any { it.route == currentRoute }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (isTopLevelRoute && !useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp,
                    ) {
                        primaryNavItems.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = item.label,
                                    )
                                },
                                label = {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan.copy(alpha = 0.16f),
                                ),
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (isTopLevelRoute && useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        primaryNavItems.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan.copy(alpha = 0.16f),
                                ),
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = MeshRoutes.HOME,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        composable(MeshRoutes.HOME) {
                            HomeDashboardScreen(
                                uiState = uiState,
                                onToggleMeshRadio = { toggleMeshWithPermissionCheck() },
                                onOpenMeshNetwork = { navigateTopLevel(MeshRoutes.MESH) },
                                onOpenGateway = { navController.navigate(MeshRoutes.GATEWAY) },
                                onOpenContacts = { navController.navigate(MeshRoutes.CONTACTS) },
                                onOpenChats = { navigateTopLevel(MeshRoutes.CHATS) },
                                onOpenCalls = { navigateTopLevel(MeshRoutes.CALLS) },
                                onOpenWallet = { navigateTopLevel(MeshRoutes.WALLET) },
                                onOpenProfile = { navigateTopLevel(MeshRoutes.PROFILE) },
                                onShowQr = { showQrDialog = true },
                                onCopyMeshId = { id -> viewModel.showBanner("Copied $id to clipboard") },
                            )
                        }

                        composable(MeshRoutes.MESH) {
                            MeshNetworkScreen(
                                uiState = uiState,
                                onToggleMeshRadio = { toggleMeshWithPermissionCheck() },
                                onConnectPeer = { viewModel.connectToPeer(it) },
                                onDisconnectAllPeers = { viewModel.disconnectAllPeers() },
                                onToggleRelay = { viewModel.toggleRelay(it) },
                                onFlushQueue = { viewModel.flushPendingQueue() },
                                onDeletePendingPacket = { viewModel.deletePendingPacket(it) },
                                onRunProtocolSelfTest = { viewModel.runProtocolSelfTest() },
                                onOpenGateway = { navController.navigate(MeshRoutes.GATEWAY) },
                            )
                        }

                        composable(MeshRoutes.CHATS) {
                            ChatListScreen(
                                uiState = uiState,
                                onOpenChat = { peerId -> navController.navigate(MeshRoutes.chatDetail(peerId)) },
                                onOpenContacts = { navController.navigate(MeshRoutes.CONTACTS) },
                                onAddContact = { meshId, name ->
                                    viewModel.addContact(meshId, name) { res ->
                                        res.onSuccess { contact ->
                                            navController.navigate(MeshRoutes.chatDetail(contact.meshId))
                                        }
                                    }
                                },
                            )
                        }

                        composable(
                            route = MeshRoutes.CHAT_DETAIL,
                            arguments = listOf(navArgument("peerMeshId") { type = NavType.StringType }),
                        ) { entry ->
                            val peerId = entry.arguments?.getString("peerMeshId").orEmpty()
                            val messages by viewModel.observeMessagesForPeer(peerId)
                                .collectAsStateWithLifecycle(initialValue = emptyList())
                            val peerContact = uiState.contacts.firstOrNull { it.meshId == peerId }
                            val peerName = peerContact?.displayName ?: peerId
                            IndividualChatScreen(
                                peerMeshId = peerId,
                                peerDisplayName = peerName,
                                hasEcdhKey = peerContact?.publicKeyBase64?.isNotBlank() == true,
                                messages = messages,
                                isDirectPeerConnected = uiState.connectedPeerCount > 0,
                                onBack = { navController.popBackStack() },
                                onSendMessage = { text -> viewModel.sendEncryptedMessage(peerId, text) },
                                onSendLocationPin = { preferExact, label ->
                                    launchEncryptedLocationShare(peerId, preferExact, label)
                                },
                                onRetryMessage = { msgId -> viewModel.retryMessage(msgId) },
                                onClearConversation = { viewModel.clearConversation(peerId) },
                                onStartVoiceCall = { launchOfflineCallWithPermission(peerId, peerName) },
                            )
                        }

                        composable(MeshRoutes.CONTACTS) {
                            ContactsScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onAddContact = { meshId, name -> viewModel.addContact(meshId, name) },
                                onOpenChat = { peerId -> navController.navigate(MeshRoutes.chatDetail(peerId)) },
                                onStartCall = { peerId, name -> launchOfflineCallWithPermission(peerId, name) },
                                onToggleVerified = { id, verified -> viewModel.toggleContactVerified(id, verified) },
                                onToggleBlocked = { id, blocked -> viewModel.toggleContactBlocked(id, blocked) },
                                onDeleteContact = { id -> viewModel.deleteContact(id) },
                                onShowMyQr = { showQrDialog = true },
                            )
                        }

                        composable(MeshRoutes.CALLS) {
                            CallsScreen(
                                uiState = uiState,
                                onStartOfflineCall = { id, name -> launchOfflineCallWithPermission(id, name) },
                                onAcceptCall = { viewModel.acceptIncomingCall() },
                                onRejectCall = { viewModel.rejectIncomingCall() },
                                onToggleMute = { viewModel.toggleCallMute() },
                                onToggleSpeaker = { viewModel.toggleCallSpeaker() },
                                onEndCall = { viewModel.endActiveVoiceCall() },
                                onClearCallHistory = { viewModel.clearCallHistory() },
                                onOpenContacts = { navController.navigate(MeshRoutes.CONTACTS) },
                            )
                        }

                        composable(MeshRoutes.WALLET) {
                            WalletScreen(
                                uiState = uiState,
                                onSyncCloudClaims = { viewModel.syncGatewayBridgeToCloud() },
                                onLinkGoogleAccount = { triggerOptionalGoogleSignIn() },
                            )
                        }

                        composable(MeshRoutes.GATEWAY) {
                            GatewayDashboardScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onToggleGateway = { viewModel.toggleGateway(it) },
                                onLimitChanged = { viewModel.setGatewayDailyLimitMb(it) },
                                onSyncCloudGateway = { viewModel.syncGatewayBridgeToCloud() },
                                onLinkGoogleAccount = { triggerOptionalGoogleSignIn() },
                                onMarkCloudPacketDelivered = { id, hops ->
                                    viewModel.markCloudPacketDelivered(id, hops)
                                },
                            )
                        }

                        composable(MeshRoutes.PROFILE) {
                            ProfileAndSettingsScreen(
                                uiState = uiState,
                                onUpdateDisplayName = { viewModel.updateDisplayName(it) },
                                onPhotoSelected = { uri ->
                                    viewModel.updatePhotoUri(uri.toString())
                                    viewModel.showBanner("Profile avatar updated via Android Photo Picker.")
                                },
                                onToggleRelay = { viewModel.toggleRelay(it) },
                                onSetMaxTtl = { viewModel.setMaxHopTtl(it) },
                                onToggleDarkTheme = { viewModel.toggleDarkTheme(it) },
                                onOpenGateway = { navController.navigate(MeshRoutes.GATEWAY) },
                                onOpenContacts = { navController.navigate(MeshRoutes.CONTACTS) },
                                onLinkGoogleAccount = { triggerOptionalGoogleSignIn() },
                                onSignOut = {
                                    viewModel.stopMeshRadio()
                                    signOutGoogle(credentialManager, scope)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQrDialog) {
        val profile = uiState.profile
        AlertDialog(
            onDismissRequest = { showQrDialog = false },
            title = { Text("Share Your Mesh ID") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    MeshQrCodeCard(
                        meshId = profile?.meshId ?: "MESH-LOCAL",
                        fingerprint = profile?.publicKeyFingerprint ?: "KEY-PENDING",
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Other Mesh Connect users can add this ID or paste your MESHCONNECT| token offline without a SIM card.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val token = MeshIdentityCrypto.buildShareIdentityToken(
                            meshId = profile?.meshId ?: "MESH-LOCAL",
                            publicKeyBase64 = profile?.publicKeyBase64.orEmpty(),
                            displayName = profile?.displayName ?: "Local Node",
                        )
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, token)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share Mesh Identity Token"))
                    },
                ) { Text("Share Token") }
            },
            dismissButton = {
                TextButton(onClick = { showQrDialog = false }) { Text("Done") }
            },
        )
    }
}
