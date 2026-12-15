package com.wanderlust.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.wanderlust.app.MainActivity
import com.wanderlust.app.WanderlustApp
import com.wanderlust.app.data.TravelRepository
import com.wanderlust.app.data.TripFull
import com.wanderlust.app.data.TripStatus
import com.wanderlust.app.domain.ItineraryBuilder
import com.wanderlust.app.domain.TimelineEvent
import com.wanderlust.app.domain.timeFmt
import com.wanderlust.app.reminders.ReminderScheduler
import com.wanderlust.app.ui.theme.palette
import com.wanderlust.app.weather.DayWeather
import com.wanderlust.app.weather.Weather
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.LocalTime

/** What the "today" widget shows. Pure, so it can be unit-tested. */
data class TodaySnapshot(
    val tripId: Long,
    val title: String,
    val dayLabel: String,
    val next: TimelineEvent?,
    val later: List<TimelineEvent>,
    val doneForToday: Boolean,
)

object TodayPlan {
    /** The ongoing trip (else the next one starting within 2 days) and what's next on it today. */
    fun snapshot(full: TripFull?, now: java.time.LocalDateTime = java.time.LocalDateTime.now()): TodaySnapshot? {
        full ?: return null
        val t = full.trip
        val start = t.startDate ?: return null
        val today = now.toLocalDate()
        val day = ItineraryBuilder.build(full).days.firstOrNull { it.date == today }
        val events = day?.events.orEmpty()
        val time = now.toLocalTime()
        // the next thing still to come; untimed items count as "anytime today"
        val upcoming = events.filter { it.time == null || !it.time.isBefore(time.minusMinutes(30)) }
        val label = when {
            today.isBefore(start) -> "Starts ${if (start == today.plusDays(1)) "tomorrow" else "in ${java.time.temporal.ChronoUnit.DAYS.between(today, start)} days"}"
            else -> "Day ${java.time.temporal.ChronoUnit.DAYS.between(start, today) + 1}"
        }
        return TodaySnapshot(t.id, t.destination.ifBlank { t.name }, label, upcoming.firstOrNull(), upcoming.drop(1).take(2),
            doneForToday = events.isNotEmpty() && upcoming.isEmpty())
    }

    suspend fun pickTrip(repo: TravelRepository, today: LocalDate = LocalDate.now()): TripFull? {
        val trips = repo.tripsOnce().filter { !it.isArchived && it.startDate != null }
        val trip = trips.filter { TravelRepository.tripStatus(it, today) == TripStatus.ONGOING }.minByOrNull { it.startDate!! }
            ?: trips.filter { TravelRepository.tripStatus(it, today) == TripStatus.UPCOMING && !it.startDate!!.isAfter(today.plusDays(2)) }.minByOrNull { it.startDate!! }
            ?: return null
        return repo.tripFullOnce(trip.id)
    }
}

/** Home-screen widget for travel days: the next activity, what follows, and today's weather. */
class TodayWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = (context.applicationContext as WanderlustApp).container.repo
        val full = runCatching { TodayPlan.pickTrip(repo) }.getOrNull()
        val snap = TodayPlan.snapshot(full)
        val weather: DayWeather? = full?.let { f ->
            withTimeoutOrNull(8000) { runCatching { Weather.forTrip(context, f).spotsOn(LocalDate.now()).firstOrNull()?.weather }.getOrNull() }
        }
        val open = Intent(context, MainActivity::class.java).apply {
            snap?.let { putExtra(ReminderScheduler.EXTRA_TRIP, it.tripId); putExtra(ReminderScheduler.EXTRA_TAB, "PLAN") }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        provideContent {
            val colors = full?.let { palette(it.trip.themeIndex).colors } ?: listOf(Color(0xFF7B61FF), Color(0xFF00C2A8))
            val white = ColorProvider(Color.White)
            val soft = ColorProvider(Color.White.copy(alpha = 0.8f))
            Column(
                GlanceModifier.fillMaxSize().background(colors.first()).cornerRadius(24.dp).padding(14.dp).clickable(actionStartActivity(open)),
                verticalAlignment = Alignment.Vertical.Top,
            ) {
                if (snap == null) {
                    Text("Wanderlust · Today", style = TextStyle(color = soft, fontSize = 12.sp))
                    Spacer(GlanceModifier.height(6.dp))
                    Text("No trip today", style = TextStyle(color = white, fontSize = 18.sp, fontWeight = FontWeight.Bold))
                    Text("Your plan for each travel day shows up here.", style = TextStyle(color = soft, fontSize = 12.sp))
                    return@Column
                }
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                    Column(GlanceModifier.defaultWeight()) {
                        Text("${snap.dayLabel} · ${snap.title}", maxLines = 1, style = TextStyle(color = soft, fontSize = 12.sp, fontWeight = FontWeight.Medium))
                    }
                    if (weather != null) Text("${weather.emoji} ${weather.temps()}", style = TextStyle(color = white, fontSize = 13.sp, fontWeight = FontWeight.Bold))
                }
                Spacer(GlanceModifier.height(6.dp))
                val next = snap.next
                when {
                    next != null -> {
                        Text(if (next.time != null) "Next · ${next.time.format(timeFmt)}" else "Today", style = TextStyle(color = soft, fontSize = 11.sp))
                        Text("${next.emoji} ${next.title}", maxLines = 2, style = TextStyle(color = white, fontSize = 18.sp, fontWeight = FontWeight.Bold))
                        snap.later.forEach { e ->
                            Spacer(GlanceModifier.height(3.dp))
                            Row {
                                Text(e.time?.format(timeFmt) ?: "··:··", style = TextStyle(color = soft, fontSize = 12.sp))
                                Spacer(GlanceModifier.width(8.dp))
                                Text("${e.emoji} ${e.title}", maxLines = 1, style = TextStyle(color = white, fontSize = 12.sp))
                            }
                        }
                    }
                    snap.doneForToday -> Text("That’s everything for today 🌙", style = TextStyle(color = white, fontSize = 16.sp, fontWeight = FontWeight.Bold))
                    else -> {
                        Text("Free day ☀️", style = TextStyle(color = white, fontSize = 18.sp, fontWeight = FontWeight.Bold))
                        Text("Nothing planned — tap to add something.", style = TextStyle(color = soft, fontSize = 12.sp))
                    }
                }
            }
        }
    }

    companion object {
        suspend fun refresh(context: Context) { runCatching { TodayWidget().updateAll(context) } }
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}
