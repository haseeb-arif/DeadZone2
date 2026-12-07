package com.deadzone.ui.screens

import android.Manifest
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.deadzone.data.PlaceEntity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deadzone.core.*
import com.deadzone.ui.AppViewModel
import com.deadzone.ui.TestState
import com.deadzone.ui.theme.*
import com.deadzone.shared.SharedRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun WelcomeScreen(onStart: () -> Unit, onSkip: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    val pages = listOf(
        Triple(Icons.Filled.Wifi, "See where your connection works", "Test a spot, see a map, and get proof to fix weak Wi-Fi or mobile signal."),
        Triple(Icons.Filled.Map, "A map of your room", "Squares turn green, amber or red, with a shape and a number, so weak corners stand out."),
        Triple(Icons.Filled.Router, "Advice you can use", "Why a spot is weak, where the router should go, and a letter you can send."),
    )
    val (icon, title, text) = pages[page]
    Page("Dead Zone") {
        InfoCard {
            IconBadge(icon)
            Text(title, style = MaterialTheme.typography.titleMedium)
            Body(text)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.semantics { contentDescription = "Page ${page + 1} of 3" }) {
                repeat(3) { i ->
                    Box(Modifier.size(if (i == page) 24.dp else 8.dp, 8.dp).background(if (i == page) Primary else Line, CircleShape))
                }
            }
        }
        PrimaryButton(if (page < 2) "Next" else "Get started", onClick = { if (page < 2) page++ else onStart() })
        TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Skip") }
    }
}
@Composable
private fun FeatureRow(icon: ImageVector, title: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon)
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Body(text)
        }
    }
}

