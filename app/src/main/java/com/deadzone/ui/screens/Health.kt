package com.deadzone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deadzone.core.*
import com.deadzone.ui.AppViewModel
import com.deadzone.ui.theme.*
import java.time.Instant
import java.time.ZoneId

/** 24 bars, one per hour. Each bar has its own shape and number below, so colour is never the only signal. */
@Composable
fun HourBars(byHour: Map<Int, Double>) {
    val max = (byHour.values.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            for (h in 0 until 24) {
                val v = byHour[h]
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                    if (v != null) Box(
                        Modifier.fillMaxWidth().fillMaxHeight((v / max).toFloat().coerceIn(0.06f, 1f))
                            .background(statusForMbps(v).ink(), RoundedCornerShape(3.dp)),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("0", "6", "12", "18", "23").forEach { Text(it + "h", fontSize = 11.sp, color = TextMuted) }
        }
        val slow = byHour.minByOrNull { it.value }
        val fast = byHour.maxByOrNull { it.value }
        if (slow != null && fast != null) {
            Body("Fastest around ${fast.key}:00 (${fmtMbps(fast.value)} Mbps). Slowest around ${slow.key}:00 (${fmtMbps(slow.value)} Mbps).")
        }
    }
}

@Composable
fun HealthScreen(vm: AppViewModel, onBack: () -> Unit) {
    val all by vm.allReadings.collectAsState()
    Page("Network health", onBack = onBack, subtitle = "Busy hours and repeating slow times") {
        val zone = ZoneId.systemDefault()
        val wifi = all.filter { it.signalKind == SignalKind.WIFI && it.downMbps != null }
        if (wifi.size < 5) {
            InfoCard {
                Text("Not enough tests yet", style = MaterialTheme.typography.titleMedium)
                Body("Run at least 5 speed tests, ideally at different times of day. You have ${wifi.size}.")
            }
            return@Page
        }
        SectionTitle("Speed by hour of day")
        InfoCard { HourBars(Hourly.medianByHour(wifi.map { HourSample(Instant.ofEpochMilli(it.timeMillis).atZone(zone).hour, it.downMbps!!) })) }

        val jit = wifi.mapNotNull { it.jitterMs }
        val loss = wifi.mapNotNull { it.lossPct }
        val delays = wifi.mapNotNull { it.delayMs }.sorted()
        if (jit.isNotEmpty() && delays.isNotEmpty()) {
            val spike = (delays.last() / median(delays).coerceAtLeast(1.0)).coerceAtLeast(1.0)
            val level = Health.congestion(jit.average(), if (loss.isEmpty()) 0.0 else loss.average(), spike)
            InfoCard {
                Text("Congestion: ${level.word}", style = MaterialTheme.typography.titleMedium)
                Body("A rough estimate from jitter, lost requests and delay spikes in your tests. It is a hint, not a measurement.")
            }
        }
        val weak = wifi.filter { statusForMbps(it.downMbps!!) == Status.WEAK }
        val repeated = Health.repeatedOutages(weak.map { it.timeMillis }, zone)
        SectionTitle("Repeating slow times")
        if (repeated.isEmpty()) Body("No day and hour has been slow more than once yet.")
        repeated.forEach {
            InfoCard {
                Text("${it.day.name.lowercase().replaceFirstChar { c -> c.uppercase() }}s around ${it.hour}:00", style = MaterialTheme.typography.bodyLarge)
                Body("Slow ${it.count} times. If this is your hostel or ISP, the report letter can include it.")
            }
        }
        Body("This is based only on your own tests, so it shows when you tested, not the whole network.")
    }
}
