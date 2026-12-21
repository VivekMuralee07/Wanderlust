package com.wanderlust.app.weather

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanderlust.app.ui.components.GlassCard
import com.wanderlust.app.ui.components.SmallLabel
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** "🌤️ Taipei 24°/18°" pill for one location on one day. */
@Composable
fun SpotChip(spot: Spot, modifier: Modifier = Modifier) {
    val w = spot.weather
    Row(
        modifier.clip(RoundedCornerShape(50)).background(com.wanderlust.app.ui.theme.glass(0.08f)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(w.emoji, fontSize = 14.sp)
        Text(" ${spot.label.ifBlank { w.label }} ", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp))
        Text(w.temps(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        w.rainChance?.takeIf { it >= 30 }?.let { Text("  💧$it%", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Every location you're at on a day, as chips. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpotChips(spots: List<Spot>, modifier: Modifier = Modifier) {
    if (spots.isEmpty()) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        spots.forEach { SpotChip(it) }
    }
}

/** Small weather badge for one planned place. */
@Composable
fun PlaceWeatherBadge(w: DayWeather) {
    Text("${w.emoji} ${w.temps()}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Card for "today": each place you're visiting today with its weather. */
@Composable
fun TodayWeatherCard(spots: List<Spot>, modifier: Modifier = Modifier) {
    if (spots.isEmpty()) return
    GlassCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SmallLabel("Today’s weather · ${LocalDate.now().format(DateTimeFormatter.ofPattern("EEE d MMM"))}")
            spots.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.weather.emoji, fontSize = 28.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.label.ifBlank { s.weather.label }, fontWeight = FontWeight.SemiBold)
                        Text(listOfNotNull(s.weather.label.takeIf { it.isNotBlank() }, s.places.takeIf { it.isNotEmpty() }?.joinToString(", "))
                            .joinToString(" · "), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(s.weather.temps(), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        s.weather.rainChance?.takeIf { it >= 20 }?.let { Text("💧$it%", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

/**
 * The forecast for every city on the trip, for every trip date: "Kaohsiung · Dec 22–28", "Alishan · Dec 22–28"…
 * The days the itinerary puts you in that city are highlighted.
 */
@Composable
fun CityForecastSection(weather: TripWeather, modifier: Modifier = Modifier) {
    val cities = weather.cityForecasts()
    if (cities.isEmpty()) return
    val all = cities.flatMap { it.days }
    val first = all.minOf { it.date }; val last = all.maxOf { it.date }
    val range = if (first == last) first.format(DateTimeFormatter.ofPattern("EEE d MMM"))
        else "${first.format(DateTimeFormatter.ofPattern("d MMM"))} – ${last.format(DateTimeFormatter.ofPattern("d MMM"))}"
    val anyTypical = all.any { it.typical }
    Column(modifier.padding(bottom = 14.dp)) {
        SmallLabel("Weather forecast · $range", Modifier.padding(start = 20.dp, bottom = 6.dp))
        cities.forEach { c -> CityForecastCard(c, Modifier.padding(horizontal = 20.dp, vertical = 5.dp)) }
        Text(listOfNotNull("Highlighted: the days you’re there", "💧 average chance of rain 8 am–8 pm",
            "“typical” = same dates last year (beyond the 16-day forecast)".takeIf { anyTypical }, "Data: Open-Meteo.com").joinToString(" · "),
            fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp))
    }
}

@Composable
fun CityForecastCard(c: CityForecast, modifier: Modifier = Modifier) {
    val today = LocalDate.now()
    val accent = MaterialTheme.colorScheme.primary
    GlassCard(modifier.fillMaxWidth(), corner = 18.dp) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("📍", fontSize = 14.sp)
                Spacer(Modifier.width(6.dp))
                Text(c.label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                val hi = c.days.maxOf { it.maxC }; val lo = c.days.minOf { it.minC }
                Text("${Weather.temp(lo)} – ${Weather.temp(hi)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val there = c.visiting.sorted().joinToString(", ") { it.format(DateTimeFormatter.ofPattern("EEE d")) }
            val sub = listOfNotNull(there.takeIf { it.isNotBlank() }?.let { "You’re here $it" }, c.places.takeIf { it.isNotEmpty() }?.joinToString(", "))
            if (sub.isNotEmpty()) Text(sub.joinToString(" · "), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 34.dp, end = 14.dp, top = 2.dp))
            Spacer(Modifier.padding(top = 8.dp))
            androidx.compose.foundation.lazy.LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(c.days.size) { i ->
                    val w = c.days[i]
                    val here = w.date in c.visiting
                    Column(
                        Modifier.clip(RoundedCornerShape(14.dp))
                            .background(if (here) accent.copy(alpha = 0.16f) else Color.Transparent)
                            .then(if (here) Modifier.border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp)) else Modifier)
                            .padding(horizontal = 8.dp, vertical = 8.dp).widthIn(min = 50.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(if (w.date == today) "Today" else w.date.format(DateTimeFormatter.ofPattern("EEE")), fontSize = 10.sp,
                            color = if (here) accent else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = if (here) FontWeight.Bold else FontWeight.Normal)
                        Text(w.date.format(DateTimeFormatter.ofPattern("d MMM")), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(w.emoji, fontSize = 22.sp, modifier = Modifier.padding(vertical = 2.dp))
                        Text(Weather.temp(w.maxC), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(Weather.temp(w.minC), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(w.rainChance?.let { "💧$it%" } ?: if (w.typical) "typical" else " ", fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
