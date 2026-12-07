package com.example.adb

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object AdbAutoConnector {
    private const val TAG = "AdbAutoConnector"

    suspend fun tryAutoReconnect(context: Context, client: AdbClient, onConnected: (String, Int) -> Unit) {
        withContext(Dispatchers.IO) {
            runCatching {
                val host = "127.0.0.1"
                val port = 5555
                Log.d(TAG, "Attempting auto-reconnect to $host:$port")
                val result = client.connect(host, port)
                if (result.isSuccess) {
                    onConnected(host, port)
                }
            }.onFailure {
                Log.d(TAG, "Auto-reconnect failed: ${it.message}")
            }
        }
    }
}
