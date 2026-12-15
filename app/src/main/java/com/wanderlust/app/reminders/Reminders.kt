package com.wanderlust.app.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.wanderlust.app.MainActivity
import com.wanderlust.app.R
import com.wanderlust.app.WanderlustApp
import com.wanderlust.app.data.Lodging
import com.wanderlust.app.data.Transport
import com.wanderlust.app.data.TravelDocument
import com.wanderlust.app.vault.DocumentAlerts
import com.wanderlust.app.data.TransportType
import com.wanderlust.app.data.Trip
import com.wanderlust.app.domain.timeFmt
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId

/** A button on a reminder notification: open a web page (e.g. airline check-in) or the trip's bookings. */
data class ReminderAction(val label: String, val url: String? = null, val tab: String? = null)

data class Reminder(
    val key: String, val at: LocalDateTime, val title: String, val text: String, val tripId: Long,
    val actions: List<ReminderAction> = emptyList(),
)

/** Plans and schedules trip notifications with AlarmManager (no exact-alarm permission needed). */
class ReminderScheduler(private val context: Context) {
    private val prefs = context.getSharedPreferences("wanderlust_reminders", Context.MODE_PRIVATE)

    companion object {
        const val CHANNEL = "trip_reminders"
        const val EXTRA_TRIP = "open_trip"

        /** Pure function so it can be unit-tested. */
        const val EXTRA_TAB = "open_tab"

        /** Web search for the carrier's online check-in page. */
        fun checkInUrl(tr: Transport): String {
            val carrier = tr.name.ifBlank { tr.flightNumber.take(2) }
            return "https://www.google.com/search?q=" + java.net.URLEncoder.encode("$carrier online check-in ${tr.flightNumber}".trim(), "UTF-8")
        }

        fun plan(
            trips: List<Trip>, transports: List<Transport>, lodgings: List<Lodging>, now: LocalDateTime = LocalDateTime.now(),
            airportLeadHours: Int = 3, documents: List<TravelDocument> = emptyList(),
        ): List<Reminder> {
            val horizon = now.plusDays(60)
            val ticket = ReminderAction("Show ticket", tab = "BOOKINGS")
            val out = mutableListOf<Reminder>()
            val active = trips.filter { !it.isArchived }.associateBy { it.id }
            active.values.forEach { t ->
                val start = t.startDate ?: return@forEach
                val where = t.destination.ifBlank { t.name }
                listOf(7L to "One week to go ✈️", 3L to "3 days to go 🧳", 1L to "Tomorrow you’re off to $where! 🎉").forEach { (d, title) ->
                    out += Reminder("trip-${t.id}-$d", start.minusDays(d).atTime(9, 0), title,
                        if (d == 1L) "Double-check your packing list and tickets." else "$where is coming up on ${start.dayOfMonth} ${start.month.name.lowercase().replaceFirstChar { it.uppercase() }}.", t.id)
                }
            }
            transports.filter { it.tripId in active }.forEach { tr ->
                val dep = tr.departure ?: return@forEach
                val type = TransportType.of(tr.type)
                val label = listOf(type.label, tr.flightNumber).filter { it.isNotBlank() }.joinToString(" ")
                val to = tr.toCode.ifBlank { tr.toLocation }
                if (type == TransportType.PLANE) {
                    out += Reminder("tr-${tr.id}-checkin", dep.minusHours(24), "Check in for $label${if (to.isNotBlank()) " to $to" else ""}",
                        "Online check-in is usually open now. Departs ${dep.format(timeFmt)} tomorrow" + (tr.bookingRef.takeIf { it.isNotBlank() }?.let { " · Ref $it" } ?: ""), tr.tripId,
                        listOf(ReminderAction("Check in", url = checkInUrl(tr)), ticket))
                    val lead = airportLeadHours.coerceIn(1, 6).toLong()
                    out += Reminder("tr-${tr.id}-leave", dep.minusHours(lead), "Time to head to the airport ✈️",
                        "$label departs at ${dep.format(timeFmt)} — in $lead hours" + (tr.fromCode.takeIf { it.isNotBlank() }?.let { " from $it" } ?: "") +
                            (tr.gate.takeIf { it.isNotBlank() }?.let { " · Gate $it" } ?: "") + (tr.seat.takeIf { it.isNotBlank() }?.let { " · Seat $it" } ?: ""), tr.tripId,
                        listOf(ticket))
                } else {
                    out += Reminder("tr-${tr.id}-leave", dep.minusHours(1), "${type.emoji} $label leaves in 1 hour",
                        "Departs ${dep.format(timeFmt)} from ${tr.fromLocation.ifBlank { tr.fromCode }}", tr.tripId, listOf(ticket))
                }
            }
            lodgings.filter { it.tripId in active }.forEach { l ->
                l.checkIn?.let { ci -> out += Reminder("lo-${l.id}-in", ci.toLocalDate().atTime(9, 0).coerceAtMost(ci.minusHours(1)), "Check-in today 🏨",
                    "${l.name} from ${ci.format(timeFmt)}" + (l.reservationNumber.takeIf { it.isNotBlank() }?.let { " · Res. $it" } ?: ""), l.tripId) }
                l.checkOut?.let { co -> out += Reminder("lo-${l.id}-out", co.toLocalDate().atTime(7, 30).coerceAtMost(co.minusHours(1)), "Check-out today",
                    "Leave ${l.name} by ${co.format(timeFmt)}", l.tripId) }
            }
            val soon = out.filter { it.at.isAfter(now) && it.at.isBefore(horizon) }.toMutableList()
            soon += DocumentAlerts.reminders(documents, active.values.toList(), now)
            return soon.sortedBy { it.at }
        }
    }

