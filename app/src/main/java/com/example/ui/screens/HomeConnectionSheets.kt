package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.adb.DiscoveredAdbService
import com.example.shizuku.ShizukuStatus
import com.example.ui.PairingUiState
import com.example.ui.theme.MonoFontFamily
import java.io.File

@Composable
fun DeviceInformationCard(
    modifier: Modifier = Modifier,
    keyFingerprint: String? = null
) {
    val deviceName = remember {
        val mfg = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val model = Build.MODEL.orEmpty()
        listOf(mfg, model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Perangkat Android" }
    }
    val androidVersion = remember {
        "${Build.VERSION.RELEASE ?: "-"} (SDK ${Build.VERSION.SDK_INT})"
    }
    val securityPatch = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Build.VERSION.SECURITY_PATCH.ifBlank { "-" }
        } else {
            "-"
        }
    }
    val kernelVersion = remember { readShortKernelVersion() }
    val primaryAbi = remember { Build.SUPPORTED_ABIS.firstOrNull() ?: "-" }
    val buildDisplay = remember { Build.DISPLAY.takeIf { it.isNotBlank() } ?: "-" }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("device_info_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Informasi Perangkat",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                DeviceInfoCell(label = "Perangkat", value = deviceName, modifier = Modifier.weight(1f))
                DeviceInfoCell(label = "Versi Android", value = androidVersion, modifier = Modifier.weight(1f))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                DeviceInfoCell(label = "Patch Keamanan", value = securityPatch, modifier = Modifier.weight(1f))
                DeviceInfoCell(label = "Kernel", value = kernelVersion, modifier = Modifier.weight(1f))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                DeviceInfoCell(label = "ABI yang Didukung", value = primaryAbi, modifier = Modifier.weight(1f))
                DeviceInfoCell(
                    label = if (keyFingerprint == null) "Build" else "Kunci RSA ADB",
                    value = keyFingerprint?.take(14)?.plus("…") ?: buildDisplay,
                    isMono = keyFingerprint != null,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DeviceInfoCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    isMono: Boolean = false
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (isMono) {
                MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun readShortKernelVersion(): String {
    val fromProc = runCatching {
        File("/proc/version").takeIf { it.canRead() }?.readText()
            ?.split(" ")
            ?.getOrNull(2)
            ?.substringBefore("-")
    }.getOrNull()
    if (!fromProc.isNullOrBlank()) return fromProc
    return System.getProperty("os.version")?.substringBefore("-") ?: "-"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WirelessPairingSheet(
    pairHost: String,
    pairPort: String,
    pairCode: String,
    pairingState: PairingUiState,
    onPairHostChange: (String) -> Unit,
    onPairPortChange: (String) -> Unit,
    onPairCodeChange: (String) -> Unit,
    onPairSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Pairing Wireless Debugging (TLS)",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Buka Opsi Developer -> Debug Nirkabel -> Pasangkan perangkat dengan kode penyandingan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = pairHost,
                    onValueChange = onPairHostChange,
                    label = { Text("Host / IP") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("pair_host_input")
                )
                OutlinedTextField(
                    value = pairPort,
                    onValueChange = { onPairPortChange(it.filter(Char::isDigit)) },
                    label = { Text("Port Pairing") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pair_port_input")
                )
            }

            OutlinedTextField(
                value = pairCode,
                onValueChange = { input ->
                    onPairCodeChange(input.filter(Char::isDigit).take(6))
                },
                label = { Text("Kode Pairing 6-Digit") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pair_code_input")
            )

            AnimatedVisibility(
                visible = pairingState !is PairingUiState.Idle,
                enter = fadeIn() + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                exit = fadeOut() + shrinkVertically()
            ) {
                val statusColor = when (pairingState) {
                    is PairingUiState.Success -> MaterialTheme.colorScheme.primary
                    is PairingUiState.Error -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.secondary
                }
                val statusText = when (pairingState) {
                    is PairingUiState.Pairing -> "Melakukan handshake TLS 1.3 & SPAKE2 ke ${pairingState.host}:${pairingState.port}..."
                    is PairingUiState.Success -> pairingState.message
                    is PairingUiState.Error -> pairingState.message
                    PairingUiState.Idle -> ""
                }
                Surface(
                    color = statusColor.copy(alpha = 0.14f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (pairingState is PairingUiState.Pairing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = statusColor
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = statusColor
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Tutup")
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = pairingState !is PairingUiState.Pairing &&
                        pairHost.isNotBlank() &&
                        (pairPort.toIntOrNull() ?: 0) in 1..65535 &&
                        pairCode.length == 6,
                    onClick = onPairSubmit,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_pair_button")
                ) {
                    Text("Pasangkan Sekarang")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BridgeAndMdnsSheet(
    shizukuStatus: ShizukuStatus,
    isAdbConnected: Boolean,
    isExecuting: Boolean,
    isDiscovering: Boolean,
    discoveredServices: List<DiscoveredAdbService>,
    autoActivateShizuku: Boolean,
    keyFingerprint: String,
    onToggleAutoActivate: (Boolean) -> Unit,
    onActivateShizukuViaAdb: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onRefreshShizuku: () -> Unit,
    onOpenShizukuApp: () -> Unit,
    onRestartDiscovery: () -> Unit,
    onConnectDiscovered: (DiscoveredAdbService) -> Unit,
    onResetIdentity: () -> Unit,
    onDismiss: () -> Unit
) {
    val shizukuColor = when {
        shizukuStatus.isReady -> MaterialTheme.colorScheme.primary
        shizukuStatus.isBinderAlive -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Kontrol Shizuku & mDNS",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Kelola bridge Shizuku, penemuan mDNS, dan kunci RSA ADB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Tutup")
                }
            }

            // Shizuku Bridge Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ),
                border = BorderStroke(1.dp, shizukuColor.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("shizuku_bridge_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = shizukuColor.copy(alpha = 0.16f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.AdminPanelSettings,
                                        contentDescription = null,
                                        tint = shizukuColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Shizuku Bridge",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = when {
                                        !shizukuStatus.isInstalled && !shizukuStatus.isBinderAlive -> "Shizuku belum terpasang"
                                        shizukuStatus.isReady -> "Aktif • ${shizukuStatus.privilegeLabel}"
                                        shizukuStatus.isBinderAlive -> "Binder Aktif • Butuh Izin"
                                        else -> "Terpasang • Layanan Belum Aktif"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = shizukuColor
                                )
                            }
                        }
                        IconButton(
                            onClick = onRefreshShizuku,
                            modifier = Modifier.testTag("refresh_shizuku_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Perbarui status Shizuku")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Auto-Aktifkan Shizuku saat ADB Terhubung",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = autoActivateShizuku,
                            onCheckedChange = onToggleAutoActivate,
                            modifier = Modifier.testTag("auto_activate_shizuku_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            enabled = isAdbConnected && !isExecuting,
                            onClick = {
                                onDismiss()
                                onActivateShizukuViaAdb()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("activate_shizuku_adb_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Aktifkan via ADB", maxLines = 1)
                        }

                        if (shizukuStatus.isBinderAlive && !shizukuStatus.hasPermission) {
                            Button(
                                onClick = onRequestShizukuPermission,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("request_shizuku_permission_button")
                            ) {
                                Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Minta Izin", maxLines = 1)
                            }
                        } else {
                            OutlinedButton(
                                enabled = shizukuStatus.isInstalled,
                                onClick = onOpenShizukuApp,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("open_shizuku_app_button")
                            ) {
                                Icon(Icons.Filled.Launch, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Buka Shizuku", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // mDNS Discovery Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Radar,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Pemindaian mDNS Nirkabel",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isDiscovering) "Memindai _adb-tls-connect & _adb-tls-pairing"
                                    else "Pemindaian dijeda",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = onRestartDiscovery,
                            modifier = Modifier.testTag("refresh_mdns_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Muat ulang pemindaian mDNS")
                        }
                    }

                    if (discoveredServices.isEmpty()) {
                        Text(
                            text = "Belum ada endpoint mDNS aktif. Pastikan Debug Nirkabel aktif di jaringan Wi-Fi yang sama.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        discoveredServices.forEach { service ->
                            DiscoveredServiceRow(
                                service = service,
                                onAction = { onConnectDiscovered(service) }
                            )
                        }
                    }
                }
            }

            // RSA Key Card
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Kunci RSA-2048 ADB",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = keyFingerprint,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    TextButton(
                        onClick = onResetIdentity,
                        modifier = Modifier.testTag("reset_rsa_key_button")
                    ) {
                        Text("Reset")
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveredServiceRow(
    service: DiscoveredAdbService,
    onAction: () -> Unit
) {
    val isConnect = service.serviceType == DiscoveredAdbService.ServiceKind.TLS_CONNECT
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isConnect) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isConnect) Icons.Filled.CheckCircle else Icons.Filled.Key,
                            contentDescription = null,
                            tint = if (isConnect) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = if (isConnect) "Endpoint Koneksi TLS" else "Endpoint Pairing Kode",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = "${service.host}:${service.port}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
            FilledTonalButton(
                onClick = onAction,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("mdns_action_${service.port}")
            ) {
                Text(if (isConnect) "Sambung" else "Pair")
            }
        }
    }
}

@Composable
fun WirelessDebuggingInstructionDialog(
    onDismiss: () -> Unit,
    onOpenDeveloperSettings: () -> Unit,
    onOpenStepByStep: () -> Unit
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Aktifkan Wireless Debugging",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Silakan aktifkan \"Wireless debugging\" di \"Opsi pengembang\". \"Wireless debugging\" otomatis dinonaktifkan saat jaringan berubah.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Catatan, jangan menonaktifkan \"Opsi pengembang\" atau \"USB debugging\", jika tidak Mizzx PRIME+ akan terhenti.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onOpenStepByStep,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp)
                    ) {
                        Text(
                            text = "Langkah demi Langkah",
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = onDismiss,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
                        ) {
                            Text(
                                text = "Batal",
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        TextButton(
                            onClick = onOpenDeveloperSettings,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
                        ) {
                            Text(
                                text = "Pengembang",
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WirelessDebuggingStepByStepDialog(
    onDismiss: () -> Unit,
    onOpenDeveloperSettings: () -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Panduan Langkah demi Langkah",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "1. Aktifkan 'Opsi pengembang' di Setelan > Tentang ponsel (ketuk Nomor build 7x).",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "2. Kembali ke Mizzx PRIME+ lalu tekan tombol 'Pairing'. Notifikasi pencarian layanan akan muncul dan Opsi pengembang terbuka otomatis.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "3. Masuk ke menu 'Wireless debugging' (Debugging nirkabel) -> aktifkan sakelarnya -> pilih 'Pasangkan perangkat dengan kode penyambungan'.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "4. Tarik panel notifikasi, ketik kode 6 digit yang muncul di layar pada kolom 'Pairing code', lalu tekan kirim.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "5. Setelah muncul notifikasi 'Pairing successful', kembali ke Mizzx PRIME+ dan tekan tombol 'Start'.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenDeveloperSettings) {
                Text("Buka Pengembang")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}

@Composable
fun WirelessDebuggingControlSection(
    isConnecting: Boolean,
    isConnected: Boolean,
    onStartPairingFlow: () -> Unit,
    onStartAdbConnection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showInstructionDialog by remember { mutableStateOf(false) }
    var showStepByStepDialog by remember { mutableStateOf(false) }

    val openDeveloperSettings = {
        val devIntent = Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(devIntent) }
    }

    val scope = rememberCoroutineScope()

    val startPairingAndOpenDev = {
        com.example.adb.AdbPairingService.start(context)
        onStartPairingFlow()
        scope.launch {
            kotlinx.coroutines.delay(300L)
            openDeveloperSettings()
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        startPairingAndOpenDev()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.Wifi,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Start via Wireless Debugging",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        Text(
            text = "Pada Android 11 atau lebih baru, Anda dapat mengaktifkan Wireless debugging dan memulai Mizzx PRIME+ langsung dari perangkat Anda, tanpa terhubung ke Shizuku atau komputer.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = "Silakan lihat panduan langkah demi langkah terlebih dahulu.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // 1. Tombol Instruksi
        Button(
            onClick = { showInstructionDialog = true },
            modifier = Modifier.widthIn(min = 175.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Instruksi")
        }

        // 2. Tombol Pairing
        Button(
            onClick = {
                val needNotifPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED

                if (needNotifPerm) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    startPairingAndOpenDev()
                }
            },
            modifier = Modifier.widthIn(min = 175.dp)
        ) {
            Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Pairing")
        }

        // 3. Tombol Start / Terhubung
        Button(
            onClick = {
                if (!isConnected) {
                    onStartAdbConnection()
                }
            },
            enabled = !isConnecting && !isConnected,
            modifier = Modifier.widthIn(min = 175.dp)
        ) {
            Icon(
                imageVector = if (isConnected) Icons.Filled.CheckCircle else Icons.Filled.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(if (isConnected) "Terhubung" else "Start")
        }
    }

    if (showInstructionDialog) {
        WirelessDebuggingInstructionDialog(
            onDismiss = { showInstructionDialog = false },
            onOpenDeveloperSettings = {
                showInstructionDialog = false
                openDeveloperSettings()
            },
            onOpenStepByStep = {
                showInstructionDialog = false
                showStepByStepDialog = true
            }
        )
    }

    if (showStepByStepDialog) {
        WirelessDebuggingStepByStepDialog(
            onDismiss = { showStepByStepDialog = false },
            onOpenDeveloperSettings = {
                showStepByStepDialog = false
                openDeveloperSettings()
            }
        )
    }

    if (isConnecting) {
        androidx.compose.ui.window.Dialog(onDismissRequest = {}) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = "Menghubungkan...",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
