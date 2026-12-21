package com.wanderlust.app.weather

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.wanderlust.app.data.Geocoder
import com.wanderlust.app.data.TripFull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

data class DayWeather(
    val date: LocalDate,
    val code: Int,
    val maxC: Double,
    val minC: Double,
    val rainChance: Int?,
    val typical: Boolean,
    /** City the weather is for, e.g. "Taipei". */
    val place: String = "",
) {
    val emoji get() = Weather.emoji(code)
    val label get() = Weather.label(code)
    fun temps(): String = "${Weather.temp(maxC)}/${Weather.temp(minC)}"
}

/** Weather at one location on one day, and which planned places are there. */
data class Spot(val label: String, val weather: DayWeather, val places: List<String> = emptyList(), val placeIds: List<Long> = emptyList())

/**
 * Weather for the trip: [days] = the main location each day, [places] = each planned place on its day,
 * [spots] = every distinct location you visit each day (places in the same city share one spot).
 */
/**
 * The forecast for one city on every date of the trip (e.g. Kaohsiung, Dec 22–28), not only the days you're
 * there. [visiting] = the dates the itinerary puts you in this city; [places] = what you'll see there.
 */
data class CityForecast(
    val label: String,
    val days: List<DayWeather>,
    val visiting: Set<LocalDate> = emptySet(),
    val places: List<String> = emptyList(),
)

data class TripWeather(
    val days: Map<LocalDate, DayWeather> = emptyMap(),
    val places: Map<Long, DayWeather> = emptyMap(),
    val spots: Map<LocalDate, List<Spot>> = emptyMap(),
    val cities: List<CityForecast> = emptyList(),
) {
    fun isEmpty() = days.isEmpty() && spots.isEmpty() && cities.isEmpty()

    /** Every city on the trip with its forecast. Without a full download (tests, old data), it is built from the spots. */
    fun cityForecasts(): List<CityForecast> = cities.ifEmpty {
        val dates = (spots.keys + days.keys).sorted()
        dates.flatMap { d -> spotsOn(d).map { d to it } }.groupBy { Weather.cityKey(it.second.label) }.map { (_, list) ->
            CityForecast(list.first().second.label, list.map { it.second.weather }.distinctBy { it.date }.sortedBy { it.date },
                list.map { it.first }.toSet(), list.flatMap { it.second.places }.distinct())
        }
    }
    /** The spots for [date], falling back to the day's main location. */
    fun spotsOn(date: LocalDate): List<Spot> = spots[date]?.takeIf { it.isNotEmpty() }
        ?: days[date]?.let { listOf(Spot(it.place, it)) } ?: emptyList()
}

/** Where the traveler is on a day, and why we think so. */
data class DayLocation(val lat: Double, val lon: Double, val label: String, val countryCode: String = "", val elevation: Double? = null)

/** Two points whose heights differ this much get separate forecasts (≈ 2–3 °C apart). */
internal const val MAX_ELEVATION_GAP_M = 300.0

/**
 * Weather from Open-Meteo (free, no key) that follows the itinerary: each day uses the city of the
 * places planned that day, else that night's hotel, else where that day's flight/train arrives, else the
 * previous day's city / the trip destination. Days within 16 days get the forecast; later days get the
 * weather on the same dates last year ("typical").
 */
object Weather {
    private val weatherCache = ConcurrentHashMap<String, Pair<Long, Map<LocalDate, DayWeather>>>()
    private val fahrenheit = Locale.getDefault().country in setOf("US", "LR", "MM")

    fun temp(c: Double): String = if (fahrenheit) "${(c * 9 / 5 + 32).roundToInt()}°" else "${c.roundToInt()}°"

    /** Test hook: replaces network weather. */
    @Volatile var testOverride: ((TripFull) -> TripWeather)? = null