    suspend fun reschedule() {
        val app = (context.applicationContext as WanderlustApp).container
        val am = context.getSystemService(AlarmManager::class.java)
        // cancel what we scheduled last time
        prefs.getStringSet("codes", emptySet())!!.forEach { code -> am.cancel(pending(code.toInt(), null)) }
        if (!app.settings.state.value.remindersEnabled) { prefs.edit().putStringSet("codes", emptySet()).apply(); return }
        val list = plan(app.repo.tripsOnce(), app.repo.transportsOnce(), app.repo.lodgingsOnce(),
            airportLeadHours = app.settings.state.value.airportLeadHours, documents = app.repo.documentsOnce())
        val codes = mutableSetOf<String>()
        list.forEach { r ->
            val code = r.key.hashCode()
            codes += code.toString()
            val millis = r.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending(code, r))
        }
        prefs.edit().putStringSet("codes", codes).apply()
    }

    private fun pending(code: Int, r: Reminder?): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            if (r != null) {
                putExtra("title", r.title); putExtra("text", r.text); putExtra("trip", r.tripId); putExtra("code", code)
                r.actions.take(2).forEachIndexed { n, a -> putExtra("a${n}_label", a.label); putExtra("a${n}_url", a.url); putExtra("a${n}_tab", a.tab) }
            }
        }
        return PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}

/** Shows a reminder notification. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        ensureChannel(context)
        val tripId = intent.getLongExtra("trip", 0)
        val open = PendingIntent.getActivity(
            context, tripId.toInt(),
            Intent(context, MainActivity::class.java).putExtra(ReminderScheduler.EXTRA_TRIP, tripId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val code = intent.getIntExtra("code", 0)
        val builder = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(intent.getStringExtra("title"))
            .setContentText(intent.getStringExtra("text"))
            .setStyle(NotificationCompat.BigTextStyle().bigText(intent.getStringExtra("text")))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        for (n in 0..1) {
            val label = intent.getStringExtra("a${n}_label") ?: continue
            val url = intent.getStringExtra("a${n}_url")
            val target = if (url != null) Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            else Intent(context, MainActivity::class.java).putExtra(ReminderScheduler.EXTRA_TRIP, tripId)
                .putExtra(ReminderScheduler.EXTRA_TAB, intent.getStringExtra("a${n}_tab")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = PendingIntent.getActivity(context, code * 4 + n + 1, target, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            builder.addAction(0, label, pi)
        }
        runCatching { NotificationManagerCompat.from(context).notify(code, builder.build()) }
    }

    companion object {
        fun ensureChannel(context: Context) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(ReminderScheduler.CHANNEL, "Trip reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Countdowns, flight check-in, hotel check-in/out and document expiry reminders"
                }
            )
        }
    }
}

/** Alarms are cleared on reboot and app update — schedule them again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = (context.applicationContext as WanderlustApp).container
        app.appScope.launch {
            try {
                app.reminders.reschedule()
                com.wanderlust.app.widget.CountdownWidget.refresh(context)
            } finally { pending.finish() }
        }
    }
}
