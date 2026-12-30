package com.acavdar.mikat.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acavdar.mikat.core.AppPreferences
import com.acavdar.mikat.core.IslamicContent
import com.acavdar.mikat.core.KazaKey
import com.acavdar.mikat.ui.theme.LocalMikatColors
import java.time.LocalDate

@Composable
fun ZikirKazaTab(
    prefs: AppPreferences,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    var subMode by remember { mutableIntStateOf(0) } // 0 = Zikirmatik, 1 = Kaza Takibi

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Üst Alt-Sekme Seçici
        Surface(
            shape = CircleShape,
            color = extras.subtleSurface,
            border = BorderStroke(1.dp, extras.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(4.dp)) {
                SegmentTabButton("Zikirmatik", selected = subMode == 0, modifier = Modifier.weight(1f)) { subMode = 0 }
                SegmentTabButton("Kaza Takibi", selected = subMode == 1, modifier = Modifier.weight(1f)) { subMode = 1 }
            }
        }

        if (subMode == 0) {
            ZikirmatikView(prefs = prefs, onUpdatePrefs = onUpdatePrefs, onHapticTick = onHapticTick)
        } else {
            KazaTrackerView(prefs = prefs, onUpdatePrefs = onUpdatePrefs, onHapticTick = onHapticTick)
        }

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun SegmentTabButton(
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
private fun ZikirmatikView(
    prefs: AppPreferences,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    val preset = IslamicContent.zikirPresets[prefs.zikirPresetIndex.coerceIn(0, IslamicContent.zikirPresets.lastIndex)]
    val target = prefs.zikirTarget
    val progress = if (target > 0) (prefs.zikirCount.toFloat() / target.toFloat()).coerceIn(0f, 1f) else 0f

    // Zikir Seçim Şeridi
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IslamicContent.zikirPresets.forEachIndexed { idx, item ->
            val selected = prefs.customZikirTitle == null && idx == prefs.zikirPresetIndex
            FilterChip(
                selected = selected,
                onClick = {
                    onUpdatePrefs(
                        prefs.copy(
                            zikirPresetIndex = idx,
                            zikirCount = 0,
                            zikirTarget = item.defaultTarget,
                            tesbihatMode = idx in 0..2 && prefs.tesbihatMode,
                            customZikirArabic = null,
                            customZikirTitle = null,
                            customZikirMeaning = null
                        )
                    )
                },
                label = { Text(item.title, fontSize = 12.sp) }
            )
        }
    }

    val activeArabic = prefs.customZikirArabic ?: preset.arabic
    val activeTitle = prefs.customZikirTitle ?: preset.title
    val activeMeaning = prefs.customZikirMeaning ?: preset.meaning

    // Aktif Zikir Kartı
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, extras.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = activeArabic,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = extras.brass,
                textAlign = TextAlign.Center
            )
            Text(
                text = activeTitle,
                fontFamily = FontFamily.Serif,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = activeMeaning,
                fontSize = 12.sp,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }

    // Büyük Dokunmatik Dairesel Tesbih Sayacı
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(226.dp)
                .clip(CircleShape)
                .background(cs.surface)
                .clickable {
                    val nextCount = prefs.zikirCount + 1
                    val reachedGoal = target > 0 && nextCount >= target
                    onHapticTick(reachedGoal)

                    if (reachedGoal && prefs.tesbihatMode && prefs.zikirPresetIndex in 0..1) {
                        // 33-33-33 Namaz Tesbihatı: Sübhanallah -> Elhamdülillah -> Allahu Ekber otomatik geçiş
                        val nextIdx = prefs.zikirPresetIndex + 1
                        onUpdatePrefs(
                            prefs.copy(
                                zikirPresetIndex = nextIdx,
                                zikirCount = 0,
                                zikirTarget = 33,
                                zikirTotal = prefs.zikirTotal + 1
                            )
                        )
                    } else if (reachedGoal && target > 0) {
                        onUpdatePrefs(
                            prefs.copy(
                                zikirCount = 0,
                                zikirTotal = prefs.zikirTotal + 1
                            )
                        )
                    } else {
                        onUpdatePrefs(
                            prefs.copy(
                                zikirCount = nextCount,
                                zikirTotal = prefs.zikirTotal + 1
                            )
                        )
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                drawArc(
                    color = extras.border,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = 16f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = if (progress >= 0.99f) extras.aligned else cs.primary,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    style = Stroke(width = 16f, cap = StrokeCap.Round)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = prefs.zikirCount.toString(),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface
                )
                Text(
                    text = if (target > 0) "/ $target" else "Sınırsız",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp,
                    color = extras.brass,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Dokun & Zikret",
                    fontSize = 11.5.sp,
                    color = cs.onSurfaceVariant
                )
            }
        }
    }

    // Hedef ve 33-33-33 Tesbihat Kontrolleri
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for ((lbl, tgt) in listOf("33" to 33, "99" to 99, "100" to 100, "∞" to 0)) {
            val active = prefs.zikirTarget == tgt
            Surface(
                onClick = { onUpdatePrefs(prefs.copy(zikirTarget = tgt)) },
                shape = CircleShape,
                color = if (active) cs.primary else cs.surface,
                border = BorderStroke(1.dp, if (active) cs.primary else extras.border),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = lbl,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (active) cs.onPrimary else cs.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, extras.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Namaz Tesbihatı (33-33-33)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text("33’te otomatik sonraki zikre geçer", fontSize = 11.5.sp, color = cs.onSurfaceVariant)
            }
            Switch(
                checked = prefs.tesbihatMode,
                onCheckedChange = { onUpdatePrefs(prefs.copy(tesbihatMode = it)) }
            )
        }
    }

    // Alt Kontrol Satırı (Geri Al, Sıfırla, Toplam)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = {
                if (prefs.zikirCount > 0) {
                    onUpdatePrefs(prefs.copy(zikirCount = prefs.zikirCount - 1))
                }
            },
            shape = CircleShape,
            border = BorderStroke(1.dp, extras.border)
        ) {
            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("-1", fontSize = 12.sp)
        }

        Text(
            text = "Toplam: ${prefs.zikirTotal}",
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurfaceVariant
        )

        OutlinedButton(
            onClick = { onUpdatePrefs(prefs.copy(zikirCount = 0)) },
            shape = CircleShape,
            border = BorderStroke(1.dp, extras.border)
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Sıfırla", fontSize = 12.sp)
        }
    }
}