    suspend fun forTrip(context: Context, full: TripFull): TripWeather = withContext(Dispatchers.IO) {
        testOverride?.let { return@withContext it(full) }
        val t = full.trip
        val start = t.startDate ?: return@withContext TripWeather()
        val end = t.endDate ?: start
        val today = LocalDate.now()
        if (end.isBefore(today)) return@withContext TripWeather()
        val from = maxOf(start, today)
        val dates = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.toList()

        val geo = GeoCache(context)
        val dayLocations = locateDays(full, dates, geo)
        // fetch each distinct city once (rounded to ~10 km, and to ~250 m of height: a mountain stop and the
        // valley town in the same grid square get separate forecasts)
        fun key(l: DayLocation) = "${(l.lat * 10).roundToInt()},${(l.lon * 10).roundToInt()}" + (l.elevation?.let { "@${(it / 250).roundToInt()}" } ?: "")
        // every planned place on these dates: its own coordinates, or else its city
        val placeLocs = mutableMapOf<Long, DayLocation>()
        full.places.filter { it.visitAt != null && it.visitAt.toLocalDate() in dates }.forEach { p ->
            val loc = if (p.latitude != null && p.longitude != null) DayLocation(p.latitude, p.longitude, p.city)
            else p.city.takeIf { it.isNotBlank() }?.let { c -> geo.locate(listOf(c, p.countryName.ifBlank { t.destination }).filter { it.isNotBlank() }.joinToString(", "), fallback = c) }
            if (loc != null) placeLocs[p.id] = loc
        }
        // the height of every point, so the forecast is for that height (Alishan at 2,200 m, not the plains below)
        val heights = Elevation.lookup(context, placeLocs.values + dayLocations.values)
        fun withHeight(l: DayLocation) = l.copy(elevation = l.elevation ?: heights[Elevation.key(l)])
        placeLocs.replaceAll { _, l -> withHeight(l) }
        val dayLocsWithHeight = dayLocations.mapValues { (_, l) -> withHeight(l) }
        // One point per city: every place in "Kaohsiung" (and the hotel there) uses the same coordinates, so the
        // city chip, each place's badge and the day strip all show the same numbers. Without this, two places a
        // few km apart can fall in different forecast grid cells and "Kaohsiung" shows two temperatures.
        val canonical = linkedMapOf<String, DayLocation>()
        full.places.filter { it.id in placeLocs }.sortedBy { it.visitAt }.forEach { p ->
            val k = cityKey(p.city.ifBlank { placeLocs.getValue(p.id).label })
            if (k.isNotBlank()) canonical.putIfAbsent(k, placeLocs.getValue(p.id))
        }
        dayLocsWithHeight.values.forEach { l -> cityKey(l.label).takeIf { it.isNotBlank() }?.let { canonical.putIfAbsent(it, l) } }
        // (only within ~30 km, in case two different towns share a name, and at a similar height)
        fun same(l: DayLocation, city: String = l.label) =
            canonical[cityKey(city)]?.takeIf { PlaceLocator.distanceKm(it, l) <= 30 && Elevation.similar(it, l) }?.copy(label = l.label) ?: l
        full.places.filter { it.id in placeLocs }.forEach { p -> placeLocs[p.id] = same(placeLocs.getValue(p.id), p.city.ifBlank { placeLocs.getValue(p.id).label }) }
        val days = dayLocsWithHeight.mapValues { (_, l) -> same(l) }

        val series = (days.values + placeLocs.values).distinctBy(::key).associate { l -> key(l) to runCatching { fetch(l, from, end) }.getOrDefault(emptyMap()) }
        val lookup: (DayLocation, LocalDate) -> DayWeather? = { l, d -> series[key(l)]?.get(d) }

        val spots = buildSpots(full, dates, placeLocs, days, lookup)
        val cities = buildCities(full, dates, placeLocs, days, spots) { l -> series[key(l)].orEmpty() }
        // a place's badge shows its spot's weather; the day's headline is the spot for that day's main city
        val placeWeather = spots.values.flatten().flatMap { s -> s.placeIds.map { it to s.weather } }.toMap()
        TripWeather(
            days = days.mapNotNull { (d, l) ->
                val main = spots[d]?.let { list -> list.firstOrNull { cityKey(it.label) == cityKey(l.label) } ?: list.maxByOrNull { it.places.size } }
                (main?.weather ?: lookup(l, d)?.copy(place = l.label))?.let { d to it }
            }.toMap(),
            places = placeLocs.mapNotNull { (id, l) ->
                (placeWeather[id] ?: lookup(l, full.places.first { it.id == id }.visitAt!!.toLocalDate())?.copy(place = l.label))?.let { id to it }
            }.toMap(),
            spots = spots,
            cities = cities,
        )
    }

