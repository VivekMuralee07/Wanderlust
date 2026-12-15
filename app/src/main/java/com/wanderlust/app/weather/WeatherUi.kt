package com.wanderlust.app.weather

import androidx.compose.foundation.background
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

/** Overview strip: one card per day listing every place's weather that day. */
@Composable
fun TripWeatherStrip(weather: TripWeather) {
    val dates = (weather.spots.keys + weather.days.keys).toSortedSet().toList()
    if (dates.isEmpty()) return
    val all = dates.flatMap { weather.spotsOn(it) }
    val typical = all.isNotEmpty() && all.all { it.weather.typical }
    val today = LocalDate.now()
    Column(Modifier.padding(bottom = 14.dp)) {
        SmallLabel(if (typical) "Typical weather at your planned places (last year)" else "Weather at your planned places", Modifier.padding(start = 20.dp, bottom = 6.dp))
        androidx.compose.foundation.lazy.LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(dates.size) { i ->
                val d = dates[i]
                val spots = weather.spotsOn(d)
                GlassCard(corner = 18.dp) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp).widthIn(min = 92.dp, max = 170.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (d == today) "Today" else d.format(DateTimeFormatter.ofPattern("EEE d")), fontSize = 11.sp,
                            color = if (d == today) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal)
                        if (spots.size == 1) {
                            val s = spots.first()
                            Text(s.label, fontSize = 10.sp, color = MaterialTheme.colorScheme.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(s.weather.emoji, fontSize = 26.sp)
                            Text(s.weather.temps(), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            s.weather.rainChance?.takeIf { it >= 30 }?.let { Text("💧$it%", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        } else spots.take(4).forEach { s ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(s.weather.emoji, fontSize = 16.sp)
                                Text(" ${s.label}", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                Text(" ${s.weather.temps()}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (spots.size > 4) Text("+${spots.size - 4} more", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Text("Weather data by Open-Meteo.com", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 20.dp, top = 4.dp))
    }
}