@Composable
fun PermissionsScreen(onDone: () -> Unit) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onDone() }
    Page("Before we start", subtitle = "Both permissions are optional. The speed test works without them.") {
        InfoCard {
            FeatureRow(Icons.Filled.LocationOn, "Location", "Android needs it to show nearby Wi-Fi networks and which router you are on.")
            FeatureRow(Icons.Filled.SimCard, "Phone state", "Lets us read your SIM signal strength.")
        }
        SectionTitle("What we never collect")
        InfoCard {
            listOf("Your name, number or contacts", "Your location history (the walk map is not saved)", "Anything shared, unless you turn sharing on").forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = GoodInk)
                    Text(t, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        InfoCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Share my readings", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Body("Off. You can turn it on later.")
                }
                Switch(checked = false, onCheckedChange = null, enabled = false)
            }
        }
        PrimaryButton("Allow", onClick = {
            launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.READ_PHONE_STATE))
        })
        SecondaryButton("Not now", onDone)
    }
}
@Composable
fun HomeScreen(vm: AppViewModel, onTest: () -> Unit, onAddPlace: () -> Unit, onSpot: () -> Unit) {
    val place by vm.place.collectAsState()
    val allForPlace by vm.readings.collectAsState()
    val spot by vm.spot.collectAsState()
    val cellular by vm.cellularMode.collectAsState()
    val p = place
    if (p == null) {
        Page("Dead Zone", subtitle = "Map your signal, room by room") {
            InfoCard {
                IconBadge(Icons.Filled.Wifi)
                Text("No places yet", style = MaterialTheme.typography.titleMedium)
                Body("A place is a room or floor. You test a few squares and the app draws a map of where the signal is strong and weak.")
            }
            PrimaryButton("Add your first place", onClick = onAddPlace)
        }
        return
    }
    val readings = allForPlace.filter { (it.signalKind == SignalKind.CELLULAR) == cellular }
    val speeds = speedsByCell(readings)
    val weak = speeds.values.count { statusForMbps(it) == Status.WEAK }
    val bestCell = speeds.maxByOrNull { it.value }?.key
    val s = spot
    val last = if (s == null) null else readings.filter { it.cell == s }.maxByOrNull { it.timeMillis }
    Page(p.name, subtitle = "${speeds.size} of ${p.cols * p.rows} squares tested") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModeChip("Wi-Fi", !cellular, Modifier.weight(1f)) { vm.cellularMode.value = false }
            ModeChip("SIM", cellular, Modifier.weight(1f)) { vm.cellularMode.value = true }
        }
        if (cellular) Body("SIM mode records tower signal. Turn Wi-Fi off first if you want the speed to be your SIM's speed.")
        if (speeds.isEmpty()) {
            InfoCard {
                Text("Take your first test", style = MaterialTheme.typography.titleMedium)
                Body("1. Tap a square below.  2. Stand in that spot in your room.  3. Press Test. Do 3 or more squares to unlock the router advice.")
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricTile("Weak squares", "$weak", Modifier.weight(1f))
                MetricTile("Best speed", bestCell?.let { fmtMbps(speeds.getValue(it)) + " Mbps" } ?: "None yet", Modifier.weight(1f))
            }
        }
        InfoCard {
            HeatGrid(vm.grid(p), speeds, vm.router(p), s, onTap = { vm.spot.value = it }, best = bestCell)
            Legend()
            Body("Good is 8 Mbps or more, Fair 3 to 8, Weak under 3. A ~ means an estimate between your tests. Blue R is your router. The black ring marks your best spot.")
        }
        InfoCard {
            if (s == null) {
                Text("You are at: nowhere yet", style = MaterialTheme.typography.titleMedium)
                Body("Tap a square on the map, stand there, then press Test.")
            } else {
                Text("You are at: square ${s.col + 1}, ${s.row + 1}", style = MaterialTheme.typography.titleMedium)
                if (last == null) Body("Not tested yet.")
                else {
                    last.status()?.let { StatusChip(it) }
                    Body("Last test ${clock(last.timeMillis)}" + (last.downMbps?.let { ", ${fmtMbps(it)} Mbps" } ?: ""))
                }
            }
        }
        PrimaryButton(if (s == null) "Pick a square first" else "Test this square", enabled = s != null, onClick = {
            vm.runTest(s!!, signalOnly = false); onTest()
        })
        if (s != null) {
            TextButton(onClick = { vm.runTest(s, signalOnly = true); onTest() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Signal only, no data used")
            }
            if (last != null) TextButton(onClick = onSpot, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("See history for this square")
            }
        }
        val recent = readings.take(4)
        if (recent.isNotEmpty()) {
            SectionTitle("Recent tests")
            recent.forEach { r ->
                InfoCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        r.status()?.let { StatusChip(it) }
                        Column(Modifier.weight(1f)) {
                            Text(r.downMbps?.let { "${fmtMbps(it)} Mbps" } ?: r.signalDbm?.let { "$it dBm" } ?: "No data",
                                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            Body("Square ${r.cell.col + 1}, ${r.cell.row + 1} · ${clock(r.timeMillis)}")
                        }
                    }
                }
            }
        }
    }
}
@Composable
fun TestingScreen(vm: AppViewModel, onDone: () -> Unit, onFailed: () -> Unit, onCancel: () -> Unit) {
    val state by vm.test.collectAsState()
    var tenths by remember { mutableIntStateOf(0) }
    LaunchedEffect(state) {
        when (state) {
            is TestState.Done -> onDone()
            is TestState.Failed -> onFailed()
            else -> {}
        }
    }
    LaunchedEffect(Unit) {
        while (true) { delay(100); tenths++ }
    }
    val progress = (tenths / 100f).coerceAtMost(0.95f)
    val left = ((100 - tenths) / 10).coerceAtLeast(0)
    val stage = when { tenths < 25 -> 0; tenths < 70 -> 1; else -> 2 }
    val steps = listOf("Checking delay and jitter", "Measuring download speed", "Measuring upload speed")
    Page("Testing this square", subtitle = "Please stay where you are.") {
        InfoCard {
            Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(180.dp)) {
                    val w = 14.dp.toPx()
                    val tl = Offset(w / 2, w / 2)
                    val sz = Size(this.size.width - w, this.size.height - w)
                    drawArc(color = Line, startAngle = 0f, sweepAngle = 360f, useCenter = false, topLeft = tl, size = sz, style = Stroke(w))
                    drawArc(color = Primary, startAngle = -90f, sweepAngle = 360f * progress, useCenter = false,
                        topLeft = tl, size = sz, style = Stroke(w, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (left > 0) "$left" else "...", style = MaterialTheme.typography.headlineMedium.copy(fontSize = 48.sp))
                    Body(if (left > 0) "seconds left (about)" else "Almost done")
                }
            }
            steps.forEachIndexed { i, text ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(if (i < stage) Icons.Filled.CheckCircle else Icons.Filled.Schedule, contentDescription = null,
                        tint = if (i <= stage) Primary else TextMuted)
                    Text(text, style = MaterialTheme.typography.bodyLarge, color = if (i <= stage) TextDark else TextMuted)
                }
            }
        }
        Body("A full test uses about 7 MB of data. Signal only uses none.")
        SecondaryButton("Cancel test") { vm.cancelTest(); onCancel() }
    }
}
@Composable
fun ErrorScreen(vm: AppViewModel, onRetry: () -> Unit, onBack: () -> Unit) = Page("Test did not finish") {
    InfoCard {
        IconBadge(Icons.Filled.Warning, tint = WeakInk, background = WeakBg)
        Text("We could not reach the test server", style = MaterialTheme.typography.titleMedium)
        listOf("1. Check that Wi-Fi or mobile data is on and has internet.",
            "2. Move a little and try again.",
            "3. If a campus or hostel network blocks tests, use Signal only instead.").forEach { Body(it) }
    }
    PrimaryButton("Try again", onClick = { vm.spot.value?.let { vm.runTest(it, false) }; onRetry() })
    SecondaryButton("Use signal only") { vm.spot.value?.let { vm.runTest(it, true) }; onRetry() }
    SecondaryButton("Back to map") { vm.resetTest(); onBack() }
}
@Composable
fun ResultScreen(vm: AppViewModel, onWhy: () -> Unit, onRouter: () -> Unit, onHome: () -> Unit) {
    val state by vm.test.collectAsState()
    val simple by vm.simpleMode.collectAsState()
    var help by remember { mutableStateOf(false) }
    val r = (state as? TestState.Done)?.reading
    Page("Result", onBack = onHome) {
        if (r == null) { Body("No result yet."); return@Page }
        val status = r.status()
        val verdicts = verdictsFor(r)
        InfoCard {
            if (status != null) StatusChip(status)
            if (r.downMbps != null) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(fmtMbps(r.downMbps), style = MaterialTheme.typography.headlineMedium.copy(fontSize = 56.sp))
                    Text("Mbps download", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 10.dp))
                }
            } else r.signalDbm?.let {
                Text("$it dBm", style = MaterialTheme.typography.headlineMedium.copy(fontSize = 48.sp))
            }
            if (verdicts != null) Text(headline(verdicts), style = MaterialTheme.typography.titleMedium)
        }
        if (r.downMbps != null && !simple) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("Upload", r.upMbps?.let { "${fmtMbps(it)} Mbps" } ?: "n/a", Modifier.weight(1f))
                MetricTile("Delay", r.delayMs?.let { "${"%.0f".format(it)} ms" } ?: "n/a", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("Jitter", r.jitterMs?.let { "${"%.0f".format(it)} ms" } ?: "n/a", Modifier.weight(1f))
                MetricTile("Lost requests", r.lossPct?.let { "${"%.0f".format(it)}%" } ?: "n/a", Modifier.weight(1f))
            }
            r.signalDbm?.let { Body("Signal strength $it dBm") }
        }
        if (verdicts != null) {
            SectionTitle("What works here")
            InfoCard {
                verdicts.forEach { v ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val icon = when (v.activity) {
                            Activity.VOICE_CALL -> Icons.Filled.Call
                            Activity.VIDEO_CLASS -> Icons.Filled.VideoCall
                            Activity.LARGE_DOWNLOAD -> Icons.Filled.Download
                            Activity.GAMING -> Icons.Filled.SportsEsports
                        }
                        Icon(icon, contentDescription = null, tint = TextMuted)
                        Text(v.activity.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        StatusChip(v.status)
                    }
                }
            }
        }
        if (status == Status.WEAK || status == Status.FAIR) PrimaryButton("Why is this spot weak?", onClick = onWhy)
        SecondaryButton("Where should my router go?", onRouter)
        SecondaryButton("Back to map", onHome)
        TextButton(onClick = { help = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("What do these words mean?") }
        TextButton(onClick = { vm.discardReading(r.id); vm.resetTest(); onHome() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Discard this reading")
        }
    }
    if (help) GlossaryDialog { help = false }
}
private val causeText = mapOf(
    CauseType.FAR_FROM_ROUTER to "Far from the router",
    CauseType.WALLS to "Walls in the way",
    CauseType.CROWDED_CHANNEL to "Crowded Wi-Fi channel",
    CauseType.EVENING_SLOWDOWN to "Slow at the same hours",
)
private val causeDetail = mapOf(
    CauseType.FAR_FROM_ROUTER to "Signal drops with distance. Try moving the router nearer the middle of where you use it.",
    CauseType.WALLS to "Walls, especially thick ones, weaken the signal. Move the router so fewer walls sit between it and you.",
    CauseType.CROWDED_CHANNEL to "Many nearby networks use your channel and compete for airtime. Ask the owner to change the channel or use the 5 GHz band.",
    CauseType.EVENING_SLOWDOWN to "Readings here are slow at the same hours each day, which suggests shared load. Do big downloads off-peak.",
)
private val causeIcon = mapOf(
    CauseType.FAR_FROM_ROUTER to Icons.Filled.Place,
    CauseType.WALLS to Icons.Filled.GridView,
    CauseType.CROWDED_CHANNEL to Icons.Filled.Groups,
    CauseType.EVENING_SLOWDOWN to Icons.Filled.Schedule,
)

