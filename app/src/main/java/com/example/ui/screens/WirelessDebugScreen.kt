package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.adb.AdbConnectionState
import com.example.adb.DiscoveredAdbService
import com.example.ui.PairingUiState

/**
 * Layar "Debug Nirkabel": satu tempat untuk seluruh proses Wireless Debugging
 * (mDNS discovery -> pairing -> koneksi) beserta log aktivitasnya.
 * Memakai sheet yang sudah ada: [WirelessPairingSheet] dan [ManualConnectSheet].
 */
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
    onConnect: (host: String, port: Int) -> Unit,
    onDisconnect: () -> Unit,
    onClearActivity: () -> Unit,
    onClearPairingState: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val wirelessSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    val pairingService = services.firstOrNull {
        it.serviceType == DiscoveredAdbService.ServiceKind.TLS_PAIRING
    }
    val connectService = services.firstOrNull {
        it.serviceType == DiscoveredAdbService.ServiceKind.TLS_CONNECT
    }

    var showPairSheet by remember { mutableStateOf(false) }
    var pairHost by remember { mutableStateOf("127.0.0.1") }
    var pairPort by remember { mutableStateOf("") }
    var pairCode by remember { mutableStateOf("") }

    var showConnectSheet by remember { mutableStateOf(false) }
    var manualHost by remember { mutableStateOf("127.0.0.1") }
    var manualPort by remember { mutableStateOf(if (wirelessSupported) "" else "5555") }

    LaunchedEffect(Unit) { onStartDiscovery() }

    // Isi otomatis host/port dari hasil mDNS.
    LaunchedEffect(pairingService?.host, pairingService?.port) {
        pairingService?.let {
            pairHost = it.host
            pairPort = it.port.toString()
        }
    }
    LaunchedEffect(connectService?.host, connectService?.port) {
        connectService?.let {
            manualHost = it.host
            manualPort = it.port.toString()
        }
    }
    LaunchedEffect(pairingState) {
        if (pairingState is PairingUiState.Success) {
            showPairSheet = false
            pairCode = ""
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) onSendPairingNotification() }

    fun sendNotification() {
        val needPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needPermission) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onSendPairingNotification()
        }
    }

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
            statusDetail = "Ikuti langkah di bawah ini."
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

        // Status
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = MaterialTheme.shapes.large
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(statusTitle, style = MaterialTheme.typography.titleMedium, color = statusColor, fontWeight = FontWeight.Bold)
                    Text(statusDetail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = if (isDiscovering) "Pemindaian mDNS: aktif" else "Pemindaian mDNS: berhenti",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Langkah
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                ),
                shape = MaterialTheme.shapes.large
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!wirelessSupported) {
                        Text(
                            "Android di bawah 11 tidak punya pairing kode. Jalankan 'adb tcpip 5555' lewat USB sekali, lalu pakai 'Hubungkan manual' ke 127.0.0.1:5555.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text("1. Aktifkan Debugging nirkabel", fontWeight = FontWeight.SemiBold)
                        OutlinedButton(onClick = onOpenDeveloperSettings, modifier = Modifier.fillMaxWidth()) {
                            Text("Buka Opsi Developer")
                        }

                        Text("2. Pairing", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (pairingService != null) {
                                "Layanan pairing terdeteksi di ${pairingService.host}:${pairingService.port}"
                            } else {
                                "Buka 'Pasangkan perangkat dengan kode pairing' di Opsi Developer, port terisi otomatis."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = { sendNotification() }, modifier = Modifier.fillMaxWidth()) {
                            Text("Pairing lewat notifikasi")
                        }
                        OutlinedButton(
                            onClick = {
                                onClearPairingState()
                                showPairSheet = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Pairing manual (split-screen)") }
                    }

                    Text(if (wirelessSupported) "3. Hubungkan" else "Hubungkan", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = connectService != null && !connected,
                            onClick = { connectService?.let { onConnect(it.host, it.port) } },
                            modifier = Modifier.weight(1f)
                        ) { Text("Hubungkan otomatis") }
                        OutlinedButton(
                            onClick = { showConnectSheet = true },
                            modifier = Modifier.weight(1f)
                        ) { Text("Manual") }
                    }
                    if (connected) {
                        OutlinedButton(onClick = onDisconnect, modifier = Modifier.fillMaxWidth()) {
                            Text("Putuskan sesi")
                        }
                    }
                }
            }
        }

        // Layanan terdeteksi
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Layanan terdeteksi", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onRestartDiscovery) { Text("Pindai ulang") }
            }
        }
        if (services.isEmpty()) {
            item {
                Text(
                    "Belum ada layanan. Pastikan Debugging nirkabel aktif dan perangkat tersambung Wi-Fi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(services, key = { "${it.serviceType}:${it.serviceName}" }) { svc ->
                val isPairing = svc.serviceType == DiscoveredAdbService.ServiceKind.TLS_PAIRING
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(if (isPairing) "Pairing" else "Koneksi", fontWeight = FontWeight.SemiBold)
                            Text("${svc.host}:${svc.port}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = {
                            if (isPairing) {
                                pairHost = svc.host
                                pairPort = svc.port.toString()
                                onClearPairingState()
                                showPairSheet = true
                            } else {
                                onConnect(svc.host, svc.port)
                            }
                        }) { Text(if (isPairing) "Pasangkan" else "Hubungkan") }
                    }
                }
            }
        }

        // Log aktivitas
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Aktivitas proses", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onClearActivity) { Text("Bersihkan") }
            }
        }
        if (activity.isEmpty()) {
            item {
                Text(
                    "Belum ada aktivitas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(activity.asReversed()) { line ->
                Text(
                    text = line,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }

    if (showPairSheet) {
        WirelessPairingSheet(
            pairHost = pairHost,
            pairPort = pairPort,
            pairCode = pairCode,
            pairingState = pairingState,
            onPairHostChange = { pairHost = it },
            onPairPortChange = { pairPort = it },
            onPairCodeChange = { pairCode = it },
            onPairSubmit = {
                val port = pairPort.toIntOrNull()
                if (port != null) onPair(pairHost.trim(), port, pairCode)
            },
            onDismiss = { showPairSheet = false }
        )
    }

    if (showConnectSheet) {
        ManualConnectSheet(
            manualHost = manualHost,
            manualPort = manualPort,
            onManualHostChange = { manualHost = it },
            onManualPortChange = { manualPort = it.filter(Char::isDigit) },
            onConnectSubmit = {
                val port = manualPort.toIntOrNull()
                if (port != null) {
                    onConnect(manualHost.trim(), port)
                    showConnectSheet = false
                }
            },
            onDismiss = { showConnectSheet = false }
        )
    }
}
