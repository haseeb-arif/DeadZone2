package com.deadzone.shared

import android.content.Context
import com.deadzone.core.Sample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalTime
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Fill these two in from Supabase: Project settings -> API.
 * The anon key is meant to be public; the table's row rules (supabase_setup.sql) are what protect the data.
 */
object SupabaseConfig {
    const val URL = "https://nvsqhenwplyyfbvvuxmn.supabase.co"        // for example "https://abcdxyz.supabase.co"
    const val ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Im52c3FoZW53cGx5eWZidnZ1eG1uIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTY2ODI4MjEsImV4cCI6MjExMjI1ODgyMX0.zod9Il-ZEJ24WeZ8VwHFC7btJtl-YYqHi2rmIQZ_BdI"
}

data class SharedRow(val id: String, val mbps: Double, val hour: Int)

/** Opt-in sharing of speed readings between people on the same router. Off until the user joins. */
class SharedBackend(context: Context) {
    private val prefs = context.getSharedPreferences("deadzone_shared", Context.MODE_PRIVATE)
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
    private val json = "application/json".toMediaType()

    val configured: Boolean get() = SupabaseConfig.URL.isNotBlank() && SupabaseConfig.ANON_KEY.isNotBlank()

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(v) { prefs.edit().putBoolean("enabled", v).apply() }

    /** Random ID made on this phone. It is never shown and never tied to a name or number. */
    private val userId: String
        get() = prefs.getString("uid", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("uid", it).apply() }

    private fun myIds(): Set<String> = prefs.getStringSet("myIds", emptySet()) ?: emptySet()

    private fun req(path: String) = Request.Builder()
        .url(SupabaseConfig.URL.trimEnd('/') + "/rest/v1/" + path)
        .header("apikey", SupabaseConfig.ANON_KEY)
        .header("Authorization", "Bearer ${SupabaseConfig.ANON_KEY}")

    suspend fun upload(networkId: String, mbps: Double): Boolean = withContext(Dispatchers.IO) {
        if (!configured || !enabled) return@withContext false
        val id = UUID.randomUUID().toString()
        val body = JSONObject().put("id", id).put("user_id", userId).put("network_id", networkId)
            .put("mbps", Math.round(mbps * 10) / 10.0).put("hour", LocalTime.now().hour).toString()
        try {
            client.newCall(req("shared_readings").header("Prefer", "return=minimal")
                .post(body.toRequestBody(json)).build()).execute().use { r ->
                if (r.isSuccessful) { prefs.edit().putStringSet("myIds", myIds() + id).apply() }
                r.isSuccessful
            }
        } catch (e: Exception) { false }
    }

    /** Recent readings by other people on this router. Null means the server could not be reached. */
    suspend fun fetchRows(networkId: String): List<SharedRow>? = withContext(Dispatchers.IO) {
        if (!configured) return@withContext null
        try {
            client.newCall(req("shared_readings?network_id=eq.$networkId&select=id,mbps,hour&order=created_at.desc&limit=200")
                .get().build()).execute().use { r ->
                if (!r.isSuccessful) return@use null
                val arr = JSONArray(r.body?.string() ?: "[]")
                val mine = myIds()
                (0 until arr.length()).map { arr.getJSONObject(it) }
                    .filter { it.getString("id") !in mine }
                    .map { SharedRow(it.getString("id"), it.getDouble("mbps"), it.optInt("hour", 0)) }
            }
        } catch (e: Exception) { null }
    }

    /** Stops sharing and asks the server to delete everything this phone uploaded. */
    suspend fun leave(): Boolean = withContext(Dispatchers.IO) {
        enabled = false
        if (!configured) return@withContext true
        try {
            val body = JSONObject().put("uid", userId).toString()
            client.newCall(req("rpc/delete_my_readings").post(body.toRequestBody(json)).build()).execute().use { r ->
                if (r.isSuccessful) prefs.edit().remove("myIds").apply()
                r.isSuccessful
            }
        } catch (e: Exception) { false }
    }
}