@Composable
fun WhyScreen(vm: AppViewModel, onRouter: () -> Unit, onBack: () -> Unit) {
    val place by vm.place.collectAsState()
    val readings by vm.readings.collectAsState()
    val spot by vm.spot.collectAsState()
    Page("Why this spot is weak", onBack = onBack, subtitle = "Worked out from your own readings") {
        val p = place; val s = spot
        if (p == null || s == null) { Body("Pick a spot on the map first."); return@Page }
        val zone = ZoneId.systemDefault()
        val here = readings.filter { it.cell == s && it.downMbps != null }
        val hourly = here.map { HourSample(Instant.ofEpochMilli(it.timeMillis).atZone(zone).hour, it.downMbps!!) }
        val dbms = readings.mapNotNull { it.signalDbm }
        val sameChannel = remember { vm.sameChannelCount() }
        val input = WhyInput(vm.grid(p), s, vm.router(p), here.firstOrNull()?.signalDbm, dbms.maxOrNull(),
            nearbyOnSameChannel = sameChannel, hourly = hourly)
        val causes = remember(readings, spot) { WhyWeak.explain(input) }
        if (causes.isEmpty()) {
            InfoCard {
                Text("No clear cause yet", style = MaterialTheme.typography.titleMedium)
                Body("Your readings do not point to one reason. Test a few more squares and a few different hours, then check again.")
            }
        }
        causes.forEach { c ->
            InfoCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconBadge(causeIcon.getValue(c.type))
                    Column(Modifier.weight(1f)) {
                        Text(causeText.getValue(c.type), style = MaterialTheme.typography.titleMedium)
                        Text(if (c.confidence == Confidence.LIKELY) "Likely" else "Possible",
                            style = MaterialTheme.typography.labelLarge, color = if (c.confidence == Confidence.LIKELY) WeakInk else FairInk)
                    }
                }
                Body(causeDetail.getValue(c.type))
            }
        }
        Body("These are explanations from your own readings, not proof. Change one thing, then test again.")
        PrimaryButton("Where should my router go?", onClick = onRouter)
    }
}

