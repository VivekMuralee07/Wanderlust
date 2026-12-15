package com.wanderlust.app.stats

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.wanderlust.app.LocalApp
import com.wanderlust.app.data.ExpenseCategory
import com.wanderlust.app.data.TripFull
import com.wanderlust.app.data.flagEmoji
import com.wanderlust.app.domain.dateRange
import com.wanderlust.app.domain.dayFmt
import com.wanderlust.app.expenses.ExchangeRates
import com.wanderlust.app.ui.theme.Display
import com.wanderlust.app.ui.theme.Night
import com.wanderlust.app.ui.theme.TripPalettes
import com.wanderlust.app.ui.theme.palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.LocalDate

/** Stats for one trip ([tripId] > 0) or a year in travel ([tripId] = 0), with a shareable image. */
@Composable
fun StatsScreen(nav: NavHostController, tripId: Long) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val home = app.settings.state.collectAsState().value.homeCurrency
    val allTrips by app.repo.trips.collectAsState(initial = null)
    val visited by app.repo.visitedCountries.collectAsState(initial = emptyList())
    val years = remember(allTrips, visited) {
        ((allTrips.orEmpty().mapNotNull { it.startDate?.year }) + visited.mapNotNull { it.year }).distinct().sortedDescending()
            .ifEmpty { listOf(LocalDate.now().year) }
    }
    var year by remember(years) { mutableIntStateOf(years.firstOrNull { it <= LocalDate.now().year } ?: years.first()) }

    val trips by produceState<List<TripFull>?>(null, tripId, year, allTrips) {
        val list = allTrips ?: return@produceState
        value = if (tripId > 0) listOfNotNull(app.repo.tripFullOnce(tripId))
        else list.filter { t -> val s = t.startDate; val e = t.endDate ?: s; s != null && (s.year == year || e!!.year == year) }
            .mapNotNull { app.repo.tripFullOnce(it.id) }
    }
    val distances by produceState<Map<Long, Double>?>(null, trips) {
        value = null
        trips?.let { t -> value = runCatching { StatsCalculator.distances(context.applicationContext, t) }.getOrDefault(emptyMap()) }
    }
    val t = trips ?: run { Box(Modifier.fillMaxSize().background(Night), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return }
    val single = if (tripId > 0) t.firstOrNull() else null
    val p = single?.let { palette(it.trip.themeIndex) } ?: TripPalettes[1]
    val stats = remember(t, distances, year, visited) {
        if (single != null) StatsCalculator.compute(single.trip.destination.ifBlank { single.trip.name }, "Trip in numbers · " + dateRange(single.trip.startDate, single.trip.endDate),
            t, home, distances)
        else StatsCalculator.compute("My $year in travel", "Year in review", t, home, distances, year, visited)
    }

    Box(Modifier.fillMaxSize().background(Night)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).wrapContentWidth().widthIn(max = 720.dp)) {
            // hero
            Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(p.colors.first().copy(alpha = 0.55f), Night)))) {
                Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                        Spacer(Modifier.weight(1f))
                        FilledTonalButton(onClick = {
                            scope.launch {
                                runCatching { withContext(Dispatchers.Default) { StatsCard.render(context, stats, p.colors) } }
                                    .onSuccess { app.files.share(context, it, "image/png", stats.title) }
                                    .onFailure { Toast.makeText(context, "Couldn't make the image: ${it.message}", Toast.LENGTH_LONG).show() }
                            }
                        }) { Icon(Icons.Default.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Share card") }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(stats.subtitle.uppercase(), letterSpacing = 3.sp, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.colors.last())
                    Text(stats.title, style = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 42.sp, lineHeight = 46.sp,
                        brush = Brush.linearGradient(listOf(Color.White, Color.White, p.colors.last()))))
                    if (tripId == 0L && years.size > 1) Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        years.forEach { y -> FilterChip(selected = y == year, onClick = { year = y }, label = { Text("$y") }) }
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
            if (t.isEmpty() && stats.countries.isEmpty()) {
                Text("No trips in $year yet — plan one and watch these numbers grow ✈️", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(20.dp))
                return@Column
            }
            val nf = NumberFormat.getIntegerInstance()
            val tiles = buildList {
                add(Triple(stats.nights.toDouble(), if (stats.nights == 1) "night away" else "nights away", "🌙"))
                add(Triple(stats.countries.size.toDouble(), if (stats.countries.size == 1) "country" else "countries", "🌍"))
                if (tripId == 0L) add(Triple(stats.trips.toDouble(), if (stats.trips == 1) "trip" else "trips", "🧳")) else add(Triple(stats.cities.toDouble(), if (stats.cities == 1) "city" else "cities", "🏙️"))
                add(Triple(stats.flights.toDouble(), if (stats.flights == 1) "flight" else "flights", "✈️"))
                add(Triple(stats.kmFlown ?: -1.0, "km flown", "🛫"))
                add(Triple(stats.kmOverland ?: -1.0, "km by train, bus & road", "🚆"))
                add(Triple(stats.placesVisited.toDouble(), "places visited", "📍"))
                add(Triple(stats.photos.toDouble(), if (stats.photos == 1) "photo" else "photos", "📸"))
            }
            tiles.chunked(2).forEachIndexed { row, pair ->
                Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEachIndexed { i, (v, label, emoji) -> BigStat(v, label, emoji, p.colors, row * 2 + i, Modifier.weight(1f)) }
                }
            }
            if (stats.countries.isNotEmpty()) Highlight("Countries", stats.countries.joinToString("  ") { flagEmoji(it) }, p.colors)
            if (stats.spent > 0) Highlight("Spent", ExchangeRates.format(stats.spent, stats.currency) +
                (stats.topCategory?.let { " · mostly ${ExpenseCategory.of(it).emoji} ${ExpenseCategory.of(it).label.lowercase()}" } ?: ""), p.colors)
            stats.priciestDay?.let { (d, v) -> Highlight("Most expensive day", "${d.format(dayFmt)} · ${ExchangeRates.format(v, stats.currency)}", p.colors) }
            if (tripId == 0L) stats.longestTrip?.let { (n, nights) -> Highlight("Longest trip", "$n · $nights nights", p.colors) }
            if (stats.journalEntries > 0) Highlight("Journal", "${stats.journalEntries} entr${if (stats.journalEntries == 1) "y" else "ies"} written", p.colors)
            Text("Distances are straight lines between the places you departed from and arrived at" +
                if (distances == null) " — still measuring…" else ".", fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f), modifier = Modifier.padding(20.dp))
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
    }
}

@Composable
private fun BigStat(value: Double, label: String, emoji: String, colors: List<Color>, index: Int, modifier: Modifier) {
    val anim = remember(value) { Animatable(0f) }
    LaunchedEffect(value) { anim.animateTo(1f, tween(900, delayMillis = index * 60, easing = FastOutSlowInEasing)) }
    Column(modifier.clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.04f))))
        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(24.dp)).padding(16.dp)) {
        Text(emoji, fontSize = 20.sp)
        Text(if (value < 0) "…" else NumberFormat.getIntegerInstance().format((value * anim.value).toLong()),
            style = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 34.sp, brush = Brush.linearGradient(listOf(Color.White, colors.last()))))
        Text(label, fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
    }
}

@Composable
private fun Highlight(title: String, text: String, colors: List<Color>) {
    Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.06f)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(36.dp).clip(RoundedCornerShape(2.dp)).background(Brush.verticalGradient(colors)))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title.uppercase(), fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.55f))
            Text(text, fontSize = 15.sp, color = Color.White)
        }
    }
}
