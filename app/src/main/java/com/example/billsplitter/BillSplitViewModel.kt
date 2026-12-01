package com.example.billsplitter

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.min

data class BillSplitUiState(
    val people: List<Person> = emptyList(),
    val bills: List<Bill> = emptyList()
) {
    val totalSpent: Double
        get() = bills.filterNot { it.isSettlement }.sumOf { it.amount }

    val billsByDate: Map<LocalDate, List<Bill>>
        get() = bills.sortedByDescending { it.date }.groupBy { it.date }

    val balances: List<PersonBalance>
        get() {
            val map = people.associate { it.id to 0.0 }.toMutableMap()
            for (bill in bills) {
                map[bill.paidById] = (map[bill.paidById] ?: 0.0) + bill.amount
                for ((memberId, shareAmt) in bill.shares) {
                    map[memberId] = (map[memberId] ?: 0.0) - shareAmt
                }
            }
            return people.map { person ->
                val raw = map[person.id] ?: 0.0
                val cleaned = if (abs(raw) < 0.01) 0.0 else raw
                PersonBalance(person, cleaned)
            }.sortedByDescending { it.netAmount }
        }

    val suggestedSettlements: List<Settlement>
        get() {
            val debtors = balances.filter { it.netAmount < -0.01 }
                .map { it.person to abs(it.netAmount) }.toMutableList()
            val creditors = balances.filter { it.netAmount > 0.01 }
                .map { it.person to it.netAmount }.toMutableList()

            val result = mutableListOf<Settlement>()
            var i = 0
            var j = 0
            while (i < debtors.size && j < creditors.size) {
                val (debtor, debtAmt) = debtors[i]
                val (creditor, credAmt) = creditors[j]
                val transfer = min(debtAmt, credAmt)

                if (transfer > 0.01) {
                    result.add(Settlement(debtor, creditor, transfer))
                }

                debtors[i] = debtor to (debtAmt - transfer)
                creditors[j] = creditor to (credAmt - transfer)

                if (debtors[i].second < 0.01) i++
                if (creditors[j].second < 0.01) j++
            }
            return result
        }
}

class BillSplitViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("bill_splitter_prefs", Context.MODE_PRIVATE)
    private val _uiState = MutableStateFlow(loadState())
    val uiState: StateFlow<BillSplitUiState> = _uiState.asStateFlow()

    fun addPerson(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        updateAndSave { state ->
            state.copy(people = state.people + Person(name = trimmed))
        }
    }

    fun removePerson(personId: String) {
        updateAndSave { state ->
            state.copy(people = state.people.filterNot { it.id == personId })
        }
    }

    fun addBill(
        title: String,
        amount: Double,
        date: LocalDate,
        paidById: String,
        shares: Map<String, Double>,
        isSettlement: Boolean = false
    ) {
        if (title.isBlank() || amount <= 0.0 || shares.isEmpty()) return
        val newBill = Bill(
            title = title.trim(),
            amount = amount,
            date = date,
            paidById = paidById,
            shares = shares,
            isSettlement = isSettlement
        )
        updateAndSave { state ->
            state.copy(bills = state.bills + newBill)
        }
    }

    fun recordSettlement(settlement: Settlement) {
        addBill(
            title = "Settlement: ${settlement.fromPerson.name} → ${settlement.toPerson.name}",
            amount = settlement.amount,
            date = LocalDate.now(),
            paidById = settlement.fromPerson.id,
            shares = mapOf(settlement.toPerson.id to settlement.amount),
            isSettlement = true
        )
    }

    fun deleteBill(billId: String) {
        updateAndSave { state ->
            state.copy(bills = state.bills.filterNot { it.id == billId })
        }
    }

    private fun updateAndSave(transform: (BillSplitUiState) -> BillSplitUiState) {
        _uiState.update { current ->
            val updated = transform(current)
            saveState(updated)
            updated
        }
    }

    private fun saveState(state: BillSplitUiState) {
        val root = JSONObject()
        val peopleArr = JSONArray()
        state.people.forEach { p ->
            peopleArr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
            })
        }
        val billsArr = JSONArray()
        state.bills.forEach { b ->
            val sharesObj = JSONObject()
            b.shares.forEach { (k, v) -> sharesObj.put(k, v) }
            billsArr.put(JSONObject().apply {
                put("id", b.id)
                put("title", b.title)
                put("amount", b.amount)
                put("date", b.date.toString())
                put("paidById", b.paidById)
                put("shares", sharesObj)
                put("isSettlement", b.isSettlement)
            })
        }
        root.put("people", peopleArr)
        root.put("bills", billsArr)
        prefs.edit().putString("data", root.toString()).apply()
    }

    private fun loadState(): BillSplitUiState {
        val raw = prefs.getString("data", null) ?: return sampleInitialState()
        return try {
            val root = JSONObject(raw)
            val peopleArr = root.getJSONArray("people")
            val people = (0 until peopleArr.length()).map { i ->
                val obj = peopleArr.getJSONObject(i)
                Person(id = obj.getString("id"), name = obj.getString("name"))
            }
            val billsArr = root.getJSONArray("bills")
            val bills = (0 until billsArr.length()).map { i ->
                val obj = billsArr.getJSONObject(i)
                val sharesObj = obj.getJSONObject("shares")
                val shares = mutableMapOf<String, Double>()
                val keys = sharesObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    shares[key] = sharesObj.getDouble(key)
                }
                Bill(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    amount = obj.getDouble("amount"),
                    date = LocalDate.parse(obj.getString("date")),
                    paidById = obj.getString("paidById"),
                    shares = shares,
                    isSettlement = obj.optBoolean("isSettlement", false)
                )
            }
            BillSplitUiState(people = people, bills = bills)
        } catch (e: Exception) {
            sampleInitialState()
        }
    }

    private fun sampleInitialState(): BillSplitUiState {
        val p1 = Person(name = "Aarav")
        val p2 = Person(name = "Sita")
        val p3 = Person(name = "Rohan")
        val today = LocalDate.now()
        val initial = BillSplitUiState(
            people = listOf(p1, p2, p3),
            bills = listOf(
                Bill(
                    title = "Lunch & Drinks",
                    amount = 1500.0,
                    date = today,
                    paidById = p1.id,
                    shares = mapOf(p1.id to 500.0, p2.id to 500.0, p3.id to 500.0)
                ),
                Bill(
                    title = "Taxi Fare",
                    amount = 600.0,
                    date = today.minusDays(1),
                    paidById = p2.id,
                    shares = mapOf(p1.id to 300.0, p2.id to 300.0)
                )
            )
        )
        saveState(initial)
        return initial
    }
}
