package com.deadzone.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deadzone.R
import com.deadzone.core.Status

val Primary = Color(0xFF1D4ED8)
val TextDark = Color(0xFF111827)
val TextMuted = Color(0xFF4B5563)
val Surface0 = Color(0xFFFFFFFF)
val Surface1 = Color(0xFFF3F4F6)
val Bg = Color(0xFFF6F7FB)
val Line = Color(0xFFE5E7EB)

val GoodInk = Color(0xFF0F766E); val GoodBg = Color(0xFFCCFBF1)
val FairInk = Color(0xFFB45309); val FairBg = Color(0xFFFEF3C7)
val WeakInk = Color(0xFFB91C1C); val WeakBg = Color(0xFFFEE2E2)

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

fun Status.ink() = when (this) { Status.GOOD -> GoodInk; Status.FAIR -> FairInk; Status.WEAK -> WeakInk }
fun Status.bg() = when (this) { Status.GOOD -> GoodBg; Status.FAIR -> FairBg; Status.WEAK -> WeakBg }

private val Typo = Typography(
    headlineMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, color = TextDark),
    titleMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = TextDark),
    bodyLarge = TextStyle(fontFamily = Inter, fontSize = 16.sp, color = TextDark),
    bodyMedium = TextStyle(fontFamily = Inter, fontSize = 14.sp, color = TextMuted),
    labelLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
)

@Composable
fun DeadZoneTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(primary = Primary, onPrimary = Color.White, background = Surface0,
            surface = Surface0, onSurface = TextDark, surfaceVariant = Surface1),
        typography = Typo,
        content = content,
    )
}

/** Status is never shown by colour alone: a shape and a word always go with it. */
@Composable
fun StatusChip(status: Status, modifier: Modifier = Modifier) {
    Row(
        modifier.background(status.bg(), RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusShape(status, 14.dp)
        Spacer(Modifier.width(8.dp))
        Text(status.word, color = status.ink(), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun StatusShape(status: Status, size: androidx.compose.ui.unit.Dp) {
    val ink = status.ink()
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        when (status) {
            Status.GOOD -> drawCircle(ink, radius = w / 2)
            Status.FAIR -> drawPath(Path().apply {
                moveTo(w / 2, 0f); lineTo(w, h); lineTo(0f, h); close()
            }, ink)
            Status.WEAK -> drawPath(Path().apply {
                moveTo(w / 2, 0f); lineTo(w, h / 2); lineTo(w / 2, h); lineTo(0f, h / 2); close()
            }, ink)
        }
    }
}

@Composable
fun InfoCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().background(Surface0, RoundedCornerShape(18.dp)).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content,
    )
}
