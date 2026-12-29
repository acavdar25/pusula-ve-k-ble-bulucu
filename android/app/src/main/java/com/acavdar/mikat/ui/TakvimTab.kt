package com.acavdar.mikat.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acavdar.mikat.core.*
import com.acavdar.mikat.ui.theme.LocalMikatColors
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TakvimTab(prefs: AppPreferences) {
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    var subMode by remember { mutableIntStateOf(0) } // 0 = 30 Günlük İmsakiye, 1 = Dini Günler

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = extras.subtleSurface,
            border = BorderStroke(1.dp, extras.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(4.dp)) {
                TakvimChip("30 Günlük İmsakiye", selected = subMode == 0, modifier = Modifier.weight(1f)) { subMode = 0 }
                TakvimChip("Dini Günler", selected = subMode == 1, modifier = Modifier.weight(1f)) { subMode = 1 }
            }
        }

        if (subMode == 0) {
            ImsakiyeSection(prefs = prefs)
        } else {
            ReligiousDaysSection()
        }
    }
}

@Composable
private fun TakvimChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) cs.primary else Color.Transparent,
        modifier = modifier
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) cs.onPrimary else cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 8.dp)
        )
    }
}

@Composable
private fun ImsakiyeSection(prefs: AppPreferences) {
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    val zoneId = remember(prefs.location.timeZoneId) {
        runCatching { ZoneId.of(prefs.location.timeZoneId) }.getOrDefault(ZoneId.systemDefault())
    }
    val today = remember { LocalDate.now(zoneId) }
    val fmt = remember { DateTimeFormatter.ofPattern("dd MMM EEE", Locale("tr", "TR")) }

    val days = remember(prefs.location, prefs.method, prefs.asrSchool) {
        (0L until 30L).map { offset ->
            val d = today.plusDays(offset)
            d to PrayerCalculator.calculateOffline(
                date = d,
                lat = prefs.location.lat,
                lng = prefs.location.lng,
                zoneId = zoneId,
                method = prefs.method,
                asrSchool = prefs.asrSchool
            )
        }
    }

    Text(
        text = "${prefs.location.name} • ${prefs.method.displayName}",
        fontSize = 12.sp,
        color = cs.onSurfaceVariant
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, extras.border),
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(extras.subtleSurface)
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                ) {
                    ImsCell("Tarih", weight = 1.45f, bold = true, align = TextAlign.Start)
                    ImsCell("İms", weight = 1f, bold = true)
                    ImsCell("Gün", weight = 1f, bold = true)
                    ImsCell("Öğl", weight = 1f, bold = true)
                    ImsCell("İkn", weight = 1f, bold = true)
                    ImsCell("Akş", weight = 1f, bold = true)
                    ImsCell("Yat", weight = 1f, bold = true)
                }
            }
            items(days) { (date, sched) ->
                val isTodayRow = date == today
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isTodayRow) cs.primary.copy(alpha = 0.11f) else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                ) {
                    ImsCell(date.format(fmt), weight = 1.45f, bold = isTodayRow, align = TextAlign.Start, mono = false)
                    ImsCell(sched.times[PrayerKey.IMSAK]?.formatted ?: "-", weight = 1f, bold = isTodayRow)
                    ImsCell(sched.times[PrayerKey.GUNES]?.formatted ?: "-", weight = 1f, bold = isTodayRow)
                    ImsCell(sched.times[PrayerKey.OGLE]?.formatted ?: "-", weight = 1f, bold = isTodayRow)
                    ImsCell(sched.times[PrayerKey.IKINDI]?.formatted ?: "-", weight = 1f, bold = isTodayRow)
                    ImsCell(sched.times[PrayerKey.AKSAM]?.formatted ?: "-", weight = 1f, bold = isTodayRow)
                    ImsCell(sched.times[PrayerKey.YATSI]?.formatted ?: "-", weight = 1f, bold = isTodayRow)
                }
                HorizontalDivider(color = extras.border.copy(alpha = 0.5f), thickness = 0.6.dp)
            }
        }
    }
}

@Composable
private fun RowScope.ImsCell(
    text: String,
    weight: Float,
    bold: Boolean = false,
    align: TextAlign = TextAlign.Center,
    mono: Boolean = true
) {
    Text(
        text = text,
        modifier = Modifier.weight(weight),
        textAlign = align,
        fontSize = 11.5.sp,
        fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        maxLines = 1
    )
}

@Composable
private fun ReligiousDaysSection() {
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    val today = remember { LocalDate.now() }
    val events = remember(today) { IslamicContent.upcomingReligiousDays(today) }
    val fmt = remember { DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", Locale("tr", "TR")) }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        events.firstOrNull()?.let { nextEvent ->
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(listOf(extras.heroStart, extras.heroEnd)),
                            RoundedCornerShape(18.dp)
                        )
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "YAKLAŞAN MÜBAREK GÜN",
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = nextEvent.name,
                                fontFamily = FontFamily.Serif,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(shape = CircleShape, color = extras.heroAccent) {
                                Text(
                                    text = if (nextEvent.daysUntil == 0L) "Bugün!" else "${nextEvent.daysUntil} gün kaldı",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF153D34),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            text = "${nextEvent.date.format(fmt)} • ${nextEvent.hijriLabel}",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        items(events) { ev ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.surface,
                border = BorderStroke(1.dp, extras.border)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(ev.name, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
                        Text(ev.date.format(fmt), fontSize = 12.sp, color = cs.onSurfaceVariant)
                        Text(ev.hijriLabel, fontSize = 11.5.sp, color = extras.brass, fontWeight = FontWeight.Medium)
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (ev.daysUntil <= 14) extras.brassSoft else extras.subtleSurface
                    ) {
                        Text(
                            text = if (ev.daysUntil == 0L) "Bugün" else "${ev.daysUntil} gün",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (ev.daysUntil <= 14) extras.brass else cs.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}
