package com.example.billsplitter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                BillSplitterApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillSplitterApp(vm: BillSplitViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddBillDialog by remember { mutableStateOf(false) }
    var showManagePeopleDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Day-Wise Bill Splitter", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { showManagePeopleDialog = true }) {
                        Icon(Icons.Default.GroupAdd, contentDescription = "Manage People")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Dashboard, contentDescription = "Summary") },
                    label = { Text("Summary") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.CalendarMonth, contentDescription = "Day-Wise Bills") },
                    label = { Text("Day-Wise Bills") }
                )
            }
        },
        floatingActionButton = {
            if (state.people.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { showAddBillDialog = true },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Add Bill") }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (selectedTab == 0) {
                SummaryDashboardScreen(
                    state = state,
                    onSettle = { vm.recordSettlement(it) }
                )
            } else {
                DayWiseBillsScreen(
                    state = state,
                    onDeleteBill = { vm.deleteBill(it) }
                )
            }
        }
    }

    if (showManagePeopleDialog) {
        ManagePeopleDialog(
            state = state,
            onDismiss = { showManagePeopleDialog = false },
            onAddPerson = { vm.addPerson(it) },
            onRemovePerson = { vm.removePerson(it) }
        )
    }

    if (showAddBillDialog) {
        AddBillDialog(
            people = state.people,
            onDismiss = { showAddBillDialog = false },
            onAdd = { title, amount, date, paidById, shares ->
                vm.addBill(title, amount, date, paidById, shares)
                showAddBillDialog = false
            }
        )
    }
}

