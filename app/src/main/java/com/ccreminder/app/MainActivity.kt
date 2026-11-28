package com.ccreminder.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.ccreminder.app.data.remote.ApiClient
import com.ccreminder.app.ui.auth.LoginScreen
import com.ccreminder.app.ui.auth.ServerSetupScreen
import com.ccreminder.app.ui.cards.CardsScreen
import com.ccreminder.app.ui.payments.PaymentsScreen
import com.ccreminder.app.ui.settings.SettingsScreen
import com.ccreminder.app.ui.theme.CcReminderTheme

class MainActivity : ComponentActivity() {
    private lateinit var apiClient: ApiClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        apiClient = (application as CcReminderApp).apiClient
        intent?.data?.let { apiClient.handleAuthDeepLink(it) }

        setContent {
            CcReminderTheme {
                val hasConfiguredBaseUrl by apiClient.hasConfiguredBaseUrl.collectAsState()
                val isAuthenticated by apiClient.isAuthenticated.collectAsState()

                when {
                    !hasConfiguredBaseUrl -> ServerSetupScreen(apiClient = apiClient)
                    !isAuthenticated -> LoginScreen(
                        apiClient = apiClient,
                        onLoginSuccess = { }
                    )
                    else -> MainAppShell(
                        apiClient = apiClient,
                        onLoggedOut = { }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.let { apiClient.handleAuthDeepLink(it) }
    }
}

private enum class MainTab(val label: String, val icon: ImageVector) {
    PAYMENTS("Bills", Icons.Outlined.ReceiptLong),
    CARDS("Cards", Icons.Outlined.CreditCard),
    SETTINGS("Settings", Icons.Outlined.Settings)
}

@Composable
private fun MainAppShell(
    apiClient: ApiClient,
    onLoggedOut: () -> Unit
) {
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = MainTab.entries

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedIndex == index,
                        onClick = { selectedIndex = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (tabs[selectedIndex]) {
                MainTab.PAYMENTS -> PaymentsScreen(apiClient)
                MainTab.CARDS -> CardsScreen(apiClient)
                MainTab.SETTINGS -> SettingsScreen(apiClient, onLoggedOut = onLoggedOut)
            }
        }
    }
}
