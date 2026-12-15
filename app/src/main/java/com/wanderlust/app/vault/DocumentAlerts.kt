package com.wanderlust.app.vault

import com.wanderlust.app.data.DocumentType
import com.wanderlust.app.data.TravelDocument
import com.wanderlust.app.data.Trip
import com.wanderlust.app.domain.shortDateFmt
import com.wanderlust.app.reminders.Reminder
import com.wanderlust.app.reminders.ReminderAction
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Expiry checks for the document vault: per document, and against upcoming trips. Pure logic, unit-tested. */
object DocumentAlerts {
    enum class Level { OK, WARN, BAD }

    data class Issue(val doc: TravelDocument, val level: Level, val message: String, val tripId: Long? = null, val where: String = "")

    /** For display: one line per document when the same 6-month passport warning applies to several trips. */
    fun grouped(issues: List<Issue>): List<Pair<Level, String>> {
        val (sixMonth, rest) = issues.partition { it.level == Level.WARN && DocumentType.of(it.doc.type) == DocumentType.PASSPORT }
        val merged = sixMonth.groupBy { it.doc.id }.map { (_, list) ->
            if (list.size == 1) list[0].level to list[0].message
            else {
                val places = list.map { it.where }
                val names = places.dropLast(1).joinToString(", ") + " and " + places.last()
                Level.WARN to "${label(list[0].doc)} expires ${list[0].doc.expires!!.format(shortDateFmt)}, less than 6 months after your trips to $names. " +
                    "Many countries require 6 months’ validity — check the entry rules."
            }
        }
        return rest.sortedByDescending { it.level.ordinal }.map { it.level to it.message } + merged
    }

    /** Documents whose dates matter on a trip. Visas only count for trips to the country they're for. */
    private val tripRelevant = setOf(DocumentType.PASSPORT, DocumentType.VISA, DocumentType.INSURANCE, DocumentType.ID_CARD, DocumentType.DRIVING_LICENSE)

    fun label(d: TravelDocument) = d.title.ifBlank { DocumentType.of(d.type).label }

    /** The document's own status, ignoring trips. */
    fun status(d: TravelDocument, today: LocalDate = LocalDate.now()): Pair<Level, String> {
        val exp = d.expires ?: return Level.OK to "No expiry date"
        val days = ChronoUnit.DAYS.between(today, exp)
        return when {
            days < 0 -> Level.BAD to "Expired on ${exp.format(shortDateFmt)}"
            days == 0L -> Level.BAD to "Expires today"
            days <= 90 -> Level.WARN to "Expires in $days day${if (days == 1L) "" else "s"}"
            else -> Level.OK to "Valid until ${exp.format(shortDateFmt)}"
        }
    }

    private fun countryName(code: String) = if (code.length == 2) Locale("", code.uppercase()).getDisplayCountry(Locale.ENGLISH) else code

    private fun visaFor(d: TravelDocument, trip: Trip): Boolean {
        if (d.country.isBlank()) return true
        val where = (trip.destination + " " + trip.name).lowercase()
        return where.contains(d.country.lowercase()) || where.contains(countryName(d.country).lowercase())
    }

    /** Problems with [docs] for each upcoming or ongoing trip in [trips]. */
    fun tripIssues(docs: List<TravelDocument>, trips: List<Trip>, today: LocalDate = LocalDate.now()): List<Issue> {
        val out = mutableListOf<Issue>()
        trips.filter { !it.isArchived && it.startDate != null && !(it.endDate ?: it.startDate).isBefore(today) }.forEach { t ->
            val start = t.startDate!!
            val end = t.endDate ?: start
            val where = t.destination.ifBlank { t.name }
            docs.forEach { d ->
                val type = DocumentType.of(d.type)
                val exp = d.expires ?: return@forEach
                if (type !in tripRelevant) return@forEach
                if (type == DocumentType.VISA && !visaFor(d, t)) return@forEach
                val name = label(d)
                when {
                    exp.isBefore(start) -> out += Issue(d, Level.BAD, "$name expires ${exp.format(shortDateFmt)} — before your trip to $where", t.id, where)
                    exp.isBefore(end) -> out += Issue(d, Level.BAD, "$name expires ${exp.format(shortDateFmt)} — during your trip to $where", t.id, where)
                    type == DocumentType.PASSPORT && exp.isBefore(end.plusMonths(6)) ->
                        out += Issue(d, Level.WARN, "$name expires ${exp.format(shortDateFmt)}, less than 6 months after your trip to $where. Many countries require 6 months’ validity — check the entry rules.", t.id, where)
                }
            }
        }
        return out
    }

    /** Notifications: before each expiry, and ahead of trips a document won't cover. */
    fun reminders(docs: List<TravelDocument>, trips: List<Trip>, now: LocalDateTime): List<Reminder> {
        val out = mutableListOf<Reminder>()
        val open = ReminderAction("Open vault", tab = "VAULT")
        docs.forEach { d ->
            val exp = d.expires ?: return@forEach
            val type = DocumentType.of(d.type)
            val name = label(d)
            val leads = if (type == DocumentType.PASSPORT) listOf(180L, 90L, 30L) else listOf(60L, 14L)
            leads.forEach { n ->
                out += Reminder("doc-${d.id}-$n", exp.minusDays(n).atTime(9, 0), "${type.emoji} $name expires in ${if (n >= 60) "${n / 30} months" else "$n days"}",
                    "Valid until ${exp.format(shortDateFmt)}." + if (type == DocumentType.PASSPORT) " Renewing can take weeks — start soon." else "", 0, listOf(open))
            }
        }
        tripIssues(docs, trips, now.toLocalDate()).forEach { issue ->
            val trip = trips.first { it.id == issue.tripId }
            listOf(60L, 14L).forEach { n ->
                out += Reminder("doctrip-${issue.doc.id}-${trip.id}-$n", trip.startDate!!.minusDays(n).atTime(9, 30),
                    if (issue.level == Level.BAD) "⚠️ Document problem for ${trip.destination.ifBlank { trip.name }}" else "Check your passport validity",
                    issue.message, trip.id, listOf(open))
            }
        }
        return out.filter { it.at.isAfter(now) && it.at.isBefore(now.plusDays(400)) }
    }
}
