package com.wanderlust.app.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.io.File
import java.time.LocalDate

class TravelRepository(private val dao: TravelDao, private val files: FileStore) {

    val trips: Flow<List<Trip>> = dao.trips()
    val allTransports = dao.allTransports()
    val allLodgings = dao.allLodgings()
    val allPlaces = dao.allPlaces()
    val allItinerary = dao.allItinerary()
    fun recentMemories(limit: Int = 20) = dao.recentMemories(limit)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun tripFull(id: Long): Flow<TripFull?> = dao.trip(id).flatMapLatest { trip ->
        if (trip == null) flowOf(null) else {
            val a = combine(dao.transports(id), dao.lodgings(id), dao.places(id), dao.itinerary(id)) { t, l, p, i ->
                TripFull(trip, t, l, p, i)
            }
            val b = combine(dao.checklist(id), dao.journal(id), dao.attachments(id), dao.memories(id), dao.expenses(id)) { c, j, at, m, ex ->
                arrayOf(c, j, at, m, ex)
            }
            combine(a, b) { full, rest ->
                @Suppress("UNCHECKED_CAST")
                full.copy(
                    checklist = rest[0] as List<ChecklistItem>,
                    journal = rest[1] as List<JournalEntry>,
                    attachments = rest[2] as List<Attachment>,
                    memories = rest[3] as List<Memory>,
                    expenses = rest[4] as List<Expense>,
                )
            }
        }
    }

    suspend fun tripFullOnce(id: Long): TripFull? = tripFull(id).first()

    suspend fun tripsOnce() = dao.tripsOnce()

    // ---- Trips
    suspend fun saveTrip(t: Trip): Long = if (t.id == 0L) dao.insertTrip(t) else { dao.updateTrip(t); t.id }
    suspend fun trip(id: Long) = dao.tripOnce(id)
    suspend fun deleteTrip(t: Trip) {
        // remove files we own, then cascade-delete rows
        tripFullOnce(t.id)?.let { full ->
            full.attachments.forEach { File(it.filePath).delete() }
            full.memories.forEach { File(it.filePath).delete() }
            full.journal.mapNotNull { it.photoPath }.forEach { File(it).delete() }
        }
        t.coverPath?.let { File(it).delete() }
        dao.deleteTrip(t)
    }

    // ---- Bookings
    suspend fun transport(id: Long) = dao.transport(id)
    suspend fun saveTransport(t: Transport) = dao.upsertTransport(t)
    suspend fun deleteTransport(t: Transport) {
        dao.attachmentsFor(OwnerType.TRANSPORT, t.id).forEach { deleteAttachment(it) }
        dao.deleteTransport(t)
    }

    suspend fun lodging(id: Long) = dao.lodging(id)
    suspend fun saveLodging(l: Lodging) = dao.upsertLodging(l)
    suspend fun deleteLodging(l: Lodging) {
        dao.attachmentsFor(OwnerType.LODGING, l.id).forEach { deleteAttachment(it) }
        dao.deleteLodging(l)
    }

    suspend fun attachmentsFor(type: String, ownerId: Long) = dao.attachmentsFor(type, ownerId)
    suspend fun addAttachment(a: Attachment) = dao.insertAttachment(a)
    suspend fun deleteAttachment(a: Attachment) {
        File(a.filePath).delete()
        dao.deleteAttachment(a)
    }

    // ---- Places
    suspend fun place(id: Long) = dao.place(id)
    suspend fun savePlace(p: Place) = dao.upsertPlace(p)
    suspend fun deletePlace(p: Place) = dao.deletePlace(p)

    // ---- Itinerary
    suspend fun itineraryItem(id: Long) = dao.itineraryItem(id)
    /**
     * Saves an activity. On a day the traveler has reordered by hand, a new (or moved) activity is slotted in
     * by its start time and the day is renumbered; otherwise days are simply ordered by time.
     */
    suspend fun saveItinerary(i: ItineraryItem): Long {
        val old = if (i.id != 0L) dao.itineraryItem(i.id) else null
        if (old != null && old.date == i.date) return dao.upsertItinerary(i)
        val day = dao.itineraryOn(i.tripId, i.date).filter { it.id != i.id }
        if (day.none { it.sortOrder > 0 }) return dao.upsertItinerary(i.copy(sortOrder = 0))
        val ordered = day.sortedWith(ITINERARY_ORDER).toMutableList()
        val at = if (i.time == null) ordered.size else ordered.indexOfFirst { it.time != null && it.time > i.time }.let { if (it < 0) ordered.size else it }
        val id = dao.upsertItinerary(i.copy(sortOrder = at + 1))
        ordered.add(at, i.copy(id = id))
        dao.updateItinerary(ordered.mapIndexedNotNull { n, it -> if (it.id == id) null else it.copy(sortOrder = n + 1) })
        return id
    }

    /** Puts a day's activities in the given order (ids not listed keep their place after the listed ones). */
    suspend fun reorderDay(tripId: Long, date: LocalDate, orderedIds: List<Long>) {
        val day = dao.itineraryOn(tripId, date)
        val byId = day.associateBy { it.id }
        val rest = day.filter { it.id !in orderedIds }.sortedWith(ITINERARY_ORDER)
        val ordered = orderedIds.mapNotNull { byId[it] } + rest
        dao.updateItinerary(ordered.mapIndexed { n, it -> it.copy(sortOrder = n + 1) })
    }

