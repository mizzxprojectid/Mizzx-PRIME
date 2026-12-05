package com.example.gamespace

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.data.ShellPackageLoader
import java.io.File

/**
 * Activity transparan untuk memilih file .sh (atau .zip berisi .sh) dari overlay game.
 * Isi skrip disimpan sementara di cache lalu dikirim ke [OverlayService] untuk dijalankan.
 */
class ScriptPickerActivity : ComponentActivity() {

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { handle(uri) }.onFailure {
                Toast.makeText(this, "Gagal memuat skrip: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) picker.launch(arrayOf("*/*"))
    }

    private fun handle(uri: android.net.Uri) {
        val result = ShellPackageLoader.loadFromUris(contentResolver, listOf(uri))
        if (result.candidates.isEmpty()) {
            Toast.makeText(this, result.errorMessage ?: "Tidak ada skrip .sh yang valid.", Toast.LENGTH_LONG).show()
            return
        }
        val dir = File(cacheDir, "overlay_scripts").apply { mkdirs() }
        val paths = result.candidates.mapIndexed { index, c ->
            val safe = c.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "script.sh" }
            File(dir, "${System.currentTimeMillis()}_${index}_$safe").also { it.writeText(c.content) }.absolutePath
        }
        val intent = Intent(this, OverlayService::class.java)
            .setAction(OverlayService.ACTION_RUN_SCRIPT)
            .putExtra(OverlayService.EXTRA_SCRIPT_PATHS, paths.toTypedArray())
        ContextCompat.startForegroundService(this, intent)
    }
}
