package com.example.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class DiscoveredAdbService(
    val serviceName: String,
    val serviceType: ServiceKind,
    val host: String,
    val port: Int,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    enum class ServiceKind {
        TLS_CONNECT,
        TLS_PAIRING
    }
}

/**
 * Melacak layanan Android Wireless Debugging (`_adb-tls-connect._tcp` & `_adb-tls-pairing._tcp`)
 * secara real-time tanpa cache port basi.
 */
class AdbMdnsDiscovery(context: Context) {

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
    private var multicastLock: android.net.wifi.WifiManager.MulticastLock? = null
    private val resolveExecutor = Executors.newSingleThreadExecutor()

    private val discoveredMap = ConcurrentHashMap<String, DiscoveredAdbService>()
    private val activeCallbacks = ConcurrentHashMap<String, NsdManager.ServiceInfoCallback>()

    private val _services = MutableStateFlow<List<DiscoveredAdbService>>(emptyList())
    val services: StateFlow<List<DiscoveredAdbService>> = _services.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    private var connectListener: NsdManager.DiscoveryListener? = null
    private var pairingListener: NsdManager.DiscoveryListener? = null

    // Antrean serial untuk NsdManager.resolveService (Android < 14 hanya boleh 1 resolve dalam 1 waktu)
    private val resolveQueue = ConcurrentLinkedQueue<Pair<NsdServiceInfo, DiscoveredAdbService.ServiceKind>>()
    private val isResolvingLegacy = AtomicBoolean(false)

    companion object {
        const val SERVICE_TYPE_CONNECT = "_adb-tls-connect._tcp"
        const val SERVICE_TYPE_PAIRING = "_adb-tls-pairing._tcp"
    }

    @Synchronized
    fun startDiscovery() {
        if (_isDiscovering.value) return
        _isDiscovering.value = true

        runCatching {
            if (multicastLock == null) {
                multicastLock = wifiManager?.createMulticastLock("mizzx_adb_mdns")?.apply {
                    setReferenceCounted(false)
                }
            }
            multicastLock?.acquire()
        }

        connectListener = createDiscoveryListener(DiscoveredAdbService.ServiceKind.TLS_CONNECT)
        pairingListener = createDiscoveryListener(DiscoveredAdbService.ServiceKind.TLS_PAIRING)

        runCatching {
            nsdManager.discoverServices(SERVICE_TYPE_CONNECT, NsdManager.PROTOCOL_DNS_SD, connectListener)
        }
        runCatching {
            nsdManager.discoverServices(SERVICE_TYPE_PAIRING, NsdManager.PROTOCOL_DNS_SD, pairingListener)
        }
    }

    @Synchronized
    fun stopDiscovery() {
        if (!_isDiscovering.value) return
        _isDiscovering.value = false

        connectListener?.let { runCatching { nsdManager.stopServiceDiscovery(it) } }
        pairingListener?.let { runCatching { nsdManager.stopServiceDiscovery(it) } }
        connectListener = null
        pairingListener = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activeCallbacks.values.forEach { cb ->
                runCatching { nsdManager.unregisterServiceInfoCallback(cb) }
            }
            activeCallbacks.clear()
        }