@Composable
fun RouterScreen(vm: AppViewModel, onBack: () -> Unit) {
    val place by vm.place.collectAsState()
    val readings by vm.readings.collectAsState()
    var saved by remember { mutableStateOf(false) }
    Page("Router placement", onBack = onBack, subtitle = "Where it would reach the most of your room") {
        val p = place
        if (p == null) { Body("Add a place first."); return@Page }
        val speeds = speedsByCell(readings)
        val result = RouterPlacement.suggest(vm.grid(p), speeds, vm.router(p))
        if (result == null) {
            InfoCard {
                Text("Not enough tests yet", style = MaterialTheme.typography.titleMedium)
                Body("Test at least ${RouterPlacement.MIN_READINGS} different squares (${speeds.size} so far), spread around the room, and we can suggest a better router spot.")
            }
            return@Page
        }
        InfoCard {
            Text("Move the router to column ${result.suggested.col + 1}, row ${result.suggested.row + 1}", style = MaterialTheme.typography.titleMedium)
            Body("Weak squares: ${result.weakBefore} now, about ${result.weakAfter} after the move.")
        }
        SectionTitle("Now")
        InfoCard { HeatGrid(vm.grid(p), speeds, vm.router(p), null, {}, overrideValues = result.before) }
        SectionTitle("After moving (estimate)")
        InfoCard { HeatGrid(vm.grid(p), speeds, result.suggested, null, {}, overrideValues = result.after) }
        Body("This is an estimate from ${result.readingsUsed} readings. Move the router, then test the same squares again to check.")
        PrimaryButton(if (saved) "Saved. Now test again" else "I moved it: save new router spot", onClick = {
            vm.moveRouter(result.suggested); saved = true
        })
    }
}

