package com.example.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import com.example.BuildConfig
import com.example.adb.ShellStreamEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class ShizukuStatus(
    val isInstalled: Boolean = false,
    val isBinderAlive: Boolean = false,
    val hasPermission: Boolean = false,
    val version: Int = -1,
    val uid: Int = -1,
    val isServiceBound: Boolean = false
) {
    val isReady: Boolean get() = isBinderAlive && hasPermission
    val privilegeLabel: String
        get() = when (uid) {
            0 -> "Root (UID 0)"
            2000 -> "ADB Shell (UID 2000)"
            else -> if (uid >= 0) "UID $uid" else "Tidak aktif"
        }
}

/**
 * Manages Shizuku Binder lifecycle, permission prompts, UserService binding,
 * and shell execution through the official Shizuku API.
 */
class ShizukuManager(private val context: Context) {

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val PERMISSION_REQUEST_CODE = 9021
        private const val USER_SERVICE_TAG = "shellbridge_shizuku_runner"
        private const val SHELL_TIMEOUT_MS = 10 * 60 * 1000L
    }

    private val _status = MutableStateFlow(readInitialStatus())
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    @Volatile
    private var userService: IShellUserService? = null

    @Volatile
    private var pendingBindDeferred: CompletableDeferred<IShellUserService?>? = null

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shizuku_shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val userServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val stub = if (service != null && service.pingBinder()) {
                IShellUserService.Stub.asInterface(service)
            } else {
                null
            }
            userService = stub
            pendingBindDeferred?.complete(stub)
            refreshStatus()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            userService = null
            pendingBindDeferred?.complete(null)
            refreshStatus()
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        userService = null
        refreshStatus()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == PERMISSION_REQUEST_CODE) refreshStatus()
        }

    init {
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
        refreshStatus()
    }

    private fun readInitialStatus(): ShizukuStatus {
        val installed = isShizukuInstalled()
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val permission = alive && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        val ver = if (alive) runCatching { Shizuku.getVersion() }.getOrDefault(-1) else -1
        val uid = if (alive) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1
        return ShizukuStatus(
            isInstalled = installed,
            isBinderAlive = alive,
            hasPermission = permission,
            version = ver,
            uid = uid,
            isServiceBound = userService != null
        )
    }

    fun refreshStatus() {
        _status.value = readInitialStatus()
    }

    fun isShizukuInstalled(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    SHIZUKU_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun requestPermission(): Boolean {
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            refreshStatus()
            return false
        }
        if (runCatching { Shizuku.isPreV11() }.getOrDefault(true)) return false

        val alreadyGranted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (alreadyGranted) {
            refreshStatus()
            return true
        }

        return runCatching {
            Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
            true
        }.getOrElse {
            refreshStatus()
            false
        }
    }

    fun openShizukuApp(): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private suspend fun getOrBindUserService(): IShellUserService? {
        userService?.let { existing ->
            if (runCatching { existing.asBinder().pingBinder() }.getOrDefault(false)) {
                return existing
            }
            userService = null
        }

        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return null
        if (runCatching { Shizuku.checkSelfPermission() }.getOrNull() != PackageManager.PERMISSION_GRANTED) {
            return null
        }

        val deferred = CompletableDeferred<IShellUserService?>()
        pendingBindDeferred = deferred
        withContext(Dispatchers.Main) {
            runCatching {
                Shizuku.bindUserService(userServiceArgs, userServiceConnection)
            }.onFailure {
                deferred.complete(null)
            }
        }

        val bound = withTimeoutOrNull(6_000L) { deferred.await() }
        if (pendingBindDeferred === deferred) pendingBindDeferred = null
        refreshStatus()
        return bound
    }

    fun executeCommand(command: String): Flow<ShellStreamEvent> =
        executeViaShizuku(command, isScriptFile = false)

    fun executeScript(scriptContent: String): Flow<ShellStreamEvent> =
        executeViaShizuku(scriptContent, isScriptFile = true)

    private fun executeViaShizuku(payload: String, isScriptFile: Boolean): Flow<ShellStreamEvent> = channelFlow {
        val current = readInitialStatus()
        if (!current.isBinderAlive) {
            send(ShellStreamEvent.Stderr("Layanan Shizuku belum berjalan. Mulai Shizuku dari aplikasi resminya terlebih dahulu."))
            send(ShellStreamEvent.Completed(-1))
            return@channelFlow
        }
        if (!current.hasPermission) {
            send(ShellStreamEvent.Stderr("Izin Shizuku belum diberikan. Minta izin dari layar Koneksi."))
            send(ShellStreamEvent.Completed(-1))
            return@channelFlow
        }

        val service = getOrBindUserService()
        if (service == null) {
            send(ShellStreamEvent.Stderr("Gagal mengikat Shizuku UserService. Periksa status Shizuku lalu coba lagi."))
            send(ShellStreamEvent.Completed(-1))
            return@channelFlow
        }

        val requestId = UUID.randomUUID().toString()
        val completion = CompletableDeferred<Unit>()
        val completionReceived = AtomicBoolean(false)
        val callback = object : IShellOutputCallback.Stub() {
            override fun onOutput(id: String?, isStderr: Boolean, text: String?) {
                if (id != requestId || text.isNullOrEmpty()) return
                val event = if (isStderr) ShellStreamEvent.Stderr(text) else ShellStreamEvent.Stdout(text)
                trySendBlocking(event)
            }

            override fun onComplete(id: String?, exitCode: Int, errorMessage: String?) {
                if (id != requestId) return
                completionReceived.set(true)
                if (!errorMessage.isNullOrBlank()) {
                    trySendBlocking(ShellStreamEvent.Stderr(errorMessage))
                }
                trySendBlocking(ShellStreamEvent.Completed(exitCode))
                completion.complete(Unit)
            }
        }

        try {
            withContext(Dispatchers.IO) {
                service.executeShell(requestId, payload, isScriptFile, callback)
            }
            val finished = withTimeoutOrNull(SHELL_TIMEOUT_MS) {
                completion.await()
                true
            } ?: false
            if (!finished) {
                send(ShellStreamEvent.Stderr("Perintah dihentikan karena melewati batas waktu 10 menit."))
                send(ShellStreamEvent.Completed(124))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            send(ShellStreamEvent.Stderr(e.message ?: "Koneksi shell Shizuku terputus."))
            send(ShellStreamEvent.Completed(-1))
        } finally {
            if (!completionReceived.get()) {
                withContext(NonCancellable + Dispatchers.IO) {
                    runCatching { service.cancelShell(requestId) }
                }
            }
        }
    }

    fun dispose() {
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        runCatching { Shizuku.unbindUserService(userServiceArgs, userServiceConnection, true) }
        userService = null
    }
}
