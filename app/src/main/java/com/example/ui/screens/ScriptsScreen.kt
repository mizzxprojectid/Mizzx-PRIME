package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LoadedShellCandidate
import com.example.data.ScriptCategory
import com.example.data.ShellLoadResult
import com.example.data.ShellScriptEntity
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScriptsScreen(
    scripts: List<ShellScriptEntity>,
    pendingShellLoad: ShellLoadResult?,
    isConnected: Boolean,
    isExecuting: Boolean,
    onRunScript: (ShellScriptEntity, String?) -> Unit,
    onToggleAutoRun: (ShellScriptEntity, Boolean) -> Unit,
    onSaveScript: (Long, String, String, String, ScriptCategory, String, Boolean) -> Unit,
    onDeleteScript: (ShellScriptEntity) -> Unit,
    onLoadShellUris: (List<android.net.Uri>) -> Unit,
    onToggleLoadedCandidate: (String) -> Unit,
    onSetAllLoadedCandidatesSelected: (Boolean) -> Unit,
    onConfirmLoadedShell: (Boolean, Boolean) -> Unit,
    onDismissLoadedShell: () -> Unit,
    onImportAxManager: () -> Unit,
    builtinPresets: List<ShellScriptEntity> = emptyList(),
    activeWebUiSession: com.example.ui.ShellBridgeViewModel.PluginWebUiSession? = null,
    onOpenWebUi: (ShellScriptEntity) -> Unit = {},
    onDismissWebUi: () -> Unit = {},
    onExecuteWebUiCommand: (String, String) -> Pair<Int, String> = { _, _ -> -1 to "" },
    onNavigateToProducts: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedCategory by rememberSaveable { mutableStateOf<ScriptCategory?>(null) }
    var editingScript by remember { mutableStateOf<ShellScriptEntity?>(null) }
    var showEditorSheet by rememberSaveable { mutableStateOf(false) }

    val openZipPackagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onLoadShellUris(uris)
        }
    }

    val allowedCategories = remember { listOf(ScriptCategory.VVIP, ScriptCategory.PLUGIN) }
    val installed = remember(scripts) { scripts.filter { it.category in allowedCategories } }
    val filteredScripts = remember(installed, selectedCategory) {
        if (selectedCategory == null) installed
        else installed.filter { it.category == selectedCategory }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 88.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // FixLag VVIP (paling atas menu Module)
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
                                text = "FixLag VVIP",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Module VVIP 1 Bulan, 1 Tahun, dan Permanent. Lengkap dengan tutorial dan update gratis.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Button(
                                onClick = onNavigateToProducts,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("fixlag_vvip_button")
                            ) {
                                Text("Lihat produk", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Module & Plugin",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = "Pasang module VVIP Mizzx dan plugin AxManager (.zip), lalu jalankan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = {
                                openZipPackagesLauncher.launch(
                                    arrayOf(
                                        "application/zip",
                                        "application/x-zip-compressed"
                                    )
                                )
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("load_shell_button")
                        ) {
                            Icon(Icons.Filled.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pasang")
                        }
                    }
                }

                item {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportAxManager,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("import_axmanager_button")
                        ) {
                            Icon(Icons.Filled.Extension, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Ambil plugin dari AxManager")
                        }
                    }
                }

                if (builtinPresets.isNotEmpty()) {
                    item {
                        Text(
                            text = "Preset Bawaan",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(builtinPresets, key = { "preset_${it.id}" }) { preset ->
                        PresetCard(
                            preset = preset,
                            isConnected = isConnected,
                            isExecuting = isExecuting,
                            onRunWithAction = { action -> onRunScript(preset, action) }
                        )
                    }
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null },
                                label = { Text("Semua (${installed.size})") }
                            )
                        }
                        items(allowedCategories) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = {
                                    selectedCategory = if (selectedCategory == cat) null else cat
                                },
                                label = { Text(cat.label) }
                            )
                        }
                    }
                }

                if (filteredScripts.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Terminal,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text("Belum ada module / plugin", style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Tekan Pasang untuk memilih .zip module VVIP, atau ambil plugin langsung dari AxManager.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(filteredScripts, key = { it.id }) { script ->
                        ScriptCard(
                            script = script,
                            isConnected = isConnected,
                            isExecuting = isExecuting,
                            onRunWithAction = { action -> onRunScript(script, action) },
                            onToggleAutoRun = { enabled -> onToggleAutoRun(script, enabled) },
                            onEdit = {
                                editingScript = script
                                showEditorSheet = true
                            },
                            onDelete = { onDeleteScript(script) },
                            onOpenWebUi = { onOpenWebUi(script) }
                        )
                    }
                }
            }
        }
    }

    if (activeWebUiSession != null) {
        PluginWebUiSheet(
            session = activeWebUiSession,
            onExecuteCommand = onExecuteWebUiCommand,
            onDismiss = onDismissWebUi
        )
    }

    if (pendingShellLoad != null) {
        LoadShellPreviewSheet(
            loadResult = pendingShellLoad,
            canRunNow = isConnected && !isExecuting,
            onToggleCandidate = onToggleLoadedCandidate,
            onSetAllSelected = onSetAllLoadedCandidatesSelected,
            onConfirm = onConfirmLoadedShell,
            onDismiss = onDismissLoadedShell
        )
    }

    if (showEditorSheet) {
        ScriptEditorSheet(
            initialScript = editingScript,
            onDismiss = { showEditorSheet = false },
            onSave = { name, fileName, desc, category, content, autoRun ->
                onSaveScript(
                    editingScript?.id ?: 0L,
                    name,
                    fileName,
                    desc,
                    category,
                    content,
                    autoRun
                )
                showEditorSheet = false
            }
        )
    }
}