        resolveQueue.clear()
        isResolvingLegacy.set(false)
        discoveredMap.clear()
        publishList()

        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
    }

    /**
     * Menghapus entri layanan tertentu jika koneksinya terbukti ditolak (port lama/mati).
     */
    fun invalidateEndpoint(port: Int) {
        val keysToRemove = discoveredMap.filterValues { it.port == port }.keys
        if (keysToRemove.isNotEmpty()) {
            keysToRemove.forEach { discoveredMap.remove(it) }
            publishList()
        }
    }

    private fun createDiscoveryListener(kind: DiscoveredAdbService.ServiceKind): NsdManager.DiscoveryListener {
        return object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
            override fun onDiscoveryStarted(serviceType: String?) {}
            override fun onDiscoveryStopped(serviceType: String?) {}

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                resolveService(serviceInfo, kind)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val key = "${kind.name}:${serviceInfo.serviceName}"
                discoveredMap.remove(key)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    activeCallbacks.remove(key)?.let { cb ->
                        runCatching { nsdManager.unregisterServiceInfoCallback(cb) }
                    }
                }
                publishList()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveService(serviceInfo: NsdServiceInfo, kind: DiscoveredAdbService.ServiceKind) {
        val key = "${kind.name}:${serviceInfo.serviceName}"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Hapus callback lama untuk serviceName yang sama sebelum mendaftarkan pemantau baru
            activeCallbacks.remove(key)?.let { oldCb ->
                runCatching { nsdManager.unregisterServiceInfoCallback(oldCb) }
            }

            val callback = object : NsdManager.ServiceInfoCallback {
                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                    activeCallbacks.remove(key)
                }

                override fun onServiceUpdated(info: NsdServiceInfo) {
                    val rawHost = info.hostAddresses
                        .firstOrNull { it is Inet4Address }?.hostAddress
                        ?: info.hostAddresses.firstOrNull()?.hostAddress
                    val host = AdbProtocol.sanitizeHost(rawHost)
                    if (info.port > 0) {
                        // JANGAN unregister callback di sini agar perubahan port berikutnya tetap terpantau!
                        discoveredMap[key] = DiscoveredAdbService(
                            serviceName = info.serviceName,
                            serviceType = kind,
                            host = host,
                            port = info.port,
                            updatedAtMs = System.currentTimeMillis()
                        )
                        publishList()
                    }
                }

                override fun onServiceLost() {
                    discoveredMap.remove(key)
                    activeCallbacks.remove(key)
                    publishList()
                }

                override fun onServiceInfoCallbackUnregistered() {
                    activeCallbacks.remove(key)
                }
            }

            activeCallbacks[key] = callback
            runCatching {
                nsdManager.registerServiceInfoCallback(serviceInfo, resolveExecutor, callback)
            }.onFailure {
                activeCallbacks.remove(key)
            }
        } else {
            resolveQueue.add(serviceInfo to kind)
            drainLegacyResolveQueue()
        }
    }

    @Suppress("DEPRECATION")
    private fun drainLegacyResolveQueue() {
        if (!isResolvingLegacy.compareAndSet(false, true)) return
        val next = resolveQueue.poll()
        if (next == null) {
            isResolvingLegacy.set(false)
            return
        }

        val (serviceInfo, kind) = next
        runCatching {
            nsdManager.resolveService(
                serviceInfo,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo?, errorCode: Int) {
                        isResolvingLegacy.set(false)
                        drainLegacyResolveQueue()
                    }

                    override fun onServiceResolved(info: NsdServiceInfo) {
                        val rawHost = info.host?.hostAddress
                        val host = AdbProtocol.sanitizeHost(rawHost)
                        if (info.port > 0) {
                            discoveredMap["${kind.name}:${info.serviceName}"] = DiscoveredAdbService(
                                serviceName = info.serviceName,
                                serviceType = kind,
                                host = host,
                                port = info.port,
                                updatedAtMs = System.currentTimeMillis()
                            )
                            publishList()
                        }
                        isResolvingLegacy.set(false)
                        drainLegacyResolveQueue()
                    }
                }
            )
        }.onFailure {
            isResolvingLegacy.set(false)
            drainLegacyResolveQueue()
        }
    }

    private fun publishList() {
        // Urutkan berdasarkan jenis layanan, lalu yang paling baru diperbarui (updatedAtMs descending)
        _services.value = discoveredMap.values.sortedWith(
            compareBy<DiscoveredAdbService> { it.serviceType }
                .thenByDescending { it.updatedAtMs }
        )
    }

    fun isEndpointReachable(host: String, port: Int, timeoutMs: Int = 350): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun findLocalAdbConnectPort(): Int? {
        val executor = java.util.concurrent.Executors.newFixedThreadPool(32)
        val foundPort = java.util.concurrent.atomic.AtomicInteger(-1)
        val latch = java.util.concurrent.CountDownLatch(20000)

        for (port in 30000..49999) {
            if (foundPort.get() != -1) {
                latch.countDown()
                continue
            }
            executor.submit {
                try {
                    if (foundPort.get() == -1) {
                        Socket().use { socket ->
                            socket.connect(InetSocketAddress("127.0.0.1", port), 25)
                            if (foundPort.compareAndSet(-1, port)) {
                                // Port found
                            }
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    latch.countDown()
                }
            }
        }

        try {
            latch.await(3, java.util.concurrent.TimeUnit.SECONDS)
        } catch (_: Exception) {
        } finally {
            executor.shutdownNow()
        }

        val result = foundPort.get()
        return if (result != -1) result else null
    }
}
