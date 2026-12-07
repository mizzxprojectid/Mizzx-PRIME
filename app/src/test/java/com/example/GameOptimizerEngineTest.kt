package com.example

import com.example.data.OptimizerBackupEntity
import com.example.data.OptimizerLogEntity
import com.example.data.ShellBridgeDao
import com.example.data.ShellBridgeRepository
import com.example.optimizer.engine.GameOptimizerEngine
import com.example.optimizer.model.OptimizerModule
import com.example.optimizer.model.OptimizerPreset
import com.example.optimizer.registry.GameOptimizerRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeDao : ShellBridgeDao {
    override fun observeScripts() = emptyFlow<List<com.example.data.ShellScriptEntity>>()
    override suspend fun getAutoRunScripts() = emptyList<com.example.data.ShellScriptEntity>()
    override suspend fun getScriptCount() = 0
    override suspend fun getAllScriptFileNames() = emptyList<String>()
    override suspend fun insertScript(script: com.example.data.ShellScriptEntity) = 1L
    override suspend fun insertScripts(scripts: List<com.example.data.ShellScriptEntity>) {}
    override suspend fun updateScript(script: com.example.data.ShellScriptEntity) {}
    override suspend fun deleteScriptById(id: Long) {}
    override suspend fun deleteLegacyBreventStarter() {}
    override suspend fun migrateLegacyBreventCategory() {}
    override suspend fun deleteNonModuleScripts() {}
    override suspend fun setAutoRun(id: Long, enabled: Boolean) {}
    override suspend fun updateScriptRunResult(id: Long, timestamp: Long, exitCode: Int) {}
    override fun observeLogs() = emptyFlow<List<com.example.data.ExecutionLogEntity>>()
    override suspend fun insertLog(log: com.example.data.ExecutionLogEntity) = 1L
    override suspend fun clearLogs() {}

    override fun observeOptimizerBackups() = emptyFlow<List<OptimizerBackupEntity>>()
    override suspend fun getAllOptimizerBackups() = emptyList<OptimizerBackupEntity>()
    override suspend fun insertOptimizerBackup(backup: OptimizerBackupEntity) = 1L
    override suspend fun insertOptimizerBackups(backups: List<OptimizerBackupEntity>) {}
    override suspend fun deleteOptimizerBackupByTweakId(tweakId: String) {}
    override suspend fun clearOptimizerBackups() {}
    override fun observeOptimizerLogs() = emptyFlow<List<OptimizerLogEntity>>()
    override suspend fun insertOptimizerLog(log: OptimizerLogEntity) = 1L
    override suspend fun clearOptimizerLogs() {}
    override fun observeBenchmarks() = emptyFlow<List<com.example.data.BenchmarkResultEntity>>()
    override suspend fun insertBenchmarkResult(benchmark: com.example.data.BenchmarkResultEntity) = 1L
    override suspend fun clearBenchmarks() {}
}

class GameOptimizerEngineTest {

    private lateinit var repository: ShellBridgeRepository
    private lateinit var engine: GameOptimizerEngine

    @Before
    fun setUp() {
        repository = ShellBridgeRepository(FakeDao())
        engine = GameOptimizerEngine(repository)
    }

    @Test
    fun registry_containsValidTweaksForAllModules() {
        val tweaks = GameOptimizerRegistry.allTweaks
        assertTrue("Tweaks registry tidak boleh kosong", tweaks.isNotEmpty())

        val modules = tweaks.map { it.module }.toSet()
        assertTrue("Modul Render Tuning harus ada", modules.contains(OptimizerModule.RENDER_TUNING))
        assertTrue("Modul Responsivitas harus ada", modules.contains(OptimizerModule.RESPONSIVENESS))
        assertTrue("Modul Game Profile harus ada", modules.contains(OptimizerModule.GAME_PROFILE))
        assertTrue("Modul Background Control harus ada", modules.contains(OptimizerModule.BACKGROUND_CONTROL))
        assertTrue("Modul Dex Compiler harus ada", modules.contains(OptimizerModule.DEX_COMPILER))
        assertTrue("Modul Cleaner harus ada", modules.contains(OptimizerModule.CLEANER))
        assertTrue("Modul Smooth UI harus ada", modules.contains(OptimizerModule.SMOOTH_UI))
    }

    @Test
    fun getTweaksForPreset_filtersRecommendedModules() {
        val ecoTweaks = GameOptimizerRegistry.getTweaksForPreset(
            preset = OptimizerPreset.HEMAT,
            selectedModules = OptimizerPreset.HEMAT.recommendedModules
        )
        assertTrue("Eco preset harus memiliki set setidaknya 1 tweak", ecoTweaks.isNotEmpty())

        val hasRenderTuning = ecoTweaks.any { it.module == OptimizerModule.RENDER_TUNING }
        assertEquals("Eco preset default tidak menyertakan Render Tuning", false, hasRenderTuning)
    }

    @Test
    fun runOptimization_executesCommandsAndProducesSummary() = runBlocking {
        val events = engine.runOptimization(
            preset = OptimizerPreset.HEMAT,
            selectedModules = setOf(OptimizerModule.CLEANER),
            targetPackages = listOf("com.mobile.legends"),
            commandExecutor = { _ ->
                0 to "applied ok"
            }
        ).toList()

        assertTrue("Event progress harus dipancarkan", events.isNotEmpty())

        val finishedEvent = events.last() as? GameOptimizerEngine.EngineProgressEvent.Finished
        assertNotNull("Event terakhir harus berupa Finished", finishedEvent)
        assertEquals("Preset harus cocok", OptimizerPreset.HEMAT, finishedEvent!!.summary.preset)
        assertTrue("Total sukses harus > 0", finishedEvent.summary.totalSuccess > 0)
    }
}
