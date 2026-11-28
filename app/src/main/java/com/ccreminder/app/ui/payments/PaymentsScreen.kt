package com.ccreminder.app.ui.payments

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ccreminder.app.notifications.BillNotificationHelper
import com.ccreminder.app.data.model.JsonHelpers.asObjectOrNull
import com.ccreminder.app.data.model.JsonHelpers.boolVal
import com.ccreminder.app.data.model.JsonHelpers.doubleVal
import com.ccreminder.app.data.model.JsonHelpers.extractId
import com.ccreminder.app.data.model.JsonHelpers.extractObjectList
import com.ccreminder.app.data.model.JsonHelpers.intVal
import com.ccreminder.app.data.model.JsonHelpers.str
import com.ccreminder.app.data.model.PaymentRequest
import com.ccreminder.app.data.model.PaymentUpdateRequest
import com.ccreminder.app.data.remote.ApiClient
import com.ccreminder.app.data.remote.ApiResult
import com.ccreminder.app.ui.components.ConfirmDeleteDialog
import com.ccreminder.app.ui.components.EmptyState
import com.ccreminder.app.ui.components.ErrorBanner
import com.ccreminder.app.ui.components.LoadingState
import com.ccreminder.app.ui.components.StatusPill
import com.ccreminder.app.ui.theme.AmberContainer
import com.ccreminder.app.ui.theme.AmberWarning
import com.ccreminder.app.ui.theme.EmeraldContainer
import com.ccreminder.app.ui.theme.EmeraldSuccess
import com.ccreminder.app.ui.theme.IndigoPrimary
import com.google.gson.JsonObject
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

@Composable
fun PaymentsScreen(apiClient: ApiClient) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Active Bills", "Archive", "Analytics")
    val snackbarHostState = remember { SnackbarHostState() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title) }
                    )
                }
            }
            when (selectedTab) {
                0 -> ActivePaymentsTab(apiClient, snackbarHostState)
                1 -> OldPaymentsTab(apiClient)
                2 -> PaymentAnalyticsTab(apiClient)
            }
        }
    }
}

