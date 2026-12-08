package com.example.adb

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AdbPairingService : Service() {

    companion object {
        const val CHANNEL_ID = "mizzx_adb_pairing_v2"
        const val NOTIFICATION_ID = 8787
        const val KEY_PAIRING_CODE = "key_pairing_code"

        const val ACTION_START_SEARCH = "com.example.adb.ACTION_START_SEARCH"
        const val ACTION_SUBMIT_CODE = "com.example.adb.ACTION_SUBMIT_CODE"
        const val ACTION_STOP_SEARCH = "com.example.adb.ACTION_STOP_SEARCH"

        fun start(context: Context) {
            val intent = Intent(context, AdbPairingService::class.java).apply {
                action = ACTION_START_SEARCH
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AdbPairingService::class.java))
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var mdnsDiscovery: AdbMdnsDiscovery
    private lateinit var keyManager: AdbKeyManager
    private lateinit var pairingClient: AdbPairingClient
    private lateinit var notificationManager: NotificationManager

    private var watchJob: Job? = null
    @Volatile private var latestPairingService: DiscoveredAdbService? = null
    @Volatile private var latestConnectService: DiscoveredAdbService? = null

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        createNotificationChannel()

        keyManager = AdbKeyManager(applicationContext)
        pairingClient = AdbPairingClient(keyManager)
        mdnsDiscovery = AdbMdnsDiscovery(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SEARCH -> {
                mdnsDiscovery.stopDiscovery()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_SUBMIT_CODE -> {
                val remoteInput = RemoteInput.getResultsFromIntent(intent)
                val rawCode = remoteInput?.getCharSequence(KEY_PAIRING_CODE)?.toString().orEmpty()
                val cleanCode = rawCode.filter { it.isDigit() }
                if (cleanCode.length == 6) {
                    handlePairingCode(cleanCode)
                } else {
                    updateNotification(
                        title = "Kode pairing tidak valid",
                        text = "Masukkan 6 digit kode penyambungan Wi-Fi.",
                        showReplyInput = true
                    )
                }
                return START_NOT_STICKY
            }

            else -> {
                startSearchingState()
            }
        }
        return START_NOT_STICKY
    }

    private fun startSearchingState() {
        val initialNotif = buildNotification(
            title = "Searching for pairing service",
            text = "Buka Debugging nirkabel > Pasangkan perangkat dengan kode penyambungan.",
            showReplyInput = false
        )

        val startedForeground = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    initialNotif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, initialNotif)
            }
        }.isSuccess

        if (!startedForeground) {
            notificationManager.notify(NOTIFICATION_ID, initialNotif)
        }

        mdnsDiscovery.stopDiscovery()
        mdnsDiscovery.startDiscovery()

        watchJob?.cancel()
        watchJob = serviceScope.launch {
            mdnsDiscovery.services.collect { services ->
                val pairing = services.firstOrNull {
                    it.serviceType == DiscoveredAdbService.ServiceKind.TLS_PAIRING
                }
                val connect = services.firstOrNull {
                    it.serviceType == DiscoveredAdbService.ServiceKind.TLS_CONNECT
                }

                if (connect != null) {
                    latestConnectService = connect
                }

                if (pairing != null && pairing != latestPairingService) {
                    latestPairingService = pairing
                    updateNotification(
                        title = "Pairing service found",
                        text = "Ketuk 'Pairing code' dan masukkan kode 6 digit.",
                        showReplyInput = true
                    )
                } else if (pairing == null && latestPairingService != null) {
                    latestPairingService = null
                    updateNotification(
                        title = "Searching for pairing service",
                        text = "Menunggu dialog kode penyambungan Wi-Fi...",
                        showReplyInput = false
                    )
                }
            }
        }
    }

    private fun handlePairingCode(code: String) {
        val target = latestPairingService
        if (target == null) {
            updateNotification(
                title = "Pairing service tidak ditemukan",
                text = "Pastikan dialog 6 digit kode masih terbuka di layar.",
                showReplyInput = false
            )
            return
        }

        updateNotification(
            title = "Memasangkan perangkat...",
            text = "Memverifikasi kode penyambungan Wi-Fi...",
            showReplyInput = false
        )

        serviceScope.launch {
            val result = when (val res = pairingClient.pair("127.0.0.1", target.port, code)) {
                is AdbPairingClient.PairingResult.Success -> Result.success(res.peerGuid)
                is AdbPairingClient.PairingResult.Failure -> {
                    when (val res2 = pairingClient.pair(target.host, target.port, code)) {
                        is AdbPairingClient.PairingResult.Success -> Result.success(res2.peerGuid)
                        is AdbPairingClient.PairingResult.Failure -> Result.failure(Exception(res2.reason))
                    }
                }
            }

            result.onSuccess {
                delay(400L)
                val connectPort = latestConnectService?.port ?: 0
                if (connectPort > 0) {
                    getSharedPreferences("mizzx_adb_prefs", MODE_PRIVATE)
                        .edit()
                        .putInt("last_connect_port", connectPort)
                        .apply()
                }

                stopForeground(STOP_FOREGROUND_DETACH)
                notificationManager.notify(
                    NOTIFICATION_ID,
                    buildNotification(
                        title = "Pairing successful",
                        text = "You can start Mizzx PRIME+ now.",
                        showReplyInput = false,
                        showStopAction = false
                    )
                )
                mdnsDiscovery.stopDiscovery()
                stopSelf()
            }.onFailure { err ->
                updateNotification(
                    title = "Pairing gagal",
                    text = err.message ?: "Kode salah atau kedaluwarsa. Coba masukkan ulang.",
                    showReplyInput = true
                )
            }
        }
    }

    private fun updateNotification(
        title: String,
        text: String,
        showReplyInput: Boolean,
        showStopAction: Boolean = true
    ) {
        notificationManager.notify(
            NOTIFICATION_ID,
            buildNotification(title, text, showReplyInput, showStopAction)
        )
    }

    private fun buildNotification(
        title: String,
        text: String,
        showReplyInput: Boolean,
        showStopAction: Boolean = true
    ): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOnlyAlertOnce(true)
            .setOngoing(showStopAction)

        if (showReplyInput) {
            val remoteInput = RemoteInput.Builder(KEY_PAIRING_CODE)
                .setLabel("Pairing code")
                .build()

            val replyIntent = Intent(this, AdbPairingService::class.java).apply {
                action = ACTION_SUBMIT_CODE
            }
            val replyPendingIntent = PendingIntent.getService(
                this,
                101,
                replyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )

            val replyAction = NotificationCompat.Action.Builder(
                android.R.drawable.ic_menu_send,
                "Pairing code",
                replyPendingIntent
            )
                .addRemoteInput(remoteInput)
                .setAllowGeneratedReplies(false)
                .build()

            builder.addAction(replyAction)
        }

        if (showStopAction) {
            val stopIntent = Intent(this, AdbPairingService::class.java).apply {
                action = ACTION_STOP_SEARCH
            }
            val stopPendingIntent = PendingIntent.getService(
                this,
                102,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Stop searching", stopPendingIntent)
        }

        return builder.build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Wireless ADB Pairing",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Mendeteksi layanan Wireless Debugging secara otomatis"
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        watchJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }
}