@Composable
private fun ScriptCard(
    script: ShellScriptEntity,
    isConnected: Boolean,
    isExecuting: Boolean,
    onRunWithAction: (String) -> Unit,
    onToggleAutoRun: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenWebUi: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                script.category == ScriptCategory.VVIP -> VvipGold.copy(alpha = 0.75f)
                script.autoRunOnConnect -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("script_card_${script.id}")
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
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryBadge(script.category)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = script.fileName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = script.name,
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = if (script.autoRunOnConnect) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Auto",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = script.autoRunOnConnect,
                        onCheckedChange = onToggleAutoRun,
                        modifier = Modifier.testTag("script_autorun_${script.id}")
                    )
                }
            }

            if (script.description.isNotBlank()) {
                Text(
                    text = script.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = script.content.lines().take(3).joinToString("\n"),
                    style = TextStyle(
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    modifier = Modifier.padding(10.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val lastCode = script.lastExitCode
                    if (lastCode != null) {
                        Surface(
                            color = if (lastCode == 0) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "exit=$lastCode",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (lastCode == 0) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("edit_script_${script.id}")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit module")
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_script_${script.id}")
                    ) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus module",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    if (script.category == ScriptCategory.PLUGIN) {
                        Button(
                            enabled = !isExecuting,
                            onClick = onOpenWebUi,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("webui_script_${script.id}")
                        ) {
                            Icon(Icons.Filled.Extension, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("WebUI")
                        }
                    } else {
                        OutlinedButton(
                            enabled = !isExecuting,
                            onClick = { onRunWithAction("uninstall") },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("uninstall_script_${script.id}")
                        ) {
                            Text(
                                text = "Uninstall",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Button(
                            enabled = !isExecuting,
                            onClick = { onRunWithAction("install") },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("install_script_${script.id}")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Install")
                        }
                    }
                }
            }
        }
    }
}

/** Kartu preset bawaan: terpisah dari Module VVIP, tanpa edit/hapus/auto-run. */
@Composable
private fun PresetCard(
    preset: ShellScriptEntity,
    isConnected: Boolean,
    isExecuting: Boolean,
    onRunWithAction: (String) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("preset_card_${preset.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "Preset Bawaan",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Filled.Bolt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(text = preset.name, style = MaterialTheme.typography.titleMedium)
            Text(
                text = preset.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    enabled = !isExecuting,
                    onClick = { onRunWithAction("uninstall") },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("uninstall_preset_${preset.id}")
                ) {
                    Text("Uninstall", color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.width(6.dp))
                Button(
                    enabled = !isExecuting,
                    onClick = { onRunWithAction("install") },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("install_preset_${preset.id}")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Install")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScriptEditorSheet(
    initialScript: ShellScriptEntity?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, ScriptCategory, String, Boolean) -> Unit
) {
    var name by rememberSaveable(initialScript?.id) { mutableStateOf(initialScript?.name ?: "") }
    var fileName by rememberSaveable(initialScript?.id) { mutableStateOf(initialScript?.fileName ?: "module_vvip.sh") }
    var description by rememberSaveable(initialScript?.id) { mutableStateOf(initialScript?.description ?: "") }
    var category by rememberSaveable(initialScript?.id) { mutableStateOf(initialScript?.category ?: ScriptCategory.VVIP) }
    var content by rememberSaveable(initialScript?.id) {
        mutableStateOf(
            initialScript?.content ?: "#!/system/bin/sh\necho \"Menjalankan module...\"\n"
        )
    }
    var autoRun by rememberSaveable(initialScript?.id) { mutableStateOf(initialScript?.autoRunOnConnect ?: false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initialScript == null) "Tambah Module / Plugin Baru" else "Edit Module / Plugin",
                style = MaterialTheme.typography.titleLarge
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nama Module / Plugin") },
                placeholder = { Text("Contoh: Mizzx VVIP Performance") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_script_name")
            )

            OutlinedTextField(
                value = fileName,
                onValueChange = { fileName = it },
                label = { Text("Nama File Eksekusi") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_script_filename")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Deskripsi Singkat") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Tipe Paket", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(ScriptCategory.VVIP, ScriptCategory.PLUGIN)) { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.label) }
                    )
                }
            }

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = { Text("Isi Konfigurasi Eksekusi") },
                textStyle = TextStyle(
                    fontFamily = MonoFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                ),
                minLines = 6,
                maxLines = 14,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_script_content")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Run saat Wireless ADB Terhubung", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Jalankan module/plugin otomatis saat sesi ADB aktif",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = autoRun, onCheckedChange = { autoRun = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Batal")
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = content.isNotBlank(),
                    onClick = {
                        onSave(name, fileName, description, category, content, autoRun)
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("save_script_button")
                ) {
                    Text("Simpan Module")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LoadShellPreviewSheet(
    loadResult: ShellLoadResult,
    canRunNow: Boolean,
    onToggleCandidate: (String) -> Unit,
    onSetAllSelected: (Boolean) -> Unit,
    onConfirm: (autoRun: Boolean, runNow: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var autoRunBatch by rememberSaveable(loadResult.sourceLabel) { mutableStateOf(false) }
    val selectedCount = remember(loadResult.candidates) { loadResult.candidates.count { it.selected } }
    val allSelected = selectedCount == loadResult.candidates.size && loadResult.candidates.isNotEmpty()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Archive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pasang (${loadResult.sourceLabel})",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${loadResult.candidates.size} module/plugin ditemukan" +
                            if (loadResult.skippedCount > 0) " • ${loadResult.skippedCount} file pendukung dilewati" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = { onSetAllSelected(!allSelected) },
                    modifier = Modifier.testTag("toggle_all_loaded_button")
                ) {
                    Text(if (allSelected) "Batal Semua" else "Pilih Semua")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(loadResult.candidates, key = { it.id }) { candidate ->
                    LoadedCandidateRow(
                        candidate = candidate,
                        onToggle = { onToggleCandidate(candidate.id) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tandai Auto-Run saat Terhubung",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Otomatis jalankan module/plugin yang dipasang saat ADB aktif",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoRunBatch,
                    onCheckedChange = { autoRunBatch = it },
                    modifier = Modifier.testTag("batch_autorun_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Batal")
                }
                FilledTonalButton(
                    enabled = selectedCount > 0,
                    onClick = { onConfirm(autoRunBatch, false) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_load_shell_button")
                ) {
                    Text("Pasang ($selectedCount)")
                }
                Button(
                    enabled = selectedCount > 0 && canRunNow,
                    onClick = { onConfirm(autoRunBatch, true) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_load_and_run_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Pasang & Run")
                }
            }
        }
    }
}

@Composable
private fun LoadedCandidateRow(
    candidate: LoadedShellCandidate,
    onToggle: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            1.dp,
            if (candidate.selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = candidate.selected,
                onCheckedChange = { onToggle() }
            )
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = candidate.name,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.width(8.dp))
                    CategoryBadge(candidate.category, compact = true)
                }
                Text(
                    text = candidate.sourcePath,
                    style = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

private val VvipGold = Color(0xFFFFC857)

/** Label kategori module. VVIP tampil emas supaya mudah dibedakan. */
@Composable
private fun CategoryBadge(category: ScriptCategory, compact: Boolean = false) {
    val isVvip = category == ScriptCategory.VVIP
    Surface(
        color = if (isVvip) VvipGold else MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(if (compact) 5.dp else 6.dp)
    ) {
        Text(
            text = if (isVvip) "★ ${category.label}" else category.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isVvip) FontWeight.Bold else null,
            color = if (isVvip) Color(0xFF3B2A00) else MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 2.dp else 3.dp
            )
        )
    }
}

@androidx.annotation.Keep
private class MizzxWebUiBridge(
    private val context: android.content.Context,
    private val webViewProvider: () -> android.webkit.WebView?,
    private val modDir: String,
    private val token: String,
    private val onExecuteCommand: (String, String) -> Pair<Int, String>
) {
    @android.webkit.JavascriptInterface
    fun exec(cmd: String): String {
        val (_, out) = onExecuteCommand(cmd, modDir)
        return out
    }

    @android.webkit.JavascriptInterface
    fun exec(cmd: String, optionsJson: String?): String {
        val (_, out) = onExecuteCommand(cmd, modDir)
        return out
    }

    @android.webkit.JavascriptInterface
    fun exec(cmd: String, optionsJson: String?, callbackName: String?) {
        Thread {
            val (code, out) = onExecuteCommand(cmd, modDir)
            if (!callbackName.isNullOrBlank()) {
                val qOut = org.json.JSONObject.quote(out)
                val js = "javascript:if(typeof window['$callbackName']==='function'){window['$callbackName']($code,$qOut,'');}"
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    webViewProvider()?.evaluateJavascript(js, null)
                }
            }
        }.start()
    }

    @android.webkit.JavascriptInterface
    fun execSync(cmd: String): String {
        val (code, out) = onExecuteCommand(cmd, modDir)
        val escaped = org.json.JSONObject.quote(out)
        return """{"errno":$code,"stdout":$escaped,"stderr":""}"""
    }

    @android.webkit.JavascriptInterface
    fun spawn(command: String, argsJson: String?, optionsJson: String?, callbackName: String?) {
        val fullCmd = buildString {
            append(command)
            if (!argsJson.isNullOrBlank()) {
                runCatching {
                    val arr = org.json.JSONArray(argsJson)
                    for (i in 0 until arr.length()) {
                        append(" '").append(arr.getString(i).replace("'", "'\\''")).append("'")
                    }
                }
            }
        }
        exec(fullCmd, optionsJson, callbackName)
    }

    @android.webkit.JavascriptInterface
    fun getToken(): String = token

    @android.webkit.JavascriptInterface
    fun toast(msg: String) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    @android.webkit.JavascriptInterface
    fun fullScreen(enable: Boolean) {
        // No-op: WebUI sudah berjalan layar penuh
    }

    @android.webkit.JavascriptInterface
    fun moduleInfo(): String {
        val id = modDir.substringAfterLast('/')
        return """{"id":${org.json.JSONObject.quote(id)},"moduleDir":${org.json.JSONObject.quote(modDir)}}"""
    }
}

@Composable
private fun PluginWebUiSheet(
    session: com.example.ui.ShellBridgeViewModel.PluginWebUiSession,
    onExecuteCommand: (String, String) -> Pair<Int, String>,
    onDismiss: () -> Unit
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = "WebUI • ${session.modDir}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        TextButton(onClick = onDismiss) {
                            Text("Tutup")
                        }
                    }
                }

                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { ctx ->
                        var webViewRef: android.webkit.WebView? = null
                        android.webkit.WebView(ctx).apply {
                            webViewRef = this
                            isVerticalScrollBarEnabled = true
                            isHorizontalScrollBarEnabled = false
                            overScrollMode = android.view.View.OVER_SCROLL_IF_CONTENT_SCROLLS

                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = true
                            settings.allowContentAccess = true
                            @Suppress("DEPRECATION")
                            settings.allowFileAccessFromFileURLs = true
                            @Suppress("DEPRECATION")
                            settings.allowUniversalAccessFromFileURLs = true
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)

                            val bridge = MizzxWebUiBridge(
                                context = ctx,
                                webViewProvider = { webViewRef },
                                modDir = session.modDir,
                                token = session.bridgeToken,
                                onExecuteCommand = onExecuteCommand
                            )

                            addJavascriptInterface(bridge, "axeron")
                            addJavascriptInterface(bridge, "ksu")
                            addJavascriptInterface(bridge, "AxBridge")

                            webViewClient = object : android.webkit.WebViewClient() {
                                override fun onPageFinished(view: android.webkit.WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    view?.evaluateJavascript(
                                        """
                                        (function() {
                                          if (window.axeron && !window.axeron.run) {
                                            window.axeron.run = function(cmd) {
                                              return Promise.resolve(JSON.parse(window.axeron.execSync(cmd)));
                                            };
                                          }
                                        })();
                                        """.trimIndent(),
                                        null
                                    )
                                }
                            }

                            val urlWithToken = if (session.bridgeToken.isNotEmpty()) {
                                "${android.net.Uri.fromFile(session.indexFile)}?token=${session.bridgeToken}"
                            } else {
                                android.net.Uri.fromFile(session.indexFile).toString()
                            }
                            loadUrl(urlWithToken)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }
}
