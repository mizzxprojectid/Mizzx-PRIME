package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.adb.AdbConnectionState
import com.example.adb.DiscoveredAdbService
import com.example.ui.PairingUiState

@Composable
fun WirelessDebugScreen(
    connectionState: AdbConnectionState,
    services: List<DiscoveredAdbService>,
    isDiscovering: Boolean,
    pairingState: PairingUiState,
    activity: List<String>,
    onBack: () -> Unit,
    onStartDiscovery: () -> Unit,
    onRestartDiscovery: () -> Unit,
    onOpenDeveloperSettings: () -> Unit,
    onSendPairingNotification: () -> Boolean,
    onPair: (host: String, port: Int, code: String) -> Unit,
    onDisconnect: () -> Unit,
    onClearActivity: () -> Unit,
    onClearPairingState: () -> Unit,
    isConnecting: Boolean = false,
    onStartAdbConnection: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) { onStartDiscovery() }

    val connected = connectionState is AdbConnectionState.Connected
    val statusTitle: String
    val statusDetail: String
    val statusColor = when (connectionState) {
        is AdbConnectionState.Connected -> MaterialTheme.colorScheme.primary
        is AdbConnectionState.Connecting -> MaterialTheme.colorScheme.tertiary
        is AdbConnectionState.Error -> MaterialTheme.colorScheme.error
        AdbConnectionState.Disconnected -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    when (connectionState) {
        is AdbConnectionState.Connected -> {
            statusTitle = "Terhubung"
            val model = connectionState.deviceModel.ifBlank { "Perangkat Android" }
            val proto = if (connectionState.isTls) "TLS" else "TCP"
            statusDetail = "$model • ${connectionState.host}:${connectionState.port} • $proto"
        }
        is AdbConnectionState.Connecting -> {
            statusTitle = "Menghubungkan…"
            statusDetail = "${connectionState.host}:${connectionState.port}"
        }
        is AdbConnectionState.Error -> {
            statusTitle = "Gagal terhubung"
            statusDetail = connectionState.message
        }
        AdbConnectionState.Disconnected -> {
            statusTitle = "Belum terhubung"
            statusDetail = "Gunakan tombol Pairing lalu Start di bawah ini."
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                }
                Text(
                    text = "Debug Nirkabel",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = MaterialTheme.shapes.large
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(statusTitle, style = MaterialTheme.typography.titleMedium, color = statusColor, fontWeight = FontWeight.Bold)
                    Text(statusDetail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = MaterialTheme.shapes.large
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    WirelessDebuggingControlSection(
                        isConnecting = isConnecting || connectionState is AdbConnectionState.Connecting,
                        isConnected = connected,
                        onStartPairingFlow = { onSendPairingNotification() },
                        onStartAdbConnection = onStartAdbConnection
                    )
                    if (connected) {
                        OutlinedButton(onClick = onDisconnect, modifier = Modifier.fillMaxWidth()) {
                            Text("Putuskan sesi")
                        }
                    }
                }
            }
        }
    }
}
