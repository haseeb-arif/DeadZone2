package com.deadzone.data

import android.content.Context

/** Small settings kept on the phone. */
class Settings(context: Context) {
    private val p = context.getSharedPreferences("deadzone_settings", Context.MODE_PRIVATE)

    var urdu: Boolean
        get() = p.getBoolean("urdu", false)
        set(v) { p.edit().putBoolean("urdu", v).apply() }

    /** The speed the provider promises, in Mbps, used in report letters. Empty when unknown. */
    var planMbps: String
        get() = p.getString("plan", "") ?: ""
        set(v) { p.edit().putString("plan", v).apply() }
}
