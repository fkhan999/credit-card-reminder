package com.ccreminder.app.ui.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ccreminder.app.data.model.CardRequest
import com.ccreminder.app.data.model.JsonHelpers.asObjectOrNull
import com.ccreminder.app.data.model.JsonHelpers.extractId
import com.ccreminder.app.data.model.JsonHelpers.extractObjectList
import com.ccreminder.app.data.model.JsonHelpers.intVal
import com.ccreminder.app.data.model.JsonHelpers.str
import com.ccreminder.app.data.remote.ApiClient
import com.ccreminder.app.data.remote.ApiResult
import com.ccreminder.app.ui.components.ConfirmDeleteDialog
import com.ccreminder.app.ui.components.EmptyState
import com.ccreminder.app.ui.components.ErrorBanner
import com.ccreminder.app.ui.components.LoadingState
import com.google.gson.JsonObject
import kotlinx.coroutines.launch

@Composable
fun CardsScreen(apiClient: ApiClient) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("My Cards", "Billers", "Ntfy Alerts")
    val snackbarHostState = remember { SnackbarHostState() }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { index, title ->
                    Tab(selected = selectedTab == index, onClick = { selectedTab = index }, text = { Text(title) })
                }
            }
            when (selectedTab) {
                0 -> CardsListTab(apiClient, snackbarHostState)
                1 -> BillersTab(apiClient, snackbarHostState)
                2 -> NtfyTab(apiClient, snackbarHostState)
            }
        }
    }
}

