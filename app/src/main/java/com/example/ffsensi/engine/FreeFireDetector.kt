package com.example.ffsensi.engine

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.example.ffsensi.model.FreeFireApp
import com.example.ffsensi.model.FreeFirePackages

object FreeFireDetector {

    /**
     * Detects installed Free Fire & Free Fire Max games on the device using PackageManager
     * and optional shell verification (pm path).
     */
    suspend fun detectInstalledGames(
        context: Context,
        commandExecutor: (suspend (String) -> Pair<Int, String>)? = null
    ): List<FreeFireApp> {
        val pm = context.packageManager
        val detectedList = mutableListOf<FreeFireApp>()

        // Check Free Fire Standard
        val ffApp = detectSingleGame(
            pm = pm,
            packageName = FreeFirePackages.FREE_FIRE,
            appName = "Free Fire",
            isMax = false,
            commandExecutor = commandExecutor
        )
        detectedList.add(ffApp)

        // Check Free Fire Max
        val ffMaxApp = detectSingleGame(
            pm = pm,
            packageName = FreeFirePackages.FREE_FIRE_MAX,
            appName = "Free Fire MAX",
            isMax = true,
            commandExecutor = commandExecutor
        )
        detectedList.add(ffMaxApp)

        return detectedList
    }

    private suspend fun detectSingleGame(
        pm: PackageManager,
        packageName: String,
        appName: String,
        isMax: Boolean,
        commandExecutor: (suspend (String) -> Pair<Int, String>)?
    ): FreeFireApp {
        var isInstalled = false
        var versionName: String? = null
        var installPath: String? = null

        // Try PackageManager first
        runCatching {
            val info = pm.getPackageInfo(packageName, 0)
            isInstalled = true
            versionName = info.versionName
        }

        // If commandExecutor is available, verify via `pm path`
        if (commandExecutor != null) {
            val (exitCode, output) = runCatching {
                commandExecutor("pm path $packageName")
            }.getOrDefault(-1 to "")

            if (exitCode == 0 && output.isNotBlank() && output.contains("package:")) {
                isInstalled = true
                installPath = output.trim().removePrefix("package:")
            }
        }

        return FreeFireApp(
            packageName = packageName,
            appName = appName,
            isInstalled = isInstalled,
            versionName = versionName,
            isMaxEdition = isMax,
            installPath = installPath
        )
    }

    /**
     * Gets launch Intent for specified Free Fire edition.
     */
    fun getLaunchIntent(context: Context, packageName: String): Intent? {
        val pm = context.packageManager
        pm.getLaunchIntentForPackage(packageName)?.let { intent ->
            return intent.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        }

        // Fallback 1: Direct Component launch (FFMainActivity)
        val mainActivityName = FreeFirePackages.FF_MAIN_ACTIVITY
        val componentIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = ComponentName(packageName, mainActivityName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (componentIntent.resolveActivity(pm) != null) {
            return componentIntent
        }

        // Fallback 2: Package launch intent
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (launcherIntent.resolveActivity(pm) != null) launcherIntent else null
    }
}