    /**
     * One forecast per city on the trip, covering every trip date. Cities are in the order you first visit them;
     * places in the same city (or within ~15 km of each other with no city) share one entry.
     */
    private fun heightLabel(m: Double?) = m?.let { "%,d m".format(Locale.US, it.roundToInt()) } ?: "elsewhere"

    internal fun buildCities(
        full: TripFull,
        dates: List<LocalDate>,
        placeLocs: Map<Long, DayLocation>,
        dayLocations: Map<LocalDate, DayLocation>,
        spots: Map<LocalDate, List<Spot>>,
        series: (DayLocation) -> Map<LocalDate, DayWeather>,
    ): List<CityForecast> {
        class City(val label: String, val loc: DayLocation) { val visiting = sortedSetOf<LocalDate>(); val places = linkedSetOf<String>(); val names = mutableListOf<String>(); val dayNames = mutableListOf<String>() }
        val cities = mutableListOf<City>()
        fun cityFor(label: String, l: DayLocation): City {
            val k = cityKey(label)
            return cities.firstOrNull { k.isNotBlank() && cityKey(it.label.substringBefore(" · ")) == k && distanceKm(it.loc, l) <= 30 && Elevation.similar(it.loc, l) }
                ?: cities.firstOrNull { k.isBlank() && distanceKm(it.loc, l) < 15 && Elevation.similar(it.loc, l) }
                ?: cities.firstOrNull { k.isNotBlank() && cityKey(it.label.substringBefore(" · ")) == k && distanceKm(it.loc, l) <= 30 }?.let { City("$label · ${heightLabel(l.elevation)}", l).also { cities += it } }
                ?: City(label, l).also { cities += it }
        }
        for (d in dates) {
            val todays = full.places.filter { it.visitAt?.toLocalDate() == d && it.id in placeLocs }.sortedBy { it.visitAt }
            if (todays.isEmpty()) {
                dayLocations[d]?.let { l -> cityFor(l.label, l).apply { visiting += d; dayNames += l.label } }
            } else todays.forEach { p ->
                val l = placeLocs.getValue(p.id)
                val label = p.city.ifBlank { l.label.ifBlank { p.name } }
                cityFor(label, l).apply { visiting += d; places += p.name; names += label }
            }
        }
        return cities.sortedBy { it.visiting.firstOrNull() }.mapNotNull { c ->
            // the spelling your places use most often; on a tie the shortest ("Kaohsiung" rather than "Kaohsiung City")
            val label = c.names.ifEmpty { c.dayNames }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.length }).firstOrNull()?.key
                ?.let { name -> if (" · " in c.label) "$name · ${c.label.substringAfter(" · ")}" else name } ?: c.label
            val all = series(c.loc)
            val days = dates.mapNotNull { d -> all[d]?.copy(place = label) }
            if (days.isEmpty()) null else CityForecast(label, days, c.visiting.toSet(), c.places.toList())
        }
    }

    /** "Kaohsiung City", "kaohsiung", "Kaohsiung" → one key per city ("高雄市" → "高雄"), so variants share a spot. */
    internal fun cityKey(city: String): String {
        var k = java.text.Normalizer.normalize(city.trim().lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        k = k.replace(Regex("\\s+(city|district|county|prefecture|municipality|shi|ku|qu)$"), "").replace(Regex("[市區区県縣]$"), "")
        return k.replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    }

    /**
     * For each date: one spot per distinct location (rounded to ~10 km) among that day's planned places, in
     * visit order; days without places get their main location.
     */
    private fun distanceKm(a: DayLocation, b: DayLocation) = PlaceLocator.distanceKm(a, b)

    internal fun buildSpots(
        full: TripFull,
        dates: List<LocalDate>,
        placeLocs: Map<Long, DayLocation>,
        dayLocations: Map<LocalDate, DayLocation>,
        lookup: (DayLocation, LocalDate) -> DayWeather?,
    ): Map<LocalDate, List<Spot>> {
        return dates.associateWith { d ->
            val todays = full.places.filter { it.visitAt?.toLocalDate() == d && it.id in placeLocs }.sortedBy { it.visitAt }
            if (todays.isEmpty()) {
                dayLocations[d]?.let { l -> lookup(l, d)?.let { w -> listOf(Spot(l.label, w.copy(place = l.label))) } } ?: emptyList()
            } else {
                // same city name → same spot; otherwise anything within ~15 km of a spot joins it
                val groups = mutableListOf<MutableList<com.wanderlust.app.data.Place>>()
                todays.forEach { p ->
                    val l = placeLocs.getValue(p.id)
                    val g = groups.firstOrNull { g -> p.city.isNotBlank() && g.any { cityKey(it.city) == cityKey(p.city) } && Elevation.similar(placeLocs.getValue(g.first().id), l) }
                        ?: groups.firstOrNull { g -> g.none { it.city.isNotBlank() && p.city.isNotBlank() } && distanceKm(placeLocs.getValue(g.first().id), l) < 15 && Elevation.similar(placeLocs.getValue(g.first().id), l) }
                    if (g != null) g += p else groups += mutableListOf(p)
                }
                groups.mapNotNull { group ->
                    val l = placeLocs.getValue(group.first().id)
                    // name the spot after its city, or the place itself when the city is unknown
                    val city = group.map { it.city }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
                        ?: l.label.ifBlank { group.first().name }
                    // a second group with the same city name is at a different height: say so
                    val label = if (groups.count { o -> o !== group && o.any { cityKey(it.city) == cityKey(city) } } > 0 && l.elevation != null)
                        "$city · ${heightLabel(l.elevation)}" else city
                    lookup(l, d)?.let { w -> Spot(label, w.copy(place = label), group.map { it.name }, group.map { it.id }) }
                }
            }
        }.filterValues { it.isNotEmpty() }
    }

    /**
     * A geocoded hotel / station is only trusted when it's plausibly on this trip: names like "Brick Hotel"
     * also exist on other continents, and their weather would be wildly wrong.
     */
    private fun near(l: DayLocation, destination: DayLocation?): Boolean =
        destination == null || PlaceLocator.distanceKm(l, destination) <= 1500 ||
            (l.countryCode.isNotBlank() && l.countryCode == destination.countryCode)

    /** Works out where the traveler is each day from the itinerary. */
    internal suspend fun locateDays(full: TripFull, dates: List<LocalDate>, geo: GeoCache): Map<LocalDate, DayLocation> {
        val out = linkedMapOf<LocalDate, DayLocation>()
        val destination = full.trip.destination.takeIf { it.isNotBlank() }?.let { geo.locate(it) }
        var previous: DayLocation? = null
        for (d in dates) {
            // 1. places planned that day: the city with most stops
            val todays = full.places.filter { it.latitude != null && it.visitAt?.toLocalDate() == d }
            val fromPlaces = todays.groupBy { it.city.ifBlank { "${(it.latitude!! * 10).roundToInt()},${(it.longitude!! * 10).roundToInt()}" } }
                .maxByOrNull { it.value.size }?.value?.let { ps ->
                    DayLocation(ps.map { it.latitude!! }.average(), ps.map { it.longitude!! }.average(), ps.first().city.ifBlank { ps.first().name })
                }
            // 2. that night's hotel
            val fromHotel = if (fromPlaces == null) full.lodgings.firstOrNull { l ->
                val ci = l.checkIn?.toLocalDate(); val co = l.checkOut?.toLocalDate()
                ci != null && !d.isBefore(ci) && (co == null || d.isBefore(co))
            }?.let { l ->
                val dest = full.trip.destination
                geo.locate(l.address.ifBlank { listOf(l.name, dest).filter { it.isNotBlank() }.joinToString(", ") }, fallback = l.name)
                    ?.takeIf { near(it, destination) }
                    ?: geo.locate("${l.name}, $dest")?.takeIf { near(it, destination) }
            } else null
            // 3. where today's flight/train arrives
            val fromTransport = if (fromPlaces == null && fromHotel == null) full.transports
                .filter { (it.arrival ?: it.departure)?.toLocalDate() == d }.maxByOrNull { it.arrival ?: it.departure!! }
                ?.let { tr -> geo.locate(tr.toLocation.ifBlank { "${tr.toCode} airport" }, fallback = tr.toCode.takeIf { it.isNotBlank() }?.let { "$it airport" }) }
                ?.takeIf { near(it, destination) } else null
            val loc = fromPlaces ?: fromHotel ?: fromTransport ?: previous ?: destination
            if (loc != null) { out[d] = loc; previous = loc }
        }
        // days before the first known location take the first one
        out.values.firstOrNull()?.let { first -> dates.forEach { d -> if (d !in out) out[d] = first } }
        return out
    }

    /** Test hook: replaces the forecast download for one location. */
    @Volatile internal var fetchOverride: ((DayLocation, LocalDate, LocalDate) -> Map<LocalDate, DayWeather>)? = null

    private fun fetch(l: DayLocation, from: LocalDate, end: LocalDate): Map<LocalDate, DayWeather> {
        fetchOverride?.let { return it(l, from, end) }
        val cacheKey = "${(l.lat * 10).roundToInt()},${(l.lon * 10).roundToInt()},${l.elevation?.roundToInt()}-$from-$end"
        weatherCache[cacheKey]?.let { (at, m) -> if (System.currentTimeMillis() - at < CACHE_MS) return m }
        val height = l.elevation?.let { "&elevation=${it.roundToInt()}" } ?: ""
        val result = mutableMapOf<LocalDate, DayWeather>()
        val forecastEnd = LocalDate.now().plusDays(15)
        if (!from.isAfter(forecastEnd)) {
            daily("https://api.open-meteo.com/v1/forecast?latitude=${l.lat}&longitude=${l.lon}&timezone=auto$height" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                "&hourly=weather_code,precipitation_probability&start_date=$from&end_date=${minOf(end, forecastEnd)}", false)
                .forEach { result[it.date] = it }
        }
        val rest = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.filter { it !in result }.toList()
        if (rest.isNotEmpty()) {
            daily("https://archive-api.open-meteo.com/v1/archive?latitude=${l.lat}&longitude=${l.lon}&timezone=auto$height" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min&hourly=weather_code&start_date=${rest.first().minusYears(1)}&end_date=${rest.last().minusYears(1)}", true)
                .forEach { w -> val d = w.date.plusYears(1); if (d in rest) result[d] = w.copy(date = d) }
        }
        weatherCache[cacheKey] = System.currentTimeMillis() to result
        return result
    }

    /** Forecasts are refreshed at least every hour. */
    private const val CACHE_MS = 3600_000L

    private fun daily(url: String, typical: Boolean): List<DayWeather> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 10_000; readTimeout = 10_000; setRequestProperty("User-Agent", "Wanderlust-Android") }
        try {
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            return parse(json, typical)
        } finally { conn.disconnect() }
    }

    /** Turns an Open-Meteo answer into one entry per day; the hourly data decides the icon and rain chance. */
    internal fun parse(json: JSONObject, typical: Boolean): List<DayWeather> {
        val d = json.getJSONObject("daily")
        val days = d.getJSONArray("time")
        val codes = d.getJSONArray("weather_code"); val max = d.getJSONArray("temperature_2m_max"); val min = d.getJSONArray("temperature_2m_min")
        val rain = d.optJSONArray("precipitation_probability_max")
        // hourly → per date: daytime (08:00–19:59 local) codes and rain chances
        val hourlyCodes = mutableMapOf<LocalDate, MutableList<Int>>()
        val hourlyRain = mutableMapOf<LocalDate, MutableList<Int>>()
        json.optJSONObject("hourly")?.let { h ->
            val times = h.getJSONArray("time"); val hc = h.optJSONArray("weather_code"); val hp = h.optJSONArray("precipitation_probability")
            for (i in 0 until times.length()) {
                val t = java.time.LocalDateTime.parse(times.getString(i))
                if (t.hour !in DAY_HOURS) continue
                if (hc != null && !hc.isNull(i)) hourlyCodes.getOrPut(t.toLocalDate()) { mutableListOf() } += hc.getInt(i)
                if (hp != null && !hp.isNull(i)) hourlyRain.getOrPut(t.toLocalDate()) { mutableListOf() } += hp.getInt(i)
            }
        }
        return (0 until days.length()).mapNotNull { i ->
            if (max.isNull(i) || min.isNull(i)) return@mapNotNull null
            val date = LocalDate.parse(days.getString(i))
            val code = hourlyCodes[date]?.let { mainCode(it) } ?: codes.optInt(i, 0)
            val chance = hourlyRain[date]?.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
                ?: rain?.takeIf { !it.isNull(i) }?.getInt(i)
            DayWeather(date, code, max.getDouble(i), min.getDouble(i), chance, typical)
        }
    }

    /** Daytime hours used for the day's icon and rain chance (8 am to 8 pm). */
    internal val DAY_HOURS = 8..19

    /**
     * The main weather of the day from its daytime hourly codes, rather than Open-Meteo's daily code (the worst
     * hour of the day, so one shower turned a sunny day into 🌧️). Rain, snow, storms or fog count when they
     * last at least 3 daytime hours; otherwise the most common sky (ties → the cloudier one).
     */
    internal fun mainCode(hours: List<Int>): Int {
        if (hours.isEmpty()) return 0
        fun severity(c: Int) = when (c) { in 95..99 -> 7; in 71..77, 85, 86 -> 6; in 61..67, in 80..82 -> 5; in 51..57 -> 4; 45, 48 -> 3; else -> 0 }
        val wet = hours.filter { severity(it) > 0 }.groupBy { severity(it) }
            .filterValues { it.size >= 3 }.maxByOrNull { it.key }?.value
        if (wet != null) return wet.groupingBy { it }.eachCount().maxWith(compareBy<Map.Entry<Int, Int>> { it.value }.thenBy { it.key }).key
        val sky = hours.filter { severity(it) == 0 }.ifEmpty { hours }
        return sky.groupingBy { it }.eachCount().maxWith(compareBy<Map.Entry<Int, Int>> { it.value }.thenBy { it.key }).key
    }

    /** WMO weather interpretation codes. */
    fun emoji(code: Int) = when (code) {
        0 -> "☀️"; 1 -> "🌤️"; 2 -> "⛅"; 3 -> "☁️"; 45, 48 -> "🌫️"
        in 51..57 -> "🌦️"; in 61..67, in 80..82 -> "🌧️"; in 71..77, 85, 86 -> "🌨️"; in 95..99 -> "⛈️"; else -> "🌡️"
    }

    fun label(code: Int) = when (code) {
        0 -> "Clear"; 1 -> "Mostly clear"; 2 -> "Partly cloudy"; 3 -> "Cloudy"; 45, 48 -> "Fog"
        in 51..57 -> "Drizzle"; in 61..67 -> "Rain"; in 80..82 -> "Showers"; in 71..77, 85, 86 -> "Snow"; in 95..99 -> "Thunderstorms"; else -> ""
    }
}

