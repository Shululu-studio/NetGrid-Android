package com.shululutechhub.netgrid

import android.Manifest
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.shululutechhub.netgrid.ui.screens.AnalyticsScreen
import com.shululutechhub.netgrid.ui.screens.DevicesScreen
import com.shululutechhub.netgrid.ui.screens.OverviewScreen
import com.shululutechhub.netgrid.ui.screens.PairingScreen
import com.shululutechhub.netgrid.ui.theme.NetGridTheme
import com.shululutechhub.netgrid.ui.theme.NgBackground
import com.shululutechhub.netgrid.ui.theme.NgElevated
import com.shululutechhub.netgrid.ui.theme.NgQualityExcellent
import com.shululutechhub.netgrid.ui.theme.NgSurface
import com.shululutechhub.netgrid.ui.theme.NgTextMuted
import com.shululutechhub.netgrid.viewmodel.NetGridViewModel

private enum class NetGridTab(val label: String, val icon: ImageVector) {
    Overview("Overview", Icons.Default.Speed),
    Devices("Devices", Icons.Default.Devices),
    Analytics("Analytics", Icons.Default.BarChart),
    Pairing("Pairing", Icons.Default.Link)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val crashPrefs = getSharedPreferences("netgrid_crash", Context.MODE_PRIVATE)
        val previousCrash = crashPrefs.getString("last_crash", null)

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val stack = throwable.stackTraceToString().take(3000)
            crashPrefs.edit().putString("last_crash", stack).commit()
            defaultHandler?.uncaughtException(thread, throwable)
        }

        if (!previousCrash.isNullOrBlank()) {
            crashPrefs.edit().remove("last_crash").apply()
            showFallbackError("PREVIOUS CRASH LOG:\n\n$previousCrash")
            return
        }

        try {
            val viewModel = NetGridViewModel(applicationContext)

            setContent {
                NetGridTheme {
                    NetGridApp(viewModel = viewModel)
                }
            }
        } catch (e: Throwable) {
            showFallbackError("STARTUP CRASH:\n\n${e.stackTraceToString()}")
        }
    }

    private fun showFallbackError(message: String) {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(AndroidColor.parseColor("#111318"))
            setPadding(32, 64, 32, 32)
        }
        val tv = TextView(this).apply {
            text = message
            setTextColor(AndroidColor.parseColor("#F87171"))
            textSize = 13f
        }
        scroll.addView(tv)
        setContentView(scroll)
    }
}

@Composable
private fun NetGridApp(viewModel: NetGridViewModel) {
    val state by viewModel.uiState.collectAsState()
    var currentTab by remember { mutableStateOf(NetGridTab.Overview) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshLocalTelemetry(forceIsp = true)
    }

    LaunchedEffect(Unit) {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.READ_PHONE_STATE
            )
        )
    }

    Scaffold(
        containerColor = NgBackground,
        bottomBar = {
            NavigationBar(containerColor = NgSurface) {
                NetGridTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = NgQualityExcellent,
                            selectedTextColor = NgQualityExcellent,
                            unselectedIconColor = NgTextMuted,
                            unselectedTextColor = NgTextMuted,
                            indicatorColor = NgElevated
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (currentTab) {
                NetGridTab.Overview -> OverviewScreen(
                    state = state,
                    onStartSpeedTest = { viewModel.startSpeedTest() },
                    onRefresh = { viewModel.refreshLocalTelemetry(forceIsp = true) }
                )
                NetGridTab.Devices -> DevicesScreen(
                    state = state,
                    onRefresh = { viewModel.refreshDevices() },
                    onBlock = { mac -> viewModel.blockDevice(mac) },
                    onUnblock = { mac -> viewModel.unblockDevice(mac) }
                )
                NetGridTab.Analytics -> AnalyticsScreen(state = state)
                NetGridTab.Pairing -> PairingScreen(
                    state = state,
                    onEndpointChange = { viewModel.updateEndpoint(it) },
                    onCodeChange = { viewModel.updatePairingCode(it) },
                    onPairConnect = { viewModel.completePairing() },
                    onStartPairing = { viewModel.startPairing() },
                    onSyncStatus = { viewModel.syncAgentStatus() },
                    onUnpair = { viewModel.unpair() }
                )
            }
        }
    }
}
