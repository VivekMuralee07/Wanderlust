package com.wanderlust.app.facts

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.wanderlust.app.LocalApp
import com.wanderlust.app.data.TripFull
import com.wanderlust.app.data.flagEmoji
import com.wanderlust.app.expenses.ExchangeRates
import com.wanderlust.app.ui.components.GlassCard
import com.wanderlust.app.ui.components.SmallLabel
import com.wanderlust.app.ui.theme.Display
import com.wanderlust.app.ui.theme.palette
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The trip's countries: from planned places (most visited first), else the destination looked up on the map. */
suspend fun tripCountries(context: Context, full: TripFull): List<String> {
    val fromPlaces = full.places.map { it.countryCode.uppercase() }.filter { it.length == 2 }.groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }.map { it.key }
    if (fromPlaces.isNotEmpty()) return fromPlaces
    // a country name in the destination ("Taipei, Taiwan")
    val dest = full.trip.destination.lowercase()
    Locale.getISOCountries().firstOrNull { cc ->
        val n = Locale("", cc).getDisplayCountry(Locale.ENGLISH).lowercase()
        n.length > 3 && dest.contains(n)
    }?.let { return listOf(it) }
    if (full.trip.destination.isBlank()) return emptyList()
    return listOfNotNull(com.wanderlust.app.weather.GeoCache(context).locate(full.trip.destination)?.countryCode?.uppercase()?.takeIf { it.length == 2 })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickFactsScreen(nav: NavHostController, tripId: Long) {
    val app = LocalApp.current
    val context = LocalContext.current
    val full by remember(tripId) { app.repo.tripFull(tripId) }.collectAsState(initial = null)
    val f = full ?: return
    val countries by produceState<List<String>?>(null, f.trip.destination, f.places.map { it.countryCode }) {
        value = runCatching { tripCountries(context.applicationContext, f) }.getOrDefault(emptyList())
    }
    var selected by remember { mutableStateOf<String?>(null) }
    val code = selected ?: countries?.firstOrNull()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Quick facts") },
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).wrapContentWidth().widthIn(max = 720.dp).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val list = countries
            when {
                list == null -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                list.isEmpty() || code == null -> Text("Add a destination or some places to this trip and the country’s basics will show up here.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> {
                    if (list.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        list.forEach { c -> FilterChip(selected = c == code, onClick = { selected = c }, label = { Text("${flagEmoji(c)} ${Locale("", c).displayCountry}") }) }
                    }
                    CountryFactsView(f, code)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CountryFactsView(f: TripFull, code: String) {
    val app = LocalApp.current
    val context = LocalContext.current
    val facts = remember(code) { CountryFactsBook.of(context, code) }
    val home = remember { CountryFactsBook.of(context, Locale.getDefault().country) }
    val cities = remember(f, code) { (f.places.filter { it.countryCode.equals(code, true) }.map { it.city } + f.trip.destination.split(',').map { it.trim() }).distinct() }
    val zone = remember(code, cities) { TimeZones.pick(code, cities) }
    val p = palette(f.trip.themeIndex)

    // local time, ticking every 30 s
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = ZonedDateTime.now() } }
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Text("${flagEmoji(code)}  ${Locale("", code).displayCountry}", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 24.sp)
            Spacer(Modifier.height(10.dp))
            SmallLabel("Local time")
            if (zone != null) {
                Text(now.withZoneSameInstant(zone).format(DateTimeFormatter.ofPattern("HH:mm · EEE d MMM")), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = p.accent)
                Text("${TimeZones.difference(zone)} · ${TimeZones.utc(zone.rules.getOffset(now.toInstant()).totalSeconds)}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("Several time zones" + (TimeZones.range(code)?.let { ": $it" } ?: ""), fontWeight = FontWeight.SemiBold)
                Text("Add a city to your places to see its local time.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    CurrencyCard(CountryFactsBook.currencyOf(code), app.settings.state.collectAsState().value.homeCurrency)

    if (facts == null) {
        Text("This country isn’t in the offline guide yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    FactCard("🔌", "Power", "Type ${facts.plugs.joinToString(", ")} · ${facts.voltage} V", CountryFactsBook.adapterAdvice(home, facts))
    GlassCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🚨", fontSize = 26.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Emergency", fontWeight = FontWeight.SemiBold)
                Text(facts.emergency, fontSize = 14.sp)
            }
            if (facts.mainNumber.isNotBlank()) FilledTonalButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${facts.mainNumber}"))) }
            }) { Icon(Icons.Default.Call, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(facts.mainNumber) }
        }
    }
    FactCard("🚗", "On the road", if (facts.leftHandTraffic) "Traffic drives on the left" else "Traffic drives on the right",
        if (facts.leftHandTraffic != (home?.leftHandTraffic ?: facts.leftHandTraffic)) "That’s the other side from home — look ${if (facts.leftHandTraffic) "right" else "left"} first when crossing." else "")
    FactCard("💁", "Tipping", facts.tipping, "")
    Text("Basics from Wanderlust’s offline guide — rules change, so check official sources before you travel.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun FactCard(emoji: String, title: String, main: String, note: String) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Text(emoji, fontSize = 26.sp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(main, fontSize = 14.sp)
                if (note.isNotBlank()) Text(note, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
private fun CurrencyCard(local: String?, home: String) {
    val app = LocalApp.current
    if (local == null) return
    var reversed by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf("100") }
    val from = if (reversed) home else local
    val to = if (reversed) local else home
    val result by produceState<Double?>(null, amount, from, to) { value = amount.toDoubleOrNull()?.let { app.fx.convert(it, from, to) } }
    val unit by produceState<Double?>(null, local, home) { value = app.fx.convert(1.0, local, home) }
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("💱", fontSize = 26.sp); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Money · ${ExchangeRates.name(local)}", fontWeight = FontWeight.SemiBold)
                    if (local != home) Text(unit?.let { "1 $local ≈ ${ExchangeRates.format(it, home)}" } ?: "Exchange rate unavailable offline", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (local == home) { Text("Same currency as at home 🎉", fontSize = 14.sp); return@Column }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(from) }, singleLine = true, modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                IconButton(onClick = { reversed = !reversed }) { Icon(Icons.Default.SwapVert, "Swap currencies") }
            }
            Text(result?.let { "= " + ExchangeRates.format(it, to) } ?: "—", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 26.sp)
            unit?.let { u ->
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(10.0, 100.0, 1000.0, 10000.0).forEach { n ->
                        Text("${ExchangeRates.format(n, local)} ≈ ${ExchangeRates.format(n * u, home)}", fontSize = 11.sp,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
            }
        }
    }
}
