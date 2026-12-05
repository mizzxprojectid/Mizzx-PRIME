package com.example.license

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.gamespace.GameTurboService
import com.example.gamespace.OverlayService
import com.example.overlay.FpsOverlayService
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ShellBridgeTheme

/**
 * Membungkus konten aplikasi: konten hanya dirender bila lisensi valid.
 * Lisensi diperiksa ulang setiap aplikasi kembali ke foreground (ON_RESUME),
 * jadi lisensi yang kedaluwarsa saat aplikasi berjalan ikut tertangkap.
 */
@Composable
fun LicenseGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val manager = remember { LicenseManager.get(context) }
    val result by manager.state.collectAsState()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, manager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) manager.check()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Lisensi dimatikan / kedaluwarsa: hentikan service yang masih berjalan di latar belakang.
    LaunchedEffect(result.isValid) {
        if (!result.isValid) stopProtectedServices(context)
    }

    if (result.isValid) {
        content()
    } else {
        val reason = (result as? LicenseResult.Invalid)?.error?.takeIf { it != LicenseError.MISSING }
        ShellBridgeTheme(darkTheme = true) {
            LicenseScreen(manager = manager, initialError = reason)
        }
    }
}

/** Service fitur yang tidak boleh tetap berjalan tanpa lisensi aktif. */
internal fun stopProtectedServices(context: Context) {
    listOf(
        FpsOverlayService::class.java,
        GameTurboService::class.java,
        OverlayService::class.java
    ).forEach { runCatching { context.stopService(Intent(context, it)) } }
}

@Composable
fun LicenseScreen(
    manager: LicenseManager,
    initialError: LicenseError?
) {
    val context = LocalContext.current
    var input by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf(initialError) }
    val deviceId = manager.deviceIdDisplay

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.VpnKey,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = "Aktivasi Lisensi",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Kirim Device ID di bawah ini ke penjual untuk mendapatkan key, " +
                    "lalu tempel key-nya di sini.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Device ID",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = deviceId,
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                    Row {
                        TextButton(onClick = {
                            clipboard(context).setPrimaryClip(ClipData.newPlainText("Device ID", deviceId))
                            Toast.makeText(context, "Device ID disalin", Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp))
                            Text("  Salin")
                        }
                        TextButton(onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "Device ID Mizzx PRIME+: $deviceId")
                            }
                            context.startActivity(Intent.createChooser(send, "Kirim Device ID"))
                        }) {
                            Icon(Icons.Filled.Share, null, Modifier.size(18.dp))
                            Text("  Kirim")
                        }
                    }
                }
            }

            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    error = null
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Key lisensi") },
                placeholder = { Text("MZX1-...") },
                minLines = 3,
                maxLines = 6,
                textStyle = LocalTextStyle.current.copy(fontFamily = MonoFontFamily),
                isError = error != null,
                supportingText = { error?.let { Text(it.message) } }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val pasted = clipboard(context).primaryClip
                            ?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)?.coerceToText(context)?.toString()
                        if (!pasted.isNullOrBlank()) {
                            input = pasted
                            error = null
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.ContentPaste, null, Modifier.size(18.dp))
                    Text("  Tempel")
                }
                Button(
                    onClick = {
                        val result = manager.activate(input)
                        if (result.isValid) {
                            Toast.makeText(context, "Lisensi aktif", Toast.LENGTH_SHORT).show()
                        } else {
                            error = (result as LicenseResult.Invalid).error
                        }
                    },
                    enabled = input.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Aktifkan")
                }
            }
        }
    }
}

private fun clipboard(context: Context): ClipboardManager =
    context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
