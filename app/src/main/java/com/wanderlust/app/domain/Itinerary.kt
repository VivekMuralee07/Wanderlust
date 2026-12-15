package com.wanderlust.app.domain

import com.wanderlust.app.data.LodgingType
import com.wanderlust.app.data.PlaceCategory
import com.wanderlust.app.data.TransportType
import com.wanderlust.app.data.TripFull
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

enum class EventKind { TRANSPORT, CHECK_IN, CHECK_OUT, STAY, PLACE, ACTIVITY }

data class TimelineEvent(
    val kind: EventKind,
    val time: LocalTime?,
    val endTime: LocalTime? = null,
    val emoji: String,
    val title: String,
    val subtitle: String = "",
    val detail: String = "",
    val refId: Long = 0,
    val optional: Boolean = false,
    /** Hand-made position within the day (activities only); 0 = by time. */
    val order: Int = 0,
    /** Map position, when known (places). */
    val lat: Double? = null,
    val lon: Double? = null,
)

data class ItineraryDay(
    val index: Int,               // 1-based day number
    val date: LocalDate,
    val events: List<TimelineEvent>,
    val sleepingAt: String? = null,
)

data class VisualItinerary(
    val days: List<ItineraryDay>,
    val unscheduled: List<TimelineEvent>,
)

val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
val dayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM")
val longDayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")
val shortDateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")
val dateTimeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm")

fun dateRange(start: LocalDate?, end: LocalDate?): String = when {
    start == null -> "Dates not set"
    end == null || end == start -> start.format(shortDateFmt)
    start.year == end.year && start.month == end.month -> "${start.dayOfMonth}–${end.format(shortDateFmt)}"
    start.year == end.year -> "${start.format(DateTimeFormatter.ofPattern("d MMM"))} – ${end.format(shortDateFmt)}"
    else -> "${start.format(shortDateFmt)} – ${end.format(shortDateFmt)}"
}

fun tripLengthDays(start: LocalDate?, end: LocalDate?): Int =
    if (start == null) 0 else (ChronoUnit.DAYS.between(start, end ?: start) + 1).toInt()

/**
 * Builds the day-by-day itinerary from what was planned for it — activities and places, uploaded from an
 * itinerary file or added by hand. Bookings (flights, transport, hotels) live in their own section and are
 * deliberately NOT mixed in here. This is the data behind the itinerary tab, the visual itinerary and the PDF.
 */
object ItineraryBuilder {

    fun build(full: TripFull): VisualItinerary {
        val byDate = mutableMapOf<LocalDate, MutableList<TimelineEvent>>()
        val unscheduled = mutableListOf<TimelineEvent>()
        fun add(date: LocalDate?, e: TimelineEvent) {
            if (date == null) unscheduled += e else byDate.getOrPut(date) { mutableListOf() } += e
        }

        full.places.forEach { p ->
            val cat = PlaceCategory.of(p.category)
            add(p.visitAt?.toLocalDate(), TimelineEvent(EventKind.PLACE, p.visitAt?.toLocalTime()?.takeIf { it != LocalTime.MIDNIGHT },
                null, cat.emoji, p.name, listOf(cat.label, p.city.ifBlank { p.address }).filter { it.isNotBlank() }.joinToString(" · "),
                p.notes, p.id, lat = p.latitude, lon = p.longitude))
        }

        full.itinerary.forEach { i ->
            add(i.date, TimelineEvent(EventKind.ACTIVITY, i.time, i.endTime, i.emoji, i.title, "", i.notes, i.id, i.isOptional, i.sortOrder))
        }

        val trip = full.trip
        val allDates = byDate.keys.toMutableSet()
        val start = trip.startDate
        if (start != null) {
            var d: LocalDate = start
            val end = trip.endDate ?: start
            while (!d.isAfter(end)) { allDates += d; d = d.plusDays(1) }
        }
        val sorted = allDates.sorted()
        val first = trip.startDate ?: sorted.firstOrNull()
        val days = sorted.map { date ->
            val events = orderDay(byDate[date].orEmpty())
            ItineraryDay(
                index = if (first != null) ChronoUnit.DAYS.between(first, date).toInt() + 1 else 0,
                date = date, events = events,
            )
        }
        return VisualItinerary(days, unscheduled)
    }

