package com.deadzone.core

enum class Audience { WARDEN, PROVIDER, REGULATOR }
enum class Lang { ENGLISH, URDU }

data class ReportData(
    val audience: Audience,
    val lang: Lang,
    val place: String,
    val planMbps: Double?,
    val avgMbps: Double,
    val readings: Int,
    val outages: Int,
    val dateText: String,
)

/** Fills a letter template with the user's own numbers. The user reviews it before exporting. */
object Report {
    fun letter(d: ReportData): String = when (d.lang) {
        Lang.ENGLISH -> english(d)
        Lang.URDU -> urdu(d)
    }

    private fun english(d: ReportData): String {
        val greeting = when (d.audience) {
            Audience.WARDEN -> "Dear Hostel Warden,"
            Audience.PROVIDER -> "Dear Customer Support,"
            Audience.REGULATOR -> "To the Telecom Regulator,"
        }
        val plan = d.planMbps?.let { "The plan is ${fmtMbps(it)} Mbps. " } ?: ""
        return buildString {
            appendLine(greeting)
            appendLine()
            appendLine("I am writing about the internet at ${d.place}. ${plan}Across ${d.readings} readings taken with the Dead Zone app, the average speed was ${fmtMbps(d.avgMbps)} Mbps.")
            if (d.outages > 0) appendLine("The connection also dropped ${d.outages} time(s) in the same period.")
            appendLine("The readings are attached to this letter. Please look into the problem and tell me what will be done.")
            appendLine()
            appendLine("Thank you,")
            append(d.dateText)
        }
    }

    private fun urdu(d: ReportData): String {
        val greeting = when (d.audience) {
            Audience.WARDEN -> "محترم وارڈن صاحب،"
            Audience.PROVIDER -> "محترم کسٹمر سپورٹ،"
            Audience.REGULATOR -> "محترم ریگولیٹر،"
        }
        val plan = d.planMbps?.let { "ہمارا پیکج ${fmtMbps(it)} Mbps کا ہے۔ " } ?: ""
        return buildString {
            appendLine(greeting)
            appendLine()
            appendLine("میں ${d.place} کے انٹرنیٹ کے بارے میں لکھ رہا ہوں۔ ${plan}Dead Zone ایپ سے لی گئی ${d.readings} ریڈنگز میں اوسط رفتار ${fmtMbps(d.avgMbps)} Mbps رہی۔")
            if (d.outages > 0) appendLine("اسی مدت میں انٹرنیٹ ${d.outages} بار بند ہوا۔")
            appendLine("ریڈنگز اس خط کے ساتھ لگائی گئی ہیں۔ براہ کرم اس مسئلے کو دیکھیں اور بتائیں کہ کیا کارروائی کی جائے گی۔")
            appendLine()
            appendLine("شکریہ،")
            append(d.dateText)
        }
    }
}
