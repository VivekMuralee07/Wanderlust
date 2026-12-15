package com.wanderlust.app.ui.itinerary

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.wanderlust.app.LocalApp
import com.wanderlust.app.domain.EventKind
import com.wanderlust.app.domain.ItineraryBuilder
import com.wanderlust.app.domain.ItineraryDay
import com.wanderlust.app.domain.TimelineEvent
import com.wanderlust.app.domain.dateRange
import com.wanderlust.app.domain.timeFmt
import com.wanderlust.app.ui.components.EmptyState
import com.wanderlust.app.ui.components.TripCover
import com.wanderlust.app.ui.theme.Display
import com.wanderlust.app.ui.theme.Night
import com.wanderlust.app.ui.theme.TripPalette
import com.wanderlust.app.ui.theme.TripPalettes
import com.wanderlust.app.weather.DayWeather
import com.wanderlust.app.weather.Spot
import com.wanderlust.app.weather.TripWeather
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.format.DateTimeFormatter

/**
 * The "visually magnificent" itinerary: a cover hero, a pinned day strip, and each day as an editorial
 * section — big numerals, the day's weather, and a timeline of icon nodes and cards in the trip's colours.
 * Built only from the itinerary (activities + planned places). Exportable as a designed PDF.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VisualItineraryScreen(nav: NavHostController, tripId: Long) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val full by remember(tripId) { app.repo.tripFull(tripId) }.collectAsState(initial = null)
    val f = full ?: return
    var themeIndex by remember(f.trip.id) { mutableIntStateOf(f.trip.themeIndex) }
    val p = TripPalettes[themeIndex % TripPalettes.size]
    val itinerary = remember(f) { ItineraryBuilder.build(f) }
    val weather by com.wanderlust.app.weather.rememberTripWeather(f)
    val list = rememberLazyListState()
    // item indices: 0 hero, 1 style, 2 day strip (sticky), 3.. days
    val firstDayItem = 3
    val currentDay by remember { derivedStateOf { (list.firstVisibleItemIndex - firstDayItem).coerceAtLeast(0) } }
    val pinned by remember { derivedStateOf { list.firstVisibleItemIndex >= 2 } }

    Box(Modifier.fillMaxSize().background(Night)) {
        LazyColumn(Modifier.fillMaxSize().wrapContentWidth().widthIn(max = 760.dp), state = list, contentPadding = PaddingValues(bottom = 56.dp)) {
            item(key = "hero") {
                Hero(f.trip.copy(themeIndex = themeIndex), p, itinerary.days.size, f.itinerary.size, f.places.size,
                    onBack = { nav.popBackStack() },
                    onShare = {
                        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, ItineraryBuilder.asText(f, includeBookings = false)) }
                        context.startActivity(Intent.createChooser(send, "Share itinerary"))
                    },
                    onPdf = {
                        scope.launch {
                            runCatching { ItineraryPdf.export(context, f.copy(trip = f.trip.copy(themeIndex = themeIndex)), weather) }
                                .onSuccess { app.files.share(context, it, "application/pdf", "${f.trip.name} itinerary") }
                                .onFailure { Toast.makeText(context, "Export failed: ${it.message}", Toast.LENGTH_LONG).show() }
                        }
                    })
            }
            item(key = "style") {
                StylePicker(themeIndex) { i -> themeIndex = i; app.appScope.launch { app.repo.saveTrip(f.trip.copy(themeIndex = i)) } }
            }
            stickyHeader(key = "strip") {
                Column(Modifier.fillMaxWidth().background(Night)) {
                    if (pinned) Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                    if (itinerary.days.isNotEmpty()) DayStrip(itinerary.days, weather, p, selected = currentDay) { i ->
                        scope.launch { list.animateScrollToItem(firstDayItem + i) }
                    }
                }
            }
            if (itinerary.days.isEmpty() && itinerary.unscheduled.isEmpty()) item {
                EmptyState("🧭", "Your itinerary is empty", "Add trip dates, then import an itinerary or add activities and places — they’ll appear here.")
            }
            itemsIndexed(itinerary.days, key = { _, d -> d.date.toString() }) { i, d ->
                DaySection(d, i, p, weather.spotsOn(d.date), weather.places, f.places, f.trip.destination, f.lodgings)
            }
            if (itinerary.unscheduled.isNotEmpty()) item(key = "anytime") {
                Column(Modifier.padding(top = 28.dp)) {
                    SectionHeader(numeral = "✦", overline = "ANYTIME", title = "Ideas without a date", summary = "${itinerary.unscheduled.size} to fit in", p = p, spots = emptyList())
                    itinerary.unscheduled.forEachIndexed { i, e -> TimelineRow(e, p, isFirst = i == 0, isLast = i == itinerary.unscheduled.lastIndex, weather = null,
                        onNavigate = { com.wanderlust.app.domain.Directions.navigate(context, e, f.places, f.trip.destination) }) }
                }
            }
            item(key = "footer") { Footer(p) }
        }
    }
}

// --------------------------------------------------------------------------------------------- hero

@Composable
private fun Hero(trip: com.wanderlust.app.data.Trip, p: TripPalette, days: Int, activities: Int, places: Int,
                 onBack: () -> Unit, onShare: () -> Unit, onPdf: () -> Unit) {
    TripCover(trip, Modifier.fillMaxWidth().height(400.dp), scrim = false) {
        // deep scrim that melts into the page
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.25f), 0.45f to Color.Transparent, 1f to Night)))
        Row(Modifier.statusBarsPadding().padding(10.dp).fillMaxWidth()) {
            GlassIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
            Spacer(Modifier.weight(1f))
            GlassIcon(Icons.Default.Share, "Share as text", onShare)
            Spacer(Modifier.width(8.dp))
            GlassIcon(Icons.Default.PictureAsPdf, "Export PDF", onPdf)
        }
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 24.dp, vertical = 18.dp)) {
            Text("THE ITINERARY", letterSpacing = 5.sp, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.85f))
            Spacer(Modifier.height(6.dp))
            Text(trip.destination.ifBlank { trip.name }, style = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 50.sp, lineHeight = 52.sp,
                brush = Brush.linearGradient(listOf(Color.White, Color.White, p.colors.last()))), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(dateRange(trip.startDate, trip.endDate), color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip(Icons.Default.Event, plural(days, "day"))
                StatChip(Icons.Default.Star, if (activities == 1) "1 activity" else "$activities activities")
                StatChip(Icons.Default.Place, plural(places, "place"))
            }
        }
    }
}

@Composable
private fun GlassIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.28f), contentColor = Color.White),
        modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)) { Icon(icon, label) }
}

@Composable
private fun StatChip(icon: ImageVector, text: String) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f)).border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
        .padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ------------------------------------------------------------------------------------------- style

@Composable
private fun StylePicker(selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("STYLE", letterSpacing = 2.sp, fontSize = 10.sp, color = Color.White.copy(alpha = 0.55f))
            Text(TripPalettes[selected].name, fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Color.White)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TripPalettes.forEachIndexed { i, pal ->
                val on = i == selected
                Box(Modifier.size(if (on) 30.dp else 24.dp).clip(CircleShape).background(pal.brush)
                    .border(if (on) 2.dp else 0.dp, Color.White, CircleShape).clickable { onSelect(i) }, contentAlignment = Alignment.Center) {
                    if (on) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

// --------------------------------------------------------------------------------------- day strip

@Composable
private fun DayStrip(days: List<ItineraryDay>, weather: TripWeather, p: TripPalette, selected: Int, onPick: (Int) -> Unit) {
    val strip = rememberLazyListState()
    LaunchedEffect(selected) { if (selected in days.indices) strip.animateScrollToItem((selected - 1).coerceAtLeast(0)) }
    LazyRow(state = strip, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(days, key = { _, d -> d.date.toString() }) { i, d ->
            val on = i == selected
            val bg by animateColorAsState(if (on) p.accent else Color.White.copy(alpha = 0.07f), label = "chip")
            val w = weather.spotsOn(d.date).firstOrNull()?.weather
            Column(
                Modifier.clip(RoundedCornerShape(16.dp)).background(bg).border(1.dp, Color.White.copy(alpha = if (on) 0f else 0.1f), RoundedCornerShape(16.dp))
                    .clickable { onPick(i) }.padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(if (d.index >= 1) "DAY ${d.index}" else "BEFORE", fontSize = 9.sp, letterSpacing = 1.5.sp, color = Color.White.copy(alpha = if (on) 1f else 0.6f), fontWeight = FontWeight.Bold)
                Text(d.date.format(DateTimeFormatter.ofPattern("EEE d")), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text(w?.emoji ?: "·", fontSize = 12.sp)
            }
        }
    }
}

// --------------------------------------------------------------------------------------------- day

@Composable
private fun DaySection(d: ItineraryDay, index: Int, p: TripPalette, spots: List<Spot>, placeWeather: Map<Long, DayWeather>,
                       places: List<com.wanderlust.app.data.Place>, area: String, lodgings: List<com.wanderlust.app.data.Lodging> = emptyList()) {
    val context = LocalContext.current
    val legs = remember(d.events, places) { com.wanderlust.app.domain.Directions.legs(d.events, places) }
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) { anim.animateTo(1f, tween(500, delayMillis = (index * 70).coerceAtMost(420))) }
    Column(Modifier.padding(top = 26.dp).graphicsLayer { alpha = anim.value; translationY = (1 - anim.value) * 50f }) {
        val stops = d.events.size
        val first = d.events.firstOrNull { it.time != null }?.time
        SectionHeader(
            numeral = if (d.index >= 1) d.index.toString().padStart(2, '0') else "✈",
            overline = d.date.format(DateTimeFormatter.ofPattern("EEEE")).uppercase(),
            title = d.date.format(DateTimeFormatter.ofPattern("d MMMM")),
            summary = when { stops == 0 -> "A free day"; first != null -> "${plural(stops, "stop")} · from ${first.format(timeFmt)}"; else -> plural(stops, "stop") },
            p = p, spots = spots,
        )
        if (d.events.isEmpty()) FreeDay(p)
        else d.events.forEachIndexed { i, e ->
            legs[i]?.let { LegRow(it, p) }
            TimelineRow(e, p, isFirst = i == 0 && legs[i] == null, isLast = i == d.events.lastIndex, weather = if (e.kind == EventKind.PLACE) placeWeather[e.refId] else null,
                onNavigate = { com.wanderlust.app.domain.Directions.navigate(context, e, places, area, walk = legs[i]?.walk == true,
                    origin = com.wanderlust.app.domain.Directions.origin(d, i, places, lodgings, area)) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SectionHeader(numeral: String, overline: String, title: String, summary: String, p: TripPalette, spots: List<Spot>) {
    Column(Modifier.padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(numeral, style = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 58.sp, lineHeight = 58.sp, brush = Brush.linearGradient(p.colors)))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(overline, letterSpacing = 3.sp, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.colors.last())
                Text(title, fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, color = Color.White)
                Text(summary, fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f))
            }
            spots.firstOrNull()?.let { s ->
                Column(horizontalAlignment = Alignment.End) {
                    Text(s.weather.emoji, fontSize = 28.sp)
                    Text(s.weather.temps(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
        }
        if (spots.size > 1 || (spots.size == 1 && spots[0].label.isNotBlank())) {
            FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                spots.forEach { s ->
                    Text("${s.weather.emoji} ${s.label} ${s.weather.temps()}" + if (s.weather.typical) " · typical" else "", fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.07f)).padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }
        }
        // hairline in the trip colours
        Box(Modifier.padding(top = 14.dp, bottom = 6.dp).fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(p.colors.map { it.copy(alpha = 0.6f) } + Color.Transparent)))
    }
}

@Composable
private fun FreeDay(p: TripPalette) {
    Box(Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
        .background(Brush.linearGradient(listOf(p.colors.first().copy(alpha = 0.14f), Color.Transparent)))) {
        Canvas(Modifier.matchParentSize()) {
            drawRoundRect(color = Color.White.copy(alpha = 0.18f), style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(22.dp.toPx()))
        }
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🌿", fontSize = 30.sp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Free day", fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Color.White)
                Text("Wander, rest, get lost on purpose", fontSize = 13.sp, color = Color.White.copy(alpha = 0.65f))
            }
        }
    }
}

// ------------------------------------------------------------------------------------------ timeline

@Composable
private fun LegRow(leg: com.wanderlust.app.domain.Leg, p: TripPalette) {
    Row(Modifier.padding(horizontal = 20.dp).height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(52.dp))
        Box(Modifier.width(56.dp).fillMaxHeight()) {
            Canvas(Modifier.fillMaxSize()) {
                drawLine(Brush.verticalGradient(p.colors.map { it.copy(alpha = 0.55f) }), Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), strokeWidth = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            }
        }
        Text(leg.label(), fontSize = 11.sp, color = Color.White.copy(alpha = 0.75f),
            modifier = Modifier.padding(vertical = 2.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.06f)).padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

@Composable
private fun TimelineRow(e: TimelineEvent, p: TripPalette, isFirst: Boolean, isLast: Boolean, weather: DayWeather?, onNavigate: () -> Unit = {}) {
    Row(Modifier.padding(horizontal = 20.dp).height(IntrinsicSize.Min)) {
        // time
        Column(Modifier.width(52.dp).padding(top = 18.dp), horizontalAlignment = Alignment.End) {
            Text(e.time?.format(timeFmt) ?: "—", fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = if (e.time != null) Color.White else Color.White.copy(alpha = 0.4f))
            e.endTime?.let { Text(it.format(timeFmt), fontSize = 11.sp, color = Color.White.copy(alpha = 0.45f)) }
        }
        // rail + icon node
        Box(Modifier.width(56.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width / 2
                val nodeY = 31.dp.toPx()
                val brush = Brush.verticalGradient(p.colors.map { it.copy(alpha = 0.55f) })
                if (!isFirst) drawLine(brush, Offset(x, 0f), Offset(x, nodeY), strokeWidth = 3f)
                if (!isLast) drawLine(brush, Offset(x, nodeY), Offset(x, size.height), strokeWidth = 3f)
            }
            Box(Modifier.padding(top = 12.dp).size(38.dp).clip(CircleShape).background(p.brush).border(3.dp, Night, CircleShape), contentAlignment = Alignment.Center) {
                Text(e.emoji, fontSize = 17.sp)
            }
        }
        // card
        Box(Modifier.weight(1f).padding(vertical = 6.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.04f))))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.dp))) {
            // accent edge
            Box(Modifier.width(4.dp).fillMaxHeight().background(p.vertical))
            Column(Modifier.padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(e.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (e.subtitle.isNotBlank()) Text(e.subtitle, fontSize = 12.sp, color = Color.White.copy(alpha = 0.65f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    weather?.let { w ->
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
                            Text(w.emoji, fontSize = 18.sp)
                            Text(w.temps(), fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f))
                        }
                    }
                    IconButton(onClick = onNavigate, modifier = Modifier.padding(start = 4.dp).size(32.dp)) {
                        Icon(Icons.Default.Directions, "Navigate to ${e.title}", tint = p.colors.last(), modifier = Modifier.size(20.dp))
                    }
                }
                val duration = if (e.time != null && e.endTime != null && e.endTime.isAfter(e.time)) Duration.between(e.time, e.endTime) else null
                if (duration != null || e.optional) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    duration?.let { Tag(if (it.toHours() > 0) "${it.toHours()}h ${it.toMinutesPart().takeIf { m -> m > 0 }?.let { m -> "${m}m" } ?: ""}".trim() else "${it.toMinutes()} min", p) }
                    if (e.optional) Tag("optional", p)
                }
                if (e.detail.isNotBlank()) Text(e.detail, fontSize = 12.sp, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.padding(top = 6.dp), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Tag(text: String, p: TripPalette) {
    Text(text, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, color = Color.White,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(p.accent.copy(alpha = 0.35f)).padding(horizontal = 8.dp, vertical = 3.dp))
}

@Composable
private fun Footer(p: TripPalette) {
    Column(Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("✈", fontSize = 22.sp, color = Color.White.copy(alpha = 0.7f))
        Text("Bon voyage", style = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 32.sp, brush = Brush.linearGradient(p.colors)))
        Text("Made with Wanderlust", fontSize = 11.sp, letterSpacing = 1.sp, color = Color.White.copy(alpha = 0.4f))
    }
}

private fun plural(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"