@Composable
fun PlacesScreen(vm: AppViewModel, onAdd: () -> Unit, onOpen: () -> Unit) {
    val places by vm.places.collectAsState()
    val all by vm.allReadings.collectAsState()
    var filter by remember { mutableStateOf("All") }
    var pending by remember { mutableStateOf<PlaceEntity?>(null) }
    Page("Places", subtitle = "Rooms and floors you have mapped") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All", "Indoor", "Public", "Outdoor").forEach { f ->
                FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f) }, modifier = Modifier.heightIn(min = 48.dp))
            }
        }
        places.filter { filter == "All" || it.type == filter }.forEach { p ->
            val mine = all.filter { it.placeId == p.id }
            val speeds = speedsByCell(mine.filter { it.signalKind == SignalKind.WIFI })
            val st = if (speeds.isEmpty()) null else statusForMbps(median(speeds.values.toList()))
            val last = mine.maxByOrNull { it.timeMillis }
            InfoCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconBadge(when (p.type) { "Public" -> Icons.Filled.Business; "Outdoor" -> Icons.Filled.Park; else -> Icons.Filled.Home })
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        Body("${p.type} · ${mine.size} tests" + (last?.let { " · last ${clock(it.timeMillis)}" } ?: ""))
                    }
                    st?.let { StatusChip(it) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.select(p.id); onOpen() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Open map") }
                    OutlinedButton(onClick = { pending = p }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Delete") }
                }
            }
        }
        if (places.isEmpty()) Body("No places yet.")
        PrimaryButton("Add a place", onClick = onAdd)
    }
    pending?.let { p ->
        AlertDialog(onDismissRequest = { pending = null },
            title = { Text("Delete ${p.name}?") },
            text = { Text("Its map and all its readings will be deleted. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { vm.deletePlace(p.id); pending = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } })
    }
}
@Composable
fun AddPlaceScreen(vm: AppViewModel, onDone: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var touched by remember { mutableStateOf(false) }
    var type by remember { mutableStateOf("Indoor") }
    var size by remember { mutableFloatStateOf(6f) }
    val n = size.toInt()
    Page("Add a place", onBack = onDone, subtitle = "Name it, pick a type and how detailed the map should be") {
        OutlinedTextField(name, { name = it; touched = true }, label = { Text("Name") },
            placeholder = { Text("For example: Hostel room 12") },
            isError = touched && name.isBlank(),
            supportingText = { if (touched && name.isBlank()) Text("Give your place a name so you can find it later.") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        SectionTitle("Type")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Indoor", "Public", "Outdoor").forEach { t ->
                OptionCard(t, type == t, Modifier.weight(1f)) { type = t }
            }
        }
        Text("Grid size: $n x $n squares", style = MaterialTheme.typography.bodyLarge)
        Slider(size, { size = it }, valueRange = 4f..10f, steps = 5)
        InfoCard {
            HeatGrid(FloorGrid(n, n), emptyMap(), Cell(n - 1, n - 1), null, {})
            Body("Each square is a spot you can test. The router starts in the far corner (blue R). You can move it later, and mark walls under Me.")
        }
        PrimaryButton("Save place", enabled = name.isNotBlank(), onClick = { vm.addPlace(name.trim(), n, n, type); onDone() })
    }
}

@Composable
private fun OptionCard(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(56.dp).clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color(0xFFDBEAFE) else Surface0)
            .border(if (selected) 2.dp else 1.dp, if (selected) Primary else Line, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) Primary else TextDark) }
}
@Composable
fun BestTimeScreen(vm: AppViewModel) {
    val readings by vm.allReadings.collectAsState()
    var sizeMb by remember { mutableFloatStateOf(500f) }
    Page("Best time to use") {
        val zone = ZoneId.systemDefault()
        val byHour = readings.filter { it.downMbps != null }
            .groupBy { Instant.ofEpochMilli(it.timeMillis).atZone(zone).hour }
            .mapValues { (_, l) -> median(l.map { it.downMbps!! }) }
        if (byHour.size < 3) { Body("Test at different times of day. We need readings from at least 3 different hours (${byHour.size} so far)."); return@Page }
        Text("Download size: ${sizeMb.toInt()} MB", style = MaterialTheme.typography.bodyLarge)
        Slider(sizeMb, { sizeMb = it }, valueRange = 50f..5000f)
        val now = java.time.LocalTime.now().hour
        val plan = BestTime.plan(byHour, sizeMb.toDouble(), now, (now + 12) % 24)
        if (plan == null) Body("It would not finish in the next 12 hours at your usual speeds.")
        else {
            Text("Start around ${plan.startHour}:00", style = MaterialTheme.typography.titleMedium)
            Body("About ${plan.durationMinutes} minutes at roughly ${fmtMbps(plan.effectiveMbps)} Mbps.")
            if (plan.avoidHours.isNotEmpty()) Body("Slow hours to avoid: ${plan.avoidHours.joinToString { "$it:00" }}")
        }
        Body("This is an estimate from your past readings. Speeds change; test again to check.")
    }
}

