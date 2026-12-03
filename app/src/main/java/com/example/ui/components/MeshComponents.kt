package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mesh.DiscoveredPeer
import com.example.security.QrMatrixGenerator
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldLink
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.SkyPulse
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun MeshPanelCard(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.outlineVariant,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, accentColor),
            tonalElevation = 2.dp,
        ) {
            Column(modifier = Modifier.padding(16.dp), content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, accentColor),
            tonalElevation = 2.dp,
        ) {
            Column(modifier = Modifier.padding(16.dp), content = content)
        }
    }
}

@Composable
fun StatusSignalPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    pulsing: Boolean = false,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pill_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = if (pulsing) 0.35f else 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = pulseAlpha)),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun TelemetryMetricTile(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    MeshPanelCard(
        modifier = modifier,
        accentColor = accent.copy(alpha = 0.28f),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MeshEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    actionTag: String = "empty_action_button",
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    MeshPanelCard(
        modifier = modifier.fillMaxWidth(),
        accentColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                                Color.Transparent,
                            ),
                        ),
                    )
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onAction,
                    modifier = Modifier.testTag(actionTag),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text(text = actionLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun MeshQrCodeCard(
    meshId: String,
    fingerprint: String,
    modifier: Modifier = Modifier,
    qrPayload: String = "MESHCONNECT|$meshId|$fingerprint",
    displayName: String = "",
    username: String = "",
    villageArea: String = "",
) {
    val matrix = remember(qrPayload) {
        QrMatrixGenerator.generateMatrix(qrPayload, size = 0)
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            modifier = Modifier
                .size(216.dp)
                .aspectRatio(1f),
        ) {
            val rows = matrix.size
            val cols = if (rows > 0) matrix[0].size else 0
            if (rows > 0 && cols > 0) {
                val cellW = size.width / cols
                val cellH = size.height / rows
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        if (matrix[r][c]) {
                            drawRect(
                                color = Color.Black,
                                topLeft = Offset(c * cellW, r * cellH),
                                size = Size(cellW + 0.6f, cellH + 0.6f),
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (displayName.isNotBlank()) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleMedium,
                color = NavyAbyss,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val handleLine = buildString {
            if (username.isNotBlank()) append("@${username.removePrefix("@")}")
            if (villageArea.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append(villageArea)
            }
        }
        if (handleLine.isNotBlank()) {
            Text(
                text = handleLine,
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF0284C7),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Node $meshId • ${fingerprint.take(11)}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = Color(0xFF64748B),
        )
    }
}

@Composable
fun MeshTopologyRadar(
    localMeshId: String,
    isRadioActive: Boolean,
    isDiscovering: Boolean,
    peers: List<DiscoveredPeer>,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "radar_sweep")
    val pulseRadius by infinite.animateFloat(
        initialValue = 0.18f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_radius",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF0E2942),
                        NavyAbyss,
                    ),
                ),
            )
            .border(
                1.dp,
                if (isRadioActive) ElectricCyan.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(20.dp),
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = minOf(size.width, size.height) * 0.44f

            // Concentric range rings
            listOf(0.35f, 0.68f, 1f).forEach { factor ->
                drawCircle(
                    color = ElectricCyan.copy(alpha = 0.14f),
                    radius = maxR * factor,
                    center = center,
                    style = Stroke(
                        width = 1.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                    ),
                )
            }

            // Animated scan wave when active
            if (isRadioActive && isDiscovering) {
                drawCircle(
                    color = ElectricCyan.copy(alpha = (1f - pulseRadius) * 0.45f),
                    radius = maxR * pulseRadius,
                    center = center,
                    style = Stroke(width = 3f),
                )
            }

            // Discovered physical peer nodes
            peers.forEachIndexed { index, peer ->
                val angle = (2.0 * PI * index / peers.size.coerceAtLeast(1)) - PI / 4
                val dist = if (peer.isConnected) maxR * 0.52f else maxR * 0.82f
                val nodePos = Offset(
                    x = center.x + (cos(angle) * dist).toFloat(),
                    y = center.y + (sin(angle) * dist).toFloat(),
                )
                val linkColor = if (peer.isConnected) EmeraldLink else SkyPulse

                drawLine(
                    color = linkColor.copy(alpha = 0.65f),
                    start = center,
                    end = nodePos,
                    strokeWidth = if (peer.isConnected) 3.5f else 2f,
                    pathEffect = if (peer.isConnected) null else PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                )
                drawCircle(color = linkColor.copy(alpha = 0.25f), radius = 20f, center = nodePos)
                drawCircle(color = linkColor, radius = 9f, center = nodePos)
            }

            // Local Node (Center)
            drawCircle(
                color = if (isRadioActive) ElectricCyan.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.1f),
                radius = 28f,
                center = center,
            )
            drawCircle(
                color = if (isRadioActive) ElectricCyan else Color(0xFF64748B),
                radius = 12f,
                center = center,
            )
        }

        // Corner labels
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp),
        ) {
            Text(
                text = "LOCAL NODE",
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCyan,
            )
            Text(
                text = localMeshId,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = Color.White,
            )
        }

        StatusSignalPill(
            label = when {
                peers.any { it.isConnected } -> "${peers.count { it.isConnected }} DIRECT LINK"
                isDiscovering -> "SCANNING RF"
                isRadioActive -> "STANDBY"
                else -> "RADIO OFF"
            },
            color = when {
                peers.any { it.isConnected } -> EmeraldLink
                isDiscovering -> ElectricCyan
                else -> Color(0xFF94A3B8)
            },
            pulsing = isDiscovering,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp),
        )

        Text(
            text = if (peers.isEmpty()) {
                "0 physical peers detected in local Wi-Fi Direct range"
            } else {
                "${peers.size} physical peer(s) observed in local range"
            },
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF94A3B8),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp),
        )
    }
}
