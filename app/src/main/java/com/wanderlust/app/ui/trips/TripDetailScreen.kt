package com.wanderlust.app.ui.trips

import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoAwesomeMosaic
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.FilterChip
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.graphics.graphicsLayer
import com.wanderlust.app.ui.components.SegmentedPills
import com.wanderlust.app.ui.components.sharedTripCover
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Insights
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import com.wanderlust.app.ui.components.SwipeToDelete
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.wanderlust.app.LocalApp
import com.wanderlust.app.data.ChecklistItem
import com.wanderlust.app.data.Memory
import com.wanderlust.app.data.OwnerType
import com.wanderlust.app.data.PlaceCategory
import com.wanderlust.app.data.TravelRepository
import com.wanderlust.app.data.TripFull
import com.wanderlust.app.data.TripStatus
import com.wanderlust.app.data.flagEmoji
import com.wanderlust.app.domain.Countdowns
import com.wanderlust.app.domain.EventKind
import com.wanderlust.app.domain.ItineraryBuilder
import com.wanderlust.app.domain.dateRange
import com.wanderlust.app.domain.dayFmt
import com.wanderlust.app.domain.timeFmt
import com.wanderlust.app.domain.tripLengthDays
import com.wanderlust.app.ui.Routes
import com.wanderlust.app.ui.components.EmptyState
import com.wanderlust.app.ui.components.GlassCard
import com.wanderlust.app.ui.components.LiveCountdown
import com.wanderlust.app.ui.components.Pill
import com.wanderlust.app.ui.components.SmallLabel
import com.wanderlust.app.ui.components.StatTile
import com.wanderlust.app.ui.components.TripCover
import com.wanderlust.app.ui.itinerary.ItineraryPdf
import com.wanderlust.app.ui.theme.Coral
import com.wanderlust.app.ui.theme.Display
import com.wanderlust.app.ui.theme.darken
import com.wanderlust.app.ui.theme.Gold
import com.wanderlust.app.ui.theme.Teal
import com.wanderlust.app.ui.theme.Violet
import com.wanderlust.app.ui.theme.palette
import com.wanderlust.app.ui.world.MapExplorer
import kotlinx.coroutines.launch
import java.io.File

enum class TripTab(val label: String) { OVERVIEW("Overview"), PLAN("Plan"), BOOKINGS("Bookings"), MONEY("Money"), MEMORIES("Memories") }
private enum class PlanView { ITINERARY, PLACES, MAP }
private enum class MemoryView { JOURNAL, PHOTOS }