@Composable
private fun CardsListTab(apiClient: ApiClient, snackbarHostState: SnackbarHostState) {
    val scope = rememberCoroutineScope()
    var cards by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var deletingCard by remember { mutableStateOf<JsonObject?>(null) }

    fun load() {
        scope.launch {
            isLoading = true
            error = null
            when (val res = apiClient.safeCall { it.getCards() }) {
                is ApiResult.Success -> cards = res.data.extractObjectList("cards")
                is ApiResult.Error -> error = res.message
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Outlined.Add, contentDescription = "Add Card")
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (error != null) ErrorBanner(message = error!!, onRetry = { load() }, modifier = Modifier.padding(16.dp))
            when {
                isLoading -> LoadingState("Loading cards...")
                cards.isEmpty() -> EmptyState(
                    title = "No credit cards yet",
                    subtitle = "Add your credit cards to track billing cycles and due dates.",
                    icon = Icons.Outlined.CreditCard,
                    actionLabel = "Add Card",
                    onAction = { showAddDialog = true }
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(cards, key = { it.extractId("card_id") ?: it.hashCode().toString() }) { c ->
                        val bank = c.str("bank_name") ?: "Bank"
                        val last4 = c.str("last4") ?: "••••"
                        val billDay = c.intVal("bill_day") ?: 0
                        val dueDay = c.intVal("due_day") ?: 0
                        val billerId = c.str("biller_id")
                        val mobile = c.str("registered_mobile")

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("$bank •••• $last4", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Bill Day: $billDay  •  Due Day: $dueDay",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!billerId.isNullOrBlank()) {
                                        Text("Biller ID: $billerId", style = MaterialTheme.typography.labelMedium)
                                    }
                                    if (!mobile.isNullOrBlank()) {
                                        Text("Mobile: $mobile", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                IconButton(onClick = { deletingCard = c }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete Card", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddCardDialog(
            onDismiss = { showAddDialog = false },
            onSubmit = { req ->
                scope.launch {
                    when (val res = apiClient.safeCall { it.addCard(req) }) {
                        is ApiResult.Success -> {
                            showAddDialog = false
                            snackbarHostState.showSnackbar("Card added")
                            load()
                        }
                        is ApiResult.Error -> snackbarHostState.showSnackbar(res.message)
                    }
                }
            }
        )
    }

    deletingCard?.let { card ->
        ConfirmDeleteDialog(
            title = "Delete Card",
            message = "Delete ${card.str("bank_name") ?: "this card"} •••• ${card.str("last4") ?: ""}?",
            onConfirm = {
                val id = card.extractId("card_id", "cardId")
                scope.launch {
                    if (id.isNullOrBlank()) {
                        deletingCard = null
                        snackbarHostState.showSnackbar("Card ID missing")
                        return@launch
                    }
                    when (val res = apiClient.safeCall { it.deleteCard(id) }) {
                        is ApiResult.Success -> {
                            deletingCard = null
                            snackbarHostState.showSnackbar("Card deleted")
                            load()
                        }
                        is ApiResult.Error -> {
                            deletingCard = null
                            snackbarHostState.showSnackbar(res.message)
                        }
                    }
                }
            },
            onDismiss = { deletingCard = null }
        )
    }
}

@Composable
private fun BillersTab(apiClient: ApiClient, snackbarHostState: SnackbarHostState) {
    val scope = rememberCoroutineScope()
    var billers by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showUpsertDialog by remember { mutableStateOf(false) }

    fun load() {
        scope.launch {
            isLoading = true
            error = null
            when (val res = apiClient.safeCall { it.getBillers() }) {
                is ApiResult.Success -> billers = res.data.extractObjectList("billers", "operators")
                is ApiResult.Error -> error = res.message
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    val filtered = remember(billers, search) {
        if (search.isBlank()) billers
        else billers.filter {
            val text = "${it.str("bank_name", "name", "biller_name") ?: ""} ${it.str("biller_id", "id") ?: ""}"
            text.contains(search, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search billers") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Button(onClick = { showUpsertDialog = true }) { Text("Add/Edit") }
        }

        if (error != null) ErrorBanner(message = error!!, onRetry = { load() })

        when {
            isLoading -> LoadingState("Loading billers...")
            filtered.isEmpty() -> EmptyState("No billers found", "Try another search or add a custom biller.")
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered) { b ->
                    val billerId = b.str("biller_id", "id") ?: "-"
                    val name = b.str("bank_name", "biller_name", "name") ?: "Biller"
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(14.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name, style = MaterialTheme.typography.titleMedium)
                                Text("ID: $billerId", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (billerId != "-") {
                                IconButton(onClick = {
                                    scope.launch {
                                        when (val res = apiClient.safeCall { it.deleteBiller(billerId) }) {
                                            is ApiResult.Success -> {
                                                snackbarHostState.showSnackbar("Biller deleted")
                                                load()
                                            }
                                            is ApiResult.Error -> snackbarHostState.showSnackbar(res.message)
                                        }
                                    }
                                }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete Biller", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showUpsertDialog) {
        var billerId by remember { mutableStateOf("") }
        var bankName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showUpsertDialog = false },
            title = { Text("Upsert Biller") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = billerId, onValueChange = { billerId = it }, label = { Text("Biller ID") }, singleLine = true)
                    OutlinedTextField(value = bankName, onValueChange = { bankName = it }, label = { Text("Bank Name") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (billerId.isBlank() || bankName.isBlank()) return@Button
                    val payload = JsonObject().apply {
                        addProperty("biller_id", billerId.trim())
                        addProperty("bank_name", bankName.trim())
                    }
                    scope.launch {
                        when (val res = apiClient.safeCall { it.upsertBiller(payload) }) {
                            is ApiResult.Success -> {
                                showUpsertDialog = false
                                snackbarHostState.showSnackbar("Biller saved")
                                load()
                            }
                            is ApiResult.Error -> snackbarHostState.showSnackbar(res.message)
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = { OutlinedButton(onClick = { showUpsertDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun NtfyTab(apiClient: ApiClient, snackbarHostState: SnackbarHostState) {
    val scope = rememberCoroutineScope()
    var topic by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    fun load() {
        scope.launch {
            isLoading = true
            error = null
            when (val res = apiClient.safeCall { it.getNtfyTopic() }) {
                is ApiResult.Success -> {
                    val obj = res.data.asObjectOrNull()
                    topic = obj?.str("topic", "ntfy_topic") ?: ""
                }
                is ApiResult.Error -> error = res.message
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    if (isLoading) {
        LoadingState("Loading Ntfy settings...")
        return
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (error != null) ErrorBanner(message = error!!, onRetry = { load() })

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Push Notification Topic (ntfy)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Subscribe to this topic in the ntfy Android app to receive credit card bill reminders.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("Ntfy Topic") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                val payload = JsonObject().apply { addProperty("topic", topic.trim()) }
                                when (val res = apiClient.safeCall { it.saveNtfyTopic(payload) }) {
                                    is ApiResult.Success -> snackbarHostState.showSnackbar("Ntfy topic saved")
                                    is ApiResult.Error -> snackbarHostState.showSnackbar(res.message)
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Save Topic") }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                when (val res = apiClient.safeCall { it.generateNtfyTopic() }) {
                                    is ApiResult.Success -> {
                                        topic = res.data.asObjectOrNull()?.str("topic", "ntfy_topic") ?: topic
                                        snackbarHostState.showSnackbar("Generated secure topic")
                                    }
                                    is ApiResult.Error -> snackbarHostState.showSnackbar(res.message)
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Generate")
                    }
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            when (val res = apiClient.safeCall { it.testNtfyNotification() }) {
                                is ApiResult.Success -> snackbarHostState.showSnackbar("Test notification sent")
                                is ApiResult.Error -> snackbarHostState.showSnackbar(res.message)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.NotificationsActive, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Send Test Notification")
                }
            }
        }
    }
}

@Composable
private fun AddCardDialog(
    onDismiss: () -> Unit,
    onSubmit: (CardRequest) -> Unit
) {
    var last4 by remember { mutableStateOf("") }
    var bankName by remember { mutableStateOf("") }
    var billDay by remember { mutableStateOf("") }
    var dueDay by remember { mutableStateOf("") }
    var billerId by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Credit Card") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = last4,
                    onValueChange = { if (it.length <= 4) last4 = it },
                    label = { Text("Last 4 Digits*") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                OutlinedTextField(value = bankName, onValueChange = { bankName = it }, label = { Text("Bank Name*") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = billDay,
                        onValueChange = { billDay = it },
                        label = { Text("Bill Day (1-31)*") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = dueDay,
                        onValueChange = { dueDay = it },
                        label = { Text("Due Day (1-31)*") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                OutlinedTextField(value = billerId, onValueChange = { billerId = it }, label = { Text("Biller ID (optional)") }, singleLine = true)
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it },
                    label = { Text("Registered Mobile (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val b = billDay.toIntOrNull()
                val d = dueDay.toIntOrNull()
                if (last4.length != 4 || bankName.isBlank() || b == null || b !in 1..31 || d == null || d !in 1..31) {
                    error = "Enter 4 digits, bank name, and valid bill/due days (1-31)"
                    return@Button
                }
                onSubmit(
                    CardRequest(
                        last4 = last4,
                        bankName = bankName.trim(),
                        billDay = b,
                        dueDay = d,
                        billerId = billerId.trim().ifBlank { null },
                        registeredMobile = mobile.trim().ifBlank { null }
                    )
                )
            }) { Text("Add Card") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