    /**
     * Orders one day's events by time — unless the traveler reordered that day's activities by hand: then the
     * activities keep that order and places are slotted in by their visit time.
     */
    internal fun orderDay(events: List<TimelineEvent>): List<TimelineEvent> {
        val byTime = events.sortedWith(compareBy(nullsLast()) { it.time })
        val acts = events.filter { it.kind == EventKind.ACTIVITY }
        if (acts.none { it.order > 0 }) return byTime
        val ordered = acts.sortedWith(compareBy<TimelineEvent> { if (it.order > 0) it.order else Int.MAX_VALUE }.thenBy(nullsLast()) { it.time }).toMutableList()
        byTime.filter { it.kind != EventKind.ACTIVITY }.forEach { pl ->
            val at = if (pl.time == null) ordered.size else ordered.indexOfFirst { it.time != null && it.time > pl.time }.let { if (it < 0) ordered.size else it }
            ordered.add(at, pl)
        }
        return ordered
    }

    /**
     * Plain-text version: the itinerary, plus (when [includeBookings]) the bookings as a separate section.
     * Used as context for the AI assistant and for sharing.
     */
    fun asText(full: TripFull, includeBookings: Boolean = true): String = buildString {
        val t = full.trip
        appendLine("Trip: ${t.name} (id ${t.id})")
        if (t.destination.isNotBlank()) appendLine("Destination: ${t.destination}")
        appendLine("Dates: ${dateRange(t.startDate, t.endDate)}")
        if (t.description.isNotBlank()) appendLine("About: ${t.description}")
        val it = build(full)
        it.days.forEach { d ->
            appendLine((if (d.index >= 1) "Day ${d.index}" else "Before the trip") + " – ${d.date.format(longDayFmt)}")
            if (d.events.isEmpty()) appendLine("  (free day)")
            d.events.forEach { e ->
                append("  ${e.time?.format(timeFmt) ?: "—"} ${e.emoji} ${e.title}")
                if (e.subtitle.isNotBlank()) append(" — ${e.subtitle}")
                if (e.detail.isNotBlank()) append(" [${e.detail}]")
                appendLine()
            }
        }
        if (it.unscheduled.isNotEmpty()) {
            appendLine("Not yet scheduled:")
            it.unscheduled.forEach { e -> appendLine("  ${e.emoji} ${e.title} ${e.subtitle}") }
        }
        if (includeBookings && (full.transports.isNotEmpty() || full.lodgings.isNotEmpty())) {
            appendLine()
            appendLine("Bookings:")
            full.transports.sortedBy { it.departure }.forEach { tr ->
                val type = TransportType.of(tr.type)
                appendLine("  ${type.emoji} ${listOf(type.label, tr.flightNumber, tr.name).filter { it.isNotBlank() }.joinToString(" ")}: " +
                    "${tr.fromCode.ifBlank { tr.fromLocation }} → ${tr.toCode.ifBlank { tr.toLocation }}, departs ${tr.departure?.format(dateTimeFmt) ?: "?"}" +
                    (tr.arrival?.let { ", arrives ${it.format(dateTimeFmt)}" } ?: "") + (tr.bookingRef.takeIf { it.isNotBlank() }?.let { " (ref $it)" } ?: ""))
            }
            full.lodgings.sortedBy { it.checkIn }.forEach { l ->
                appendLine("  ${LodgingType.of(l.type).emoji} ${l.name}${l.address.takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""}: " +
                    "check-in ${l.checkIn?.format(dateTimeFmt) ?: "?"}, check-out ${l.checkOut?.format(dateTimeFmt) ?: "?"}" +
                    (l.reservationNumber.takeIf { it.isNotBlank() }?.let { " (res. $it)" } ?: ""))
            }
        }
        val packing = full.checklist
        if (packing.isNotEmpty()) {
            appendLine("Checklist: " + packing.joinToString { (if (it.isChecked) "[x] " else "[ ] ") + it.name })
        }
    }
}