private fun TripTab.icon() = when (this) {
    TripTab.OVERVIEW -> Icons.Default.Dashboard
    TripTab.PLAN -> Icons.Default.Map
    TripTab.BOOKINGS -> Icons.Default.ConfirmationNumber
    TripTab.MONEY -> Icons.Default.Payments
    TripTab.MEMORIES -> Icons.Default.PhotoLibrary
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TripDetailScreen(nav: NavHostController, tripId: Long, initialTab: String = "") {
    val app = LocalApp.current
    val full by remember(tripId) { app.repo.tripFull(tripId) }.collectAsState(initial = null)
    var tab by rememberSaveable { mutableStateOf(runCatching { TripTab.valueOf(initialTab) }.getOrDefault(TripTab.OVERVIEW)) }
    var planView by rememberSaveable { mutableStateOf(PlanView.ITINERARY) }
    var memoryView by rememberSaveable { mutableStateOf(MemoryView.JOURNAL) }
    var arranging by rememberSaveable { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }

    // swipe-to-delete with undo: items are hidden at once and only deleted when the undo window closes
    val pending = remember { mutableStateListOf<String>() }
    val pendingActions = remember { mutableMapOf<String, suspend () -> Unit>() }
    DisposableEffect(Unit) {
        onDispose { pendingActions.values.toList().forEach { action -> app.appScope.launch { action() } }; pendingActions.clear() }
    }
    val requestDelete: com.wanderlust.app.ui.components.DeleteRequest = { key, label, action ->
        pending += key; pendingActions[key] = action
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar("Deleted $label", actionLabel = "Undo", duration = SnackbarDuration.Short)
            val act = pendingActions.remove(key)
            if (r == SnackbarResult.ActionPerformed) pending -= key
            else if (act != null) app.appScope.launch { act(); kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { pending -= key } }
        }
    }

    val pickMemories = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        app.appScope.launch {
            uris.forEach { uri ->
                // keep when/where it was taken so it lands on the right day (and place)
                val (taken, lat, lon) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.wanderlust.app.memories.PhotoMatcher.readExif(context, uri) }
                val place = com.wanderlust.app.memories.PhotoMatcher.nearestPlace(lat, lon, full?.places.orEmpty())
                app.files.import(uri, "memories")?.let { app.repo.addMemory(Memory(tripId = tripId, filePath = it.path, caption = place?.name ?: "", takenAt = taken, latitude = lat, longitude = lon)) }
            }
        }
    }

    val raw = full ?: return
    val f = raw.copy(
        transports = raw.transports.filter { "t${it.id}" !in pending },
        lodgings = raw.lodgings.filter { "l${it.id}" !in pending },
        places = raw.places.filter { "p${it.id}" !in pending },
        journal = raw.journal.filter { "j${it.id}" !in pending },
        expenses = raw.expenses.filter { "e${it.id}" !in pending },
    )
    val p = palette(f.trip.themeIndex)
    val weather by com.wanderlust.app.weather.rememberTripWeather(raw)
    // places added without coordinates (e.g. by AI import) get located in the background → own weather + map pins
    LaunchedEffect(f.trip.id, raw.places.count { it.latitude == null }) {
        if (raw.places.any { it.latitude == null }) app.appScope.launch { com.wanderlust.app.weather.PlaceLocator.locateMissing(context.applicationContext, app.repo, raw) }
    }
    val collapsed by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }

    val fabAction: (() -> Unit)? = when (tab) {
        TripTab.PLAN -> when (planView) { PlanView.ITINERARY -> ({ nav.navigate(Routes.activity(tripId)) }); PlanView.PLACES -> ({ nav.navigate(Routes.place(tripId)) }); else -> null }
        TripTab.BOOKINGS -> ({ addMenu = true })
        TripTab.MONEY -> ({ nav.navigate(Routes.expense(tripId)) })
        TripTab.MEMORIES -> if (memoryView == MemoryView.JOURNAL) ({ nav.navigate(Routes.journal(tripId)) })
            else ({ pickMemories.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
        else -> null
    }

    // the trip's colour comes from its cover photo (sea blue, sunset orange…), so each trip feels like its place
    val art = com.wanderlust.app.ui.theme.rememberTripArt(f.trip)
    val accent = com.wanderlust.app.ui.theme.tripAccent(f.trip, art)
    // the + button steps aside while you scroll down through a list, and comes back when you scroll up
    var fabShown by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        var last = 0
        androidx.compose.runtime.snapshotFlow { listState.firstVisibleItemIndex * 100_000 + listState.firstVisibleItemScrollOffset }.collect { pos ->
            if (kotlin.math.abs(pos - last) > 24) { fabShown = pos < last || pos < 400; last = pos }
        }
    }
    LaunchedEffect(tab) { fabShown = true }
    com.wanderlust.app.ui.theme.TripColors(accent) {
    CompositionLocalProvider(com.wanderlust.app.ui.components.LocalDeleteRequest provides requestDelete) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            androidx.compose.animation.AnimatedVisibility(fabAction != null && (fabShown || addMenu), enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                Box {
                    FloatingActionButton(onClick = { fabAction?.invoke() }, containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary) { Icon(Icons.Default.Add, "Add") }
                    BookingMenu(addMenu, { addMenu = false }, tripId, nav)
                }
            }
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding()), state = listState, contentPadding = PaddingValues(bottom = 100.dp)) {
            item(key = "header") {
                // parallax + fade as the cover scrolls away
                val offset = if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 0f
                Header(f, Modifier.graphicsLayer { translationY = offset * 0.45f; alpha = (1f - offset / 900f).coerceIn(0f, 1f) },
                    onBack = { nav.popBackStack() }, onEdit = { nav.navigate(Routes.tripEdit(tripId)) })
            }
            stickyHeader(key = "tabs") {
                Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                    androidx.compose.animation.AnimatedVisibility(collapsed, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        CompactBar(f, p, onBack = { nav.popBackStack() }, onEdit = { nav.navigate(Routes.tripEdit(tripId)) })
                    }
                    TabBar(tab) { t -> tab = t; if (collapsed) scope.launch { listState.animateScrollToItem(1) } }
                }
            }
            item(key = "content") {
                AnimatedContent(tab, transitionSpec = {
                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (fadeIn(tween(260)) + slideInHorizontally(tween(260)) { dir * it / 8 }) togetherWith fadeOut(tween(120)) using SizeTransform(clip = false)
                }, label = "tab") { t ->
                    Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.TopCenter) {
                        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                            when (t) {
                                TripTab.OVERVIEW -> overview(f, nav, weather, onOpenTab = { tab = it }, onExport = {
                                    scope.launch {
                                        runCatching { ItineraryPdf.export(context, f, weather) }
                                            .onSuccess { file -> app.files.share(context, file, "application/pdf", "${f.trip.name} itinerary") }
                                            .onFailure { Toast.makeText(context, "Export failed: ${it.message}", Toast.LENGTH_LONG).show() }
                                    }
                                }, onArchive = { app.appScope.launch { app.repo.saveTrip(f.trip.copy(isArchived = !f.trip.isArchived)) } })
                                TripTab.PLAN -> {
                                    SegmentedPills(listOf(PlanView.ITINERARY to "Itinerary", PlanView.PLACES to "Places", PlanView.MAP to "Map"), planView, { planView = it },
                                        Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp))
                                    when (planView) {
                                        PlanView.ITINERARY -> plan(f, nav, weather, arranging, onArrange = { arranging = it })
                                        PlanView.PLACES -> places(f, nav, onToggle = { pl -> app.appScope.launch { app.repo.savePlace(pl.copy(visited = !pl.visited)) } })
                                        PlanView.MAP -> MapExplorer(f.places, listOf(f.trip), fixedTripId = f.trip.id, centerOn = f.trip.destination.ifBlank { null },
                                            modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(), mapHeight = 440, lodgings = f.lodgings)
                                    }
                                }
                                TripTab.BOOKINGS -> bookings(f, nav)
                                TripTab.MONEY -> com.wanderlust.app.expenses.ExpensesTab(f, nav)
                                TripTab.MEMORIES -> {
                                    SegmentedPills(listOf(MemoryView.JOURNAL to "Journal", MemoryView.PHOTOS to "Photos"), memoryView, { memoryView = it },
                                        Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp))
                                    if (memoryView == MemoryView.JOURNAL) journal(f, nav)
                                    else Memories(f, onAdd = { pickMemories.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                        onFind = { nav.navigate(Routes.gallery(f.trip.id)) },
                                        onOpenGooglePhotos = {
                                            val intent = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.photos")
                                            if (intent != null) context.startActivity(intent)
                                            else Toast.makeText(context, "Google Photos isn't installed", Toast.LENGTH_SHORT).show()
                                        })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
    }
}

/** Five tabs that always fit: icon + short label. */
@Composable
private fun TabBar(selected: TripTab, onSelect: (TripTab) -> Unit) {
    PrimaryTabRow(selectedTabIndex = selected.ordinal, containerColor = MaterialTheme.colorScheme.background) {
        TripTab.entries.forEach { t ->
            Tab(selected = selected == t, onClick = { onSelect(t) },
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant) {
                Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(t.icon(), null)
                    Text(t.label, fontSize = 11.sp, maxLines = 1, softWrap = false, fontWeight = if (selected == t) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}

/** Slim title bar shown once the cover has scrolled away. */
@Composable
private fun CompactBar(f: TripFull, p: com.wanderlust.app.ui.theme.TripPalette, onBack: () -> Unit, onEdit: () -> Unit) {
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Column(Modifier.weight(1f)) {
                Text(f.trip.destination.ifBlank { f.trip.name }, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(dateRange(f.trip.startDate, f.trip.endDate), Countdowns.label(f.trip)).joinToString(" · "),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Edit") }
        }
    }
}

/** The checklist, folded into a "Prep" card on the overview. */
@Composable
private fun PrepCard(f: TripFull, weather: com.wanderlust.app.weather.TripWeather) {
    var open by rememberSaveable { mutableStateOf(false) }
    val done = f.checklist.count { it.isChecked }
    val total = f.checklist.size
    val progress by animateFloatAsState(if (total == 0) 0f else done.toFloat() / total, label = "prep")
    GlassCard(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth(), onClick = { open = !open }) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Checklist, null, tint = MaterialTheme.colorScheme.tertiary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Prep & packing", fontWeight = FontWeight.SemiBold)
                    Text(if (total == 0) "Add things to pack or do" else if (done == total) "All done — you’re ready! 🎉" else "$done of $total done",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (open) "Hide" else "Show")
            }
            if (total > 0) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.tertiary, drawStopIndicator = {})
        }
    }
    AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column(Modifier.padding(top = 4.dp)) {
            AiPackingButton(f, weather, Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth())
            Checklist(f)
        }
    }
}

