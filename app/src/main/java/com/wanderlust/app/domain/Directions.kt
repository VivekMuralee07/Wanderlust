package com.wanderlust.app.domain

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.wanderlust.app.data.Place
import java.net.URLEncoder
import kotlin.math.roundToInt

/** How to get from one stop to the next: straight-line distance with a rough walking / transport time. */
data class Leg(val km: Double, val minutes: Int, val walk: Boolean) {
    val emoji get() = if (walk) "🚶" else "🚕"
    fun label(): String {
        val dist = if (km < 1) "${((km * 1000) / 50).roundToInt() * 50} m" else if (km < 10) "%.1f km".format(km) else "${km.roundToInt()} km"
        val time = if (minutes < 60) "$minutes min" else "${minutes / 60} h ${(minutes % 60).takeIf { it > 0 }?.let { "$it min" } ?: ""}".trim()
        return "$emoji ≈ $time ${if (walk) "walk" else "by car / transit"} · $dist"
    }
}

/**
 * Directions between itinerary stops. Times are estimates from the distance (no routing service is called):
 * walking up to 1.5 km at ~4.5 km/h, otherwise ~25 km/h in town plus 10 minutes of waiting/parking. "Navigate"
 * hands the stop to Google Maps (or any maps app / the browser) for real directions from where you are.
 */
object Directions {
    private const val DETOUR = 1.3 // streets are longer than a straight line

    fun estimate(km: Double): Leg {
        val road = km * DETOUR
        return if (road <= 1.5) Leg(road, (road / 4.5 * 60).roundToInt().coerceAtLeast(1), walk = true)
        else Leg(road, (10 + road / 25 * 60).roundToInt(), walk = false)
    }

    fun distanceKm(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(bLat - aLat); val dLon = Math.toRadians(bLon - aLon)
        val h = Math.sin(dLat / 2).let { it * it } + Math.cos(Math.toRadians(aLat)) * Math.cos(Math.toRadians(bLat)) * Math.sin(dLon / 2).let { it * it }
        return 2 * r * Math.asin(Math.sqrt(h))
    }

    /** Coordinates for an event: its own, or — for an activity named after a planned place ("Visit Longshan Temple") — that place's. */
    fun locate(e: TimelineEvent, places: List<Place>): Pair<Double, Double>? {
        if (e.lat != null && e.lon != null) return e.lat to e.lon
        if (e.kind != EventKind.ACTIVITY) return null
        val title = e.title.lowercase()
        return places.filter { it.latitude != null && it.name.length >= 4 && title.contains(it.name.lowercase()) }
            .maxByOrNull { it.name.length }?.let { it.latitude!! to it.longitude!! }
    }

    /** legs[i] = the way from event i-1 to event i, when both are on the map and not in the same spot. */
    fun legs(events: List<TimelineEvent>, places: List<Place>): Map<Int, Leg> {
        val coords = events.map { locate(it, places) }
        return (1 until events.size).mapNotNull { i ->
            val a = coords[i - 1] ?: return@mapNotNull null
            val b = coords[i] ?: return@mapNotNull null
            val km = distanceKm(a.first, a.second, b.first, b.second)
            if (km < 0.05 || km > 300) null else i to estimate(km)
        }.toMap()
    }

    /** A maps link to the event; [area] (e.g. the trip destination) helps place names without coordinates. */
    fun mapsUrl(e: TimelineEvent, places: List<Place>, area: String, walk: Boolean = false): String {
        val dest = locate(e, places)?.let { "${it.first},${it.second}" }
            ?: listOf(e.title, e.subtitle.substringAfter(" · ", ""), area).filter { it.isNotBlank() }.joinToString(", ")
        return "https://www.google.com/maps/dir/?api=1&destination=" + URLEncoder.encode(dest, "UTF-8") +
            "&travelmode=" + if (walk) "walking" else "transit"
    }

    fun navigate(context: Context, e: TimelineEvent, places: List<Place>, area: String, walk: Boolean = false) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mapsUrl(e, places, area, walk))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
