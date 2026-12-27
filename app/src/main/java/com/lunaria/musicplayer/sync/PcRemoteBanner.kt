package com.lunaria.musicplayer.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lunaria.musicplayer.ui.theme.BackgroundDark
import com.lunaria.musicplayer.ui.theme.PrimaryGlow
import com.lunaria.musicplayer.ui.theme.SecondaryAccent
import com.lunaria.musicplayer.ui.theme.SurfaceDark

/**
 * Compact status chip for browsing screens (Online / Sync).
 * Now Playing uses [PcRemoteToggleButton] as a glowing control badge instead.
 */
@Composable
fun PcRemoteBanner(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val active by PcRemoteManager.isActive.collectAsState()
    val desktopName by PcRemoteManager.desktopName.collectAsState()
    val error by PcRemoteManager.lastError.collectAsState()

    if (!active) return

    val label = desktopName?.takeIf { it.isNotBlank() } ?: "Desktop"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(BackgroundDark.copy(alpha = 0.88f))
            .border(1.dp, SecondaryAccent.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
            .clickable { PcRemoteManager.setActive(context, false) }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .shadow(10.dp, CircleShape, spotColor = SecondaryAccent)
                    .clip(CircleShape)
                    .background(SecondaryAccent.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Computer,
                    contentDescription = null,
                    tint = SecondaryAccent,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = if (error != null) {
                    "Desktop unreachable — tap for Phone"
                } else {
                    "Output: $label — tap for Phone"
                },
                color = PrimaryGlow,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                Icons.Default.Smartphone,
                contentDescription = "Switch to Phone",
                tint = SecondaryAccent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Phone",
                color = SecondaryAccent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * Tiny glowing computer overlay for album-art corners (Now Playing + Mini Player).
 * Tap switches playback back to the phone.
 */
@Composable
fun PcOutputArtBadge(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val active by PcRemoteManager.isActive.collectAsState()
    if (!active) return

    Box(
        modifier = modifier
            .size(28.dp)
            .shadow(12.dp, CircleShape, spotColor = SecondaryAccent, ambientColor = PrimaryGlow)
            .clip(CircleShape)
            .background(SurfaceDark.copy(alpha = 0.92f))
            .border(1.4.dp, SecondaryAccent, CircleShape)
            .clickable { PcRemoteManager.setActive(context, false) },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Computer,
            contentDescription = "Playing on Desktop — tap for Phone",
            tint = SecondaryAccent,
            modifier = Modifier.fillMaxSize(0.58f),
        )
    }
}