@Composable
private fun KazaTrackerView(
    prefs: AppPreferences,
    onUpdatePrefs: (AppPreferences) -> Unit,
    onHapticTick: (Boolean) -> Unit
) {
    val extras = LocalMikatColors.current
    val cs = MaterialTheme.colorScheme
    var showBulkDialog by remember { mutableStateOf(false) }

    val totalDebt = prefs.kazaCounts.values.sum()
    val goalProgress = (prefs.kazaTodayDone.toFloat() / prefs.kazaDailyGoal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    // Özet + Günlük Hedef Kartı
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.primary,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("TOPLAM KAZA BORCU", fontSize = 11.sp, color = Color.White.copy(alpha = 0.78f))
                    Text(
                        text = "$totalDebt vakit",
                        fontFamily = FontFamily.Serif,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("BUGÜN KILINAN", fontSize = 11.sp, color = Color.White.copy(alpha = 0.78f))
                    Text(
                        text = "${prefs.kazaTodayDone} / ${prefs.kazaDailyGoal}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = extras.heroAccent
                    )
                }
            }

            LinearProgressIndicator(
                progress = { goalProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(CircleShape),
                color = extras.heroAccent,
                trackColor = Color.White.copy(alpha = 0.22f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (prefs.kazaTodayDone >= prefs.kazaDailyGoal) "Günlük hedef tamamlandı!" else "Her '-1 Kıldım' dokunuşu borcu düşürür.",
                    fontSize = 11.5.sp,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Surface(
                    onClick = { showBulkDialog = true },
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.18f)
                ) {
                    Text(
                        text = "+ Yıl/Ay Ekle",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }

    // 6 Vakit Kaza Listesi (2x3 Kompakt Izgara)
    val rows = KazaKey.entries.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (pair in rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (key in pair) {
                    val count = prefs.kazaCounts[key] ?: 0
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cs.surface,
                        border = BorderStroke(1.dp, extras.border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(key.titleTr, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(
                                text = count.toString(),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (count == 0) extras.aligned else cs.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        if (count > 0) {
                                            onHapticTick(false)
                                            val nextMap = prefs.kazaCounts.toMutableMap()
                                            nextMap[key] = count - 1
                                            onUpdatePrefs(
                                                prefs.copy(
                                                    kazaCounts = nextMap,
                                                    kazaTodayDone = prefs.kazaTodayDone + 1,
                                                    kazaTodayDate = LocalDate.now().toString()
                                                )
                                            )
                                        }
                                    },
                                    enabled = count > 0,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                                ) {
                                    Text("-1 Kıldım", fontSize = 11.5.sp, maxLines = 1)
                                }
                                OutlinedIconButton(
                                    onClick = {
                                        val nextMap = prefs.kazaCounts.toMutableMap()
                                        nextMap[key] = count + 1
                                        onUpdatePrefs(prefs.copy(kazaCounts = nextMap))
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Artır", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBulkDialog) {
        var yearsText by remember { mutableStateOf("1") }
        var monthsText by remember { mutableStateOf("0") }
        var goalText by remember { mutableStateOf(prefs.kazaDailyGoal.toString()) }

        AlertDialog(
            onDismissRequest = { showBulkDialog = false },
            title = { Text("Toplu Kaza Hesapla", fontFamily = FontFamily.Serif) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Girilen yıl ve ay kadar gün sayısı tüm 6 vakte eklenir.", fontSize = 12.sp, color = cs.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = yearsText,
                            onValueChange = { yearsText = it.filter(Char::isDigit) },
                            label = { Text("Yıl") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = monthsText,
                            onValueChange = { monthsText = it.filter(Char::isDigit) },
                            label = { Text("Ay") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = goalText,
                        onValueChange = { goalText = it.filter(Char::isDigit) },
                        label = { Text("Günlük Kaza Hedefi (vakit)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val y = yearsText.toIntOrNull() ?: 0
                    val m = monthsText.toIntOrNull() ?: 0
                    val daysToAdd = y * 365 + m * 30
                    val nextGoal = (goalText.toIntOrNull() ?: prefs.kazaDailyGoal).coerceAtLeast(1)
                    val nextMap = prefs.kazaCounts.mapValues { (_, v) -> v + daysToAdd }
                    onUpdatePrefs(prefs.copy(kazaCounts = nextMap, kazaDailyGoal = nextGoal))
                    showBulkDialog = false
                }) {
                    Text("Ekle")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDialog = false }) { Text("İptal") }
            }
        )
    }
}
