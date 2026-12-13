package com.wanderlust.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.wanderlust.app.ai.PlanSchema
import com.wanderlust.app.ai.SourceFile
import com.wanderlust.app.data.Trip
import com.wanderlust.app.expenses.ExpenseSaver
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExpenseImportTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<WanderlustApp>()

    private val json = """
        {"expenses":[
          {"source_file":0,"merchant":"Din Tai Fung","total":1350,"currency":"twd","date":"2026-12-23","category":"FOOD","notes":"Dinner for 2"},
          {"source_file":1,"merchant":"Grand Hyatt Taipei","total":36000,"currency":"TWD","date":"2026-12-25","category":"LODGING","notes":"3 nights"},
          {"source_file":1,"merchant":"7-Eleven","total":85,"currency":"TWD","date":"","category":"FOOD","notes":"Snacks"},
          {"source_file":1,"merchant":"Refund","total":0,"currency":"TWD","date":"2026-12-25","category":"OTHER","notes":""}
        ]}
    """.trimIndent()

    @Test fun parsesAndSavesWithConversion(): Unit = runBlocking {
        val drafts = PlanSchema.parseExpenses(json, fileCount = 2)
        assertEquals(3, drafts.size) // zero-amount entry dropped
        assertEquals("TWD", drafts[0].currency)
        assertEquals(1, drafts[2].sourceFile)

        val app = ctx.container
        app.settings.update { it.copy(homeCurrency = "INR") }
        // cached rates (1 INR = 0.38 TWD) so no network is needed
        ctx.getSharedPreferences("wanderlust_fx", Context.MODE_PRIVATE).edit()
            .putString("rates_INR", """{"result":"success","rates":{"INR":1,"TWD":0.38}}""")
            .putLong("at_INR", System.currentTimeMillis()).apply()

        val tid = app.repo.saveTrip(Trip(name = "Taiwan", startDate = LocalDate.of(2026, 12, 22), endDate = LocalDate.of(2026, 12, 28)))
        val dir = File(ctx.filesDir, "attachments").apply { mkdirs() }
        val files = listOf("dinner.jpg", "statement.pdf").map { n -> File(dir, n).apply { writeText(n) }.let { SourceFile(it.path, if (n.endsWith("pdf")) "application/pdf" else "image/jpeg", n) } }

        val r = ExpenseSaver.save(app, tid, drafts, files)
        assertEquals(3, r.saved); assertEquals(0, r.skipped)
        val saved = app.repo.tripFullOnce(tid)!!.expenses.sortedBy { it.amount }
        assertEquals(85.0 / 0.38, saved[0].amountHome, 0.01)
        assertEquals("INR", saved[0].homeCurrency)
        assertEquals(LocalDate.of(2026, 12, 22), saved[0].date) // no date → trip start (today is before the trip)
        // two expenses from the same statement each get their own receipt file
        val fromStatement = saved.filter { it.title != "Din Tai Fung" }
        assertNotEquals(fromStatement[0].receiptPath, fromStatement[1].receiptPath)
        assertTrue(fromStatement.all { File(it.receiptPath!!).readText() == "statement.pdf" })
    }
}