@Composable
fun NetworkCheckScreen(vm: AppViewModel, onBack: () -> Unit) {
    val readings by vm.readings.collectAsState()
    Page("Network check", onBack = onBack) {
        val nearby = remember { vm.nearbyNetworks() }
        if (nearby.isEmpty()) Body("No scan results. Allow location access, and note that Android limits how often Wi-Fi scans can run.")
        val avg = readings.filter { it.jitterMs != null }
        if (avg.isNotEmpty()) {
            val level = Health.congestion(avg.mapNotNull { it.jitterMs }.average(),
                avg.mapNotNull { it.lossPct }.ifEmpty { listOf(0.0) }.average(), 1.0)
            InfoCard {
                Text("Congestion: ${level.word}", style = MaterialTheme.typography.titleMedium)
                Body("A rough estimate from jitter and lost requests, not a precise measurement.")
            }
        }
        nearby.distinctBy { it.bssid }.take(12).forEach { ap ->
            InfoCard {
                Text(ap.ssid.ifBlank { "(hidden network)" }, style = MaterialTheme.typography.bodyLarge)
                Body(Security.advice(Security.typeFrom(ap.capabilities)))
                Security.duplicateNameNote(Security.sameNameCount(nearby, ap.ssid))?.let { Body(it) }
            }
        }
    }
}