@Composable
private fun ActivePaymentsTab(
    apiClient: ApiClient,
    snackbarHostState: SnackbarHostState
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var payments by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var cards by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var lastSyncTime by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isSyncing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var markingPaidPayment by remember { mutableStateOf<JsonObject?>(null) }
    var editingPayment by remember { mutableStateOf<JsonObject?>(null) }
    var deletingPayment by remember { mutableStateOf<JsonObject?>(null) }

    fun loadData() {
        scope.launch {
            isLoading = true
            error = null
            when (val res = apiClient.safeCall { it.getPayments() }) {
                is ApiResult.Success -> {
                    payments = res.data.extractObjectList("payments")
                    BillNotificationHelper.notifyUnpaidBills(context, payments)
                }
                is ApiResult.Error -> error = res.message
            }
            if (cards.isEmpty()) {
                val cardsRes = apiClient.safeCall { it.getCards() }
                if (cardsRes is ApiResult.Success) {
                    cards = cardsRes.data.extractObjectList("cards")
                }
            }
            val syncRes = apiClient.safeCall { it.getLastSyncTime() }
            if (syncRes is ApiResult.Success) {
                val obj = syncRes.data.asObjectOrNull()
                lastSyncTime = obj?.str("last_sync_time", "last_sync", "timestamp", "time")
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { loadData() }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreateDialog = true }) {
                Icon(Icons.Outlined.Add, contentDescription = "Create Payment")
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Credit Card Bills", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = lastSyncTime?.let { "Last sync: $it" } ?: "Tap Sync All to fetch bills",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(onClick = { loadData() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isSyncing = true
                                when (val res = apiClient.safeCall { it.syncAllPayments() }) {
                                    is ApiResult.Success -> {
                                        snackbarHostState.showSnackbar("Sync triggered")
                                        loadData()
                                    }
                                    is ApiResult.Error -> snackbarHostState.showSnackbar(res.message)
                                }
                                isSyncing = false
                            }
                        },
                        enabled = !isSyncing
                    ) {
                        Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSyncing) "Syncing..." else "Sync All")
                    }
                }
            }

            if (error != null) {
                ErrorBanner(message = error!!, onRetry = { loadData() }, modifier = Modifier.padding(horizontal = 16.dp))
            }

            when {
                isLoading -> LoadingState("Loading bills...")
                payments.isEmpty() -> EmptyState(
                    title = "No active bills",
                    subtitle = "Add a payment record or sync your cards to track upcoming due dates.",
                    actionLabel = "Add Payment",
                    onAction = { showCreateDialog = true }
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(payments, key = { it.extractId("payment_id") ?: it.hashCode().toString() }) { p ->
                        PaymentCardItem(
                            payment = p,
                            onFetchBill = {
                                val id = p.extractId("payment_id", "paymentId")
                                scope.launch {
                                    if (id.isNullOrBlank()) {
                                        snackbarHostState.showSnackbar("Payment ID missing")
                                        return@launch
                                    }
                                    when (val res = apiClient.safeCall { it.fetchBillForPayment(id) }) {
                                        is ApiResult.Success -> {
                                            snackbarHostState.showSnackbar("Bill fetched")
                                            loadData()
                                        }
                                        is ApiResult.Error -> snackbarHostState.showSnackbar(res.message)
                                    }
                                }
                            },
                            onMarkPaid = { markingPaidPayment = p },
                            onEdit = { editingPayment = p },
                            onDelete = { deletingPayment = p }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreatePaymentDialog(
            cards = cards,
            onDismiss = { showCreateDialog = false },
            onSubmit = { req ->
                scope.launch {
                    when (val res = apiClient.safeCall { it.createPayment(req) }) {
                        is ApiResult.Success -> {
                            showCreateDialog = false
                            snackbarHostState.showSnackbar("Payment created")
                            loadData()
                        }
                        is ApiResult.Error -> snackbarHostState.showSnackbar(res.message)
                    }
                }
            }
        )
    }

    markingPaidPayment?.let { p ->
        MarkPaidDialog(
            payment = p,
            onDismiss = { markingPaidPayment = null },
            onSubmit = { paidAmt ->
                val id = p.extractId("payment_id", "paymentId")
                scope.launch {
                    if (id.isNullOrBlank()) {
                        markingPaidPayment = null
                        snackbarHostState.showSnackbar("Payment ID missing")
                        return@launch
                    }
                    val req = PaymentUpdateRequest(isPaid = true, paidAmount = paidAmt)
                    when (val res = apiClient.safeCall { it.updatePayment(id, req) }) {
                        is ApiResult.Success -> {
                            markingPaidPayment = null
                            snackbarHostState.showSnackbar("Marked as paid")
                            loadData()
                        }
                        is ApiResult.Error -> snackbarHostState.showSnackbar(res.message)
                    }
                }
            }
        )
    }

    editingPayment?.let { p ->
        EditPaymentDialog(
            payment = p,
            onDismiss = { editingPayment = null },
            onSubmit = { req ->
                val id = p.extractId("payment_id", "paymentId")
                scope.launch {
                    if (id.isNullOrBlank()) {
                        editingPayment = null
                        snackbarHostState.showSnackbar("Payment ID missing")
                        return@launch
                    }
                    when (val res = apiClient.safeCall { it.updatePayment(id, req) }) {
                        is ApiResult.Success -> {
                            editingPayment = null
                            snackbarHostState.showSnackbar("Payment updated")
                            loadData()
                        }
                        is ApiResult.Error -> snackbarHostState.showSnackbar(res.message)
                    }
                }
            }
        )
    }

    deletingPayment?.let { p ->
        ConfirmDeleteDialog(
            title = "Delete Payment",
            message = "Permanently delete this payment record?",
            onConfirm = {
                val id = p.extractId("payment_id", "paymentId")
                scope.launch {
                    if (id.isNullOrBlank()) {
                        deletingPayment = null
                        snackbarHostState.showSnackbar("Payment ID missing")
                        return@launch
                    }
                    when (val res = apiClient.safeCall { it.deletePayment(id) }) {
                        is ApiResult.Success -> {
                            deletingPayment = null
                            snackbarHostState.showSnackbar("Payment deleted")
                            loadData()
                        }
                        is ApiResult.Error -> {
                            deletingPayment = null
                            snackbarHostState.showSnackbar(res.message)
                        }
                    }
                }
            },
            onDismiss = { deletingPayment = null }
        )
    }
}

@Composable
private fun PaymentCardItem(
    payment: JsonObject,
    onFetchBill: () -> Unit,
    onMarkPaid: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val bank = payment.str("bank_name", "bank") ?: "Card"
    val last4 = payment.str("last4") ?: "••••"
    val amount = payment.doubleVal("amount")
    val minDue = payment.doubleVal("min_due")
    val paidAmount = payment.doubleVal("paid_amount")
    val dueDate = payment.str("due_date") ?: "-"
    val billDate = payment.str("bill_date") ?: "-"
    val isPaid = payment.boolVal("is_paid") == true

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("$bank •••• $last4", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Bill: $billDate  |  Due: $dueDate",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = if (isPaid) "PAID" else "DUE",
                    containerColor = if (isPaid) EmeraldContainer else AmberContainer,
                    contentColor = if (isPaid) EmeraldSuccess else AmberWarning
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Total Due", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        amount?.let { String.format(Locale.getDefault(), "₹%,.2f", it) } ?: "—",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Min Due", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        minDue?.let { String.format(Locale.getDefault(), "₹%,.2f", it) } ?: "—",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
                if (paidAmount != null && paidAmount > 0) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Paid", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            String.format(Locale.getDefault(), "₹%,.2f", paidAmount),
                            style = MaterialTheme.typography.bodyLarge,
                            color = EmeraldSuccess
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onFetchBill) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Fetch Bill")
                }
                if (!isPaid) {
                    TextButton(onClick = onMarkPaid) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Mark Paid")
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edit")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun OldPaymentsTab(apiClient: ApiClient) {
    val scope = rememberCoroutineScope()
    var page by remember { mutableIntStateOf(1) }
    var monthFilter by remember { mutableStateOf("") }
    var yearFilter by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    fun load() {
        scope.launch {
            isLoading = true
            error = null
            when (val res = apiClient.safeCall {
                it.getOldPayments(
                    page = page,
                    limit = 20,
                    month = monthFilter.toIntOrNull(),
                    year = yearFilter.toIntOrNull()
                )
            }) {
                is ApiResult.Success -> items = res.data.extractObjectList("payments")
                is ApiResult.Error -> error = res.message
            }
            isLoading = false
        }
    }

    LaunchedEffect(page) { load() }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = monthFilter,
                onValueChange = { monthFilter = it },
                label = { Text("Month (1-12)") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            OutlinedTextField(
                value = yearFilter,
                onValueChange = { yearFilter = it },
                label = { Text("Year") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            Button(onClick = { page = 1; load() }) { Text("Filter") }
        }

        Spacer(Modifier.height(12.dp))
        if (error != null) ErrorBanner(message = error!!, onRetry = { load() })

        when {
            isLoading -> LoadingState("Loading archive...")
            items.isEmpty() -> EmptyState("No archived payments", "Try adjusting your month or year filters.")
            else -> {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(items) { p ->
                        val bank = p.str("bank_name", "bank") ?: "Card"
                        val last4 = p.str("last4") ?: "••••"
                        val amt = p.doubleVal("amount", "paid_amount")
                        val dueDate = p.str("due_date") ?: "${p.intVal("month") ?: ""}/${p.intVal("year") ?: ""}"
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("$bank •••• $last4", style = MaterialTheme.typography.titleMedium)
                                    Text("Due: $dueDate", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    amt?.let { String.format(Locale.getDefault(), "₹%,.2f", it) } ?: "—",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = { if (page > 1) page-- }, enabled = page > 1) { Text("Previous") }
                    Text("Page $page", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { page++ }, enabled = items.size >= 20) { Text("Next") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaymentAnalyticsTab(apiClient: ApiClient) {
    val scope = rememberCoroutineScope()
    var months by remember { mutableIntStateOf(12) }
    var cards by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var selectedCardId by remember { mutableStateOf<String?>(null) }
    var selectedCardLabel by remember { mutableStateOf("All Cards") }
    var cardDropdownExpanded by remember { mutableStateOf(false) }

    var analyticsData by remember { mutableStateOf<JsonObject?>(null) }
    var analyticsList by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val cardsRes = apiClient.safeCall { it.getCards() }
        if (cardsRes is ApiResult.Success) {
            cards = cardsRes.data.extractObjectList("cards")
        }
    }

    fun load() {
        scope.launch {
            isLoading = true
            error = null
            when (val res = apiClient.safeCall { it.getPaymentAnalytics(cardId = selectedCardId, months = months) }) {
                is ApiResult.Success -> {
                    analyticsData = res.data.asObjectOrNull()
                    analyticsList = res.data.extractObjectList("monthly", "monthly_totals", "breakdown", "by_month", "trend", "data")
                }
                is ApiResult.Error -> error = res.message
            }
            isLoading = false
        }
    }

    LaunchedEffect(months, selectedCardId) { load() }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(3, 6, 12, 24).forEach { m ->
                FilterChip(
                    selected = months == m,
                    onClick = { months = m },
                    label = { Text("${m}M") }
                )
            }
        }

        if (cards.isNotEmpty()) {
            ExposedDropdownMenuBox(
                expanded = cardDropdownExpanded,
                onExpandedChange = { cardDropdownExpanded = !cardDropdownExpanded }
            ) {
                OutlinedTextField(
                    value = selectedCardLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Filter by Card") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(cardDropdownExpanded) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = cardDropdownExpanded, onDismissRequest = { cardDropdownExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("All Cards") },
                        onClick = {
                            selectedCardId = null
                            selectedCardLabel = "All Cards"
                            cardDropdownExpanded = false
                        }
                    )
                    cards.forEach { c ->
                        val id = c.extractId("card_id", "cardId") ?: ""
                        val label = "${c.str("bank_name") ?: "Card"} •••• ${c.str("last4") ?: ""}"
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                selectedCardId = id.ifBlank { null }
                                selectedCardLabel = label
                                cardDropdownExpanded = false
                            }
                        )
                    }
                }
            }
        }

        if (error != null) ErrorBanner(message = error!!, onRetry = { load() })

        when {
            isLoading -> LoadingState("Loading analytics...")
            analyticsData == null && analyticsList.isEmpty() ->
                EmptyState("No analytics data", "Analytics will appear once you have payment records.")
            else -> {
                val data = analyticsData
                val monthly = if (analyticsList.isNotEmpty()) analyticsList
                else data?.extractObjectList("monthly", "monthly_totals", "breakdown", "by_month", "trend") ?: emptyList()
                val byCard = data?.extractObjectList("by_card", "card_breakdown", "cards") ?: emptyList()

                val totalSpend = data?.doubleVal("total_spend", "total_billed", "total_amount", "total")
                    ?: monthly.sumOf { it.doubleVal("total", "amount", "spend", "billed") ?: 0.0 }
                val totalPaid = data?.doubleVal("total_paid", "paid")
                    ?: monthly.sumOf { it.doubleVal("paid", "paid_amount") ?: 0.0 }
                val outstanding = (totalSpend - totalPaid).coerceAtLeast(0.0)
                val paidRatio = if (totalSpend > 0) (totalPaid / totalSpend).toFloat().coerceIn(0f, 1f) else 0f

                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Card(
                                modifier = Modifier.weight(1f),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Text("Total Billed", style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        String.format(Locale.getDefault(), "₹%,.0f", totalSpend),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Card(
                                modifier = Modifier.weight(1f),
                                colors = CardDefaults.cardColors(containerColor = EmeraldContainer)
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Text("Total Paid", style = MaterialTheme.typography.labelMedium, color = EmeraldSuccess)
                                    Text(
                                        String.format(Locale.getDefault(), "₹%,.0f", totalPaid),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldSuccess
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        "Payment Completion (${(paidRatio * 100).toInt()}%)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        String.format(Locale.getDefault(), "Due: ₹%,.0f", outstanding),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = AmberWarning
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { paidRatio },
                                    modifier = Modifier.fillMaxWidth().height(10.dp),
                                    color = EmeraldSuccess
                                )
                            }
                        }
                    }

                    if (monthly.isNotEmpty()) {
                        item {
                            val maxVal = monthly.maxOfOrNull {
                                maxOf(
                                    it.doubleVal("total", "amount", "spend", "billed") ?: 0.0,
                                    it.doubleVal("paid", "paid_amount") ?: 0.0
                                )
                            }?.coerceAtLeast(1.0) ?: 1.0

                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Monthly Trend", style = MaterialTheme.typography.titleMedium)
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Box(Modifier.size(8.dp).clip(CircleShape).background(IndigoPrimary))
                                                Text("Billed", style = MaterialTheme.typography.labelMedium)
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Box(Modifier.size(8.dp).clip(CircleShape).background(EmeraldSuccess))
                                                Text("Paid", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }

                                    Canvas(modifier = Modifier.fillMaxWidth().height(160.dp)) {
                                        val count = monthly.size.coerceAtLeast(1)
                                        val groupWidth = size.width / count
                                        val barWidth = (groupWidth * 0.28f).coerceIn(6.dp.toPx(), 22.dp.toPx())
                                        val gap = 3.dp.toPx()

                                        monthly.forEachIndexed { idx, row ->
                                            val billed = (row.doubleVal("total", "amount", "spend", "billed") ?: 0.0) / maxVal
                                            val paid = (row.doubleVal("paid", "paid_amount") ?: 0.0) / maxVal
                                            val centerX = idx * groupWidth + groupWidth / 2f

                                            val billedH = (billed * size.height).toFloat().coerceAtLeast(4f)
                                            drawRoundRect(
                                                color = IndigoPrimary,
                                                topLeft = Offset(centerX - barWidth - gap / 2f, size.height - billedH),
                                                size = Size(barWidth, billedH),
                                                cornerRadius = CornerRadius(6f, 6f)
                                            )

                                            val paidH = (paid * size.height).toFloat().coerceAtLeast(if (paid > 0) 4f else 0f)
                                            if (paidH > 0f) {
                                                drawRoundRect(
                                                    color = EmeraldSuccess,
                                                    topLeft = Offset(centerX + gap / 2f, size.height - paidH),
                                                    size = Size(barWidth, paidH),
                                                    cornerRadius = CornerRadius(6f, 6f)
                                                )
                                            }
                                        }
                                    }

                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                                        monthly.takeLast(6).forEach { row ->
                                            val lbl = (row.str("label", "month", "period") ?: "").take(6)
                                            Text(lbl, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        items(monthly) { row ->
                            val label = row.str("label", "month", "period") ?: "Period"
                            val billed = row.doubleVal("total", "amount", "spend", "billed") ?: 0.0
                            val paid = row.doubleVal("paid", "paid_amount") ?: 0.0
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(String.format(Locale.getDefault(), "Billed: ₹%,.0f", billed), style = MaterialTheme.typography.bodyMedium)
                                        if (paid > 0) {
                                            Text(
                                                String.format(Locale.getDefault(), "Paid: ₹%,.0f", paid),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = EmeraldSuccess
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (byCard.isNotEmpty()) {
                        item { Text("By Card", style = MaterialTheme.typography.titleMedium) }
                        items(byCard) { c ->
                            val name = "${c.str("bank_name", "bank") ?: "Card"} •••• ${c.str("last4") ?: ""}"
                            val amt = c.doubleVal("total", "total_spend", "amount") ?: 0.0
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(String.format(Locale.getDefault(), "₹%,.0f", amt), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkPaidDialog(
    payment: JsonObject,
    onDismiss: () -> Unit,
    onSubmit: (Double) -> Unit
) {
    val bank = payment.str("bank_name", "bank") ?: "Card"
    val last4 = payment.str("last4") ?: "••••"
    val fullAmount = payment.doubleVal("amount")
    val minDue = payment.doubleVal("min_due")
    val initialAmount = fullAmount ?: minDue ?: 0.0

    var paidAmountText by remember { mutableStateOf(if (initialAmount > 0) initialAmount.toString() else "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mark Paid • $bank •••• $last4") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedTextField(
                    value = paidAmountText,
                    onValueChange = { paidAmountText = it; error = null },
                    label = { Text("Paid Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (fullAmount != null) {
                        OutlinedButton(onClick = { paidAmountText = fullAmount.toString(); error = null }) {
                            Text("Full ₹${fullAmount.toInt()}")
                        }
                    }
                    if (minDue != null) {
                        OutlinedButton(onClick = { paidAmountText = minDue.toString(); error = null }) {
                            Text("Min ₹${minDue.toInt()}")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val value = paidAmountText.trim().toDoubleOrNull()
                if (value == null || value < 0) {
                    error = "Enter a valid paid amount"
                    return@Button
                }
                onSubmit(value)
            }) { Text("Confirm Paid") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreatePaymentDialog(
    cards: List<JsonObject>,
    onDismiss: () -> Unit,
    onSubmit: (PaymentRequest) -> Unit
) {
    val now = Calendar.getInstance()
    var selectedCardId by remember { mutableStateOf(cards.firstOrNull()?.str("_id", "id") ?: "") }
    var selectedCardLabel by remember {
        mutableStateOf(cards.firstOrNull()?.let { "${it.str("bank_name") ?: "Card"} •••• ${it.str("last4") ?: ""}" } ?: "")
    }
    var expanded by remember { mutableStateOf(false) }
    var month by remember { mutableStateOf((now.get(Calendar.MONTH) + 1).toString()) }
    var year by remember { mutableStateOf(now.get(Calendar.YEAR).toString()) }
    var amount by remember { mutableStateOf("") }
    var minDue by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Payment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                if (cards.isNotEmpty()) {
                    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                        OutlinedTextField(
                            value = selectedCardLabel,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Card") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            cards.forEach { card ->
                                val id = card.str("_id", "id") ?: ""
                                val label = "${card.str("bank_name") ?: "Card"} •••• ${card.str("last4") ?: ""}"
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        selectedCardId = id
                                        selectedCardLabel = label
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = selectedCardId,
                        onValueChange = { selectedCardId = it },
                        label = { Text("Card ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = month,
                        onValueChange = { month = it },
                        label = { Text("Month") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = year,
                        onValueChange = { year = it },
                        label = { Text("Year") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Amount (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = minDue,
                    onValueChange = { minDue = it },
                    label = { Text("Min Due (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val m = month.toIntOrNull()
                val y = year.toIntOrNull()
                if (selectedCardId.isBlank() || m == null || m !in 1..12 || y == null) {
                    error = "Valid card, month (1-12), and year are required"
                    return@Button
                }
                onSubmit(
                    PaymentRequest(
                        cardId = selectedCardId,
                        month = m,
                        year = y,
                        amount = amount.toDoubleOrNull(),
                        minDue = minDue.toDoubleOrNull()
                    )
                )
            }) { Text("Create") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EditPaymentDialog(
    payment: JsonObject,
    onDismiss: () -> Unit,
    onSubmit: (PaymentUpdateRequest) -> Unit
) {
    var billDate by remember { mutableStateOf(payment.str("bill_date") ?: "") }
    var dueDate by remember { mutableStateOf(payment.str("due_date") ?: "") }
    var amount by remember { mutableStateOf(payment.doubleVal("amount")?.toString() ?: "") }
    var minDue by remember { mutableStateOf(payment.doubleVal("min_due")?.toString() ?: "") }
    var paidAmount by remember { mutableStateOf(payment.doubleVal("paid_amount")?.toString() ?: "") }
    var isPaid by remember { mutableStateOf(payment.boolVal("is_paid") == true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Payment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = billDate, onValueChange = { billDate = it }, label = { Text("Bill Date") }, singleLine = true)
                OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("Due Date") }, singleLine = true)
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = minDue,
                    onValueChange = { minDue = it },
                    label = { Text("Min Due") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = paidAmount,
                    onValueChange = { paidAmount = it },
                    label = { Text("Paid Amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isPaid, onCheckedChange = { isPaid = it })
                    Text("Mark as Paid")
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSubmit(
                    PaymentUpdateRequest(
                        billDate = billDate.ifBlank { null },
                        dueDate = dueDate.ifBlank { null },
                        isPaid = isPaid,
                        amount = amount.toDoubleOrNull(),
                        minDue = minDue.toDoubleOrNull(),
                        paidAmount = paidAmount.toDoubleOrNull()
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
