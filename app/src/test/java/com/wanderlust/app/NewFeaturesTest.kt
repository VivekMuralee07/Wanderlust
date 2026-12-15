package com.wanderlust.app

import androidx.test.core.app.ApplicationProvider
import com.wanderlust.app.data.Expense
import com.wanderlust.app.data.ItineraryItem
import com.wanderlust.app.data.Place
import com.wanderlust.app.data.Transport
import com.wanderlust.app.data.TravelDocument
import com.wanderlust.app.data.TravelRepository
import com.wanderlust.app.data.Trip
import com.wanderlust.app.data.TripFull
import com.wanderlust.app.domain.Directions
import com.wanderlust.app.domain.EventKind
import com.wanderlust.app.domain.ItineraryBuilder
import com.wanderlust.app.domain.Split
import com.wanderlust.app.facts.CountryFactsBook
import com.wanderlust.app.facts.TimeZones
import com.wanderlust.app.memories.GalleryPhoto
import com.wanderlust.app.memories.PhotoMatcher
import com.wanderlust.app.reminders.ReminderScheduler
import com.wanderlust.app.stats.StatsCalculator
import com.wanderlust.app.ui.trips.moved
import com.wanderlust.app.vault.DocumentAlerts
import com.wanderlust.app.widget.TodayPlan
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NewFeaturesTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<WanderlustApp>()
    private val d0 = LocalDate.of(2026, 12, 22)

    // ---------------------------------------------------------------- directions
    @Test fun directionsBetweenStops() {
        val temple = Place(id = 1, tripId = 1, name = "Longshan Temple", latitude = 25.0372, longitude = 121.4999)
        val market = Place(id = 2, tripId = 1, name = "Ximending", latitude = 25.0422, longitude = 121.5079)
        val tower = Place(id = 3, tripId = 1, name = "Taipei 101", latitude = 25.0340, longitude = 121.5645)
        val full = TripFull(Trip(id = 1, name = "T", startDate = d0, endDate = d0), places = listOf(
            temple.copy(visitAt = d0.atTime(9, 0)), market.copy(visitAt = d0.atTime(11, 0)), tower.copy(visitAt = d0.atTime(17, 0))),
            itinerary = listOf(ItineraryItem(id = 9, tripId = 1, date = d0, time = LocalTime.of(10, 0), title = "Tea near Longshan Temple")))
        val events = ItineraryBuilder.build(full).days.first().events
        val legs = Directions.legs(events, full.places)
        // temple → tea at the temple: same spot, no leg; tea → Ximending: short walk; Ximending → Taipei 101: ride
        assertNull(legs[1])
        assertTrue(legs[2]!!.walk)
        assertTrue(!legs[3]!!.walk && legs[3]!!.minutes in 15..40)
        assertTrue(Directions.mapsUrl(events[3], full.places, "Taipei").contains("25.034%2C121.5645"))
        // an activity with no matching place falls back to a text search
        val e = events[1].copy(title = "Dinner somewhere nice")
        assertTrue(Directions.mapsUrl(e, emptyList(), "Taipei").contains("Dinner+somewhere+nice"))
    }

    // ---------------------------------------------------------------- reminders
    @Test fun airportLeadAndActions() {
        val now = LocalDateTime.of(2026, 12, 1, 12, 0)
        val trip = Trip(id = 1, name = "Taiwan", destination = "Taipei", startDate = d0, endDate = d0.plusDays(5))
        val flight = Transport(id = 5, tripId = 1, type = "PLANE", name = "EVA Air", flightNumber = "BR 18", toCode = "TPE", departure = LocalDateTime.of(2026, 12, 21, 23, 30))
        val r = ReminderScheduler.plan(listOf(trip), listOf(flight), emptyList(), now, airportLeadHours = 4)
        assertEquals(LocalDateTime.of(2026, 12, 21, 19, 30), r.first { it.key == "tr-5-leave" }.at)
        val checkin = r.first { it.key == "tr-5-checkin" }
        assertEquals(listOf("Check in", "Show ticket"), checkin.actions.map { it.label })
        assertTrue(checkin.actions[0].url!!.contains("EVA+Air+online+check-in"))
    }

    // ---------------------------------------------------------------- document vault
    @Test fun documentChecks() {
        val today = LocalDate.of(2026, 10, 1)
        val trip = Trip(id = 1, name = "Japan", destination = "Kyoto, Japan", startDate = LocalDate.of(2026, 12, 22), endDate = LocalDate.of(2026, 12, 30))
        val passport = TravelDocument(id = 1, type = "PASSPORT", expires = LocalDate.of(2027, 3, 1))
        val insurance = TravelDocument(id = 2, type = "INSURANCE", expires = LocalDate.of(2026, 12, 25))
        val visaElsewhere = TravelDocument(id = 3, type = "VISA", country = "TH", expires = LocalDate.of(2026, 11, 1))
        val visaJapan = TravelDocument(id = 4, type = "VISA", country = "JP", expires = LocalDate.of(2026, 12, 1))
        val issues = DocumentAlerts.tripIssues(listOf(passport, insurance, visaElsewhere, visaJapan), listOf(trip), today)
        assertEquals(DocumentAlerts.Level.WARN, issues.first { it.doc.id == 1L }.level) // < 6 months after the trip
        assertEquals(DocumentAlerts.Level.BAD, issues.first { it.doc.id == 2L }.level)  // ends during the trip
        assertTrue(issues.none { it.doc.id == 3L })                                    // a Thai visa doesn't matter for Japan
        assertTrue(issues.first { it.doc.id == 4L }.message.contains("before"))
        assertEquals(DocumentAlerts.Level.WARN, DocumentAlerts.status(insurance, today.plusDays(30)).first)
        assertEquals(DocumentAlerts.Level.BAD, DocumentAlerts.status(visaElsewhere, today.plusDays(60)).first)
        val rem = DocumentAlerts.reminders(listOf(passport), listOf(trip), today.atTime(8, 0))
        assertTrue(rem.any { it.key == "doc-1-90" && it.at == LocalDate.of(2026, 12, 1).atTime(9, 0) })
        assertTrue(rem.any { it.key == "doctrip-1-1-14" })
        assertEquals("•••••789", com.wanderlust.app.vault.maskNumber("Z1234789"))
    }

    // ---------------------------------------------------------------- quick facts
    @Test fun countryFacts() {
        val book = CountryFactsBook.all(ctx)
        assertTrue(book.size > 100)
        val jp = book.getValue("JP"); val inn = book.getValue("IN"); val gb = book.getValue("GB"); val us = book.getValue("US")
        assertEquals("110", jp.mainNumber)
        assertTrue(jp.leftHandTraffic)
        assertTrue(CountryFactsBook.adapterAdvice(inn, gb).startsWith("You’ll need a plug adapter"))
        assertTrue(CountryFactsBook.adapterAdvice(us, jp).contains("no adapter needed"))
        assertTrue(CountryFactsBook.adapterAdvice(inn, us).contains("Voltage"))
        assertEquals("JPY", CountryFactsBook.currencyOf("JP"))
        assertEquals(ZoneId.of("Asia/Tokyo"), TimeZones.pick("JP", emptyList()))
        assertEquals("America/Los_Angeles", TimeZones.pick("US", listOf("Los Angeles"))?.id)
        assertNull(TimeZones.pick("US", listOf("Nowhere")))
        assertEquals("UTC+5:30", TimeZones.utc(19800))
    }

    // ---------------------------------------------------------------- packing list parsing
    @Test fun packingParse() {
        val raw = """{"items":[{"list":"Clothing","name":"Rain jacket","why":"Showers forecast"},{"list":"Nope","name":"Plug adapter (type A)","why":""},{"list":"Clothing","name":"rain jacket","why":""}]}"""
        val s = com.wanderlust.app.ai.PlanSchema.parsePacking(raw)
        assertEquals(2, s.size)
        assertEquals("Gear", s[1].list)
    }

    // ---------------------------------------------------------------- reordering
    @Test fun reorderAndMove(): Unit = runBlocking {
        val repo = ctx.container.repo
        val t = repo.saveTrip(Trip(name = "R", startDate = d0, endDate = d0.plusDays(2)))
        val a = repo.saveItinerary(ItineraryItem(tripId = t, date = d0, time = LocalTime.of(9, 0), title = "A"))
        val b = repo.saveItinerary(ItineraryItem(tripId = t, date = d0, time = LocalTime.of(12, 0), title = "B"))
        val c = repo.saveItinerary(ItineraryItem(tripId = t, date = d0, time = null, title = "C"))
        suspend fun order(date: LocalDate) = ItineraryBuilder.build(repo.tripFullOnceBlocking(t)).days.first { it.date == date }.events.map { it.title }
        assertEquals(listOf("A", "B", "C"), order(d0))
        repo.reorderDay(t, d0, listOf(c, a, b))
        assertEquals(listOf("C", "A", "B"), order(d0))
        // a new 10:00 activity slots in after A on a hand-ordered day
        repo.saveItinerary(ItineraryItem(tripId = t, date = d0, time = LocalTime.of(10, 0), title = "D"))
        assertEquals(listOf("C", "A", "D", "B"), order(d0))
        // move B to the next day; today stays in order
        repo.moveItinerary(repo.itineraryItem(b)!!, d0.plusDays(1))
        assertEquals(listOf("C", "A", "D"), order(d0))
        assertEquals(listOf("B"), order(d0.plusDays(1)))
        assertEquals(listOf(3, 1, 2), listOf(1, 2, 3).moved(2, 0))
        // places are slotted in by time on a hand-ordered day
        val events = ItineraryBuilder.orderDay(listOf(
            ItineraryBuilder.build(repo.tripFullOnceBlocking(t)).days.first().events,
            listOf(com.wanderlust.app.domain.TimelineEvent(EventKind.PLACE, LocalTime.of(9, 30), null, "📍", "P")),
        ).flatten())
        assertEquals(listOf("C", "A", "P", "D"), events.map { it.title })
    }

    private suspend fun TravelRepository.tripFullOnceBlocking(id: Long) = tripFullOnce(id)!!

    // ---------------------------------------------------------------- splitting
    @Test fun splitBills() {
        fun e(amount: Double, paidBy: String = "", split: String = "*") =
            Expense(tripId = 1, title = "x", amount = amount, currency = "INR", amountHome = amount, homeCurrency = "INR", date = d0, paidBy = paidBy, splitWith = split)
        val s = Split.summarize(listOf(e(3000.0), e(900.0, paidBy = "Asha"), e(500.0, split = ""), e(600.0, paidBy = "Ravi", split = "You,Ravi")), listOf("Asha", "Ravi"))
        // You: paid 3500, share 1000+300+500+300 = 2100 → +1400
        assertEquals(1400.0, s.balances.getValue("You"), 0.01)
        assertEquals(2100.0, s.shares.getValue("You"), 0.01)
        assertEquals(0.0, s.balances.values.sum(), 0.01)
        assertEquals(1400.0, s.transfers.filter { it.to == "You" }.sumOf { it.amount }, 0.01)
        assertTrue(s.transfers.all { it.amount > 0 })
    }

    // ---------------------------------------------------------------- today widget
    @Test fun todaySnapshot() {
        val full = TripFull(Trip(id = 3, name = "T", destination = "Taipei", startDate = d0, endDate = d0.plusDays(3)), itinerary = listOf(
            ItineraryItem(id = 1, tripId = 3, date = d0.plusDays(1), time = LocalTime.of(9, 0), title = "Breakfast"),
            ItineraryItem(id = 2, tripId = 3, date = d0.plusDays(1), time = LocalTime.of(14, 0), title = "Taipei 101"),
            ItineraryItem(id = 3, tripId = 3, date = d0.plusDays(1), time = LocalTime.of(19, 0), title = "Night market")))
        val s = TodayPlan.snapshot(full, d0.plusDays(1).atTime(11, 0))!!
        assertEquals("Day 2", s.dayLabel)
        assertEquals("Taipei 101", s.next!!.title)
        assertEquals(listOf("Night market"), s.later.map { it.title })
        assertTrue(TodayPlan.snapshot(full, d0.plusDays(1).atTime(22, 0))!!.doneForToday)
        assertEquals("Starts tomorrow", TodayPlan.snapshot(full, d0.minusDays(1).atTime(9, 0))!!.dayLabel)
    }

    // ---------------------------------------------------------------- gallery matching
    @Test fun photoMatching() {
        val places = listOf(Place(id = 1, tripId = 1, name = "Taipei 101", latitude = 25.0340, longitude = 121.5645),
            Place(id = 2, tripId = 1, name = "Longshan Temple", latitude = 25.0372, longitude = 121.4999))
        assertEquals("Taipei 101", PhotoMatcher.nearestPlace(25.0335, 121.5650, places)?.name)
        assertNull(PhotoMatcher.nearestPlace(25.10, 121.70, places))
        val uri = android.net.Uri.parse("content://x/1")
        val photos = listOf(GalleryPhoto(1, uri, d0.minusDays(1).atTime(23, 0)), GalleryPhoto(2, uri, d0.atTime(10, 0)), GalleryPhoto(3, uri, d0.plusDays(1).atTime(8, 0)))
        val byDay = PhotoMatcher.byTripDay(photos, d0, d0.plusDays(3))
        assertEquals(listOf(d0, d0.plusDays(1)), byDay.keys.toList())
    }

    // ---------------------------------------------------------------- stats
    @Test fun stats() {
        val t1 = TripFull(Trip(id = 1, name = "Japan", destination = "Kyoto", startDate = LocalDate.of(2026, 3, 1), endDate = LocalDate.of(2026, 3, 8)),
            transports = listOf(Transport(id = 1, tripId = 1, type = "PLANE"), Transport(id = 2, tripId = 1, type = "TRAIN")),
            places = listOf(Place(tripId = 1, name = "a", countryCode = "jp", city = "Kyoto", visited = true), Place(tripId = 1, name = "b", countryCode = "JP", city = "kyoto")),
            expenses = listOf(Expense(tripId = 1, title = "a", amount = 1.0, currency = "INR", amountHome = 5000.0, homeCurrency = "INR", date = LocalDate.of(2026, 3, 2), category = "FOOD"),
                Expense(tripId = 1, title = "b", amount = 1.0, currency = "INR", amountHome = 900.0, homeCurrency = "INR", date = LocalDate.of(2026, 3, 3), category = "LODGING")))
        val t2 = TripFull(Trip(id = 2, name = "NYE", startDate = LocalDate.of(2026, 12, 30), endDate = LocalDate.of(2027, 1, 3)))
        val s = StatsCalculator.compute("My 2026", "Year", listOf(t1, t2), "INR", mapOf(1L to 5800.0, 2L to 450.0), 2026,
            listOf(com.wanderlust.app.data.VisitedCountry(countryCode = "TW", name = "Taiwan", year = 2026), com.wanderlust.app.data.VisitedCountry(countryCode = "FR", name = "France", year = 2019)))
        assertEquals(7 + 2, s.nights)            // NYE trip: only 2 nights fall in 2026
        assertEquals(listOf("JP", "TW"), s.countries)
        assertEquals(1, s.cities)
        assertEquals(5800.0, s.kmFlown!!, 0.1)
        assertEquals(450.0, s.kmOverland!!, 0.1)
        assertEquals(LocalDate.of(2026, 3, 2), s.priciestDay!!.first)
        assertEquals("FOOD", s.topCategory)
        val card = com.wanderlust.app.stats.StatsCard.render(ctx, s, com.wanderlust.app.ui.theme.palette(2).colors)
        assertTrue(card.length() > 10_000)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DocumentGroupingTest {
    @Test fun passportWarningsAreMerged() {
        val today = LocalDate.of(2026, 10, 1)
        val trips = listOf(
            Trip(id = 1, name = "a", destination = "Kyoto", startDate = LocalDate.of(2026, 12, 22), endDate = LocalDate.of(2026, 12, 30)),
            Trip(id = 2, name = "b", destination = "Lisbon", startDate = LocalDate.of(2027, 1, 22), endDate = LocalDate.of(2027, 1, 30)))
        val issues = DocumentAlerts.tripIssues(listOf(TravelDocument(id = 1, type = "PASSPORT", expires = LocalDate.of(2027, 3, 1))), trips, today)
        assertEquals(2, issues.size)
        val g = DocumentAlerts.grouped(issues)
        assertEquals(1, g.size)
        assertTrue(g[0].second.contains("trips to Kyoto and Lisbon"))
    }
}
