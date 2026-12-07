package com.deadzone.measure

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.deadzone.core.AccessPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class SpeedResult(
    val downMbps: Double?,
    val upMbps: Double? = null,
    val delayMs: Double?,
    val jitterMs: Double?,
    val lossPct: Double?,
)

/** Reads signal strength from the phone. Both calls return null when the phone will not say. */
class SignalProbe(private val context: Context) {

    @Suppress("DEPRECATION")
    fun wifiDbm(): Int? {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
        val info = wm.connectionInfo ?: return null
        val rssi = info.rssi
        return if (rssi in -127..-1) rssi else null
    }

    @Suppress("DEPRECATION")
    fun wifiFrequencyMhz(): Int {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return 0
        return wm.connectionInfo?.frequency ?: 0
    }

    @Suppress("DEPRECATION")
    fun wifiBssid(): String? {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
        return wm.connectionInfo?.bssid
    }

    fun cellularDbm(): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return null
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return null
        val s = tm.signalStrength ?: return null
        return s.cellSignalStrengths.firstOrNull()?.dbm?.takeIf { it in -140..-30 }
    }

    /** Nearby networks. Android limits how often Wi-Fi scans may run, so this can return old results. */
    @Suppress("DEPRECATION")
    fun nearby(): List<AccessPoint> {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return emptyList()
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return emptyList()
        return try {
            wm.scanResults.map { AccessPoint(it.SSID.orEmpty(), it.BSSID.orEmpty(), it.capabilities.orEmpty(), it.frequency) }
        } catch (e: SecurityException) {
            emptyList()
        }
    }
}

/** A small speed test: delay and jitter from short requests, speed from one download. */
class SpeedTest {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun run(): SpeedResult = withContext(Dispatchers.IO) {
        val pings = mutableListOf<Double>()
        var failed = 0
        repeat(PINGS) {
            val t0 = System.nanoTime()
            try {
                client.newCall(Request.Builder().url("$BASE?bytes=0").build()).execute().use { r ->
                    if (r.isSuccessful) pings += (System.nanoTime() - t0) / 1e6 else failed++
                }
            } catch (e: Exception) {
                failed++
            }
        }
        val delay = pings.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
        val jitter = if (pings.size >= 2) pings.zipWithNext { a, b -> abs(a - b) }.average() else null
        val loss = failed * 100.0 / PINGS

        val down = try {
            val t0 = System.nanoTime()
            var bytes = 0L
            client.newCall(Request.Builder().url("$BASE?bytes=$DOWN_BYTES").build()).execute().use { r ->
                val src = r.body?.source()
                val buf = ByteArray(16 * 1024)
                val stream = src?.inputStream()
                while (stream != null) {
                    val n = stream.read(buf)
                    if (n < 0) break
                    bytes += n
                }
            }
            val secs = (System.nanoTime() - t0) / 1e9
            if (bytes > 0 && secs > 0) bytes * 8 / 1e6 / secs else null
        } catch (e: Exception) {
            null
        }
        val up = try {
            val body = ByteArray(UP_BYTES).toRequestBody()
            val t0 = System.nanoTime()
            client.newCall(Request.Builder().url("https://speed.cloudflare.com/__up").post(body).build())
                .execute().use { r -> if (!r.isSuccessful) null else UP_BYTES * 8 / 1e6 / ((System.nanoTime() - t0) / 1e9) }
        } catch (e: Exception) {
            null
        }
        SpeedResult(down, up, delay, jitter, loss)
    }

    companion object {
        private const val BASE = "https://speed.cloudflare.com/__down"
        private const val DOWN_BYTES = 6_000_000
        private const val PINGS = 6
        private const val UP_BYTES = 1_000_000
    }
}
