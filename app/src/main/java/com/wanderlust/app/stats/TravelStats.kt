package com.wanderlust.app.stats

import android.content.Context
import com.wanderlust.app.data.TransportType
import com.wanderlust.app.data.TripFull
import com.wanderlust.app.data.VisitedCountry
import com.wanderlust.app.domain.Directions
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Headline numbers for one trip or one year of travel. */
data class TravelStats(
    val title: String,
    val subtitle: String,
    val trips: Int,
    val countries: List<String>,
    val cities: Int,
    val nights: Int,
    val flights: Int,
    val kmFlown: Double?,
    val kmOverland: Double?,
    val placesVisited: Int,
    val photos: Int,
    val journalEntries: Int,
    val spent: Double,
    val currency: String,
    val priciestDay: Pair<LocalDate, Double>?,
    val topCategory: String?,
    val longestTrip: Pair<String, Int>?,
)

object StatsCalculator {
    /** Nights of a trip that fall in [year] (all nights when year is null). */
    fun nights(full: TripFull, year: Int? = null): Int {
        val s = full.trip.startDate ?: return 0
        val e = full.trip.endDate ?: return 0
        if (!e.isAfter(s)) return 0
        if (year == null) return ChronoUnit.DAYS.between(s, e).toInt()
        val from = maxOf(s, LocalDate.of(year, 1, 1)); val to = minOf(e, LocalDate.of(year + 1, 1, 1))
        return ChronoUnit.DAYS.between(from, to).toInt().coerceAtLeast(0)
    }

    /**
     * [distances] maps transport id → km (null while not yet looked up). [visited] adds countries entered by hand
     * for that year. Expenses count only those in [home].
     */
    fun compute(
        title: String, subtitle: String, trips: List<TripFull>, home: String,
        distances: Map<Long, Double>?, year: Int? = null, visited: List<VisitedCountry> = emptyList(),
    ): TravelStats {
        val transports = trips.flatMap { it.transports }
        val flights = transports.filter { TransportType.of(it.type) == TransportType.PLANE }
        val countries = (trips.flatMap { it.places.map { p -> p.countryCode.uppercase() } } +
            visited.filter { year == null || it.year == year }.map { it.countryCode.uppercase() })
            .filter { it.length == 2 }.distinct()
        val expenses = trips.flatMap { it.expenses }.filter { it.homeCurrency == home }
        val byDay = expenses.groupBy { it.date }.mapValues { (_, v) -> v.sumOf { it.amountHome } }
        val topCat = expenses.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amountHome } }.maxByOrNull { it.value }?.key
        val longest = trips.map { it.trip.destination.ifBlank { it.trip.name } to nights(it) }.filter { it.second > 0 }.maxByOrNull { it.second }
        return TravelStats(
            title = title, subtitle = subtitle, trips = trips.size, countries = countries,
            cities = trips.flatMap { it.places.map { p -> p.city.trim().lowercase() } }.filter { it.isNotBlank() }.distinct().size,
            nights = trips.sumOf { nights(it, year) },
            flights = flights.size,
            kmFlown = distances?.let { d -> flights.sumOf { d[it.id] ?: 0.0 } },
            kmOverland = distances?.let { d -> transports.filter { TransportType.of(it.type) != TransportType.PLANE }.sumOf { d[it.id] ?: 0.0 } },
            placesVisited = trips.sumOf { t -> t.places.count { it.visited } },
            photos = trips.sumOf { it.memories.size },
            journalEntries = trips.sumOf { it.journal.size },
            spent = expenses.sumOf { it.amountHome }, currency = home,
            priciestDay = byDay.maxByOrNull { it.value }?.toPair(),
            topCategory = topCat,
            longestTrip = longest,
        )
    }

    /** Straight-line distance of every flight/train/etc., locating airports and stations by name (cached). */
    suspend fun distances(context: Context, trips: List<TripFull>): Map<Long, Double> {
        val geo = com.wanderlust.app.weather.GeoCache(context)
        val out = mutableMapOf<Long, Double>()
        trips.flatMap { it.transports }.forEach { t ->
            val plane = TransportType.of(t.type) == TransportType.PLANE
            fun q(loc: String, code: String) = loc.ifBlank { if (plane && code.isNotBlank()) "$code airport" else code }
            val fromQ = q(t.fromLocation, t.fromCode); val toQ = q(t.toLocation, t.toCode)
            if (fromQ.isBlank() || toQ.isBlank()) return@forEach
            val a = geo.locate(fromQ, fallback = t.fromCode.takeIf { plane && it.isNotBlank() }?.let { "$it airport" }) ?: return@forEach
            val b = geo.locate(toQ, fallback = t.toCode.takeIf { plane && it.isNotBlank() }?.let { "$it airport" }) ?: return@forEach
            out[t.id] = Directions.distanceKm(a.lat, a.lon, b.lat, b.lon)
        }
        return out
    }
}