/**
 * Heights of points from Open-Meteo's elevation service (90 m terrain model), cached on the phone. Used so the
 * forecast is for the place's real height and so points at very different heights aren't merged.
 */
internal object Elevation {
    /** Test hook: replaces the elevation service. */
    @Volatile var testOverride: ((List<DayLocation>) -> Map<String, Double>)? = null

    fun key(l: DayLocation) = "%.3f,%.3f".format(Locale.ROOT, l.lat, l.lon)

    fun similar(a: DayLocation, b: DayLocation): Boolean {
        val ea = a.elevation ?: return true; val eb = b.elevation ?: return true
        return kotlin.math.abs(ea - eb) <= MAX_ELEVATION_GAP_M
    }

    fun lookup(context: Context, points: Collection<DayLocation>): Map<String, Double> {
        val wanted = points.filter { it.elevation == null }.distinctBy(::key)
        if (wanted.isEmpty()) return emptyMap()
        testOverride?.let { return it(wanted) }
        if (Weather.fetchOverride != null) return emptyMap() // tests with fake forecasts don't go online
        val prefs = context.getSharedPreferences("wanderlust_elevation", Context.MODE_PRIVATE)
        val out = mutableMapOf<String, Double>()
        val missing = wanted.filter { l -> prefs.getFloat(key(l), Float.NaN).takeIf { !it.isNaN() }?.let { out[key(l)] = it.toDouble() } == null }
        missing.chunked(100).forEach { batch ->
            runCatching {
                val url = "https://api.open-meteo.com/v1/elevation?latitude=" + batch.joinToString(",") { "%.4f".format(Locale.ROOT, it.lat) } +
                    "&longitude=" + batch.joinToString(",") { "%.4f".format(Locale.ROOT, it.lon) }
                val conn = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 10_000; readTimeout = 10_000; setRequestProperty("User-Agent", "Wanderlust-Android") }
                val arr = try { JSONObject(conn.inputStream.bufferedReader().readText()).getJSONArray("elevation") } finally { conn.disconnect() }
                val edit = prefs.edit()
                batch.forEachIndexed { i, l -> if (i < arr.length() && !arr.isNull(i)) { val e = arr.getDouble(i); out[key(l)] = e; edit.putFloat(key(l), e.toFloat()) } }
                edit.apply()
            } // offline: no heights; the forecast service then uses its own terrain model at the point
        }
        return out
    }
}

