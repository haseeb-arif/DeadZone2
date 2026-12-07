package com.deadzone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deadzone.core.*
import com.deadzone.ui.theme.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Latest speed per cell, used to draw the heat map. */
fun speedsByCell(readings: List<Reading>): Map<Cell, Double> =
    readings.filter { it.downMbps != null }.groupBy { it.cell }
        .mapValues { (_, l) -> l.maxByOrNull { it.timeMillis }!!.downMbps!! }

fun clock(ms: Long): String =
    DateTimeFormatter.ofPattern("d MMM, HH:mm").format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

@Composable
fun Page(title: String, onBack: (() -> Unit)? = null, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium)
        }
        content()
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(14.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp))
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(14.dp)) { Text(text) }
}

@Composable
fun Body(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium)

@Composable
fun SectionTitle(text: String) = Text(text, style = MaterialTheme.typography.titleMedium)

@Composable
fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.background(Surface0, RoundedCornerShape(16.dp)).border(1.dp, Line, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun IconBadge(icon: ImageVector, tint: Color = Primary, background: Color = Color(0xFFDBEAFE)) {
    Box(Modifier.size(40.dp).background(background, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint)
    }
}

@Composable
fun ListRow(icon: ImageVector, title: String, subtitle: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Surface0, RoundedCornerShape(16.dp)).border(1.dp, Line, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconBadge(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = TextMuted)
    }
}

@Composable
fun ModeChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(48.dp).clip(RoundedCornerShape(12.dp))
            .background(if (selected) Primary else Surface0, RoundedCornerShape(12.dp))
            .border(1.dp, if (selected) Primary else Line, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (selected) Color.White else TextDark, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * The floor as a grid. Measured squares show their speed; estimated squares show "~" and are lighter.
 * Every square carries a shape and a number, so colour is never the only signal. Walls are drawn as dark edges.
 */
@Composable
fun HeatGrid(
    grid: FloorGrid,
    speeds: Map<Cell, Double>,
    router: Cell?,
    selected: Cell?,
    onTap: (Cell) -> Unit,
    overrideValues: List<List<Double>>? = null,
    best: Cell? = null,
) {
    val map = if (overrideValues == null) HeatMap.fill(grid, speeds) else null
    val compact = grid.cols > 7
    val shape = RoundedCornerShape(10.dp)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (row in 0 until grid.rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (col in 0 until grid.cols) {
                    val cell = Cell(col, row)
                    val value: Double?
                    val measured: Boolean
                    if (overrideValues != null) { value = overrideValues[row][col]; measured = true }
                    else { val hc = map!![row][col]; value = hc?.value; measured = hc?.measured == true }
                    val status = value?.let { statusForMbps(it) }
                    val wallRight = grid.walls.any { it.x1 == it.x2 && Math.abs(it.x1 - (col + 0.5)) < 1e-6 }
                    val wallBottom = grid.walls.any { it.y1 == it.y2 && Math.abs(it.y1 - (row + 0.5)) < 1e-6 }
                    val desc = "Square ${col + 1}, ${row + 1}. " + (status?.word ?: "Not tested") +
                        (if (value != null) ", ${fmtMbps(value)} megabits per second" else "") +
                        (if (cell == router) ". Router is here" else "") + (if (cell == best) ". Best spot" else "")
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(shape)
                            .background(status?.bg() ?: Surface1)
                            .then(if (cell == best) Modifier.border(2.dp, TextDark, shape) else Modifier)
                            .then(if (cell == selected) Modifier.border(3.dp, Primary, shape) else Modifier)
                            .drawWithContent {
                                drawContent()
                                val t = 4.dp.toPx()
                                if (wallRight) drawRect(TextDark, Offset(size.width - t, 0f), Size(t, size.height))
                                if (wallBottom) drawRect(TextDark, Offset(0f, size.height - t), Size(size.width, t))
                            }
                            .semantics(mergeDescendants = true) { contentDescription = desc }
                            .clickable { onTap(cell) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (status != null) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.alpha(if (measured) 1f else 0.7f)) {
                                StatusShape(status, if (compact) 8.dp else 11.dp)
                                Text((if (measured) "" else "~") + fmtMbps(value!!), color = status.ink(),
                                    fontSize = if (compact) 10.sp else 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (cell == router) {
                            Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(15.dp).background(Primary, CircleShape),
                                contentAlignment = Alignment.Center) {
                                Text("R", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (cell == best) {
                            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp)
                                .background(TextDark, RoundedCornerShape(6.dp)).padding(horizontal = 4.dp)) {
                                Text("Best", color = Color.White, fontSize = 8.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Legend() {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Status.entries.forEach { StatusChip(it) } }
}