@Composable
private fun Header(f: TripFull, modifier: Modifier, onBack: () -> Unit, onEdit: () -> Unit) {
    val t = f.trip
    TripCover(t, modifier.sharedTripCover(t.id).fillMaxWidth().height(300.dp), credit = true) {
        Row(Modifier.statusBarsPadding().padding(8.dp).fillMaxWidth()) {
            val c = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.3f), contentColor = Color.White)
            IconButton(onClick = onBack, colors = c) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onEdit, colors = c) { Icon(Icons.Default.Edit, "Edit") }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
            Pill(Countdowns.label(t))
            Spacer(Modifier.height(8.dp))
            Text(t.destination.ifBlank { t.name }, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 40.sp, color = Color.White)
            Text(listOfNotNull(t.name.takeIf { it != t.destination && t.destination.isNotBlank() }, dateRange(t.startDate, t.endDate)).joinToString(" · "),
                color = Color.White.copy(alpha = 0.85f))
        }
    }
}

@Composable
private fun overview(f: TripFull, nav: NavHostController, weather: com.wanderlust.app.weather.TripWeather, onOpenTab: (TripTab) -> Unit, onExport: () -> Unit, onArchive: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
    val t = f.trip
    val status = TravelRepository.tripStatus(t)
    val target = Countdowns.target(t, f.transports)
    if (status == TripStatus.UPCOMING && target != null) run {
        GlassCard(Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
            Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                SmallLabel("Countdown to take-off")
                Spacer(Modifier.height(10.dp))
                LiveCountdown(target, onCover = false)
            }
        }
        Spacer(Modifier.height(14.dp))
    }
    val todaySpots = weather.spotsOn(java.time.LocalDate.now())
    if (status == TripStatus.ONGOING && todaySpots.isNotEmpty()) run {
        com.wanderlust.app.weather.TodayWeatherCard(todaySpots, Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        Spacer(Modifier.height(10.dp))
    }
    if (!weather.isEmpty()) run { com.wanderlust.app.weather.CityForecastSection(weather) }
    run {
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FeatureCard(androidx.compose.material.icons.Icons.Default.AutoAwesomeMosaic, "Visual itinerary", "Your days, beautifully laid out", Color(0xFFA48BFF), Modifier.weight(1f)) { nav.navigate(Routes.itinerary(t.id)) }
            FeatureCard(androidx.compose.material.icons.Icons.AutoMirrored.Filled.MenuBook, "Journal summary", "Your trip story & stats", Teal, Modifier.weight(1f)) { nav.navigate(Routes.summary(t.id)) }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FeatureCard(androidx.compose.material.icons.Icons.Default.Explore, "Quick facts", "Local time, money, plugs, emergency", Gold, Modifier.weight(1f)) { nav.navigate(Routes.facts(t.id)) }
            FeatureCard(androidx.compose.material.icons.Icons.Default.Insights, "Trip stats", "Distance, nights, spending — shareable", Color(0xFF5B9BFF), Modifier.weight(1f)) { nav.navigate(Routes.tripStats(t.id)) }
        }
        Spacer(Modifier.height(14.dp))
    }
    run {
        // travel documents that won't cover this trip
        val app = LocalApp.current
        val docs by app.repo.documents.collectAsState(initial = emptyList())
        val issues = remember(docs, t) { com.wanderlust.app.vault.DocumentAlerts.tripIssues(docs, listOf(t)) }
        if (issues.isNotEmpty()) {
            com.wanderlust.app.vault.TripCheckCard(issues, Modifier.padding(horizontal = 20.dp).clickable { nav.navigate(Routes.VAULT) }, title = "Travel documents")
            Spacer(Modifier.height(12.dp))
        }
    }
    run {
        val days = tripLengthDays(t.startDate, t.endDate)
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("${if (days > 0) days else "–"}", "Days", Modifier.weight(1f), Gold)
            StatTile("${f.transports.size + f.lodgings.size}", "Bookings", Modifier.weight(1f).clickable { onOpenTab(TripTab.BOOKINGS) }, Coral)
            StatTile("${f.places.size}", "Places", Modifier.weight(1f).clickable { onOpenTab(TripTab.PLAN) }, Teal)
            StatTile("${f.expenses.size}", "Expenses", Modifier.weight(1f).clickable { onOpenTab(TripTab.MONEY) }, Violet)
        }
    }
    run { Spacer(Modifier.height(8.dp)); PrepCard(f, weather) }
    val docs = f.attachments.filter { it.ownerType == OwnerType.TRIP }
    if (docs.isNotEmpty()) run { TripDocuments(docs) }
    if (t.description.isNotBlank()) run {
        Text(t.description, modifier = Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    run {
        val upcomingEvents = ItineraryBuilder.build(f).days.firstOrNull { d -> !d.date.isBefore(java.time.LocalDate.now()) && d.events.isNotEmpty() }
        if (upcomingEvents != null) {
            Text("Next up · ${upcomingEvents.date.format(dayFmt)}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp))
            upcomingEvents.events.take(4).forEach { e ->
                Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(e.time?.format(timeFmt) ?: "··:··", color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(52.dp))
                    Text("${e.emoji}  ${e.title}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    run {
        var calendar by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { calendar = true }, modifier = Modifier.padding(start = 20.dp, top = 12.dp)) { Icon(Icons.Default.CalendarMonth, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Add to calendar") }
        if (calendar) com.wanderlust.app.calendar.CalendarDialog(f) { calendar = false }
        Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onExport) { Icon(Icons.Default.PictureAsPdf, null); Spacer(Modifier.width(6.dp)); Text("Export PDF") }
            OutlinedButton(onClick = onArchive) { Icon(Icons.Default.Archive, null); Spacer(Modifier.width(6.dp)); Text(if (t.isArchived) "Unarchive" else "Archive") }
        }
    }
    }
}

@Composable
private fun FeatureCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    // calm tile: solid surface, one coloured icon, a hint of the colour in the corner
    val tint = if (com.wanderlust.app.ui.theme.LocalIsDark.current) color else color.darken(0.55f)
    Column(modifier.clip(RoundedCornerShape(22.dp))
        .background(MaterialTheme.colorScheme.surface)
        .background(Brush.radialGradient(listOf(color.copy(alpha = 0.16f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(0f, 0f), radius = 420f))
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
        .clickable(onClick = onClick).padding(16.dp)) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(title, fontWeight = FontWeight.Bold)
        Text(body, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 16.sp)
    }
}

@Composable
private fun bookings(f: TripFull, nav: NavHostController) {
    Column(Modifier.fillMaxWidth()) {
    // Bookings are their own section: added by uploading tickets/confirmations or by hand — never from the itinerary.
    AddBookingButton(f.trip.id, nav, palette(f.trip.themeIndex))
    val p = palette(f.trip.themeIndex)
    run {
        BookingSectionHeader(Icons.Default.Flight, "Flights & transport", f.transports.size)
        if (f.transports.isEmpty()) Text("No flights or transport yet — tap “Add a booking”.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
    }
    (f.transports).forEach { t -> androidx.compose.runtime.key("t${t.id}") {
        val app = LocalApp.current
        SwipeToDelete("t${t.id}", t.flightNumber.ifBlank { t.name.ifBlank { "booking" } }, { app.repo.deleteTransport(t) }, Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
            BoardingPass(t, p, f.attachments.filter { it.ownerType == OwnerType.TRANSPORT && it.ownerId == t.id }) { nav.navigate(Routes.transport(f.trip.id, t.id)) }
        }
    }}
    run {
        BookingSectionHeader(Icons.Default.Hotel, "Hotels & stays", f.lodgings.size)
        if (f.lodgings.isEmpty()) Text("No hotels or stays yet — tap “Add a booking”.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
    }
    (f.lodgings).forEach { l -> androidx.compose.runtime.key("l${l.id}") {
        val app = LocalApp.current
        SwipeToDelete("l${l.id}", l.name.ifBlank { "stay" }, { app.repo.deleteLodging(l) }, Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
            StayCard(l, f.attachments.filter { it.ownerType == OwnerType.LODGING && it.ownerId == l.id }) { nav.navigate(Routes.lodging(f.trip.id, l.id)) }
        }
    }}
    }
}

@Composable
private fun BookingSectionHeader(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (count > 0) Text("$count", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 3.dp))
    }
}

@Composable
private fun plan(f: TripFull, nav: NavHostController, weather: com.wanderlust.app.weather.TripWeather, arranging: Boolean = false, onArrange: (Boolean) -> Unit = {}) {
    val app = LocalApp.current
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
    val it = ItineraryBuilder.build(f)
    run {
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { nav.navigate(Routes.itinerary(f.trip.id)) }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.AutoAwesomeMosaic, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Visual view") }
            OutlinedButton(onClick = { nav.navigate(Routes.scan(f.trip.id, "itinerary")) }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.AutoAwesome, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Import (AI)") }
        }
        if (f.itinerary.isNotEmpty() || f.places.isNotEmpty()) Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (f.itinerary.isNotEmpty()) FilterChip(selected = arranging, onClick = { onArrange(!arranging) },
                label = { Text(if (arranging) "Done arranging" else "Rearrange") },
                leadingIcon = { Icon(if (arranging) Icons.Default.Check else Icons.Default.SwapVert, null, Modifier.size(18.dp)) },
                modifier = Modifier.padding(start = 8.dp))
            Spacer(Modifier.weight(1f))
            var clear by remember { mutableStateOf(false) }
            TextButton(onClick = { clear = true }) {
                Icon(Icons.Default.DeleteSweep, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                Text("Clear itinerary…", color = MaterialTheme.colorScheme.error)
            }
            if (clear) ClearItineraryDialog(f, onDismiss = { clear = false })
        }
        if (arranging) Text("Drag ⠿ to change the order within a day, or move an activity to another day.", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
    }
    if (it.days.isEmpty()) run { EmptyState("📅", "Set your trip dates", "Add dates to the trip and each day will appear here.") }
    (it.days).forEach { d -> androidx.compose.runtime.key(d.date.toString()) {
        GlassCard(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (d.index >= 1) "Day ${d.index}" else "Before trip", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.width(10.dp))
                    Text(d.date.format(dayFmt), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { nav.navigate(Routes.activity(f.trip.id, 0, d.date.toString())) }) { Text("+ Add") }
                }
                com.wanderlust.app.weather.SpotChips(weather.spotsOn(d.date), Modifier.padding(bottom = 6.dp))
                if (arranging) {
                    ReorderableDay(d, it.days,
                        onReorder = { ids -> app.appScope.launch { app.repo.reorderDay(f.trip.id, d.date, ids) } },
                        onMove = { id, to -> app.appScope.launch { f.itinerary.firstOrNull { i -> i.id == id }?.let { i -> app.repo.moveItinerary(i, to) } } })
                    return@Column
                }
                if (d.events.isEmpty()) Text("Free day — add an activity or ask the AI for ideas", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val legs = remember(d.events, f.places) { com.wanderlust.app.domain.Directions.legs(d.events, f.places) }
                d.events.forEachIndexed { idx, e ->
                    legs[idx]?.let { leg -> Text(leg.label(), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 50.dp)) }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                        when (e.kind) {
                            EventKind.ACTIVITY -> nav.navigate(Routes.activity(f.trip.id, e.refId))
                            EventKind.TRANSPORT -> nav.navigate(Routes.transport(f.trip.id, e.refId))
                            EventKind.CHECK_IN, EventKind.CHECK_OUT, EventKind.STAY -> nav.navigate(Routes.lodging(f.trip.id, e.refId))
                            EventKind.PLACE -> nav.navigate(Routes.place(f.trip.id, e.refId))
                        }
                    }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(e.time?.format(timeFmt) ?: "", color = MaterialTheme.colorScheme.secondary, modifier = Modifier.width(50.dp), fontSize = 13.sp)
                        Text("${e.emoji}  ${e.title}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        if (e.kind == EventKind.PLACE) weather.places[e.refId]?.let { com.wanderlust.app.weather.PlaceWeatherBadge(it) }
                        IconButton(onClick = { com.wanderlust.app.domain.Directions.navigate(context, e, f.places, f.trip.destination, walk = legs[idx]?.walk == true,
                            origin = com.wanderlust.app.domain.Directions.origin(d, idx, f.places, f.lodgings, f.trip.destination)) },
                            modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Directions, "Navigate to ${e.title}", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }}
    if (it.unscheduled.isNotEmpty()) run {
        Text("Unscheduled", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(20.dp, 12.dp))
        it.unscheduled.forEach { e -> Text("${e.emoji}  ${e.title}", modifier = Modifier.padding(horizontal = 28.dp, vertical = 3.dp)) }
    }
    }
}

@Composable
private fun places(f: TripFull, nav: NavHostController, onToggle: (com.wanderlust.app.data.Place) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
    if (f.places.isEmpty()) run { EmptyState("📍", "No places yet", "Save attractions, restaurants and hidden gems you want to see.") }
    (f.places).forEach { pl -> androidx.compose.runtime.key(pl.id) {
        val cat = PlaceCategory.of(pl.category)
        val app = LocalApp.current
        SwipeToDelete("p${pl.id}", pl.name, { app.repo.deletePlace(pl) }, Modifier.padding(horizontal = 20.dp, vertical = 5.dp)) {
        GlassCard(Modifier.fillMaxWidth(), onClick = { nav.navigate(Routes.place(f.trip.id, pl.id)) }) {
          Column {
            val photo = com.wanderlust.app.places.rememberPlacePhoto(pl, f.trip.destination)
            photo?.let { img ->
                Box(Modifier.fillMaxWidth().height(150.dp)) {
                    androidx.compose.foundation.Image(img.image, pl.name, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(
                        0.55f to androidx.compose.ui.graphics.Color.Transparent, 1f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f))))
                    Text("Photo: ${img.credit}", fontSize = 9.sp, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp))
                }
            }
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                com.wanderlust.app.ui.components.CategoryBadge(com.wanderlust.app.ui.components.CategoryIcons.place(cat), 46.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(pl.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(
                        pl.countryCode.takeIf { it.isNotBlank() }?.let { flagEmoji(it) },
                        pl.city.ifBlank { pl.address }.takeIf { it.isNotBlank() },
                        pl.visitAt?.format(dayFmt),
                        pl.rating?.let { "★".repeat(it.toInt()) },
                    ).joinToString(" · "), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Checkbox(checked = pl.visited, onCheckedChange = { onToggle(pl) })
            }
          }
        }
        }
    }}
    }
}

@Composable
private fun Checklist(f: TripFull) {
    val app = LocalApp.current
    var newItem by remember { mutableStateOf("") }
    var listName by remember { mutableStateOf("Packing") }
    val lists = (f.checklist.map { it.listName } + listOf("Packing", "To-do")).distinct()
    Column(Modifier.padding(horizontal = 20.dp)) {
        val done = f.checklist.count { it.isChecked }
        if (f.checklist.isNotEmpty()) {
            Text("$done of ${f.checklist.size} done", color = MaterialTheme.colorScheme.onSurfaceVariant)
            LinearProgressIndicator(progress = { done.toFloat() / f.checklist.size }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).height(8.dp).clip(RoundedCornerShape(4.dp)), color = Teal)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            lists.forEach { l -> androidx.compose.material3.FilterChip(selected = l == listName, onClick = { listName = l }, label = { Text(l) }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(newItem, { newItem = it }, label = { Text("Add to $listName") }, singleLine = true, modifier = Modifier.weight(1f))
            IconButton(onClick = {
                if (newItem.isNotBlank()) {
                    val name = newItem.trim(); newItem = ""
                    app.appScope.launch { app.repo.saveChecklist(ChecklistItem(tripId = f.trip.id, name = name, listName = listName)) }
                }
            }) { Icon(Icons.Default.Add, "Add") }
        }
        Spacer(Modifier.height(8.dp))
        val flying = com.wanderlust.app.domain.Baggage.flights(f.transports).isNotEmpty()
        if (flying) BaggageRulesCard(f, Modifier.padding(vertical = 6.dp))
        f.checklist.groupBy { it.listName }.forEach { (name, items) ->
            SmallLabel(name, Modifier.padding(top = 10.dp, bottom = 2.dp))
            items.forEach { c ->
                val checkedAlpha by animateFloatAsState(if (c.isChecked) 0.55f else 1f, tween(300), label = "check")
                val bounce = remember(c.id) { Animatable(1f) }
                LaunchedEffect(c.isChecked) { if (c.isChecked) { bounce.snapTo(0.85f); bounce.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 500f)) } }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.graphicsLayer { alpha = checkedAlpha }) {
                    Checkbox(checked = c.isChecked, onCheckedChange = { app.appScope.launch { app.repo.saveChecklist(c.copy(isChecked = it)) } },
                        modifier = Modifier.graphicsLayer { scaleX = bounce.value; scaleY = bounce.value })
                    Text(c.name, modifier = Modifier.weight(1f), color = if (c.isChecked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (c.isChecked) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                    if (flying && com.wanderlust.app.domain.Baggage.isPackingList(c.listName)) BagChip(c)
                    IconButton(onClick = { app.appScope.launch { app.repo.deleteChecklist(c) } }) { Icon(Icons.Default.Delete, "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}

@Composable
private fun journal(f: TripFull, nav: NavHostController) {
    Column(Modifier.fillMaxWidth()) {
    run {
        OutlinedButton(onClick = { nav.navigate(Routes.summary(f.trip.id)) }, modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
            Icon(Icons.Default.AutoStories, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Your trip story & summary")
        }
        Spacer(Modifier.height(8.dp))
    }
    if (f.journal.isEmpty()) run { EmptyState("✍️", "Start your travel journal", "Capture how each day felt — later we’ll turn it into a story.") }
    (f.journal.sortedByDescending { it.date }).forEach { e -> androidx.compose.runtime.key(e.id) {
        val app = LocalApp.current
        SwipeToDelete("j${e.id}", e.title, { app.repo.deleteJournal(e) }, Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        GlassCard(Modifier.fillMaxWidth(), onClick = { nav.navigate(Routes.journal(f.trip.id, e.id)) }) {
            Column {
                e.photoPath?.let { AsyncImage(File(it), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(160.dp)) }
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(e.mood, fontSize = 24.sp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(e.title, fontWeight = FontWeight.Bold)
                            Text(e.date.format(dayFmt), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (e.content.isNotBlank()) Text(e.content, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        }
    }}
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Memories(f: TripFull, onAdd: () -> Unit, onFind: () -> Unit, onOpenGooglePhotos: () -> Unit) {
    val app = LocalApp.current
    val context = LocalContext.current
    var toDelete by remember { mutableStateOf<Memory?>(null) }
    Column(Modifier.padding(horizontal = 20.dp)) {
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("📸  Bring in your memories", fontWeight = FontWeight.SemiBold)
                Text(
                    "Find photos taken on your trip dates — they’re filed under each day, and the place when the photo has a location. " +
                        "Or pick photos yourself (your Google Photos cloud library appears in the picker).",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                androidx.compose.material3.Button(onClick = onFind, modifier = Modifier.padding(top = 10.dp).fillMaxWidth()) {
                    Icon(Icons.Default.AutoAwesome, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Find trip photos")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    OutlinedButton(onClick = onAdd, modifier = Modifier.weight(1f)) { Text("Pick photos") }
                    OutlinedButton(onClick = onOpenGooglePhotos, modifier = Modifier.weight(1f)) { Text("Google Photos", maxLines = 1) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (f.memories.isEmpty()) EmptyState("🖼️", "No memories yet", "Photos you add appear here and on your home screen.")
        // grouped by trip day when we know when they were taken
        val start = f.trip.startDate
        val groups = f.memories.sortedWith(compareBy(nullsLast()) { it.takenAt }).groupBy { it.takenAt?.toLocalDate() }
        groups.forEach { (date, list) ->
            if (groups.size > 1 || date != null) {
                val title = when {
                    date == null -> "Other photos"
                    start != null && !date.isBefore(start) -> "Day ${java.time.temporal.ChronoUnit.DAYS.between(start, date) + 1} · ${date.format(dayFmt)}"
                    else -> date.format(dayFmt)
                }
                val placesHere = list.map { it.caption }.filter { it.isNotBlank() }.distinct()
                Text(title + if (placesHere.isNotEmpty()) "  ·  " + placesHere.take(3).joinToString(", ") else "",
                    fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(top = 10.dp, bottom = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            list.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                    row.forEach { m ->
                        AsyncImage(
                            File(m.filePath), m.caption, contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                                .combinedClickable(onClick = { app.files.open(context, m.filePath, "image/*") }, onLongClick = { toDelete = m }),
                        )
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    toDelete?.let { m ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Remove photo?") },
            text = { Text("It will be removed from Wanderlust (not from Google Photos).") },
            confirmButton = { TextButton(onClick = { app.appScope.launch { app.repo.deleteMemory(m) }; toDelete = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
        )
    }
}


@Composable
private fun TripDocuments(docs: List<com.wanderlust.app.data.Attachment>) {
    val app = LocalApp.current
    val context = LocalContext.current
    Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 18.dp)) {
        SmallLabel("Trip documents")
        docs.forEach { d ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .clickable { app.files.open(context, d.filePath, d.mimeType) }) {
                Text(if (d.mimeType.startsWith("image/")) "🖼️" else "📄", fontSize = 18.sp)
                Text("  ${d.name}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { app.appScope.launch { app.repo.deleteAttachment(d) } }) {
                    Icon(Icons.Default.Delete, "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}



/** Bookings: one "Add a booking" button that opens a menu (upload with AI / flight / hotel). */
@Composable
private fun AddBookingButton(tripId: Long, nav: NavHostController, p: com.wanderlust.app.ui.theme.TripPalette) {
    var open by remember { mutableStateOf(false) }
    val arrow by animateFloatAsState(if (open) 180f else 0f, label = "arrow")
    val on = MaterialTheme.colorScheme.onPrimary
    Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)))).clickable { open = true }.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(on.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Add, null, tint = on)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Add a booking", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = on)
                Text("Upload tickets with AI, or enter one by hand", fontSize = 12.sp, color = on.copy(alpha = 0.88f))
            }
            Icon(Icons.Default.ExpandMore, null, tint = on, modifier = Modifier.graphicsLayer { rotationZ = arrow })
        }
        BookingMenu(open, { open = false }, tripId, nav)
    }
}

@Composable
private fun BookingMenu(expanded: Boolean, onDismiss: () -> Unit, tripId: Long, nav: NavHostController) {
    DropdownMenu(
        expanded = expanded, onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 12.dp, modifier = Modifier.widthIn(min = 300.dp),
    ) {
        Text("ADD A BOOKING", letterSpacing = 2.sp, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 18.dp, top = 8.dp, bottom = 4.dp))
        BookingOption(Icons.Default.AutoAwesome, listOf(Violet, Coral), "Upload with AI", "E-tickets, boarding passes, hotel confirmations — PDFs or photos, several at once") {
            onDismiss(); nav.navigate(Routes.scan(tripId, "bookings"))
        }
        androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal = 18.dp, vertical = 2.dp), color = MaterialTheme.colorScheme.outlineVariant)
        BookingOption(Icons.Default.Flight, listOf(Teal, Color(0xFF0F4C81)), "Flight or transport", "Enter a flight, train, bus or ferry by hand") {
            onDismiss(); nav.navigate(Routes.transport(tripId))
        }
        BookingOption(Icons.Default.Hotel, listOf(Gold, Coral), "Hotel or stay", "Enter a hotel, apartment or other stay by hand") {
            onDismiss(); nav.navigate(Routes.lodging(tripId))
        }
    }
}

@Composable
private fun BookingOption(icon: androidx.compose.ui.graphics.vector.ImageVector, colors: List<Color>, title: String, subtitle: String, onClick: () -> Unit) {
    DropdownMenuItem(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        leadingIcon = {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(colors)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color.White)
            }
        },
        text = {
            Column(Modifier.padding(start = 4.dp, top = 4.dp, bottom = 4.dp).widthIn(max = 230.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}