/** Remembers place-name → coordinates lookups so hotels/airports are geocoded once (Nominatim asks for ≤1 request/s). */
internal class GeoCache(context: Context) {
    private val app = context.applicationContext
    private val prefs = context.getSharedPreferences("wanderlust_geocache", Context.MODE_PRIVATE).also { p ->
        // v2: whole countries resolve to their main city instead of the geographic centre — drop older answers
        if (p.getInt(VERSION_KEY, 1) < VERSION) p.edit().clear().putInt(VERSION_KEY, VERSION).apply()
    }
    private var lastNetwork = 0L

    companion object {
        const val VERSION_KEY = "_v"
        const val VERSION = 2

        @Volatile private var capitals: Map<String, DayLocation>? = null

        /** The main city of a country (e.g. TW → Taipei), from assets/capitals.txt. */
        fun mainCity(context: Context, countryCode: String): DayLocation? {
            val map = capitals ?: runCatching {
                context.assets.open("capitals.txt").bufferedReader().readLines()
                    .filter { it.isNotBlank() && !it.startsWith("#") }
                    .mapNotNull { line -> line.split(';').takeIf { it.size >= 4 }?.let { it[0] to DayLocation(it[1].toDouble(), it[2].toDouble(), it[3], it[0]) } }
                    .toMap()
            }.getOrDefault(emptyMap()).also { capitals = it }
            return map[countryCode.uppercase()]
        }
    }

