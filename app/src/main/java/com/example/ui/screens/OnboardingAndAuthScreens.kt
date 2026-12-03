package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.UserProfileEntity
import com.example.ui.components.MeshPanelCard
import com.example.ui.components.StatusSignalPill
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldLink
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.NavyDeep

@Composable
fun SplashScreen(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NavyAbyss),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_mesh_hero_bg_1796230406537),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.25f,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            NavyAbyss.copy(alpha = 0.7f),
                            NavyAbyss.copy(alpha = 0.92f),
                        ),
                    ),
                ),
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_mesh_icon_1796230434368),
                contentDescription = "Mesh Connect Logo",
                modifier = Modifier
                    .size(104.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .border(1.5.dp, ElectricCyan.copy(alpha = 0.55f), RoundedCornerShape(28.dp)),
                contentScale = ContentScale.Crop,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "MESH CONNECT",
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "SIM-less Community Mesh Network",
                style = MaterialTheme.typography.bodyMedium,
                color = ElectricCyan,
            )
            Spacer(modifier = Modifier.height(28.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = ElectricCyan,
                strokeWidth = 2.5.dp,
            )
            Spacer(modifier = Modifier.height(36.dp))
            Text(
                text = "BY DAS TECH SOLUTIONS",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF94A3B8),
            )
        }
    }
}

@Composable
fun OnboardingIdentityScreen(
    profile: UserProfileEntity?,
    onCompleteSetup: (displayName: String, username: String, villageArea: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var displayName by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var villageArea by rememberSaveable { mutableStateOf("") }
    var hasEditedUsername by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(NavyAbyss, NavyDeep, NavyAbyss),
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.img_mesh_icon_1796230434368),
                        contentDescription = "Mesh Connect",
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "MESH CONNECT",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "DAS TECH SOLUTIONS",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                        )
                    }
                }
                StatusSignalPill(label = "OFFLINE-FIRST", color = EmeraldLink)
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Step Indicators
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(3) { idx ->
                    Box(
                        modifier = Modifier
                            .height(5.dp)
                            .width(if (idx == step) 36.dp else 14.dp)
                            .clip(CircleShape)
                            .background(
                                if (idx <= step) ElectricCyan else Color(0xFF263E63),
                            ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            when (step) {
                0 -> {
                    Image(
                        painter = painterResource(id = R.drawable.img_mesh_relay_art_1796230404305),
                        contentDescription = "Peer-to-peer phone relay diagram",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.dp, ElectricCyan.copy(alpha = 0.3f), RoundedCornerShape(22.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Spacer(modifier = Modifier.height(22.dp))
                    Text(
                        text = "Communicate Without SIM or Internet",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Every Android phone becomes a peer node. Discover nearby phones over Wi-Fi Direct, send AES-256-GCM encrypted messages, and queue packets with store-and-forward routing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF94A3B8),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    FeatureBulletCard(
                        icon = Icons.Default.Sensors,
                        title = "Direct Local Wireless Links",
                        detail = "Real Wi-Fi Direct discovery and peer-to-peer sockets without mobile data.",
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FeatureBulletCard(
                        icon = Icons.Default.Hub,
                        title = "Multi-Hop Relay Engine",
                        detail = "TTL hop limits, loop protection, and duplicate filtering. Relays never decrypt your chats.",
                    )
                }

                1 -> {
                    Image(
                        painter = painterResource(id = R.drawable.img_mesh_hero_bg_1796230406537),
                        contentDescription = "Community mesh topology",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.dp, ElectricCyan.copy(alpha = 0.3f), RoundedCornerShape(22.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Spacer(modifier = Modifier.height(22.dp))
                    Text(
                        text = "Honest Range & Consent-First Relays",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Mesh range depends on active neighboring devices and physical radio environment. Gateway Mode and Relay Mode are always opt-in with transparent data limits.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF94A3B8),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    FeatureBulletCard(
                        icon = Icons.Default.Lock,
                        title = "End-to-End Encrypted Payloads",
                        detail = "Keys stay inside Android Keystore. Intermediate phones forward opaque ciphertext only.",
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FeatureBulletCard(
                        icon = Icons.Default.VerifiedUser,
                        title = "Zero Fake Connectivity",
                        detail = "Local peer links, mesh hops, and global Internet links are always shown separately.",
                    )
                }

                else -> {
                    Text(
                        text = "Create Your Mesh Profile",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Friends will recognize you by your Name, @username, and Village/Area — your technical Mesh ID works automatically under the hood.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF94A3B8),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(18.dp))

                    val textFieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = Color(0xFF263E63),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = ElectricCyan,
                        unfocusedLabelColor = Color(0xFF94A3B8),
                    )

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { next ->
                            displayName = next
                            if (!hasEditedUsername) {
                                username = com.example.security.MeshIdentityCrypto.normalizeUsername(
                                    raw = "",
                                    fallbackName = next,
                                    meshId = profile?.meshId ?: "MESH-0001",
                                )
                            }
                        },
                        label = { Text("Your Name") },
                        placeholder = { Text("e.g., Rahim Mia / Arjun Das") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_display_name_input"),
                        shape = RoundedCornerShape(14.dp),
                        colors = textFieldColors,
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = username,
                        onValueChange = { next ->
                            hasEditedUsername = true
                            username = next.removePrefix("@").lowercase()
                                .replace(Regex("[^a-z0-9._\\-]"), "")
                                .take(24)
                        },
                        label = { Text("@username (Easy Search Handle)") },
                        placeholder = { Text("e.g., rahim_dhaka") },
                        prefix = { Text("@", color = ElectricCyan) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_username_input"),
                        shape = RoundedCornerShape(14.dp),
                        colors = textFieldColors,
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = villageArea,
                        onValueChange = { villageArea = it.take(80) },
                        label = { Text("Village / Area (Optional)") },
                        placeholder = { Text("e.g., Mirpur, Dhaka / North Village") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_village_area_input"),
                        shape = RoundedCornerShape(14.dp),
                        colors = textFieldColors,
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    MeshPanelCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentColor = ElectricCyan.copy(alpha = 0.28f),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "AUTO-ROUTING HARDWARE KEY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan,
                                )
                                Text(
                                    text = "Node ${profile?.meshId ?: "MESH-INIT"} • Works automatically in background",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = Color(0xFF94A3B8),
                                )
                            }
                            StatusSignalPill(
                                label = if (profile?.hardwareBackedKey == true) "EC-256 KEY" else "LOCAL KEY",
                                color = EmeraldLink,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step-- },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("onboarding_back_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Back")
                    }
                }
                Button(
                    onClick = {
                        if (step < 2) {
                            step++
                        } else {
                            val finalName = displayName.trim().ifBlank { "User ${profile?.meshId?.takeLast(4) ?: "01"}" }
                            val finalHandle = com.example.security.MeshIdentityCrypto.normalizeUsername(
                                raw = username,
                                fallbackName = finalName,
                                meshId = profile?.meshId ?: "MESH-0001",
                            )
                            onCompleteSetup(finalName, finalHandle, villageArea.trim())
                        }
                    },
                    modifier = Modifier
                        .weight(if (step > 0) 1.5f else 1f)
                        .height(52.dp)
                        .testTag(if (step < 2) "onboarding_next_button" else "onboarding_finish_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = NavyAbyss,
                    ),
                ) {
                    Text(
                        text = if (step < 2) "Continue" else "Enter Mesh Network",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureBulletCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    detail: String,
) {
    MeshPanelCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ElectricCyan.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = ElectricCyan,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8),
                )
            }
        }
    }
}
