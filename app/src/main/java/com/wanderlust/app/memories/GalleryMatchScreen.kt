package com.wanderlust.app.memories

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.wanderlust.app.LocalApp
import com.wanderlust.app.data.Memory
import com.wanderlust.app.domain.dayFmt
import com.wanderlust.app.ui.theme.Display
import com.wanderlust.app.ui.theme.palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.temporal.ChronoUnit

private fun photoPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED, Manifest.permission.ACCESS_MEDIA_LOCATION)
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.ACCESS_MEDIA_LOCATION)
    Build.VERSION.SDK_INT >= 29 -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.ACCESS_MEDIA_LOCATION)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private fun granted(context: android.content.Context, p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

private fun canReadPhotos(context: android.content.Context) = when {
    Build.VERSION.SDK_INT >= 34 -> granted(context, Manifest.permission.READ_MEDIA_IMAGES) || granted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT >= 33 -> granted(context, Manifest.permission.READ_MEDIA_IMAGES)
    else -> granted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
}

/**
 * "Find my trip photos": looks through the phone's gallery for photos taken on the trip's dates, files each
 * under its trip day and — when the photo has a location — the planned place it was taken at.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryMatchScreen(nav: NavHostController, tripId: Long) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val full by remember(tripId) { app.repo.tripFull(tripId) }.collectAsState(initial = null)
    val f = full ?: return
    val start = f.trip.startDate
    val end = f.trip.endDate ?: start
    val p = palette(f.trip.themeIndex)

    var allowed by remember { mutableStateOf(canReadPhotos(context)) }
    var photos by remember { mutableStateOf<List<GalleryPhoto>?>(null) }
    var already by remember { mutableStateOf(emptySet<String>()) }
    val selected = remember { mutableStateListOf<Long>() }
    var importing by remember { mutableStateOf(false) }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { allowed = canReadPhotos(context) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(100)) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        app.appScope.launch {
            var n = 0
            uris.forEach { uri ->
                val (taken, lat, lon) = withContext(Dispatchers.IO) { PhotoMatcher.readExif(context, uri) }
                val place = PhotoMatcher.nearestPlace(lat, lon, f.places)
                app.files.import(uri, "memories")?.let {
                    app.repo.addMemory(Memory(tripId = tripId, filePath = it.path, caption = place?.name ?: "", takenAt = taken, latitude = lat, longitude = lon)); n++
                }
            }
            withContext(Dispatchers.Main) { Toast.makeText(context, "Added $n photo${if (n == 1) "" else "s"}", Toast.LENGTH_SHORT).show(); nav.popBackStack() }
        }
    }

    LaunchedEffect(allowed, start, end) {
        if (!allowed || start == null || end == null) return@LaunchedEffect
        already = app.repo.memorySources(tripId)
        val withLoc = Build.VERSION.SDK_INT < 29 || granted(context, Manifest.permission.ACCESS_MEDIA_LOCATION)
        val found = runCatching { GalleryScanner.scan(context, start, end, withLoc) }.getOrDefault(emptyList())
        photos = PhotoMatcher.byTripDay(found, start, end).values.flatten()
        selected.clear(); selected.addAll(photos!!.filter { "ms:${it.id}" !in already }.map { it.id })
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Find trip photos") },
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (allowed && !photos.isNullOrEmpty()) Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = {
                        importing = true
                        val chosen = photos!!.filter { it.id in selected && "ms:${it.id}" !in already }
                        app.appScope.launch {
                            chosen.forEach { ph ->
                                val place = PhotoMatcher.nearestPlace(ph.lat, ph.lon, f.places)
                                app.files.import(ph.uri, "memories")?.let {
                                    app.repo.addMemory(Memory(tripId = tripId, filePath = it.path, caption = place?.name ?: "", takenAt = ph.takenAt,
                                        latitude = ph.lat, longitude = ph.lon, sourceId = "ms:${ph.id}"))
                                }
                            }
                            withContext(Dispatchers.Main) {
                                Toast.makeText(context, "Added ${chosen.size} photo${if (chosen.size == 1) "" else "s"} to your memories", Toast.LENGTH_SHORT).show()
                                nav.popBackStack()
                            }
                        }
                    },
                    enabled = !importing && selected.any { id -> "ms:$id" !in already },
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                ) {
                    if (importing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    else Text("Add ${selected.count { "ms:$it" !in already }} photos to memories")
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when {
                start == null -> Message("📅", "Set the trip dates first", "Photos are matched to your trip by the day they were taken.")
                !allowed -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🖼️", fontSize = 56.sp)
                    Text("Find your trip photos automatically", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.padding(top = 12.dp))
                    Text("Wanderlust can look through your phone’s photos for ones taken between ${start.format(dayFmt)} and ${end!!.format(dayFmt)}, " +
                        "and file them under the right day — and the place, if the photo has a location. Photos never leave your phone.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
                    Button(onClick = { ask.launch(photoPermissions()) }) { Icon(Icons.Default.PhotoLibrary, null); Spacer(Modifier.width(8.dp)); Text("Allow photo access") }
                    TextButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Or pick photos yourself") }
                    Text("Google Photos users: photos backed up only to the cloud aren’t on the phone — use “pick photos yourself”, which includes your cloud library.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                photos == null -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(); Text("Looking through your photos…", modifier = Modifier.padding(top = 12.dp))
                }
                photos!!.isEmpty() -> Message("🔍", "No photos from those dates", "Nothing in your gallery was taken between ${start.format(dayFmt)} and ${end!!.format(dayFmt)}. " +
                    "You can still pick photos yourself.") { TextButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Pick photos") } }
                else -> {
                    val days = photos!!.groupBy { it.takenAt.toLocalDate() }
                    LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        days.forEach { (date, list) ->
                            item(key = "h$date", span = { GridItemSpan(maxLineSpan) }) {
                                val dayNo = ChronoUnit.DAYS.between(start, date) + 1
                                val placesHere = list.mapNotNull { PhotoMatcher.nearestPlace(it.lat, it.lon, f.places)?.name }.distinct()
                                val allOn = list.all { it.id in selected || "ms:${it.id}" in already }
                                Row(Modifier.padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Day $dayNo · ${date.format(dayFmt)}", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = p.accent)
                                        Text("${list.size} photos" + if (placesHere.isNotEmpty()) " · " + placesHere.take(3).joinToString(", ") else "",
                                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    TextButton(onClick = {
                                        if (allOn) selected.removeAll(list.map { it.id }.toSet())
                                        else selected.addAll(list.filter { it.id !in selected && "ms:${it.id}" !in already }.map { it.id })
                                    }) { Text(if (allOn) "None" else "All") }
                                }
                            }
                            items(list, key = { it.id }) { ph ->
                                val done = "ms:${ph.id}" in already
                                val on = ph.id in selected || done
                                Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(10.dp)).clickable(enabled = !done) {
                                    if (ph.id in selected) selected.remove(ph.id) else selected.add(ph.id)
                                }) {
                                    AsyncImage(ph.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    if (!on) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
                                    Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(CircleShape)
                                        .background(if (on) p.accent else Color.Black.copy(alpha = 0.3f)).border(2.dp, Color.White, CircleShape),
                                        contentAlignment = Alignment.Center) {
                                        if (on) Icon(Icons.Default.Check, if (done) "Already added" else "Selected", tint = Color.White, modifier = Modifier.size(14.dp))
                                    }
                                    if (done) Text("Added", fontSize = 10.sp, color = Color.White, modifier = Modifier.align(Alignment.BottomStart)
                                        .background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(emoji: String, title: String, body: String, action: @Composable (() -> Unit)? = null) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(emoji, fontSize = 48.sp)
        Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 8.dp))
        Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        action?.invoke()
    }
}
