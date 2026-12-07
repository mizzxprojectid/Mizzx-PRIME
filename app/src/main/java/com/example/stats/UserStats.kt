package com.example.stats

import android.content.Context
import android.os.Build
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Penghitung pengguna anonim berbasis Firebase.
 *
 * Data yang dikirim (tanpa nama/email/IMEI/ID iklan):
 *   - UID anonim Firebase (acak, dibuat per-instalasi)
 *   - waktu pertama & terakhir dibuka, versi aplikasi, versi Android (SDK)
 *
 * Total pengguna disimpan di dokumen `stats/global.total` dan hanya naik 1 saat
 * sebuah instalasi baru terdaftar (diverifikasi oleh firestore.rules).
 * Jika Firebase belum dikonfigurasi (google-services.json belum ada), semua fungsi
 * diam-diam tidak melakukan apa-apa dan aplikasi tetap berjalan normal.
 */
object UserStats {
    private const val PREFS = "prime_user_stats"
    private const val KEY_REGISTERED_UID = "registered_uid"
    private const val KEY_LAST_PING = "last_ping_ms"
    private const val PING_INTERVAL_MS = 24L * 60 * 60 * 1000

    private fun isConfigured(context: Context): Boolean =
        runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    /** Daftarkan instalasi ini (sekali) dan perbarui "terakhir dibuka" maksimal 1x per hari. */
    suspend fun registerIfNeeded(context: Context) {
        val app = context.applicationContext
        if (!isConfigured(app)) return
        runCatching {
            val auth = FirebaseAuth.getInstance()
            val uid = auth.currentUser?.uid ?: auth.signInAnonymously().await().user?.uid ?: return
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val db = FirebaseFirestore.getInstance()
            val userRef = db.collection("users").document(uid)
            val version = runCatching {
                app.packageManager.getPackageInfo(app.packageName, 0).versionName
            }.getOrNull() ?: "?"

            if (prefs.getString(KEY_REGISTERED_UID, null) != uid) {
                val registered = runCatching {
                    db.runBatch { b ->
                        b.set(
                            userRef,
                            mapOf(
                                "createdAt" to FieldValue.serverTimestamp(),
                                "lastSeen" to FieldValue.serverTimestamp(),
                                "appVersion" to version,
                                "sdk" to Build.VERSION.SDK_INT
                            )
                        )
                        b.set(
                            db.collection("stats").document("global"),
                            mapOf("total" to FieldValue.increment(1)),
                            SetOptions.merge()
                        )
                    }.await()
                }.isSuccess
                if (registered || touch(userRef, version)) {
                    prefs.edit().putString(KEY_REGISTERED_UID, uid).putLong(KEY_LAST_PING, now).apply()
                }
            } else if (now - prefs.getLong(KEY_LAST_PING, 0L) > PING_INTERVAL_MS) {
                if (touch(userRef, version)) prefs.edit().putLong(KEY_LAST_PING, now).apply()
            }
        }
    }

    private suspend fun touch(
        userRef: com.google.firebase.firestore.DocumentReference,
        version: String
    ): Boolean = runCatching {
        userRef.update(
            mapOf(
                "lastSeen" to FieldValue.serverTimestamp(),
                "appVersion" to version,
                "sdk" to Build.VERSION.SDK_INT
            )
        ).await()
    }.isSuccess

    /** Total pengguna terdaftar, atau null bila belum bisa diambil (offline / belum dikonfigurasi). */
    suspend fun fetchTotal(context: Context): Long? {
        if (!isConfigured(context.applicationContext)) return null
        return runCatching {
            FirebaseFirestore.getInstance()
                .collection("stats").document("global")
                .get().await()
                .let { if (it.exists()) it.getLong("total") else 0L }
        }.getOrNull()
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