    /** Moves an activity to another day, keeping its time. */
    suspend fun moveItinerary(i: ItineraryItem, to: LocalDate) {
        if (i.date == to) return
        saveItinerary(i.copy(date = to))
        // the day it left keeps its custom order, renumbered without gaps
        val left = dao.itineraryOn(i.tripId, i.date)
        if (left.any { it.sortOrder > 0 }) dao.updateItinerary(left.sortedWith(ITINERARY_ORDER).mapIndexed { n, it -> it.copy(sortOrder = n + 1) })
    }
    suspend fun deleteItinerary(i: ItineraryItem) = dao.deleteItinerary(i)

    // ---- Checklist
    suspend fun saveChecklist(c: ChecklistItem) = dao.upsertChecklist(c)
    suspend fun deleteChecklist(c: ChecklistItem) = dao.deleteChecklist(c)

    // ---- Journal
    suspend fun journalEntry(id: Long) = dao.journalEntry(id)
    suspend fun saveJournal(j: JournalEntry) = dao.upsertJournal(j)
    suspend fun deleteJournal(j: JournalEntry) {
        j.photoPath?.let { File(it).delete() }
        dao.deleteJournal(j)
    }

    // ---- Memories
    suspend fun addMemory(m: Memory) = dao.insertMemory(m)
    suspend fun deleteMemory(m: Memory) {
        File(m.filePath).delete()
        dao.deleteMemory(m)
    }

    // ---- Expenses
    suspend fun expense(id: Long) = dao.expense(id)
    suspend fun saveExpense(e: Expense) = dao.upsertExpense(e)
    suspend fun deleteExpense(e: Expense) {
        e.receiptPath?.let { File(it).delete() }
        dao.deleteExpense(e)
    }

    // ---- Clear a trip's plan (e.g. before re-importing an itinerary with AI)
    data class ClearChoice(
        val activities: Boolean = true,
        val places: Boolean = true,
        val transports: Boolean = false,
        val lodgings: Boolean = false,
        val documents: Boolean = false,
    )

    /** Deletes the chosen parts of a trip's plan. Expenses, journal, checklist and photos are never touched. */
    suspend fun clearPlan(tripId: Long, choice: ClearChoice) {
        if (choice.activities) dao.clearItineraryItems(tripId)
        if (choice.places) dao.clearPlaces(tripId)
        val full = tripFullOnce(tripId) ?: return
        if (choice.transports) full.transports.forEach { deleteTransport(it) }
        if (choice.lodgings) full.lodgings.forEach { deleteLodging(it) }
        if (choice.documents) full.attachments.filter { it.ownerType == OwnerType.TRIP }.forEach { deleteAttachment(it) }
    }

    // ---- Document vault
    val documents = dao.documents()
    suspend fun documentsOnce() = dao.documentsOnce()
    suspend fun document(id: Long) = dao.document(id)
    suspend fun saveDocument(d: TravelDocument) = dao.upsertDocument(d)
    suspend fun deleteDocument(d: TravelDocument) {
        d.filePath?.let { File(it).delete() }
        dao.deleteDocument(d)
    }

    // ---- Gallery memories
    suspend fun memorySources(tripId: Long) = dao.memorySources(tripId).toSet()
    suspend fun memoriesOnce() = dao.memoriesOnce()
    suspend fun expensesOnce() = dao.expensesOnce()
    suspend fun placesOnce() = dao.placesOnce()

    // ---- Visited countries
    val visitedCountries = dao.visitedCountries()
    suspend fun saveCountry(c: VisitedCountry) = dao.upsertCountry(c)
    suspend fun deleteCountry(c: VisitedCountry) = dao.deleteCountry(c)

    // ---- Chat history
    suspend fun chatMessages() = dao.chatMessages()
    suspend fun addChat(m: ChatMessageEntity) = dao.insertChat(m)
    suspend fun clearChat() = dao.clearChat()

    suspend fun transportsOnce() = dao.transportsOnce()
    suspend fun lodgingsOnce() = dao.lodgingsOnce()

    /** Seeds a starter packing list, like AdventureLog's checklists. */
    suspend fun seedPackingList(tripId: Long) {
        listOf("Passport / ID", "Phone charger & adapter", "Travel insurance docs", "Medication",
            "Toiletries", "Comfortable shoes", "Headphones", "Copies of tickets").forEach {
            dao.upsertChecklist(ChecklistItem(tripId = tripId, listName = "Packing", name = it))
        }
    }

    fun fileStore() = files

    companion object {
        /** Order of activities within a day: hand-made order first, then start time. */
        val ITINERARY_ORDER: Comparator<ItineraryItem> = compareBy<ItineraryItem> { if (it.sortOrder > 0) it.sortOrder else Int.MAX_VALUE }
            .thenBy(nullsLast()) { it.time }.thenBy { it.id }

        fun tripStatus(trip: Trip, today: LocalDate = LocalDate.now()): TripStatus = when {
            trip.startDate == null -> TripStatus.PLANNING
            today.isBefore(trip.startDate) -> TripStatus.UPCOMING
            trip.endDate != null && today.isAfter(trip.endDate) -> TripStatus.PAST
            trip.endDate == null && today.isAfter(trip.startDate) -> TripStatus.PAST
            else -> TripStatus.ONGOING
        }
    }
}

enum class TripStatus { PLANNING, UPCOMING, ONGOING, PAST }