@Composable
fun SummaryDashboardScreen(
    state: BillSplitUiState,
    onSettle: (Settlement) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Total Group Expenses", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = "$CURRENCY ${formatMoney(state.totalSpent)}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${state.bills.count { !it.isSettlement }} bills across ${state.billsByDate.size} day(s)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        item {
            Text(
                text = "Remaining Amount (To Give / To Take)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(state.balances, key = { it.person.id }) { item ->
            val isTake = item.netAmount > 0.01
            val isGive = item.netAmount < -0.01
            val statusColor = when {
                isTake -> Color(0xFF1B873F)
                isGive -> Color(0xFFC62828)
                else -> Color.Gray
            }
            val statusLabel = when {
                isTake -> "To Take"
                isGive -> "To Give"
                else -> "Settled"
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(statusColor.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = item.person.name.take(1).uppercase(),
                                color = statusColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(item.person.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                            Text(statusLabel, style = MaterialTheme.typography.bodySmall, color = statusColor, fontWeight = FontWeight.Medium)
                        }
                    }

                    Text(
                        text = if (isTake) "+$CURRENCY ${formatMoney(item.netAmount)}"
                        else if (isGive) "-$CURRENCY ${formatMoney(abs(item.netAmount))}"
                        else "$CURRENCY 0.00",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = statusColor
                    )
                }
            }
        }

        if (state.suggestedSettlements.isNotEmpty()) {
            item {
                Text(
                    text = "How to Settle Up",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            items(state.suggestedSettlements) { settlement ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${settlement.fromPerson.name} → ${settlement.toPerson.name}",
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "$CURRENCY ${formatMoney(settlement.amount)}",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        FilledTonalButton(onClick = { onSettle(settlement) }) {
                            Text("Mark Paid")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DayWiseBillsScreen(
    state: BillSplitUiState,
    onDeleteBill: (String) -> Unit
) {
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, dd MMM yyyy") }
    val peopleMap = remember(state.people) { state.people.associateBy { it.id } }

    if (state.bills.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No bills yet. Tap + Add Bill below.", color = Color.Gray)
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        state.billsByDate.forEach { (date, dayBills) ->
            val dayTotal = dayBills.filterNot { it.isSettlement }.sumOf { it.amount }

            item(key = "header_$date") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = date.format(dateFormatter),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "Total: $CURRENCY ${formatMoney(dayTotal)}",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            items(dayBills, key = { it.id }) { bill ->
                val payerName = peopleMap[bill.paidById]?.name ?: "Unknown"
                val splitSummary = bill.shares.entries.joinToString(", ") { (id, share) ->
                    "${peopleMap[id]?.name ?: "?"} (${formatMoney(share)})"
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(14.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bill.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text("Paid by: $payerName", style = MaterialTheme.typography.bodySmall)
                            Text("Split: $splitSummary", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "$CURRENCY ${formatMoney(bill.amount)}",
                                fontWeight = FontWeight.Bold,
                                color = if (bill.isSettlement) Color(0xFF1B873F) else MaterialTheme.colorScheme.primary
                            )
                            IconButton(onClick = { onDeleteBill(bill.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Gray)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ManagePeopleDialog(
    state: BillSplitUiState,
    onDismiss: () -> Unit,
    onAddPerson: (String) -> Unit,
    onRemovePerson: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    val balanceMap = remember(state.balances) { state.balances.associate { it.person.id to it.netAmount } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manage People") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("New Person Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilledIconButton(
                        onClick = {
                            if (name.isNotBlank()) {
                                onAddPerson(name)
                                name = ""
                            }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add")
                    }
                }

                HorizontalDivider()

                state.people.forEach { person ->
                    val bal = balanceMap[person.id] ?: 0.0
                    val canDelete = abs(bal) < 0.01
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(person.name, fontWeight = FontWeight.Medium)
                        if (canDelete) {
                            IconButton(onClick = { onRemovePerson(person.id) }) {
                                Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color.Gray)
                            }
                        } else {
                            Text("Active balance", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBillDialog(
    people: List<Person>,
    onDismiss: () -> Unit,
    onAdd: (String, Double, LocalDate, String, Map<String, Double>) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var paidById by remember { mutableStateOf(people.firstOrNull()?.id ?: "") }
    var isCustomSplit by remember { mutableStateOf(false) }

    val selectedEqualIds = remember { mutableStateListOf<String>().apply { addAll(people.map { it.id }) } }
    val customAmounts = remember { mutableStateMapOf<String, String>() }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    val totalAmount = amountText.toDoubleOrNull() ?: 0.0
    val customSum = people.sumOf { customAmounts[it.id]?.toDoubleOrNull() ?: 0.0 }
    val customRemaining = totalAmount - customSum

    val isValid = if (!isCustomSplit) {
        title.isNotBlank() && totalAmount > 0 && paidById.isNotEmpty() && selectedEqualIds.isNotEmpty()
    } else {
        title.isNotBlank() && totalAmount > 0 && paidById.isNotEmpty() && abs(customRemaining) < 0.01
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Day-Wise Bill") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Description (e.g., Dinner)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount ($CURRENCY)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.DateRange, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Date: $selectedDate")
                }

                Text("Paid By:", fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    people.forEach { person ->
                        FilterChip(
                            selected = paidById == person.id,
                            onClick = { paidById = person.id },
                            label = { Text(person.name) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isCustomSplit,
                        onClick = { isCustomSplit = false },
                        label = { Text("Equal Split") }
                    )
                    FilterChip(
                        selected = isCustomSplit,
                        onClick = { isCustomSplit = true },
                        label = { Text("Custom Split") }
                    )
                }

                if (!isCustomSplit) {
                    people.forEach { person ->
                        val checked = selectedEqualIds.contains(person.id)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) selectedEqualIds.remove(person.id)
                                    else selectedEqualIds.add(person.id)
                                }
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (it) selectedEqualIds.add(person.id)
                                    else selectedEqualIds.remove(person.id)
                                }
                            )
                            Text(person.name)
                        }
                    }
                } else {
                    Text(
                        text = "Remaining to assign: $CURRENCY ${formatMoney(customRemaining)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (abs(customRemaining) < 0.01 && totalAmount > 0) Color(0xFF1B873F) else Color(0xFFC62828),
                        fontWeight = FontWeight.SemiBold
                    )
                    people.forEach { person ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(person.name, modifier = Modifier.weight(1f))
                            OutlinedTextField(
                                value = customAmounts[person.id] ?: "",
                                onValueChange = { customAmounts[person.id] = it },
                                placeholder = { Text("0.00") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.width(110.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val shares: Map<String, Double> = if (!isCustomSplit) {
                        val each = totalAmount / selectedEqualIds.size
                        selectedEqualIds.associateWith { each }
                    } else {
                        people.mapNotNull { p ->
                            val amt = customAmounts[p.id]?.toDoubleOrNull() ?: 0.0
                            if (amt > 0.0) p.id to amt else null
                        }.toMap()
                    }
                    onAdd(title, totalAmount, selectedDate, paidById, shares)
                },
                enabled = isValid
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

fun formatMoney(amount: Double): String = String.format(Locale.getDefault(), "%.2f", amount)
