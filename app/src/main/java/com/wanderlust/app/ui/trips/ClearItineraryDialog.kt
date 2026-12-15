package com.wanderlust.app.ui.trips

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanderlust.app.LocalApp
import com.wanderlust.app.data.OwnerType
import com.wanderlust.app.data.TravelRepository
import com.wanderlust.app.data.TripFull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Choice list shared by the clear dialog and the AI import "replace" option. */
@Composable
fun ClearChoiceList(f: TripFull, choice: TravelRepository.ClearChoice, onChange: (TravelRepository.ClearChoice) -> Unit) {
    val docs = f.attachments.count { it.ownerType == OwnerType.TRIP }
    @Composable
    fun row(label: String, count: Int, checked: Boolean, set: (Boolean) -> TravelRepository.ClearChoice) {
        Row(Modifier.fillMaxWidth().clickable(enabled = count > 0) { onChange(set(!checked)) }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = checked && count > 0, enabled = count > 0, onCheckedChange = { onChange(set(it)) })
            Text("$label ($count)", color = if (count > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Column {
        row("Activities", f.itinerary.size, choice.activities) { choice.copy(activities = it) }
        row("Planned places", f.places.size, choice.places) { choice.copy(places = it) }
        row("Flights & transport", f.transports.size, choice.transports) { choice.copy(transports = it) }
        row("Hotel stays", f.lodgings.size, choice.lodgings) { choice.copy(lodgings = it) }
        row("Trip documents", docs, choice.documents) { choice.copy(documents = it) }
    }
}

/** "Clear itinerary": delete the chosen parts of the plan so it can be re-imported. */
@Composable
fun ClearItineraryDialog(f: TripFull, onDismiss: () -> Unit, onCleared: () -> Unit = {}) {
    val app = LocalApp.current
    val context = LocalContext.current
    var choice by remember { mutableStateOf(TravelRepository.ClearChoice()) }
    var sure by remember { mutableStateOf(false) }
    val docs = f.attachments.count { it.ownerType == OwnerType.TRIP }
    val n = (if (choice.activities) f.itinerary.size else 0) + (if (choice.places) f.places.size else 0) +
        (if (choice.transports) f.transports.size else 0) + (if (choice.lodgings) f.lodgings.size else 0) + (if (choice.documents) docs else 0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (sure) "Delete $n item${if (n == 1) "" else "s"}?" else "Clear itinerary") },
        text = {
            Column {
                if (!sure) {
                    Text("Choose what to delete from “${f.trip.name}”. Expenses, journal, checklist and photos are kept.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ClearChoiceList(f, choice) { choice = it }
                    if (choice.transports || choice.lodgings) Text("Uploaded tickets attached to deleted bookings are deleted too.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp))
                } else {
                    Text("This can’t be undone. Tip: Settings → Backup & restore → Back up now keeps a copy first.", fontSize = 13.sp)
                    Text("Afterwards you can import a new itinerary with AI.", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = n > 0, onClick = {
                if (!sure) { sure = true; return@TextButton }
                app.appScope.launch {
                    app.repo.clearPlan(f.trip.id, choice)
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Deleted $n item${if (n == 1) "" else "s"}", Toast.LENGTH_SHORT).show()
                        onCleared()
                    }
                }
                onDismiss()
            }) { Text(if (sure) "Delete" else "Continue", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
