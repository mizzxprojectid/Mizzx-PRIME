package com.example.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class LoadedShellCandidate(
    val id: String,
    val name: String,
    val fileName: String,
    val sourcePath: String,
    val content: String,
    val category: ScriptCategory,
    val selected: Boolean = true
)

data class ShellLoadResult(
    val sourceLabel: String,
    val isZipArchive: Boolean,
    val candidates: List<LoadedShellCandidate>,
    val skippedCount: Int = 0,
    val errorMessage: String? = null
)

/**
 * Memuat paket .zip khusus Module VVIP dan Plugin dari AxManager dengan proteksi Zip-Bomb / path-traversal.
 */
object ShellPackageLoader {
    private const val MAX_TOTAL_EXTRACTED_BYTES = 8 * 1024 * 1024 // 8 MiB
    private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)

    fun loadFromUris(resolver: ContentResolver, uris: List<Uri>): ShellLoadResult {
        if (uris.isEmpty()) {
            return ShellLoadResult("Kosong", false, emptyList(), errorMessage = "Tidak ada file paket yang dipilih.")
        }

        val allCandidates = mutableListOf<LoadedShellCandidate>()
        var totalSkipped = 0
        var anyZip = false
        val labels = mutableListOf<String>()

        for (uri in uris) {
            val fileName = resolveFileName(resolver, uri) ?: "paket_${labels.size + 1}.zip"
            labels.add(fileName)
            val result = resolver.openInputStream(uri)?.use { stream ->
                loadFromStream(fileName, stream)
            } ?: ShellLoadResult(fileName, false, emptyList(), errorMessage = "Gagal membuka $fileName")

            if (result.errorMessage != null && uris.size == 1) {
                return result
            }
            if (result.isZipArchive) anyZip = true
            allCandidates.addAll(result.candidates)
            totalSkipped += result.skippedCount
        }

        val combinedLabel = if (labels.size == 1) labels.first() else "${labels.size} paket dipilih"
        return if (allCandidates.isEmpty()) {
            ShellLoadResult(
                sourceLabel = combinedLabel,
                isZipArchive = anyZip,
                candidates = emptyList(),
                skippedCount = totalSkipped,
                errorMessage = "Ditolak: Hanya mendukung paket .zip Module VVIP atau Plugin AxManager."
            )
        } else {
            ShellLoadResult(
                sourceLabel = combinedLabel,
                isZipArchive = anyZip,
                candidates = allCandidates,
                skippedCount = totalSkipped
            )
        }
    }

    fun loadFromStream(fileName: String, inputStream: InputStream): ShellLoadResult {
        val rawBytes = readBounded(inputStream, MAX_TOTAL_EXTRACTED_BYTES + 1024)
        if (rawBytes.isEmpty()) {
            return ShellLoadResult(fileName, false, emptyList(), errorMessage = "File $fileName kosong.")
        }

        val looksLikeZip = fileName.lowercase().endsWith(".zip") || startsWithZipMagic(rawBytes)
        return if (looksLikeZip) {
            parseZipBytes(fileName, rawBytes)
        } else {
            ShellLoadResult(
                sourceLabel = fileName,
                isZipArchive = false,
                candidates = emptyList(),
                errorMessage = "Hanya mendukung paket .zip untuk Module VVIP dan Plugin AxManager."
            )
        }
    }

    private fun parseZipBytes(archiveName: String, zipBytes: ByteArray): ShellLoadResult {
        var propText = ""
        val cleanEntries = mutableMapOf<String, ByteArray>()
        var totalExtracted = 0
        var skipped = 0

        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val rawName = entry.name.replace('\\', '/')
                if (entry.isDirectory ||
                    rawName.startsWith("__MACOSX/") ||
                    rawName.contains("..") ||
                    rawName.substringAfterLast('/').startsWith("._")
                ) {
                    if (!entry.isDirectory) skipped++
                    zis.closeEntry()
                    entry = zis.nextEntry
                    continue
                }

                val bytes = readBounded(zis, MAX_TOTAL_EXTRACTED_BYTES)
                totalExtracted += bytes.size
                if (totalExtracted > MAX_TOTAL_EXTRACTED_BYTES) {
                    return ShellLoadResult(
                        sourceLabel = archiveName,
                        isZipArchive = true,
                        candidates = emptyList(),
                        errorMessage = "Ukuran paket $archiveName melebihi batas 8 MB."
                    )
                }

                cleanEntries[rawName] = bytes
                if (rawName.substringAfterLast('/') == "module.prop") {
                    propText = bytes.toString(Charsets.UTF_8)
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        // Hapus prefix folder root tunggal jika arsip dibungkus di dalam satu subfolder
        val normalizedEntries = stripCommonRootDir(cleanEntries)

        val props = propText.lines().mapNotNull { line ->
            val eq = line.indexOf('=')
            if (eq <= 0) null else line.substring(0, eq).trim() to line.substring(eq + 1).trim()
        }.toMap()

        val lowerProp = propText.lowercase()
        val lowerArchive = archiveName.lowercase()
        val isAxManagerPlugin = props["axeronplugin"] != null ||
                lowerProp.contains("axeronplugin") ||
                lowerProp.contains("axmanager") ||
                lowerArchive.contains("axmanager")

        val isValidModule = propText.isNotBlank() ||
                lowerProp.contains("vvip") ||
                lowerProp.contains("premium") ||
                lowerProp.contains("mizzx") ||
                lowerArchive.contains("vvip") ||
                lowerArchive.contains("premium") ||
                lowerArchive.contains("mizzx")

        val category = when {
            isAxManagerPlugin -> ScriptCategory.PLUGIN
            isValidModule -> ScriptCategory.VVIP
            else -> return ShellLoadResult(
                sourceLabel = archiveName,
                isZipArchive = true,
                candidates = emptyList(),
                errorMessage = "Ditolak: $archiveName bukan Module VVIP atau Plugin dari AxManager."
            )
        }

        val hasRunnableScript = normalizedEntries.keys.any {
            it == "service.sh" || it == "action.sh" || it == "post-fs-data.sh" || it.endsWith(".sh")
        }
        if (!hasRunnableScript) {
            return ShellLoadResult(
                sourceLabel = archiveName,
                isZipArchive = true,
                candidates = emptyList(),
                errorMessage = "Tidak ditemukan skrip eksekusi di dalam $archiveName."
            )
        }

        val rawId = props["id"]?.takeIf { it.isNotBlank() }
            ?: archiveName.removeSuffix(".zip").removeSuffix(".ZIP")
        val safeId = rawId.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('_').ifEmpty { "mizzx_module" }
        val displayName = props["name"]?.takeIf { it.isNotBlank() }
            ?: prettifyScriptName(safeId)
        val versionSuffix = props["version"]?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""

        // Kemas ulang arsip bersih agar bisa diekstrak utuh beserta subfolder (scripts/, dll.) saat dijalankan
        val repackedB64 = repackCleanZipBase64(normalizedEntries)

        val runnerScript = buildString {
            appendLine("#!/system/bin/sh")
            appendLine("# Paket: $displayName$versionSuffix")
            appendLine("ACTION=\"\${1:-install}\"")
            appendLine("MODID=\"$safeId\"")
            appendLine("MODDIR=\"/data/local/tmp/mizzx_modules/\$MODID\"")
            appendLine("MODPATH=\"\$MODDIR\"")
            appendLine("export MODDIR MODPATH AXERON=true")
            appendLine("ui_print() { echo \"\$@\"; }")
            appendLine("abort() { echo \"[ERROR] \$@\" >&2; exit 1; }")
            appendLine("set_perm() { chmod \"\$4\" \"\$1\" 2>/dev/null || true; }")
            appendLine("set_perm_recursive() { chmod -R \"\$5\" \"\$1\" 2>/dev/null || true; }")
            appendLine("mkdir -p \"\$MODDIR\"")
            appendLine("cat << 'EOF_MIZZX_ZIP' | base64 -d > \"\$MODDIR/bundle.zip\"")
            appendLine(repackedB64)
            appendLine("EOF_MIZZX_ZIP")
            appendLine("unzip -oq \"\$MODDIR/bundle.zip\" -d \"\$MODDIR\"")
            appendLine("rm -f \"\$MODDIR/bundle.zip\"")
            appendLine("chmod -R 0755 \"\$MODDIR\"")
            appendLine("cd \"\$MODDIR\" || exit 1")
            appendLine("")
            appendLine("if [ \"\$ACTION\" = \"uninstall\" ]; then")
            appendLine("  echo \"[Mizzx] Menjalankan Uninstall $displayName...\"")
            appendLine("  for un in \"\$MODDIR\"/stop*.sh \"\$MODDIR\"/uninstall*.sh \"\$MODDIR\"/scripts/stop*.sh \"\$MODDIR\"/scripts/uninstall*.sh; do")
            appendLine("    if [ -f \"\$un\" ]; then")
            appendLine("      sh \"\$un\" start")
            appendLine("      exit \$?")
            appendLine("    fi")
            appendLine("  done")
            appendLine("  echo \"[Mizzx] Skrip uninstall khusus tidak ditemukan, membersihkan folder module...\"")
            appendLine("  rm -rf \"\$MODDIR\"")
            appendLine("  exit 0")
            appendLine("fi")
            appendLine("")
            appendLine("echo \"[Mizzx] Menjalankan Install $displayName...\"")
            appendLine("for target in \"\$MODDIR\"/install*.sh \"\$MODDIR\"/vvip*.sh \"\$MODDIR\"/start*.sh \"\$MODDIR\"/scripts/install*.sh \"\$MODDIR\"/scripts/vvip*.sh \"\$MODDIR\"/scripts/start*.sh \"\$MODDIR\"/service.sh \"\$MODDIR\"/action.sh; do")
            appendLine("  if [ -f \"\$target\" ]; then")
            appendLine("    echo \"[Mizzx] Eksekusi \$(basename \"\$target\")...\"")
            appendLine("    sh \"\$target\" start")
            appendLine("    exit \$?")
            appendLine("  fi")
            appendLine("done")
            appendLine("for alt in \"\$MODDIR\"/*.sh \"\$MODDIR\"/scripts/*.sh; do")
            appendLine("  [ -f \"\$alt\" ] || continue")
            appendLine("  case \"\$(basename \"\$alt\")\" in customize.sh|uninstall*.sh|stop*.sh) continue ;; esac")
            appendLine("  echo \"[Mizzx] Eksekusi \$(basename \"\$alt\")...\"")
            appendLine("  sh \"\$alt\" start")
            appendLine("  exit \$?")
            appendLine("  done")
        }

        val candidate = LoadedShellCandidate(
            id = "pkg:$safeId:${System.nanoTime()}",
            name = "$displayName$versionSuffix",
            fileName = "$safeId.sh",
            sourcePath = archiveName,
            content = runnerScript,
            category = category
        )

        return ShellLoadResult(
            sourceLabel = archiveName,
            isZipArchive = true,
            candidates = listOf(candidate),
            skippedCount = skipped
        )
    }

    private fun stripCommonRootDir(entries: Map<String, ByteArray>): Map<String, ByteArray> {
        if (entries.isEmpty()) return entries
        val firstSegments = entries.keys.map { it.substringBefore('/', "") }.toSet()
        if (firstSegments.size == 1 && firstSegments.first().isNotEmpty() && !entries.containsKey("module.prop")) {
            val prefix = firstSegments.first() + "/"
            return entries.mapKeys { it.key.removePrefix(prefix) }.filterKeys { it.isNotEmpty() }
        }
        return entries
    }

    private fun repackCleanZipBase64(entries: Map<String, ByteArray>): String {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((path, data) in entries) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(data)
                zos.closeEntry()
            }
        }
        return Base64.encodeToString(baos.toByteArray(), Base64.DEFAULT).trim()
    }

    private fun startsWithZipMagic(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        for (i in 0..3) {
            if (bytes[i] != ZIP_MAGIC[i]) return false
        }
        return true
    }

    private fun readBounded(stream: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(buf.size, maxBytes - total)
            val read = stream.read(buf, 0, toRead)
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun prettifyScriptName(fileName: String): String {
        return fileName.removeSuffix(".sh")
            .removeSuffix(".SH")
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .replaceFirstChar { it.uppercase() }
            .ifEmpty { "Module" }
    }

    private fun resolveFileName(resolver: ContentResolver, uri: Uri): String? {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}
