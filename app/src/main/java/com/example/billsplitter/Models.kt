package com.example.billsplitter

import java.time.LocalDate
import java.util.UUID

const val CURRENCY = "Rs."

data class Person(
    val id: String = UUID.randomUUID().toString(),
    val name: String
)

data class Bill(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val amount: Double,
    val date: LocalDate,
    val paidById: String,
    val shares: Map<String, Double>, // personId -> amount owed
    val isSettlement: Boolean = false
)

data class PersonBalance(
    val person: Person,
    val netAmount: Double // Positive = To Take, Negative = To Give
)

data class Settlement(
    val fromPerson: Person,
    val toPerson: Person,
    val amount: Double
)
