package com.wanderlust.app

import androidx.test.core.app.ApplicationProvider
import com.wanderlust.app.data.Lodging
import com.wanderlust.app.data.Place
import com.wanderlust.app.data.Trip
import com.wanderlust.app.data.TripFull
import com.wanderlust.app.domain.Directions
import com.wanderlust.app.domain.EventKind
import com.wanderlust.app.domain.ItineraryDay
import com.wanderlust.app.domain.TimelineEvent
import com.wanderlust.app.places.PlacePhotos
import com.wanderlust.app.weather.GeoCache
import com.wanderlust.app.weather.Weather
import com.wanderlust.app.weather.Elevation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.URLDecoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MapsPhotosWeatherTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<WanderlustApp>()
    private val day = LocalDate.of(2026, 12, 24)
    private val hotel = Lodging(id = 1, tripId = 1, name = "Brick Hotel", address = "Taipei",
        checkIn = LocalDateTime.of(2026, 12, 23, 15, 0), checkOut = LocalDateTime.of(2026, 12, 26, 11, 0))
    private val longshan = Place(id = 10, tripId = 1, name = "Longshan Temple", latitude = 25.0372, longitude = 121.4999,
        city = "Taipei", visitAt = LocalDateTime.of(day, LocalTime.of(10, 0)))
    private val taipei101 = Place(id = 11, tripId = 1, name = "Taipei 101", latitude = 25.0340, longitude = 121.5645,
        city = "Taipei", visitAt = LocalDateTime.of(day, LocalTime.of(15, 0)))

    private fun ev(p: Place) = TimelineEvent(EventKind.PLACE, p.visitAt!!.toLocalTime(), null, "📍", p.name, refId = p.id, lat = p.latitude, lon = p.longitude)
    private fun query(url: String, key: String) = URLDecoder.decode(url.substringAfter("$key=", "").substringBefore('&'), "UTF-8")

    @Test fun directionsStartFromPreviousStop() {
        val d = ItineraryDay(3, day, listOf(ev(longshan), ev(taipei101)))
        // the second stop starts from the first one…
        val o2 = Directions.origin(d, 1, listOf(longshan, taipei101), listOf(hotel), "Taiwan")
        assertEquals("25.0372,121.4999", o2)
        val url = Directions.mapsUrl(d.events[1], listOf(longshan, taipei101), "Taiwan", origin = o2)
        assertEquals("25.0372,121.4999", query(url, "origin"))
        assertEquals("25.034,121.5645", query(url, "destination"))
        // …the first stop of the day from that night's hotel
        assertEquals("Brick Hotel, Taipei", Directions.origin(d, 0, listOf(longshan, taipei101), listOf(hotel), "Taiwan"))
        // no hotel booked: from wherever the phone is (no origin in the link)
        assertNull(Directions.origin(d, 0, emptyList(), emptyList(), "Taiwan"))
        assertTrue("origin=" !in Directions.mapsUrl(d.events[0], emptyList(), "Taiwan"))

        // the trip map: route in visit order, and "From <previous stop>"
        assertEquals(listOf(10L, 11L), Directions.route(listOf(taipei101, longshan)).map { it.id })
        assertEquals("Longshan Temple", Directions.cameFrom(taipei101, listOf(longshan, taipei101), listOf(hotel), "Taiwan")!!.first)
        assertEquals("Brick Hotel", Directions.cameFrom(longshan, listOf(longshan, taipei101), listOf(hotel), "Taiwan")!!.first)
        assertEquals("25.0372,121.4999", query(Directions.placeUrl(taipei101, "25.0372,121.4999", "Taiwan"), "origin"))
    }

    @Test fun placePhotosMatchByNameAndDistance() {
        val c = { t: String, lat: Double?, lon: Double?, img: String? -> PlacePhotos.Candidate(t, img?.let { "https://upload.wikimedia.org/$it" }, img, lat, lon) }
        // nearby articles: the matching landmark wins over its neighbours
        val near = listOf(
            c("Wanhua District", 25.03, 121.49, "Wanhua.jpg"),
            c("Bangka Lungshan Temple", 25.0372, 121.4999, "Lungshan.jpg"),
            c("Taipei 101", 25.0340, 121.5645, "Taipei_101.jpg"),
        )
        assertEquals("Taipei 101", PlacePhotos.pick(taipei101, near)!!.title)
        // a same-named article on another continent is ignored; logos/maps/SVGs too
        assertNull(PlacePhotos.pick(taipei101, listOf(c("Taipei 101", 40.7, -74.0, "x.jpg"))))
        assertNull(PlacePhotos.pick(taipei101, listOf(c("Taipei 101", 25.034, 121.5645, "Taipei_101_logo.svg"))))
        assertNull(PlacePhotos.pick(taipei101, listOf(c("Taipei 101", 25.034, 121.5645, null))))
        // names compare without accents, punctuation or "(disambiguation)"
        val gion = Place(tripId = 1, name = "Gion")
        assertEquals("Gion (Kyoto)", PlacePhotos.pick(gion, listOf(c("Gion (Kyoto)", null, null, "Gion.jpg")))!!.title)
        assertTrue(PlacePhotos.similarity("Café de Flore", "Cafe de Flore") > 0.99)
        assertTrue(PlacePhotos.similarity("Shilin Night Market", "Shilin District") < 0.5)
    }

    @Test fun placePhotosFallBackToWikidataAndCommons() {
        val enEmpty = """{"batchcomplete":true}"""
        // spelling variants still match ("Longshan" vs the article's "Lungshan")
        assertTrue(PlacePhotos.similarity("Longshan Temple", "Bangka Lungshan Temple") >= 0.6)
        try {
            // a night market with no Wikipedia article or Wikidata image: Commons photos taken at the spot
            val market = Place(id = 20, tripId = 1, name = "Raohe Night Market", latitude = 25.0509, longitude = 121.5776, city = "Taipei", countryCode = "TW")
            PlacePhotos.httpOverride = { url ->
                when {
                    "commons.wikimedia.org" in url && "geosearch" in url -> """{"query":{"pages":[
                        {"title":"File:Songshan Ciyou Temple gate.jpg","coordinates":[{"lat":25.0512,"lon":121.5779}],"imageinfo":[{"thumburl":"https://upload.wikimedia.org/a.jpg","mime":"image/jpeg"}]},
                        {"title":"File:Raohe Street Night Market entrance 2019.jpg","coordinates":[{"lat":25.0507,"lon":121.5770}],"imageinfo":[{"thumburl":"https://upload.wikimedia.org/raohe.jpg","mime":"image/jpeg"}]},
                        {"title":"File:Raohe map.svg","coordinates":[{"lat":25.0509,"lon":121.5776}],"imageinfo":[{"thumburl":"https://upload.wikimedia.org/m.png","mime":"image/svg+xml"}]}]}}"""
                    "wbsearchentities" in url -> """{"search":[]}"""
                    else -> enEmpty
                }
            }
            val f = PlacePhotos.find(market, "Taiwan")!!
            assertEquals("https://upload.wikimedia.org/raohe.jpg", f.imageUrl)
            assertEquals("Wikimedia Commons", f.credit)

            // a landmark found through its Wikidata item (image property), checked against the pin
            val temple = Place(id = 21, tripId = 1, name = "Longshan Temple", latitude = 25.0372, longitude = 121.4999, countryCode = "TW")
            PlacePhotos.httpOverride = { url ->
                when {
                    "wbsearchentities" in url -> """{"search":[{"id":"Q1"},{"id":"Q2"}]}"""
                    "wbgetentities" in url -> """{"entities":{
                        "Q1":{"labels":{"en":{"value":"Longshan Temple"}},"claims":{"P18":[{"mainsnak":{"datavalue":{"value":"Longshan Temple Lukang.jpg"}}}],
                              "P625":[{"mainsnak":{"datavalue":{"value":{"latitude":24.05,"longitude":120.43}}}}]}},
                        "Q2":{"labels":{"en":{"value":"Bangka Lungshan Temple"}},"aliases":{"en":[{"value":"Longshan Temple"}]},
                              "claims":{"P18":[{"mainsnak":{"datavalue":{"value":"Lungshan Temple of Manka.jpg"}}}],
                              "P625":[{"mainsnak":{"datavalue":{"value":{"latitude":25.0372,"longitude":121.4999}}}}]}}}}"""
                    else -> enEmpty
                }
            }
            val t = PlacePhotos.find(temple, "Taiwan")!!
            // the same-named temple 140 km away (Lukang) is skipped
            assertEquals("https://commons.wikimedia.org/wiki/Special:FilePath/Lungshan_Temple_of_Manka.jpg?width=1000", t.imageUrl)

            // nothing anywhere → null ("no photo", retried after a week); offline → error, so nothing is remembered
            PlacePhotos.httpOverride = { url -> if ("wbsearchentities" in url) """{"search":[]}""" else enEmpty }
            assertNull(PlacePhotos.find(market, "Taiwan"))
            PlacePhotos.httpOverride = { throw java.io.IOException("offline") }
            assertTrue(runCatching { PlacePhotos.find(market, "Taiwan") }.isFailure)
        } finally { PlacePhotos.httpOverride = null }
    }

    @Test fun weatherIgnoresFarAwayHotelMatchesAndUsesMainCity() = runBlocking {
        assertEquals("Taipei", GeoCache.mainCity(ctx, "TW")!!.label)
        assertEquals("Tokyo", GeoCache.mainCity(ctx, "jp")!!.label)

        val prefs = ctx.getSharedPreferences("wanderlust_geocache", android.content.Context.MODE_PRIVATE)
        // an old (v1) cache with the centre-of-Taiwan answer is thrown away…
        prefs.edit().clear().putString("taiwan", "23.6|120.9|Taiwan|TW").apply()
        GeoCache(ctx)
        assertNull(prefs.getString("taiwan", null))
        // …and "Brick Hotel" matching a hotel in London must not move Taiwan's weather to London
        prefs.edit().putString("taiwan", "25.033|121.5654|Taipei|TW")
            .putString("brick hotel, taiwan", "51.52|-0.07|London|GB").putString("brick hotel", "51.52|-0.07|London|GB").apply()
        val trip = Trip(id = 1, name = "Taiwan", destination = "Taiwan", startDate = day, endDate = day.plusDays(1))
        val londonHotel = hotel.copy(address = "")
        val locs = Weather.locateDays(TripFull(trip, lodgings = listOf(londonHotel)), listOf(day), GeoCache(ctx))
        assertEquals("Taipei", locs.getValue(day).label)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OneWeatherPerCityTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<WanderlustApp>()

    @Test fun kaohsiungShowsOneTemperaturePerDay() = runBlocking {
        val d22 = LocalDate.now().plusDays(7)
        val trip = Trip(id = 1, name = "Taiwan", destination = "Taiwan", startDate = d22, endDate = d22.plusDays(1))
        // three Kaohsiung stops in different ~10 km forecast cells, with the city written two ways
        val places = listOf(
            Place(id = 1, tripId = 1, name = "Pier-2 Art Center", city = "Kaohsiung", latitude = 22.6203, longitude = 120.2819, visitAt = d22.atTime(10, 0)),
            Place(id = 2, tripId = 1, name = "Lotus Pond", city = "Kaohsiung City", latitude = 22.6817, longitude = 120.2943, visitAt = d22.atTime(14, 0)),
            Place(id = 3, tripId = 1, name = "Cijin Island", city = "Kaohsiung", latitude = 22.6125, longitude = 120.2669, visitAt = d22.plusDays(1).atTime(10, 0)),
            Place(id = 4, tripId = 1, name = "Dragon Tiger Pagodas", city = "Kaohsiung", latitude = 22.6810, longitude = 120.2950, visitAt = d22.plusDays(1).atTime(15, 0)),
        )
        // fake forecast: a different temperature in every grid cell, so any mix-up shows
        Weather.fetchOverride = { l, from, end ->
            generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }
                .associateWith { d -> com.wanderlust.app.weather.DayWeather(d, 1, 20 + l.lat * 10 % 7, 15.0, 10, false) }
        }
        try {
            val w = Weather.forTrip(ctx, TripFull(trip, places = places))
            for (d in listOf(d22, d22.plusDays(1))) {
                val spots = w.spotsOn(d)
                assertEquals("one Kaohsiung spot on $d", 1, spots.size)
                val t = spots[0].weather.maxC
                // every place badge and the day's headline agree with the chip
                places.filter { it.visitAt!!.toLocalDate() == d }.forEach { assertEquals(t, w.places.getValue(it.id).maxC, 0.0) }
                assertEquals(t, w.days.getValue(d).maxC, 0.0)
            }
            assertEquals(Weather.cityKey("Kaohsiung City"), Weather.cityKey("kaohsiung"))
        } finally { Weather.fetchOverride = null }
    }

    @Test fun everyCityGetsTheWholeTripForecast() = runBlocking {
        val start = LocalDate.now().plusDays(1)
        val end = start.plusDays(6)
        val trip = Trip(id = 1, name = "Taiwan", destination = "Taiwan", startDate = start, endDate = end)
        val places = listOf(
            Place(id = 1, tripId = 1, name = "Pier-2 Art Center", city = "Kaohsiung", latitude = 22.6203, longitude = 120.2819, visitAt = start.atTime(10, 0)),
            Place(id = 2, tripId = 1, name = "Lotus Pond", city = "Kaohsiung City", latitude = 22.6817, longitude = 120.2943, visitAt = start.plusDays(1).atTime(10, 0)),
            Place(id = 3, tripId = 1, name = "Alishan Forest", city = "Alishan", latitude = 23.5100, longitude = 120.8050, visitAt = start.plusDays(3).atTime(9, 0)),
            Place(id = 4, tripId = 1, name = "Taipei 101", city = "Taipei", latitude = 25.0340, longitude = 121.5645, visitAt = start.plusDays(5).atTime(11, 0)),
        )
        Weather.fetchOverride = { l, from, until ->
            generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(until) }
                .associateWith { d -> com.wanderlust.app.weather.DayWeather(d, 1, 30 - (l.lat - 22) * 5, 15.0, 10, false) }
        }
        try {
            val w = Weather.forTrip(ctx, TripFull(trip, places = places))
            val cities = w.cityForecasts()
            assertEquals(listOf("Kaohsiung", "Alishan", "Taipei"), cities.map { it.label })
            val dates = generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.toList()
            cities.forEach { c -> assertEquals("${c.label} covers every trip date", dates, c.days.map { it.date }) }
            // a day with nothing planned counts as staying where you were the day before
            assertEquals(setOf(start, start.plusDays(1), start.plusDays(2)), cities[0].visiting)
            assertEquals(listOf("Pier-2 Art Center", "Lotus Pond"), cities[0].places)
            assertEquals(setOf(start.plusDays(3), start.plusDays(4)), cities[1].visiting)
            // Alishan's numbers are Alishan's, not Kaohsiung's, on every date
            assertEquals(cities[1].days.first().maxC, cities[1].days.last().maxC, 0.0)
            assertTrue(cities[1].days.first().maxC < cities[0].days.first().maxC)
            // the per-day chips still agree with the city forecast on the days you're there
            assertEquals(cities[1].days[3].maxC, w.spotsOn(start.plusDays(3)).single().weather.maxC, 0.0)
        } finally { Weather.fetchOverride = null }
    }

    @Test fun iconIsTheMainWeatherNotTheWorstHour() {
        // sunny day with a 2-hour shower: sunny, not 🌧️
        assertEquals(0, Weather.mainCode(List(8) { 0 } + listOf(61, 61) + listOf(2, 2)))
        // a properly wet afternoon: rain
        assertEquals(61, Weather.mainCode(List(5) { 3 } + List(4) { 61 } + List(3) { 0 }))
        // one thunderstorm hour doesn't beat 3 hours of showers
        assertEquals(80, Weather.mainCode(listOf(80, 80, 80, 95) + List(8) { 2 }))
        // ties go to the cloudier sky
        assertEquals(3, Weather.mainCode(List(6) { 1 } + List(6) { 3 }))
    }

    @Test fun rainChanceIsTheDaytimeAverage() {
        val hours = (0..23).map { "\"2026-12-22T%02d:00\"".format(it) }
        // 90% only from 14:00 to 15:59, 0% otherwise; the worst hour is a shower
        val probs = (0..23).map { if (it in 14..15) 90 else 0 }
        val codes = (0..23).map { if (it in 14..15) 61 else 1 }
        val json = org.json.JSONObject("""{"daily":{"time":["2026-12-22"],"weather_code":[61],"temperature_2m_max":[24.0],"temperature_2m_min":[18.0],
            "precipitation_probability_max":[90]},"hourly":{"time":$hours,"weather_code":$codes,"precipitation_probability":$probs}}""")
        val d = Weather.parse(json, typical = false).single()
        assertEquals(1, d.code)
        assertEquals(15, d.rainChance) // 180 / 12 daytime hours, not the 90% peak
    }

    @Test fun mountainStopsGetTheirOwnForecast() = runBlocking {
        val start = LocalDate.now().plusDays(1)
        val trip = Trip(id = 1, name = "Taiwan", destination = "Taiwan", startDate = start, endDate = start.plusDays(1))
        // same township name, ~8 km apart, 1,900 m apart in height
        val places = listOf(
            Place(id = 1, tripId = 1, name = "Fenqihu", city = "Alishan", latitude = 23.5050, longitude = 120.6950, visitAt = start.atTime(10, 0)),
            Place(id = 2, tripId = 1, name = "Alishan Forest", city = "Alishan", latitude = 23.5100, longitude = 120.8050, visitAt = start.plusDays(1).atTime(9, 0)),
        )
        val asked = mutableListOf<Double?>()
        Elevation.testOverride = { pts -> pts.associate { Elevation.key(it) to if (it.lon > 120.75) 2200.0 else 1400.0 } }
        Weather.fetchOverride = { l, from, until ->
            synchronized(asked) { asked += l.elevation }
            generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(until) }
                .associateWith { d -> com.wanderlust.app.weather.DayWeather(d, 1, 30 - (l.elevation ?: 0.0) / 150, 10.0, 10, false) }
        }
        try {
            val w = Weather.forTrip(ctx, TripFull(trip, places = places))
            assertTrue("forecast asked for each height", asked.containsAll(listOf(1400.0, 2200.0)))
            assertTrue("the forest is colder", w.places.getValue(2).maxC < w.places.getValue(1).maxC)
            val cities = w.cityForecasts()
            assertEquals(listOf("Alishan", "Alishan · 2,200 m"), cities.map { it.label })
        } finally { Weather.fetchOverride = null; Elevation.testOverride = null }
    }
}
