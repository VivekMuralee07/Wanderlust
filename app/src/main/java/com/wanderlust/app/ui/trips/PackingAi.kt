package com.wanderlust.app.ui.trips

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanderlust.app.LocalApp
import com.wanderlust.app.ai.AiException
import com.wanderlust.app.ai.PackingSuggestion
import com.wanderlust.app.data.ChecklistItem
import com.wanderlust.app.data.TripFull
import com.wanderlust.app.domain.dayFmt
import com.wanderlust.app.weather.TripWeather
import kotlinx.coroutines.launch

/** Weather in a few lines for the AI: "Mon, 14 Dec · Taipei 22°/16° Rain". */
fun weatherSummary(w: TripWeather): String = w.days.toSortedMap().entries.joinToString("\n") { (d, dw) ->
    "${d.format(dayFmt)} · ${w.spotsOn(d).joinToString { s -> "${s.label} ${s.weather.temps()} ${s.weather.label}" }.ifBlank { "${dw.place} ${dw.temps()} ${dw.label}" }}" +
        if (dw.typical) " (typical for the date)" else ""
}

/** "Suggest with AI": builds a packing list for this trip, lets the traveler pick, and adds the picks to the checklist. */
@Composable
fun AiPackingButton(f: TripFull, weather: TripWeather, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by app.settings.state.collectAsState()
    var loading by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<List<PackingSuggestion>?>(null) }

    FilledTonalButton(
        onClick = {
            if (!settings.aiEnabled) { Toast.makeText(context, "Add your Claude API key in Settings to use AI", Toast.LENGTH_LONG).show(); return@FilledTonalButton }
            loading = true
            scope.launch {
                try { suggestions = app.ai.packingList(f, weatherSummary(weather)) }
                catch (e: AiException) { Toast.makeText(context, e.message, Toast.LENGTH_LONG).show() }
                finally { loading = false }
            }
        },
        enabled = !loading, modifier = modifier,
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Icon(Icons.Default.AutoAwesome, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(if (loading) "Packing your bag…" else "Suggest a packing list with AI")
    }

    suggestions?.let { list ->
        val picked = remember(list) { mutableStateListOf<Int>().apply { addAll(list.indices) } }
        AlertDialog(
            onDismissRequest = { suggestions = null },
            title = { Text("Packing ideas for ${f.trip.destination.ifBlank { f.trip.name }}") },
            text = {
                if (list.isEmpty()) Text("Nothing new to add — your list already covers it.")
                else LazyColumn(Modifier.heightIn(max = 460.dp)) {
                    list.groupBy { it.list }.forEach { (group, items) ->
                        item(key = "h$group") { Text(group.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)) }
                        items(items, key = { "i" + list.indexOf(it) }) { s ->
                            val i = list.indexOf(s)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = i in picked, onCheckedChange = { if (it) picked += i else picked -= i })
                                Column {
                                    Text(s.name, fontSize = 14.sp)
                                    if (s.why.isNotBlank()) Text(s.why, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = picked.isNotEmpty(), onClick = {
                    val chosen = picked.sorted().map { list[it] }
                    suggestions = null
                    app.appScope.launch {
                        chosen.forEach { s -> app.repo.saveChecklist(ChecklistItem(tripId = f.trip.id, listName = s.list, name = s.name)) }
                    }
                    Toast.makeText(context, "Added ${chosen.size} item${if (chosen.size == 1) "" else "s"} to your list", Toast.LENGTH_SHORT).show()
                }) { Text("Add ${picked.size}") }
            },
            dismissButton = { TextButton(onClick = { suggestions = null }) { Text("Cancel") } },
        )
    }
}
