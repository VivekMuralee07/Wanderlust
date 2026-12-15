package com.wanderlust.app.domain

import com.wanderlust.app.data.Expense
import kotlin.math.abs
import kotlin.math.min

/** Who owes whom on a shared trip. "You" is always a participant. Amounts are in the home currency. */
object Split {
    const val YOU = "You"

    data class Transfer(val from: String, val to: String, val amount: Double)

    data class Summary(
        /** + means others owe this person, − means they owe. */
        val balances: Map<String, Double>,
        val transfers: List<Transfer>,
        /** What each person actually consumed (their shares). */
        val shares: Map<String, Double>,
        /** What each person paid. */
        val paid: Map<String, Double>,
    )

    fun payer(e: Expense) = e.paidBy.ifBlank { YOU }

    fun sharers(e: Expense, participants: List<String>): List<String> = when (e.splitWith.trim()) {
        "" -> listOf(payer(e))
        "*" -> participants
        else -> e.splitWith.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct().ifEmpty { listOf(payer(e)) }
    }

    fun summarize(expenses: List<Expense>, companions: List<String>): Summary {
        val people = listOf(YOU) + companions.filter { !it.equals(YOU, true) }
        val bal = linkedMapOf<String, Double>().apply { people.forEach { put(it, 0.0) } }
        val shares = linkedMapOf<String, Double>().apply { people.forEach { put(it, 0.0) } }
        val paid = linkedMapOf<String, Double>().apply { people.forEach { put(it, 0.0) } }
        expenses.forEach { e ->
            val who = sharers(e, people)
            val each = e.amountHome / who.size
            val p = payer(e)
            bal[p] = (bal[p] ?: 0.0) + e.amountHome
            paid[p] = (paid[p] ?: 0.0) + e.amountHome
            who.forEach { s -> bal[s] = (bal[s] ?: 0.0) - each; shares[s] = (shares[s] ?: 0.0) + each }
        }
        return Summary(bal, settle(bal), shares, paid)
    }

    /** Fewest-ish transfers: biggest debtor pays biggest creditor, repeatedly. */
    fun settle(balances: Map<String, Double>): List<Transfer> {
        val debt = balances.filterValues { it < -0.005 }.mapValues { -it.value }.toMutableMap()
        val cred = balances.filterValues { it > 0.005 }.toMutableMap()
        val out = mutableListOf<Transfer>()
        while (debt.isNotEmpty() && cred.isNotEmpty()) {
            val d = debt.maxBy { it.value }; val c = cred.maxBy { it.value }
            val amt = min(d.value, c.value)
            out += Transfer(d.key, c.key, amt)
            if (abs(d.value - amt) < 0.005) debt.remove(d.key) else debt[d.key] = d.value - amt
            if (abs(c.value - amt) < 0.005) cred.remove(c.key) else cred[c.key] = c.value - amt
        }
        return out
    }
}
