package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.mesh.HardwareRadioState
import com.example.ui.theme.AmberRelay
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldLink
import com.example.ui.theme.NavyAbyss

data class PermissionGroupItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val permissions: List<String>,
    val isGranted: Boolean,
)

object MeshPermissionCatalog {
    fun buildPermissionGroups(context: Context): List<PermissionGroupItem> {
        val nearbyPerms = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }

        val voicePerms = listOf(Manifest.permission.RECORD_AUDIO)

        // Foreground-only encrypted location pin sharing (never background location)
        val locationPerms = listOf(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
        )

        val groups = mutableListOf(
            PermissionGroupItem(
                id = "nearby",
                title = "Nearby Wi-Fi & Bluetooth",
                subtitle = "Discover & connect nearby phones offline (BLE + Wi-Fi Direct)",
                icon = Icons.Default.Sensors,
                permissions = nearbyPerms,
                isGranted = nearbyPerms.all { isPermGranted(context, it) },
            ),
            PermissionGroupItem(
                id = "microphone",
                title = "Microphone (Voice Call)",
                subtitle = "Direct offline phone-to-phone voice calling without SIM",
                icon = Icons.Default.Mic,
                permissions = voicePerms,
                isGranted = voicePerms.all { isPermGranted(context, it) },
            ),
            PermissionGroupItem(
                id = "location",
                title = "Foreground Location Pin",
                subtitle = "Optional opt-in encrypted location sharing (never in background)",
                icon = Icons.Default.LocationOn,
                permissions = locationPerms,
                isGranted = isPermGranted(context, Manifest.permission.ACCESS_COARSE_LOCATION),
            ),
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notifPerms = listOf(Manifest.permission.POST_NOTIFICATIONS)
            groups.add(
                PermissionGroupItem(
                    id = "notifications",
                    title = "Relay Service Notification",
                    subtitle = "Keeps offline Mesh Relay active reliably while chatting",
                    icon = Icons.Default.Notifications,
                    permissions = notifPerms,
                    isGranted = notifPerms.all { isPermGranted(context, it) },
                ),
            )
        }
        return groups
    }

    fun getAllMissingPermissions(context: Context): List<String> {
        return buildPermissionGroups(context)
            .flatMap { it.permissions }
            .distinct()
            .filterNot { isPermGranted(context, it) }
    }

    private fun isPermGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}

@Composable
fun StartupPermissionsDialog(
    radioState: HardwareRadioState,
    permissionGroups: List<PermissionGroupItem>,
    onRequestPermissions: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val missingPerms = permissionGroups
        .filter { !it.isGranted }
        .flatMap { it.permissions }
        .distinct()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Mesh Permissions & Radios",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Enable these permissions so offline Mesh discovery, voice calls & relay work automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                permissionGroups.forEach { group ->
                    PermissionStatusRow(
                        icon = group.icon,
                        title = group.title,
                        subtitle = group.subtitle,
                        isEnabled = group.isGranted,
                        actionLabel = "Allow",
                        testTag = "perm_row_${group.id}",
                        onAction = { onRequestPermissions(group.permissions) },
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Hardware Radios",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan,
                )

                PermissionStatusRow(
                    icon = Icons.Default.Wifi,
                    title = "Wi-Fi Radio",
                    subtitle = if (radioState.isWifiEnabled) "Wi-Fi enabled for Direct & LAN Mesh" else "Turn ON Wi-Fi for peer-to-peer links",
                    isEnabled = radioState.isWifiEnabled,
                    actionLabel = "Turn On",
                    testTag = "radio_row_wifi",
                    onAction = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
                    },
                )

                PermissionStatusRow(
                    icon = Icons.Default.Bluetooth,
                    title = "Bluetooth Radio",
                    subtitle = if (radioState.isBluetoothEnabled) "Bluetooth enabled for BLE beacons" else "Turn ON Bluetooth for low-power discovery",
                    isEnabled = radioState.isBluetoothEnabled,
                    actionLabel = "Turn On",
                    testTag = "radio_row_bluetooth",
                    onAction = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                    },
                )

                if (missingPerms.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = { onRequestPermissions(missingPerms) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = NavyAbyss,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("startup_allow_all_permissions_button"),
                    ) {
                        Text(
                            text = "Allow All Permissions & Start Mesh",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("startup_permissions_done_button"),
            ) {
                Text(if (missingPerms.isEmpty()) "Done" else "Later")
            }
        },
        dismissButton = {
            if (missingPerms.isNotEmpty()) {
                TextButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier.testTag("startup_open_app_settings_button"),
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("App Settings")
                }
            }
        },
    )
}

@Composable
private fun PermissionStatusRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isEnabled: Boolean,
    actionLabel: String,
    testTag: String,
    onAction: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isEnabled) EmeraldLink else AmberRelay,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (isEnabled) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "$title enabled",
                    tint = EmeraldLink,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                OutlinedButton(
                    onClick = onAction,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag(testTag),
                ) {
                    Text(actionLabel, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
