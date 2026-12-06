package com.example.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import com.example.BuildConfig
import com.example.adb.ShellStreamEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.util.UUID
import java.util.concurrent.CopyOnWriteArraySet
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
        private const val SHELL_TIMEOUT_MS = 10 * 60 * 1000L
        private const val FIRST_BIND_TIMEOUT_MS = 6_000L
        private const val RETRY_BIND_TIMEOUT_MS = 4_000L

        // Koneksi UserService dipakai bersama oleh semua instance ShizukuManager
        // (ViewModel, OverlayShell, dll) supaya satu instance tidak mematikan service instance lain.
        @Volatile private var sharedService: IShellUserService? = null
        @Volatile private var pendingBind: CompletableDeferred<IShellUserService?>? = null
        @Volatile private var lastBindError: String? = null
        private var sharedArgs: Shizuku.UserServiceArgs? = null
        private const val FAIL_COOLDOWN_MS = 12_000L
        private val bindScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val bindLock = Any()
        @Volatile private var bindJob: Deferred<IShellUserService?>? = null
        @Volatile private var failedUntil = 0L

        private fun resetBindCooldown() {
            failedUntil = 0L
        }
        private val stateListeners = CopyOnWriteArraySet<() -> Unit>()

        private fun notifyState() {
            stateListeners.forEach { runCatching { it() } }
        }

        @Synchronized
        private fun userServiceArgs(context: Context): Shizuku.UserServiceArgs {
            sharedArgs?.let { return it }
            return Shizuku.UserServiceArgs(
                ComponentName(context.packageName, ShellUserService::class.java.name)
            )
                .daemon(false)
                .processNameSuffix("shizuku_shell")
                .debuggable(BuildConfig.DEBUG)
                .version(BuildConfig.VERSION_CODE)
                .also { sharedArgs = it }
        }

        private val sharedConnection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                val stub = if (service != null && service.pingBinder()) {
                    IShellUserService.Stub.asInterface(service)
                } else {
                    lastBindError = "Binder UserService tidak valid"
                    null
                }
                sharedService = stub
                pendingBind?.complete(stub)
                notifyState()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                sharedService = null
                pendingBind?.complete(null)
                notifyState()
            }

            override fun onBindingDied(name: ComponentName?) {
                sharedService = null
                lastBindError = "Proses UserService mati saat dimulai"
                pendingBind?.complete(null)
                notifyState()
            }

            override fun onNullBinding(name: ComponentName?) {
                lastBindError = "UserService mengembalikan binder kosong"
                pendingBind?.complete(null)
                notifyState()
            }
        }
    }

    private val _status = MutableStateFlow(readInitialStatus())
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private val stateListener: () -> Unit = { refreshStatus() }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        resetBindCooldown()
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        sharedService = null
        refreshStatus()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == PERMISSION_REQUEST_CODE) refreshStatus()
        }

    init {
        stateListeners.add(stateListener)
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
            isServiceBound = sharedService != null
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
        resetBindCooldown()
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
        resetBindCooldown()
        val intent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private suspend fun getOrBindUserService(): IShellUserService? {
        sharedService?.let { existing ->
            if (runCatching { existing.asBinder().pingBinder() }.getOrDefault(false)) {
                return existing
            }
            sharedService = null
        }

        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            lastBindError = "binder Shizuku tidak aktif"
            return null
        }
        if (runCatching { Shizuku.checkSelfPermission() }.getOrNull() != PackageManager.PERMISSION_GRANTED) {
            lastBindError = "izin Shizuku belum diberikan"
            return null
        }
        if (runCatching { Shizuku.isPreV11() }.getOrDefault(true)) {
            lastBindError = "versi Shizuku terlalu lama, perbarui aplikasi Shizuku"
            return null
        }

        // Setelah gagal, tolak cepat supaya poller (overlay/FPS) tidak menumpuk antrean bind.
        if (SystemClock.elapsedRealtime() < failedUntil) return null

        // Hanya satu proses bind yang berjalan; berjalan di scope sendiri sehingga
        // timeout/pembatalan pemanggil tidak ikut membatalkan bind.
        val job = synchronized(bindLock) {
            bindJob?.takeIf { it.isActive } ?: bindScope.async { performBind() }.also { bindJob = it }
        }
        return job.await()
    }

    private suspend fun performBind(): IShellUserService? {
        val args = userServiceArgs(context)
        for (attempt in 0..1) {
            lastBindError = null
            val deferred = CompletableDeferred<IShellUserService?>()
            pendingBind = deferred
            withContext(Dispatchers.Main) {
                runCatching {
                    Shizuku.bindUserService(args, sharedConnection)
                }.onFailure {
                    lastBindError = it.message ?: it.javaClass.simpleName
                    deferred.complete(null)
                }
            }

            val timeoutMs = if (attempt == 0) FIRST_BIND_TIMEOUT_MS else RETRY_BIND_TIMEOUT_MS
            val bound = withTimeoutOrNull(timeoutMs) { deferred.await() }
            if (pendingBind === deferred) pendingBind = null
            if (bound != null) {
                failedUntil = 0L
                refreshStatus()
                return bound
            }
            if (lastBindError == null) {
                lastBindError = "timeout ${timeoutMs / 1000} detik menunggu proses UserService"
            }

            if (attempt == 0) {
                withContext(NonCancellable + Dispatchers.Main) {
                    runCatching { Shizuku.unbindUserService(args, sharedConnection, true) }
                }
                delay(500L)
            }
        }
        failedUntil = SystemClock.elapsedRealtime() + FAIL_COOLDOWN_MS
        refreshStatus()
        return null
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
            val fallbackProc = startShizukuProcess(
                if (isScriptFile) arrayOf("sh", "-s") else arrayOf("sh", "-c", payload)
            )
            if (fallbackProc != null) {
                try {
                    if (isScriptFile) {
                        launch(Dispatchers.IO) {
                            runCatching {
                                fallbackProc.outputStream.bufferedWriter(Charsets.UTF_8).use { w ->
                                    w.write(payload)
                                    if (!payload.endsWith("\n")) w.newLine()
                                    w.flush()
                                }
                            }
                        }
                    }
                    val outJob = launch(Dispatchers.IO) {
                        runCatching {
                            fallbackProc.inputStream.bufferedReader(Charsets.UTF_8).use { r ->
                                val buf = CharArray(2048)
                                while (true) {
                                    val n = r.read(buf)
                                    if (n <= 0) break
                                    trySendBlocking(ShellStreamEvent.Stdout(String(buf, 0, n)))
                                }
                            }
                        }
                    }
                    val errJob = launch(Dispatchers.IO) {
                        runCatching {
                            fallbackProc.errorStream.bufferedReader(Charsets.UTF_8).use { r ->
                                val buf = CharArray(2048)
                                while (true) {
                                    val n = r.read(buf)
                                    if (n <= 0) break
                                    trySendBlocking(ShellStreamEvent.Stderr(String(buf, 0, n)))
                                }
                            }
                        }
                    }
                    val code = withContext(Dispatchers.IO) {
                        withTimeoutOrNull(SHELL_TIMEOUT_MS) {
                            outJob.join()
                            errJob.join()
                            fallbackProc.waitFor()
                        } ?: run {
                            fallbackProc.destroy()
                            send(ShellStreamEvent.Stderr("Perintah dihentikan karena melewati batas waktu 10 menit."))
                            -1
                        }
                    }
                    send(ShellStreamEvent.Completed(code))
                } catch (e: CancellationException) {
                    runCatching { fallbackProc.destroy() }
                    throw e
                } catch (e: Exception) {
                    runCatching { fallbackProc.destroy() }
                    send(ShellStreamEvent.Stderr(e.message ?: "Eksekusi Shizuku gagal."))
                    send(ShellStreamEvent.Completed(-1))
                }
                return@channelFlow
            }
            val reason = lastBindError?.let { " ($it)" }.orEmpty()
            send(ShellStreamEvent.Stderr("Gagal mengikat Shizuku UserService$reason. Periksa status Shizuku lalu coba lagi."))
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
        stateListeners.remove(stateListener)
        // Sengaja TIDAK memanggil unbindUserService(remove = true): koneksi dipakai bersama
        // instance lain. Shizuku membersihkan service otomatis saat proses aplikasi berakhir.
    }

    private fun startShizukuProcess(cmd: Array<String>): Process? = runCatching {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java
        )
        method.isAccessible = true
        method.invoke(null, cmd, null, null) as? Process
    }.getOrNull()
}