    suspend fun locate(query: String, fallback: String? = null): DayLocation? =
        lookup(query) ?: fallback?.takeIf { it.isNotBlank() && it != query }?.let { lookup(it) }

    private suspend fun lookup(query: String): DayLocation? {
        val q = query.trim().lowercase()
        if (q.isBlank()) return null
        prefs.getString(q, null)?.let { s ->
            if (s == "-") return null
            val parts = s.split('|', limit = 4)
            return DayLocation(parts[0].toDouble(), parts[1].toDouble(), parts[2], parts.getOrElse(3) { "" })
        }
        val wait = 1100 - (System.currentTimeMillis() - lastNetwork)
        if (wait > 0) delay(wait)
        lastNetwork = System.currentTimeMillis()
        val r = runCatching { Geocoder.search(query).firstOrNull() }.getOrElse { return null } // network error: don't cache
        if (r == null) { prefs.edit().putString(q, "-").apply(); return null }
        if (r.kind == "country") mainCity(app, r.countryCode)?.let { c ->
            prefs.edit().putString(q, "${c.lat}|${c.lon}|${c.label}|${c.countryCode}").apply()
            return c
        }
        val label = r.city.ifBlank { r.name.ifBlank { query } }
        prefs.edit().putString(q, "${r.lat}|${r.lon}|${label.replace("|", " ")}|${r.countryCode}").apply()
        return DayLocation(r.lat, r.lon, label, r.countryCode)
    }
}

