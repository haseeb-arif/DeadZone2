package com.deadzone.core

import java.security.MessageDigest

/** Turns a router's hardware address into an anonymous ID, so the server never stores the address itself. */
object NetworkId {
    private const val SALT = "deadzone-v1:"

    fun hash(bssid: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest((SALT + bssid.trim().lowercase()).toByteArray())
        return bytes.take(8).joinToString("") { "%02x".format(it) }
    }

    /** Android returns this placeholder when it will not reveal the real address. */
    fun isUsable(bssid: String?): Boolean =
        !bssid.isNullOrBlank() && !bssid.startsWith("02:00:00") && bssid != "00:00:00:00:00:00"
}
