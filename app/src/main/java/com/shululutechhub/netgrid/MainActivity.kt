package com.shululutechhub.netgrid

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.shululutechhub.netgrid.ui.screens.*
import com.shululutechhub.netgrid.ui.theme.*
import com.shululutechhub.netgrid.viewmodel.NetGridViewModel

private enum class NetGridTab(val label: String, val icon: ImageVector) {
    Overview("Overview", Icons.Default.Speed),
    Devices("Devices", Icons.Default.Devices),
    Analytics("Analytics", Icons.Default.BarChart),
    Pairing("Pairing", Icons.Default.Link),
    Settings("Settings", Icons.Default.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val viewModel = NetGridViewModel(applicationContext)

        setContent {
            NetGridTheme {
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
                                onRefresh = { viewModel.syncAgentStatus() },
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
                            NetGridTab.Settings -> SettingsScreen(
                                state = state,
                                onBlockModeChange = { viewModel.setDefaultBlockMode(it) },
                                onClearHistory = { viewModel.clearSpeedHistory() }
                            )
                        }
                    }
                }
            }
        }
    }
}
