package com.deadzone.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.deadzone.core.*
import com.deadzone.ui.AppViewModel
import com.deadzone.ui.theme.*
import com.google.android.gms.location.*
import java.io.File
import java.time.Instant
import java.time.ZoneId

/** Writes the letter to a one-or-more page PDF in the cache folder and opens the share sheet. */
fun sharePdf(ctx: Context, text: String) {
    val doc = PdfDocument()
    val paint = Paint().apply { textSize = 12f }
    val maxChars = 80
    val lines = text.lines().flatMap { it.chunked(maxChars).ifEmpty { listOf("") } }
    val perPage = 48
    lines.chunked(perPage).forEachIndexed { i, page ->
        val p = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, i + 1).create())
        page.forEachIndexed { n, line -> p.canvas.drawText(line, 40f, 60f + n * 15f, paint) }
        doc.finishPage(p)
    }
    val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
    val file = File(dir, "deadzone_report.pdf")
    file.outputStream().use { doc.writeTo(it) }
    doc.close()
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(send, "Share report"))
}

@Composable
fun WallsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val place by vm.place.collectAsState()
    Page("Walls", onBack = onBack) {
        val p = place
        if (p == null) { Body("Add a place first."); return@Page }
        Body("Mark the walls that cross your room. Each wall runs across the whole floor, so use it for the main dividing walls.")
        Text("Walls between columns", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in 1 until p.cols.coerceAtMost(8)) {
                val t = "V$c"
                FilterChip(WallSpec.has(p.walls, t), { vm.toggleWall(t) }, { Text("$c|${c + 1}") })
            }
        }
        Text("Walls between rows", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (r in 1 until p.rows.coerceAtMost(8)) {
                val t = "H$r"
                FilterChip(WallSpec.has(p.walls, t), { vm.toggleWall(t) }, { Text("$r/${r + 1}") })
            }
        }
        Body("Walls make the heat map and the router advice more accurate. The router spot and your readings stay as they are.")
    }
}

private data class WalkPoint(val lat: Double, val lon: Double, val dbm: Int?)

@SuppressLint("MissingPermission")
@Composable
fun WalkScreen(vm: AppViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val cellular by vm.cellularMode.collectAsState()
    val points = remember { mutableStateListOf<WalkPoint>() }
    var walking by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val client = remember { LocationServices.getFusedLocationProviderClient(ctx) }
    val callback = remember {
        object : LocationCallback() {
            override fun onLocationResult(r: LocationResult) {
                r.lastLocation?.let { points += WalkPoint(it.latitude, it.longitude, vm.quickDbm()) }
            }
        }
    }
    DisposableEffect(Unit) { onDispose { client.removeLocationUpdates(callback) } }

    Page("Walk and map", onBack = onBack) {
        Body("Walk slowly outdoors with the app open. Every few seconds it notes where you are and the signal strength. GPS is weak indoors, so use this outside or by windows.")
        PrimaryButton(if (walking) "Stop walking" else "Start walking") {
            if (walking) { client.removeLocationUpdates(callback); walking = false }
            else try {
                val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 4000L).build()
                client.requestLocationUpdates(req, callback, Looper.getMainLooper()); walking = true; note = null
            } catch (e: SecurityException) { note = "Location permission is off. Allow it in the phone's settings for this app." }
        }
        note?.let { Body(it) }
        if (points.size >= 2) {
            val minLat = points.minOf { it.lat }; val maxLat = points.maxOf { it.lat }
            val minLon = points.minOf { it.lon }; val maxLon = points.maxOf { it.lon }
            val spanLat = (maxLat - minLat).coerceAtLeast(1e-5); val spanLon = (maxLon - minLon).coerceAtLeast(1e-5)
            Canvas(Modifier.fillMaxWidth().height(300.dp).background(Surface1, RoundedCornerShape(16.dp))) {
                val pad = 24f
                fun pos(p: WalkPoint) = Offset(
                    pad + ((p.lon - minLon) / spanLon).toFloat() * (size.width - 2 * pad),
                    size.height - pad - ((p.lat - minLat) / spanLat).toFloat() * (size.height - 2 * pad),
                )
                points.zipWithNext().forEach { (a, b) -> drawLine(Color(0xFF9CA3AF), pos(a), pos(b), 3f) }
                points.forEach { p ->
                    val s = p.dbm?.let { statusForDbm(it, if (cellular) SignalKind.CELLULAR else SignalKind.WIFI) }
                    drawCircle(s?.ink() ?: Color.Gray, 9f, pos(p))
                }
            }
            val weak = points.count { p -> p.dbm != null && statusForDbm(p.dbm, if (cellular) SignalKind.CELLULAR else SignalKind.WIFI) == Status.WEAK }
            Body("${points.size} points, ${weak} weak. Colours: green good, amber fair, red weak, grey no signal reading.")
        } else Body("Walk a little and the path will appear here.")
        SecondaryButton("Clear path") { points.clear() }
    }
}

@Composable
fun SimHomeScreen(vm: AppViewModel, onBack: () -> Unit) {
    val all by vm.allReadings.collectAsState()
    var dbm by remember { mutableStateOf<Int?>(null) }
    Page("SIM signal", onBack = onBack) {
        val sim = all.filter { it.signalKind == SignalKind.CELLULAR && it.signalDbm != null }
        Card2(dbm)
        SecondaryButton("Read SIM signal now") { dbm = vm.cellularReading() }
        if (sim.isEmpty()) Body("Turn on SIM signal on the Map screen and test a few spots. They will be listed here.")
        else {
            val weak = sim.filter { statusForDbm(it.signalDbm!!, SignalKind.CELLULAR) == Status.WEAK }
            Text("${sim.size} SIM readings, ${weak.size} weak", style = MaterialTheme.typography.titleMedium)
            val zone = ZoneId.systemDefault()
            val rep = Health.repeatedOutages(weak.map { it.timeMillis }, zone)
            if (rep.isEmpty()) Body("No repeating weak time yet.")
            rep.forEach { InfoCard { Text("Weak signal on ${it.day.name.lowercase().replaceFirstChar { c -> c.uppercase() }}s around ${it.hour}:00, ${it.count} times.") } }
            val best = sim.maxByOrNull { it.signalDbm!! }!!
            Body("Strongest spot so far: square ${best.cell.col + 1},${best.cell.row + 1} at ${best.signalDbm} dBm, read at ${Instant.ofEpochMilli(best.timeMillis).atZone(zone).toLocalTime().withSecond(0).withNano(0)}.")
        }
        Body("SIM signal is how strong the tower is, not how fast data is. A strong signal can still be slow when the tower is busy.")
    }
}

@Composable
private fun Card2(dbm: Int?) = InfoCard {
    if (dbm == null) Text("No reading yet", style = MaterialTheme.typography.titleMedium)
    else {
        val s = statusForDbm(dbm, SignalKind.CELLULAR)
        Text("$dbm dBm", style = MaterialTheme.typography.headlineMedium); StatusChip(s)
    }
}
