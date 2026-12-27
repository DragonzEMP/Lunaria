package com.lunaria.musicplayer.sync

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lunaria.musicplayer.ui.theme.BackgroundDark
import com.lunaria.musicplayer.ui.theme.MetallicMuted
import com.lunaria.musicplayer.ui.theme.MetallicText
import com.lunaria.musicplayer.ui.theme.SecondaryAccent
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material3.Icon
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SyncScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val repo = remember { SyncRepository(context) }
    val scope = rememberCoroutineScope()

    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf(SyncRepository.DEFAULT_PORT.toString()) }
    var pin by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Not paired") }
    var busy by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }

    val cameraPermission = rememberCameraPermissionLauncher(
        onGranted = { scanning = true },
        onDenied = {
            status = "Camera permission is needed to scan the Desktop QR. You can still type IP + PIN below."
        },
    )

    LaunchedEffect(Unit) {
        val cfg = repo.getPairingConfig()
        if (cfg != null) {
            host = cfg.host
            port = cfg.port.toString()
            status = "Paired with ${cfg.host}:${cfg.port}"
            repo.getLastSyncAt()?.let { at ->
                status += " · Last sync ${formatInstant(at)}"
            }
        }
    }

    fun pairAndSync(h: String, p: Int, code: String, fromQr: Boolean) {
        scope.launch {
            busy = true
            status = if (fromQr) "QR detected · pairing…" else "Pairing…"
            val pair = repo.savePairing(
                host = h,
                port = p,
                pin = code,
                deviceName = "Lunaria Android",
            )
            pair.fold(
                onSuccess = {
                    status = "Paired · syncing…"
                    val sync = repo.syncNow()
                    status = sync.fold(
                        onSuccess = { "Synced just now" },
                        onFailure = { friendlyUnreachable(it.message) },
                    )
                },
                onFailure = { status = friendlyUnreachable(it.message) },
            )
            busy = false
        }
    }

    if (scanning) {
        QrScannerOverlay(
            onClose = { scanning = false },
            onPayload = { payload ->
                scanning = false
                host = payload.host
                port = payload.port.toString()
                pin = payload.pin
                pairAndSync(payload.host, payload.port, payload.pin, fromQr = true)
            },
            modifier = Modifier.fillMaxSize(),
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(16.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = SecondaryAccent)
        }
        Text(
            "Sync with Desktop",
            color = MetallicText,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            "Same Wi‑Fi only · HTTP port ${SyncRepository.DEFAULT_PORT}",
            color = MetallicMuted,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                if (hasCameraPermission(context)) {
                    scanning = true
                } else {
                    cameraPermission.launch(Manifest.permission.CAMERA)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
        ) {
            Row {
                Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Scan QR Code")
            }
        }
        Text(
            "Scan the QR on Desktop (Wi‑Fi Sync). Invalid codes and offline PCs get a clear message.",
            color = MetallicMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
        )

        Text("Or enter manually", color = MetallicMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = host,
            onValueChange = { host = it },
            label = { Text("PC LAN IP") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = port,
            onValueChange = { port = it.filter { c -> c.isDigit() } },
            label = { Text("Port") },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = { if (it.length <= 4) pin = it.filter { c -> c.isDigit() } },
            label = { Text("4-digit PIN (from Desktop)") },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
        )
        Spacer(Modifier.height(12.dp))

        Text(status, color = SecondaryAccent, fontSize = 13.sp)
        if (busy) {
            Spacer(Modifier.height(8.dp))
            CircularProgressIndicator(color = SecondaryAccent)
        }
        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                pairAndSync(host, port.toIntOrNull() ?: SyncRepository.DEFAULT_PORT, pin, fromQr = false)
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy && host.isNotBlank() && pin.length == 4,
        ) { Text("Pair") }

        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                scope.launch {
                    busy = true
                    status = "Syncing…"
                    val result = repo.syncNow()
                    status = result.fold(
                        onSuccess = { "Synced just now" },
                        onFailure = { friendlyUnreachable(it.message) },
                    )
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
        ) { Text("Sync Now") }

        Spacer(Modifier.height(12.dp))
        val pcRemote by PcRemoteManager.isActive.collectAsState()
        PcRemoteBanner()
        OutlinedButton(
            onClick = {
                scope.launch {
                    val cfg = repo.getPairingConfig()
                    if (cfg == null) {
                        status = "Pair first to use Play on PC"
                        return@launch
                    }
                    PcRemoteManager.setActive(context, !pcRemote)
                    status = if (!pcRemote) "Play on PC enabled" else "Switched back to Phone"
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
        ) {
            Icon(Icons.Filled.Computer, contentDescription = null, tint = SecondaryAccent)
            Spacer(Modifier.width(8.dp))
            Text(if (pcRemote) "Switch playback to Phone" else "Play on PC (Desktop speaker)")
        }
    }
}

private fun friendlyUnreachable(message: String?): String {
    val msg = message.orEmpty()
    return when {
        msg.contains("unreachable", true) ||
            msg.contains("failed to connect", true) ||
            msg.contains("Failed to connect", true) ||
            msg.contains("timed out", true) ||
            msg.contains("ECONNREFUSED", true) ||
            msg.contains("Unable to resolve", true) ->
            "Desktop unreachable — same Wi‑Fi? Firewall allowing TCP ${SyncRepository.DEFAULT_PORT}?"
        msg.isBlank() -> "Pairing failed"
        else -> msg
    }
}

private fun formatInstant(iso: String): String = try {
    val i = Instant.parse(iso)
    i.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d, HH:mm"))
} catch (_: Exception) {
    iso
}
