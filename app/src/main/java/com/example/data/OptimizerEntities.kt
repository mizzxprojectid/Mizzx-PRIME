package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "optimizer_backups")
data class OptimizerBackupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tweakId: String,
    val key: String,
    val originalValue: String,
    val targetPackage: String? = null,
    val preset: String,
    val backedUpAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "optimizer_logs")
data class OptimizerLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val preset: String,
    val targetPackagesJson: String,
    val totalTweaks: Int,
    val successCount: Int,
    val failedCount: Int,
    val durationMs: Long,
    val detailsJson: String,
    val executedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "optimizer_benchmarks")
data class BenchmarkResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val preset: String,
    val stage: String, // "BEFORE" or "AFTER"
    val avgFps: Float,
    val minFps: Float,
    val maxFps: Float,
    val frameDrops: Int,
    val avgBatteryTempC: Float,
    val durationSec: Int,
    val recordedAt: Long = System.currentTimeMillis()
)
