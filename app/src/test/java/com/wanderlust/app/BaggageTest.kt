package com.wanderlust.app

import com.wanderlust.app.data.ChecklistItem
import com.wanderlust.app.data.Transport
import com.wanderlust.app.domain.Baggage
import com.wanderlust.app.domain.Baggage.Bag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BaggageTest {
    private fun bag(name: String) = Baggage.suggest(name).bag

    @Test fun safetyRules() {
        assertEquals(Bag.CABIN, bag("Power bank"))
        assertTrue(Baggage.suggest("Portable charger 20000mAh").must)
        assertEquals(Bag.CABIN, bag("Spare camera batteries"))
        assertTrue(Baggage.suggest("Spare camera batteries").must)
        assertEquals(Bag.CABIN, bag("JR Pass voucher"))
        assertEquals(Bag.CABIN, bag("Vape"))
        assertEquals(Bag.CHECKED, bag("Swiss Army knife"))
        assertEquals(Bag.CHECKED, bag("Scissors"))
        assertEquals(Bag.CHECKED, bag("Trekking poles"))
        assertTrue(Baggage.suggest("Multi-tool").must)
    }

    @Test fun suggestions() {
        assertEquals(Bag.CABIN, bag("Passport / ID"))
        assertEquals(Bag.CABIN, bag("Medication"))
        assertEquals(Bag.CABIN, bag("Laptop"))
        assertEquals(Bag.CABIN, bag("Phone charger & adapter"))
        assertEquals(Bag.CHECKED, bag("Toiletries"))
        assertEquals(Bag.CHECKED, bag("Sunscreen"))
        assertEquals(Bag.EITHER, bag("Comfortable shoes"))
        assertEquals(Bag.EITHER, bag("Notebook ideas")) // no false match on "book" / "ids"
    }

    @Test fun userChoiceAndConflicts() {
        val pb = ChecklistItem(tripId = 1, name = "Power bank", bag = "CHECKED")
        assertEquals(Bag.CHECKED, Baggage.bagOf(pb))
        assertNotNull(Baggage.conflict(pb))
        assertNull(Baggage.conflict(pb.copy(bag = "")))
        val shoes = ChecklistItem(tripId = 1, name = "Shoes", bag = "CABIN")
        assertEquals(Bag.CABIN, Baggage.bagOf(shoes))
        assertNull(Baggage.conflict(shoes))
        assertTrue(Baggage.isPackingList("Packing")); assertTrue(!Baggage.isPackingList("To-do"))
    }

    @Test fun airlines() {
        fun t(no: String, name: String = "") = Transport(tripId = 1, type = "PLANE", flightNumber = no, name = name)
        assertEquals("EVA Air", Baggage.airlineFor(t("BR 18"))?.name)
        assertEquals("IndiGo", Baggage.airlineFor(t("6E2041"))?.name)
        assertEquals("Air India", Baggage.airlineFor(t("AI-310"))?.name)
        assertEquals("Emirates", Baggage.airlineFor(t("", "Emirates"))?.name)
        assertNull(Baggage.airlineFor(t("ZZ 1")))
        assertNotNull(Baggage.airlineFor(t("BR 18"))!!.powerBank)
        assertEquals("2 pieces", Baggage.ticketAllowance(t("BR 18").copy(notes = "Economy · Baggage 2PC")))
        assertEquals("1 × 23 kg", Baggage.ticketAllowance(t("BR 18").copy(notes = "Baggage 1x23kg")))
        assertEquals("30 kg", Baggage.ticketAllowance(t("BR 18").copy(notes = "Baggage 30 kg")))
        val rules = Baggage.rulesFor(listOf(t("BR 18"), t("BR 17"), Transport(tripId = 1, type = "TRAIN", flightNumber = "N 1")))
        assertEquals(1, rules.size)
        assertEquals("EVA Air · BR 18, BR 17", rules[0].label)
    }
}
