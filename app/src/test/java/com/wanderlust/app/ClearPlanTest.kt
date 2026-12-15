package com.wanderlust.app

import androidx.test.core.app.ApplicationProvider
import com.wanderlust.app.ai.ActivityDraft
import com.wanderlust.app.ai.PlanDraft
import com.wanderlust.app.data.Attachment
import com.wanderlust.app.data.Expense
import com.wanderlust.app.data.ItineraryItem
import com.wanderlust.app.data.JournalEntry
import com.wanderlust.app.data.Lodging
import com.wanderlust.app.data.OwnerType
import com.wanderlust.app.data.Place
import com.wanderlust.app.data.TravelRepository
import com.wanderlust.app.data.Trip
import com.wanderlust.app.domain.PlanSaver
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ClearPlanTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<WanderlustApp>()
    private val d = LocalDate.of(2026, 12, 23)

    private suspend fun seed(): Long {
        val repo = ctx.container.repo
        val tid = repo.saveTrip(Trip(name = "Taiwan", startDate = d, endDate = d.plusDays(5)))
        repo.saveItinerary(ItineraryItem(tripId = tid, date = d, title = "Night market"))
        repo.saveItinerary(ItineraryItem(tripId = tid, date = d, title = "Tea house"))
        repo.savePlace(Place(tripId = tid, name = "Taipei 101"))
        val lid = repo.saveLodging(Lodging(tripId = tid, name = "Grand Hyatt"))
        val ticket = File(ctx.filesDir, "attachments").apply { mkdirs() }.resolve("hotel.pdf").apply { writeText("pdf") }
        repo.addAttachment(Attachment(tripId = tid, ownerType = OwnerType.LODGING, ownerId = lid, name = "hotel.pdf", filePath = ticket.path, mimeType = "application/pdf"))
        repo.saveExpense(Expense(tripId = tid, title = "Dinner", amount = 500.0, currency = "TWD", amountHome = 1300.0, homeCurrency = "INR", date = d))
        repo.saveJournal(JournalEntry(tripId = tid, date = d, title = "Day 1"))
        return tid
    }

    @Test fun clearsOnlyWhatWasChosen(): Unit = runBlocking {
        val repo = ctx.container.repo
        val tid = seed()
        repo.clearPlan(tid, TravelRepository.ClearChoice()) // default: activities + places
        var f = repo.tripFullOnce(tid)!!
        assertEquals(0, f.itinerary.size); assertEquals(0, f.places.size)
        assertEquals(1, f.lodgings.size); assertEquals(1, f.expenses.size); assertEquals(1, f.journal.size)

        repo.clearPlan(tid, TravelRepository.ClearChoice(activities = false, places = false, lodgings = true))
        f = repo.tripFullOnce(tid)!!
        assertEquals(0, f.lodgings.size)
        assertTrue(f.attachments.isEmpty())                  // hotel ticket removed with its booking
        assertEquals(1, f.expenses.size); assertEquals(1, f.journal.size)
    }

    @Test fun reimportReplacesThePlan(): Unit = runBlocking {
        val app = ctx.container
        val tid = seed()
        val plan = PlanDraft("Taiwan", null, null, emptyList(), emptyList(), emptyList(),
            listOf(ActivityDraft(0, d.plusDays(1), null, null, "Taroko Gorge tour", "🥾", "")))
        PlanSaver.save(app, tid, plan, emptyList(), replace = TravelRepository.ClearChoice())
        val f = app.repo.tripFullOnce(tid)!!
        assertEquals(listOf("Taroko Gorge tour"), f.itinerary.map { it.title })
        assertEquals(0, f.places.size)
        assertEquals(1, f.lodgings.size) // bookings kept by default
    }
}
