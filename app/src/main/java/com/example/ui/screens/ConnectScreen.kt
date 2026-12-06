package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.example.prime.PrimeIntroActivity
import com.example.prime.PrimeSwitch
import com.example.prime.SoundFx
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material3.LinearProgressIndicator
import com.example.adb.AdbConnectionState
import com.example.shizuku.ShizukuStatus

@Composable
fun ConnectScreen(
    shizukuStatus: ShizukuStatus,
    wirelessConnectionState: AdbConnectionState = AdbConnectionState.Disconnected,
    scriptsCount: Int,
    isExecuting: Boolean,
    onRequestShizukuPermission: () -> Unit,
    onRefreshShizuku: () -> Unit,
    onOpenShizukuApp: () -> Unit,
    onNavigateToScripts: () -> Unit,
    onNavigateToFeature: () -> Unit,
    onNavigateToProducts: () -> Unit = {},
    onNavigateToWireless: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val statusText = when {
        !shizukuStatus.isInstalled -> "Shizuku belum terpasang"
        !shizukuStatus.isBinderAlive -> "Layanan belum berjalan"
        !shizukuStatus.hasPermission -> "Izin aplikasi diperlukan"
        else -> "Siap menjalankan shell"
    }
    val statusColor = when {
        shizukuStatus.isReady -> MaterialTheme.colorScheme.primary
        !shizukuStatus.isInstalled -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.tertiary
    }
    val shizukuActive = shizukuStatus.isReady
    val wirelessActive = wirelessConnectionState is AdbConnectionState.Connected
    val connectionLevel = (if (shizukuActive) 1 else 0) + (if (wirelessActive) 1 else 0)
    val levelTitle = when (connectionLevel) {
        2 -> "Level 2 • Dual Engine (Maksimal)"
        1 -> "Level 1 • Aktif (${if (shizukuActive) "Shizuku" else "Debug Nirkabel"})"
        else -> "Level 0 • Belum Terhubung"
    }
    val levelDesc = when (connectionLevel) {
        2 -> "Shizuku dan Debug Nirkabel aktif bersamaan. Jalur shell & optimasi berada di level maksimal."
        1 -> "Satu jalur aktif dan siap menjalankan shell. Aktifkan keduanya untuk mencapai Level 2."
        else -> "Aktifkan Shizuku atau Debug Nirkabel untuk membuka fitur shell, animasi, dan resolusi pixel."
    }
    val levelColor = when (connectionLevel) {
        2 -> MaterialTheme.colorScheme.primary
        1 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. GAME PRIME Card at the very top
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    ),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.SportsEsports,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "GAME PRIME",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Kelola game terdeteksi & performa hardware",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        val context = LocalContext.current
                        LaunchedEffect(Unit) { SoundFx.init(context.applicationContext) }

                        PrimeSwitch(
                            onActivated = {
                                context.startActivity(
                                    Intent(context, PrimeIntroActivity::class.java),
                                    android.app.ActivityOptions.makeCustomAnimation(
                                        context, android.R.anim.fade_in, android.R.anim.fade_out
                                    ).toBundle()
                                )
                            }
                        )
                    }
                }
            }

            // Produk digital
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Produk Digital",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Module VVIP 1 Bulan, 1 Tahun, dan Permanent. Lengkap dengan tutorial dan update gratis.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            onClick = onNavigateToProducts,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Lihat produk", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Level Koneksi Gabungan (Shizuku + Debug Nirkabel)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("wireless_debug_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                    ),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Level Koneksi",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                color = levelColor.copy(alpha = 0.16f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = "LV $connectionLevel / 2",
                                    color = levelColor,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            text = levelTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = levelColor
                        )
                        LinearProgressIndicator(
                            progress = { connectionLevel / 2f },
                            modifier = Modifier.fillMaxWidth(),
                            color = levelColor
                        )
                        Text(
                            text = levelDesc,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = "Shizuku: ${if (shizukuActive) "Aktif" else "Mati"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (shizukuActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = "Nirkabel: ${if (wirelessActive) "Aktif" else "Mati"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (wirelessActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onNavigateToWireless,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Buka Debug Nirkabel", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                DeviceInformationCard(keyFingerprint = null)
            }

            // 2. Shizuku Status Card at the bottom
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("shizuku_status_card"),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = statusColor.copy(alpha = 0.14f),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (shizukuStatus.isReady) {
                                            Icons.Filled.CheckCircle
                                        } else {
                                            Icons.Filled.AdminPanelSettings
                                        },
                                        contentDescription = null,
                                        tint = statusColor,
                                        modifier = Modifier.size(25.dp)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f).padding(start = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "Koneksi Shizuku",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = statusColor
                                )
                            }
                            androidx.compose.material3.IconButton(
                                onClick = onRefreshShizuku,
                                modifier = Modifier.testTag("refresh_shizuku_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Perbarui status")
                            }
                        }

                        Text(
                            text = if (shizukuStatus.isReady) {
                                "Terhubung sebagai ${shizukuStatus.privilegeLabel}. Perintah terminal dan fitur Game Space dapat digunakan."
                            } else {
                                "Gunakan aplikasi Shizuku untuk menjalankan layanan dengan metode resminya."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (!shizukuStatus.isReady) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = if (shizukuStatus.isBinderAlive) {
                                        onRequestShizukuPermission
                                    } else {
                                        onOpenShizukuApp
                                    },
                                    enabled = !isExecuting,
                                    modifier = Modifier.fillMaxWidth().testTag("shizuku_primary_action")
                                ) {
                                    Text(
                                        when {
                                            !shizukuStatus.isInstalled -> "Buka aplikasi Shizuku"
                                            !shizukuStatus.isBinderAlive -> "Aktifkan Shizuku"
                                            else -> "Minta izin Shizuku"
                                        }
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenShizukuApp,
                                    modifier = Modifier.fillMaxWidth().testTag("open_shizuku_button")
                                ) {
                                    Icon(Icons.Filled.OpenInNew, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Buka aplikasi Shizuku")
                                }
                            }
                        }
                    }
                }
            }

            // 3. Setup Steps at the very bottom
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Cara koneksi standar",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        SetupStep("1", "Pasang dan buka aplikasi Shizuku.")
                        SetupStep(
                            "2",
                            "Untuk pairing pertama kali, mulai Pairing di Shizuku, aktifkan Debug Nirkabel Android, lalu masukkan kode pairing dari notifikasi Shizuku."
                        )
                        SetupStep(
                            "3",
                            "Tekan Mulai di aplikasi Shizuku. Setelah perangkat dimulai ulang, layanan perlu dijalankan lagi."
                        )
                        SetupStep(
                            "4",
                            "Kembali ke sini, perbarui status, lalu berikan izin Shizuku."
                        )
                        Text(
                            text = "Debug Nirkabel untuk memulai Shizuku tersedia di Android 11+. Perangkat yang sudah di-root dapat memakai metode root di aplikasi Shizuku.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupStep(number: String, description: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(28.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 3.dp)
        )
    }
}