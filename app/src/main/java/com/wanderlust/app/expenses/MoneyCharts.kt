package com.wanderlust.app.expenses

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanderlust.app.LocalApp
import com.wanderlust.app.data.Expense
import com.wanderlust.app.data.ExpenseCategory
import com.wanderlust.app.data.TripFull
import com.wanderlust.app.domain.Split
import com.wanderlust.app.ui.components.GlassCard
import com.wanderlust.app.ui.components.SmallLabel
import com.wanderlust.app.ui.theme.Coral
import com.wanderlust.app.ui.theme.Display
import com.wanderlust.app.ui.theme.Gold
import com.wanderlust.app.ui.theme.Teal
import com.wanderlust.app.ui.theme.Violet
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** One colour per category, shared by the donut and its legend. */
val categoryColors = mapOf(
    ExpenseCategory.FOOD to Coral, ExpenseCategory.TRANSPORT to Teal, ExpenseCategory.LODGING to Violet, ExpenseCategory.ACTIVITIES to Gold,
    ExpenseCategory.SHOPPING to Color(0xFFFF7AB6), ExpenseCategory.FLIGHTS to Color(0xFF4DA3FF), ExpenseCategory.FEES to Color(0xFF9AA5B1),
    ExpenseCategory.OTHER to Color(0xFF7ED957),
)

/** Category donut with the total in the middle, plus a legend with percentages. */
@Composable
fun CategoryDonut(expenses: List<Expense>, home: String) {
    val byCat = expenses.groupBy { ExpenseCategory.of(it.category) }.mapValues { (_, v) -> v.sumOf { it.amountHome } }
        .entries.sortedByDescending { it.value }
    val total = byCat.sumOf { it.value }.takeIf { it > 0 } ?: return
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(Unit) { sweep.animateTo(1f, tween(900)) }
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            SmallLabel("Where the money went")
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                Box(Modifier.size(140.dp), contentAlignment = Alignment.Center) {
                    val track = MaterialTheme.colorScheme.surfaceVariant
                    Canvas(Modifier.fillMaxSize()) {
                        val w = 22.dp.toPx()
                        val arcSize = Size(size.width - w, size.height - w)
                        val tl = Offset(w / 2, w / 2)
                        drawArc(track, 0f, 360f, false, tl, arcSize, style = Stroke(w))
                        var start = -90f
                        byCat.forEach { (c, v) ->
                            val angle = (v / total * 360f).toFloat() * sweep.value
                            drawArc(categoryColors[c] ?: Teal, start, (angle - 1.5f).coerceAtLeast(0.5f), false, tl, arcSize, style = Stroke(w, cap = StrokeCap.Butt))
                            start += angle
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Total", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(ExchangeRates.format(total, home), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    byCat.take(6).forEach { (c, v) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(categoryColors[c] ?: Teal))
                            Text("  ${c.emoji} ${c.label}", fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1)
                            Text("${(v / total * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

/** Spending per trip day as bars, with the daily budget as a dashed line. */
@Composable
fun DailyBars(expenses: List<Expense>, home: String, start: LocalDate?, end: LocalDate?, budget: Double?, accent: Color) {
    val byDay = expenses.groupBy { it.date }.mapValues { (_, v) -> v.sumOf { it.amountHome } }
    if (byDay.isEmpty()) return
    val first = listOfNotNull(start, byDay.keys.min()).min()
    val last = listOfNotNull(end, byDay.keys.max()).max()
    val days = generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.take(60).toList()
    val perDay = budget?.takeIf { it > 0 && start != null }?.let { it / days.size.coerceAtLeast(1) }
    val max = (byDay.values + listOfNotNull(perDay)).max().coerceAtLeast(1.0)
    val top = byDay.maxBy { it.value }
    var selected by remember { mutableStateOf<LocalDate?>(null) }
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(700)) }
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            SmallLabel("Spending by day")
            val sel = selected
            Text(if (sel != null) "${sel.format(DateTimeFormatter.ofPattern("EEE d MMM"))}: ${ExchangeRates.format(byDay[sel] ?: 0.0, home)}"
                else "Biggest day: ${top.key.format(DateTimeFormatter.ofPattern("EEE d MMM"))} · ${ExchangeRates.format(top.value, home)}",
                fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
            val barColor = accent
            val over = Coral
            val line = MaterialTheme.colorScheme.onSurfaceVariant
            Row(Modifier.fillMaxWidth().height(120.dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                days.forEach { d ->
                    val v = byDay[d] ?: 0.0
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(if (days.size > 14) 16.dp else 24.dp).clickable { selected = d }) {
                        Canvas(Modifier.fillMaxWidth().height(100.dp)) {
                            val h = (v / max * size.height * grow.value).toFloat()
                            drawRoundRect(if (perDay != null && v > perDay) over else barColor.copy(alpha = if (selected == null || selected == d) 1f else 0.45f),
                                Offset(0f, size.height - h), Size(size.width, h), CornerRadius(6.dp.toPx()))
                            if (perDay != null) {
                                val y = (size.height - perDay / max * size.height).toFloat()
                                drawLine(line, Offset(-4.dp.toPx(), y), Offset(size.width + 4.dp.toPx(), y), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                            }
                        }
                        Text(d.dayOfMonth.toString(), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (perDay != null) Text("- - -  daily budget ${ExchangeRates.format(perDay, home)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Travel companions + who owes whom. */
@Composable
fun SplitCard(f: TripFull, expenses: List<Expense>, home: String) {
    val app = LocalApp.current
    val companions = f.trip.companionList
    var adding by remember { mutableStateOf(false) }
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SmallLabel("Travelling with", Modifier.weight(1f))
                TextButton(onClick = { adding = true }) { Icon(Icons.Default.PersonAdd, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add") }
            }
            if (companions.isEmpty()) Text("Add the people you’re travelling with to split expenses and see who owes whom.", fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AssistChip(onClick = {}, label = { Text(Split.YOU) })
                companions.forEach { c ->
                    InputChip(selected = false, onClick = {}, label = { Text(c) }, trailingIcon = {
                        Icon(Icons.Default.Close, "Remove $c", Modifier.size(16.dp).clickable {
                            app.appScope.launch { app.repo.saveTrip(f.trip.copy(companions = (companions - c).joinToString(","))) }
                        })
                    })
                }
            }
            if (companions.isNotEmpty() && expenses.isNotEmpty()) {
                val s = Split.summarize(expenses, companions)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Your share: ${ExchangeRates.format(s.shares[Split.YOU] ?: 0.0, home)} · you paid ${ExchangeRates.format(s.paid[Split.YOU] ?: 0.0, home)}", fontSize = 13.sp)
                if (s.transfers.isEmpty()) Text("All square ✅", fontWeight = FontWeight.SemiBold, color = Teal)
                s.transfers.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${t.from} → ${t.to}", modifier = Modifier.weight(1f), fontWeight = if (t.from == Split.YOU || t.to == Split.YOU) FontWeight.SemiBold else FontWeight.Normal)
                        Text(ExchangeRates.format(t.amount, home), fontFamily = Display, fontWeight = FontWeight.Bold, color = if (t.from == Split.YOU) Coral else Teal)
                    }
                }
            }
        }
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Add a travel companion") },
            text = {
                OutlinedTextField(name, { name = it.replace(",", "") }, label = { Text("Name") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && !name.trim().equals(Split.YOU, true), onClick = {
                    val n = name.trim(); adding = false
                    app.appScope.launch { app.repo.saveTrip(f.trip.copy(companions = (companions + n).distinct().joinToString(","))) }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
}