@Composable
fun ReportScreen(vm: AppViewModel) {
    val place by vm.place.collectAsState()
    val readings by vm.readings.collectAsState()
    var audience by remember { mutableStateOf(Audience.WARDEN) }
    var lang by remember { mutableStateOf(if (vm.settings.urdu) Lang.URDU else Lang.ENGLISH) }
    var plan by remember { mutableStateOf(vm.settings.planMbps) }
    val ctx = LocalContext.current
    Page("Report") {
        val speeds = readings.mapNotNull { it.downMbps }
        if (place == null || speeds.isEmpty()) { Body("Take some readings first, then we can write a letter for you."); return@Page }
        Text("Send to", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Audience.entries.forEach { a -> FilterChip(audience == a, { audience = a }, { Text(a.name.lowercase().replaceFirstChar { it.uppercase() }) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(lang == Lang.ENGLISH, { lang = Lang.ENGLISH }, { Text("English") })
            FilterChip(lang == Lang.URDU, { lang = Lang.URDU }, { Text("اردو") })
        }
        OutlinedTextField(plan, { plan = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Plan speed in Mbps (optional)") },
            modifier = Modifier.fillMaxWidth())
        val outages = readings.count { (it.downMbps ?: 99.0) < Thresholds.FAIR_MBPS }
        val data = ReportData(audience, lang, place!!.name, plan.toDoubleOrNull(), speeds.average(), speeds.size, outages,
            DateTimeFormatter.ofPattern("d MMMM yyyy").format(java.time.LocalDate.now()))
        val text = Report.letter(data)
        InfoCard { Text(text, style = MaterialTheme.typography.bodyLarge) }
        SecondaryButton("Share as PDF") { sharePdf(ctx, text) }
        PrimaryButton("Share letter") {
            val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
            ctx.startActivity(Intent.createChooser(send, "Share letter"))
        }
    }
}

@Composable
fun MeScreen(vm: AppViewModel, onBestTime: () -> Unit, onNetwork: () -> Unit, onShared: () -> Unit,
             onWalls: () -> Unit, onWalk: () -> Unit, onSim: () -> Unit, onSettings: () -> Unit, onHealth: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Page("Me", subtitle = "Tools and privacy") {
        ListRow(Icons.Filled.Settings, "Settings", "Simple mode, data use, word help", onSettings)
        SectionTitle("Tools")
        ListRow(Icons.Filled.DirectionsWalk, "Walk and map", "Trace signal along a walk outdoors", onWalk)
        ListRow(Icons.Filled.SimCard, "SIM signal", "Tower strength and weak times", onSim)
        ListRow(Icons.Filled.GridView, "Mark walls", "Make the map and advice more accurate", onWalls)
        ListRow(Icons.Filled.Schedule, "Best time to use", "When to download big files", onBestTime)
        ListRow(Icons.Filled.Speed, "Network health", "Busy hours, congestion, repeating slow times", onHealth)
        ListRow(Icons.Filled.Security, "Network check", "Security type of nearby Wi-Fi", onNetwork)
        ListRow(Icons.Filled.Groups, "Compare with others", "Shared speeds on your Wi-Fi", onShared)
        SectionTitle("Privacy")
        InfoCard {
            Body("Your readings stay on this phone. Sharing is off and only starts if you choose it. Dead Zone gives estimates, not guarantees, and cannot detect attacks.")
        }
        SecondaryButton("Delete all my readings") { confirm = true }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Delete all readings?") }, text = { Text("This cannot be undone.") },
        confirmButton = { TextButton({ vm.clearAll(); confirm = false }) { Text("Delete") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
}
@Composable
fun SharedScreen(vm: AppViewModel, onBack: () -> Unit) {
    val backend = vm.shared
    val readings by vm.readings.collectAsState()
    val scope = rememberCoroutineScope()
    var joined by remember { mutableStateOf(backend.enabled) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf<List<SharedRow>?>(null) }
    var others by remember { mutableStateOf<List<Sample>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(joined) {
        if (joined && backend.configured) {
            loading = true; failed = false
            val id = vm.currentNetworkId()
            rows = if (id == null) emptyList() else backend.fetchRows(id)
            others = rows?.map { Sample(it.id, it.mbps) }
            failed = rows == null
            loading = false
        }
    }

    Page("Shared map", onBack = onBack) {
        if (!backend.configured) {
            InfoCard {
                Text("Sharing is not set up yet", style = MaterialTheme.typography.titleMedium)
                Body("The app needs a free Supabase project. Follow the steps in the README, then rebuild.")
            }
            return@Page
        }
        if (!joined) {
            InfoCard {
                Text("Compare with people on your Wi-Fi", style = MaterialTheme.typography.titleMedium)
                Body("If you join, each Wi-Fi speed test you run sends three things: the speed, the hour of day, and a scrambled ID of your router. No name, no phone number, no location.")
                Body("You can leave at any time and your shared readings are deleted. It is off until you tap Join.")
            }
            PrimaryButton("Join the shared map") { backend.enabled = true; joined = true }
            return@Page
        }
        val mine = readings.mapNotNull { it.downMbps }.take(10)
        val list = others
        when {
            loading -> { CircularProgressIndicator(); Body("Loading...") }
            failed -> Body("Could not reach the server. Check your internet and try again.")
            vm.currentNetworkId() == null -> Body("Connect to Wi-Fi and allow location access, so the app can tell which router you are on.")
            mine.isEmpty() -> Body("Run a speed test first, then come back to compare.")
            list == null -> {}
            else -> {
                val c = Compare.compare(median(mine), list)
                if (c == null || c.total < 3) {
                    Body("Not enough people yet (${list.size} so far). Comparisons start when 3 or more others have shared.")
                } else {
                    InfoCard {
                        Text("You are faster than ${c.fasterThan} of ${c.total}", style = MaterialTheme.typography.titleMedium)
                        Body("Typical speed here is ${fmtMbps(c.median)} Mbps. Yours is ${fmtMbps(median(mine))} Mbps.")
                        if (c.unusualIds.isNotEmpty()) Body("${c.unusualIds.size} readings look unusually low and may be a bad spot, not the network.")
                    }
                    val hourly = Hourly.medianByHour((rows ?: emptyList()).map { HourSample(it.hour, it.mbps) })
                    if (hourly.size >= 3) {
                        SectionTitle("Typical speed by hour on this Wi-Fi")
                        InfoCard { HourBars(hourly) }
                    }
                    Body("This compares speeds, not signal bars. Other people's readings are from their own spots and times, and anyone can share, so treat it as a rough guide.")
                }
            }
        }
        message?.let { Body(it) }
        SecondaryButton("Leave and delete my shared readings") {
            scope.launch {
                val ok = backend.leave()
                joined = false; others = null
                message = if (ok) "You left. Your shared readings were deleted." else "You left, but deleting is not done. Try again when you are online."
            }
        }
    }
}


@Composable
fun GlossaryDialog(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("What do these words mean?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(
                    "Mbps" to "How fast data moves. Higher is better.",
                    "Delay (ms)" to "How long a tap takes to get an answer. Lower is better.",
                    "Jitter" to "How much the delay keeps changing. Calls and games need it low.",
                    "Lost requests" to "Small test messages that never came back. Should be close to 0%.",
                    "Signal (dBm)" to "Radio strength. Closer to 0 is stronger: about -50 is strong, -90 is weak.",
                    "Good, Fair, Weak" to "Good is 8 Mbps or more, Fair 3 to 8, Weak under 3.",
                ).forEach { (w, m) ->
                    Column { Text(w, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold); Body(m) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Got it") } },
    )
}

@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val simple by vm.simpleMode.collectAsState()
    var help by remember { mutableStateOf(false) }
    Page("Settings", onBack = onBack) {
        InfoCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Simple mode", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Body("Shows plain verdicts only and hides technical numbers.")
                }
                Switch(checked = simple, onCheckedChange = { vm.setSimple(it) })
            }
        }
        InfoCard {
            Text("Data use", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Body("A full test uses about 7 MB of data. Signal only uses none.")
        }
        InfoCard {
            Text("Sharing", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Body(if (vm.shared.enabled) "On. Change it under Me, Compare with others." else "Off. Nothing leaves your phone.")
        }
        var urdu by remember { mutableStateOf(vm.settings.urdu) }
        var plan by remember { mutableStateOf(vm.settings.planMbps) }
        InfoCard {
            Text("Report defaults", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!urdu, { urdu = false; vm.settings.urdu = false }, { Text("English") }, modifier = Modifier.heightIn(min = 48.dp))
                FilterChip(urdu, { urdu = true; vm.settings.urdu = true }, { Text("اردو") }, modifier = Modifier.heightIn(min = 48.dp))
            }
            OutlinedTextField(plan, { plan = it.filter { c -> c.isDigit() || c == '.' }; vm.settings.planMbps = plan },
                label = { Text("Speed your plan promises, in Mbps") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        val ctx = LocalContext.current
        var wipe by remember { mutableStateOf(false) }
        SecondaryButton("What do these words mean?") { help = true }
        SecondaryButton("Export my readings as CSV") {
            val send = Intent(Intent.ACTION_SEND).apply { type = "text/csv"; putExtra(Intent.EXTRA_TEXT, vm.csv()); putExtra(Intent.EXTRA_SUBJECT, "Dead Zone readings") }
            ctx.startActivity(Intent.createChooser(send, "Export readings"))
        }
        SecondaryButton("Delete all my readings") { wipe = true }
        InfoCard {
            Text("About", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Body("Dead Zone 1.0, an HCI course project at NUCES Peshawar. Results are estimates from your own tests. The app cannot detect attacks or boost your signal.")
        }
        if (wipe) AlertDialog(onDismissRequest = { wipe = false },
            title = { Text("Delete all readings?") }, text = { Text("Every test on this phone will be deleted. This cannot be undone.") },
            confirmButton = { TextButton({ vm.clearAll(); wipe = false }) { Text("Delete") } },
            dismissButton = { TextButton({ wipe = false }) { Text("Cancel") } })
    }
    if (help) GlossaryDialog { help = false }
}

@Composable
fun SpotScreen(vm: AppViewModel, onTest: () -> Unit, onWhy: () -> Unit, onBack: () -> Unit) {
    val readings by vm.readings.collectAsState()
    val spot by vm.spot.collectAsState()
    Page("Square detail", onBack = onBack) {
        val s = spot
        if (s == null) { Body("Pick a square on the map first."); return@Page }
        val here = readings.filter { it.cell == s }.sortedByDescending { it.timeMillis }
        SectionTitle("Square ${s.col + 1}, ${s.row + 1}")
        here.firstOrNull()?.status()?.let { StatusChip(it) }
        val withSpeed = here.filter { it.downMbps != null }.take(8).reversed()
        if (withSpeed.isNotEmpty()) {
            val maxV = withSpeed.maxOf { it.downMbps!! }.coerceAtLeast(1.0)
            InfoCard {
                SectionTitle("Speed over time")
                Row(Modifier.fillMaxWidth().height(160.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom) {
                    withSpeed.forEach { r ->
                        val v = r.downMbps!!
                        val st = statusForMbps(v)
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            StatusShape(st, 10.dp)
                            Text(fmtMbps(v), color = st.ink(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Box(Modifier.fillMaxWidth().height((90 * (v / maxV)).coerceAtLeast(4.0).dp)
                                .background(st.ink(), RoundedCornerShape(6.dp)))
                        }
                    }
                }
                Body("Oldest on the left. Every bar has a number and a shape, so colour is not the only signal.")
            }
        }
        SectionTitle("All readings here")
        if (here.isEmpty()) Body("No readings for this square yet.")
        here.forEach { r ->
            InfoCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    r.status()?.let { StatusChip(it) }
                    Column(Modifier.weight(1f)) {
                        Text(r.downMbps?.let { "${fmtMbps(it)} Mbps" } ?: r.signalDbm?.let { "$it dBm" } ?: "No data",
                            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Body(clock(r.timeMillis))
                    }
                    IconButton(onClick = { vm.deleteReading(r) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete this reading")
                    }
                }
            }
        }
        PrimaryButton("Test this square again", onClick = { vm.runTest(s, false); onTest() })
        if (here.firstOrNull()?.status().let { it == Status.WEAK || it == Status.FAIR }) SecondaryButton("Why is it weak?", onWhy)
    }
}