/** Weather for each trip day / planned place; empty while loading, offline, or for past trips. */
@Composable
fun rememberTripWeather(full: TripFull): State<TripWeather> {
    val context = LocalContext.current.applicationContext
    val signature = Triple(
        listOf(full.trip.id, full.trip.startDate, full.trip.endDate, full.trip.destination),
        full.places.map { listOf(it.id, it.latitude, it.longitude, it.city, it.visitAt?.toLocalDate()) },
        full.lodgings.map { listOf(it.address, it.name, it.checkIn?.toLocalDate(), it.checkOut?.toLocalDate()) } +
            full.transports.map { listOf(it.toLocation, it.toCode, it.arrival?.toLocalDate()) },
    )
    return produceState(initialValue = TripWeather(), signature) {
        value = runCatching { Weather.forTrip(context, full) }.getOrDefault(TripWeather())
    }
}

/**
 * Finds map coordinates for planned places that don't have any (e.g. added by AI import) and saves them,
 * so they get their own weather and appear on the map. Matches far from the trip destination are ignored.
 */
object PlaceLocator {
    private val running = ConcurrentHashMap.newKeySet<Long>()

    suspend fun locateMissing(context: Context, repo: com.wanderlust.app.data.TravelRepository, full: TripFull) {
        val missing = full.places.filter { it.latitude == null && it.name.isNotBlank() }
        if (missing.isEmpty() || !running.add(full.trip.id)) return
        try {
            val geo = GeoCache(context)
            val anchor = full.places.firstOrNull { it.latitude != null }?.let { DayLocation(it.latitude!!, it.longitude!!, it.city) }
                ?: full.trip.destination.takeIf { it.isNotBlank() }?.let { geo.locate(it) }
            missing.forEach { p ->
                val area = listOf(p.city, p.countryName.ifBlank { full.trip.destination }).filter { it.isNotBlank() }.joinToString(", ")
                val loc = geo.locate(listOf(p.name, area).filter { it.isNotBlank() }.joinToString(", "), fallback = p.name) ?: return@forEach
                if (anchor != null && distanceKm(anchor, loc) > 1500) return@forEach // probably a different place with the same name
                val fresh = repo.place(p.id) ?: return@forEach
                if (fresh.latitude != null) return@forEach
                repo.savePlace(fresh.copy(
                    latitude = loc.lat, longitude = loc.lon,
                    city = fresh.city.ifBlank { loc.label.takeIf { it != fresh.name } ?: "" },
                    countryCode = fresh.countryCode.ifBlank { loc.countryCode },
                ))
            }
        } finally { running.remove(full.trip.id) }
    }

    internal fun distanceKm(a: DayLocation, b: DayLocation): Double {
        val r = 6371.0
        val dLat = Math.toRadians(b.lat - a.lat); val dLon = Math.toRadians(b.lon - a.lon)
        val h = Math.sin(dLat / 2).let { it * it } + Math.cos(Math.toRadians(a.lat)) * Math.cos(Math.toRadians(b.lat)) * Math.sin(dLon / 2).let { it * it }
        return 2 * r * Math.asin(Math.sqrt(h))
    }
}
