package com.lunaria.musicplayer.sync

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lunaria.musicplayer.ui.theme.PrimaryGlow
import com.lunaria.musicplayer.ui.theme.SecondaryAccent
import com.lunaria.musicplayer.ui.theme.SurfaceDark
import kotlinx.coroutines.launch

/**
 * Glowing PC / Desktop output badge.
 * Active (audio on PC): accent-lit computer icon — tap to switch back to Phone.
 * Inactive: muted laptop — tap to play on PC (requires pairing).
 */
@Composable
fun PcRemoteToggleButton(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val active by PcRemoteManager.isActive.collectAsState()
    val syncRepo = remember { SyncRepository(context) }

    IconButton(
        onClick = {
            scope.launch {
                val cfg = syncRepo.getPairingConfig()
                if (cfg == null) {
                    Toast.makeText(context, "Pair with Desktop first (Sync)", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val next = !active
                PcRemoteManager.setActive(context, next)
                Toast.makeText(
                    context,
                    if (next) "Playing on Desktop" else "Switched back to Phone",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        },
        modifier = modifier
            .size(42.dp)
            .shadow(
                elevation = if (active) 16.dp else 0.dp,
                shape = CircleShape,
                spotColor = SecondaryAccent,
                ambientColor = PrimaryGlow,
            )
            .clip(CircleShape)
            .background(
                if (active) SecondaryAccent.copy(alpha = 0.22f) else SurfaceDark.copy(alpha = 0.8f)
            )
            .border(
                width = if (active) 1.6.dp else 1.dp,
                color = if (active) SecondaryAccent else PrimaryGlow.copy(alpha = 0.35f),
                shape = CircleShape,
            ),
        enabled = enabled,
    ) {
        Icon(
            imageVector = if (active) Icons.Default.Computer else Icons.Default.Laptop,
            contentDescription = if (active) {
                "Listening on Desktop — tap to play on Phone"
            } else {
                "Play on PC"
            },
            tint = if (active) SecondaryAccent else PrimaryGlow,
            modifier = Modifier.size(22.dp),
        )
    }
}
