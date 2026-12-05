package com.example.license

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Kartu profil lisensi untuk layar Pengaturan: menampilkan detail lisensi aktif dan
 * tombol untuk menonaktifkannya di perangkat ini. Setelah dinonaktifkan, LicenseGate
 * otomatis menampilkan layar aktivasi (tidak perlu restart).
 */
@Composable
fun LicenseProfileCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val manager = remember { LicenseManager.get(context) }
    val state by manager.state.collectAsState()
    var showConfirm by rememberSaveable { mutableStateOf(false) }

    // Kartu hanya relevan saat lisensi valid (gate memastikan ini); selain itu tidak digambar.
    val info = (state as? LicenseResult.Valid)?.info ?: return
    val now = System.currentTimeMillis()
    val daysLeft = info.daysLeft(now)
    val expiringSoon = daysLeft != null && daysLeft <= 3

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Lisensi Aktif",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Paket ${info.tier.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            ProfileRow(
                label = "Masa berlaku",
                value = if (info.isLifetime) "Seumur hidup" else formatExpiry(info.expiryDay)
            )
            if (daysLeft != null) {
                ProfileRow(
                    label = "Sisa waktu",
                    value = if (daysLeft == 0L) "Berakhir hari ini (UTC)" else "$daysLeft hari lagi",
                    valueColor = if (expiringSoon) MaterialTheme.colorScheme.error else null
                )
            }
            ProfileRow(
                label = "Terikat ke",
                value = if (info.deviceBound) "Perangkat ini" else "Semua perangkat (key umum)"
            )
            ProfileRow(label = "Device ID", value = manager.deviceIdDisplay, mono = true)
            ProfileRow(label = "Serial", value = info.serial, mono = true)
            ProfileRow(label = "Key", value = maskKey(manager.storedKeyDisplay()), mono = true)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val key = manager.storedKeyDisplay()
                        if (key != null) {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Key lisensi", key))
                            Toast.makeText(context, "Key disalin", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("license_copy_key_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp))
                    Text("  Salin key")
                }
                OutlinedButton(
                    onClick = { showConfirm = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("license_deactivate_button")
                ) {
                    Icon(
                        Icons.Filled.PowerSettingsNew, null, Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Text("  Nonaktifkan", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            icon = { Icon(Icons.Filled.PowerSettingsNew, contentDescription = null) },
            title = { Text("Nonaktifkan Lisensi?") },
            text = {
                Text(
                    buildString {
                        append("Lisensi dihapus dari perangkat ini dan aplikasi kembali ke layar aktivasi. ")
                        append("Fitur overlay dan Game Turbo yang berjalan akan dihentikan.\n\n")
                        append("Key tidak dicabut: Anda bisa memasukkannya lagi selama masih berlaku. ")
                        if (info.deviceBound) {
                            append("Key ini terikat ke perangkat ini, jadi tidak bisa dipindah ke perangkat lain. ")
                        }
                        append("Salin key lebih dulu jika Anda belum menyimpannya.")
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirm = false
                        manager.deactivate()
                    },
                    modifier = Modifier.testTag("license_confirm_deactivate_button")
                ) {
                    Text("Nonaktifkan", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun ProfileRow(
    label: String,
    value: String,
    mono: Boolean = false,
    valueColor: Color? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = value,
            style = if (mono) {
                MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily)
            } else {
                MaterialTheme.typography.bodyMedium
            },
            fontWeight = FontWeight.SemiBold,
            color = valueColor ?: MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

/** expiryDay (hari sejak epoch, UTC) -> "4 Januari 2027". */
internal fun formatExpiry(expiryDay: Long): String {
    val fmt = SimpleDateFormat("d MMMM yyyy", Locale.forLanguageTag("id-ID"))
    fmt.timeZone = TimeZone.getTimeZone("UTC")
    return fmt.format(Date(expiryDay * 86_400_000L))
}

/** Menyamarkan key agar aman terlihat di layar: MZX1-AEAQAA-…-OBJ4TP. */
internal fun maskKey(display: String?): String {
    if (display.isNullOrEmpty()) return "-"
    if (display.length <= 20) return display
    return display.take(12) + "…" + display.takeLast(6)
}
