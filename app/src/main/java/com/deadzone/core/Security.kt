package com.deadzone.core

enum class SecurityType(val label: String) {
    OPEN("Open, no password"), WEP("WEP, very weak"), WPA("WPA, old"),
    WPA2("WPA2, password protected"), WPA3("WPA3, password protected"), UNKNOWN("Unknown")
}

data class AccessPoint(val ssid: String, val bssid: String, val capabilities: String, val frequencyMhz: Int = 0)

object Security {
    /** Reads the security type from Android scan capabilities, for example "[WPA2-PSK-CCMP][ESS]". */
    fun typeFrom(capabilities: String): SecurityType {
        val c = capabilities.uppercase()
        return when {
            c.isBlank() -> SecurityType.UNKNOWN
            "SAE" in c || "WPA3" in c -> SecurityType.WPA3
            "WPA2" in c || "RSN" in c -> SecurityType.WPA2
            "WPA" in c -> SecurityType.WPA
            "WEP" in c -> SecurityType.WEP
            "ESS" in c -> SecurityType.OPEN
            else -> SecurityType.UNKNOWN
        }
    }

    fun advice(t: SecurityType): String = when (t) {
        SecurityType.OPEN -> "Anyone can join. Avoid banking and passwords on this network."
        SecurityType.WEP, SecurityType.WPA -> "Old security. Ask for the router to use WPA2 or WPA3."
        SecurityType.WPA2, SecurityType.WPA3 -> "Fine for study. Avoid banking on open networks."
        SecurityType.UNKNOWN -> "Security type could not be read."
    }

    /** How many different access points share this network name. */
    fun sameNameCount(scan: List<AccessPoint>, ssid: String): Int =
        scan.filter { it.ssid == ssid }.map { it.bssid }.distinct().size

    /** Other access points on the same frequency as yours, which compete with you for airtime. */
    fun sameChannelCount(scan: List<AccessPoint>, myFrequencyMhz: Int, myBssid: String?): Int =
        if (myFrequencyMhz <= 0) 0
        else scan.filter { it.frequencyMhz == myFrequencyMhz && !it.bssid.equals(myBssid, ignoreCase = true) }
            .map { it.bssid }.distinct().size

    /** Careful wording: a pattern, never proof of an attack. Extenders and mesh Wi-Fi also share names. */
    fun duplicateNameNote(count: Int): String? =
        if (count >= 2) "$count routers use this name. A pattern worth checking, not proof of an attack. Confirm the name with your warden or owner."
        else null
}
