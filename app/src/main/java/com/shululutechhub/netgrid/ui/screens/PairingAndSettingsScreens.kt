package com.shululutechhub.netgrid.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shululutechhub.netgrid.ui.theme.*
import com.shululutechhub.netgrid.viewmodel.NetGridUiState

@Composable
fun PairingScreen(
    state: NetGridUiState,
    onEndpointChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onPairConnect: () -> Unit,
    onStartPairing: () -> Unit,
    onSyncStatus: () -> Unit,
    onUnpair: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NgBackground)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Text("Pairing & Agent Sync", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)
            Text("Connect to NetGrid Windows Agent on Port 5050", fontSize = 12.sp, color = NgTextSecondary)
        }

        // Endpoint Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NgSurface),
                border = BorderStroke(1.dp, NgBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("NetGrid Agent Endpoint", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)
                    OutlinedTextField(
                        value = state.agentEndpoint,
                        onValueChange = onEndpointChange,
                        placeholder = { Text("http://192.168.1.29:5050", color = NgTextMuted) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )

                    Text("6-Digit Pairing Code", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)
                    OutlinedTextField(
                        value = state.pairingCodeInput,
                        onValueChange = onCodeChange,
                        placeholder = { Text("e.g. 482910", color = NgTextMuted) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )

                    Button(
                        onClick = onPairConnect,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NgQualityExcellent)
                    ) {
                        Text("Pair & Connect", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }

                    // Equal-width side-by-side action buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onStartPairing,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, NgBorder)
                        ) {
                            Text(
                                text = "Start Pairing",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onSyncStatus,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, NgBorder)
                        ) {
                            Text(
                                text = "Sync Agent Status",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Agent Status Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NgSurface),
                border = BorderStroke(1.dp, NgBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Agent Status", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)
                        Text(
                            text = if (state.isPaired) "Paired" else "Not Paired",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (state.isPaired) NgQualityGood else NgQualityWeak
                        )
                    }

                    val status = state.agentStatus
                    Text(
                        text = if (status != null)
                            "Network: ${status.networkName} • Router: ${status.routerDetected} • Devices: ${status.deviceCount}"
                        else
                            "Enter your Windows PC LAN IP (Port 5050) and tap Start Pairing.",
                        fontSize = 12.sp,
                        color = NgTextSecondary
                    )

                    if (!state.statusMessage.isNullOrBlank()) {
                        Text(state.statusMessage, fontSize = 12.sp, color = NgQualityExcellent)
                    }

                    if (state.isPaired) {
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = onUnpair,
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, NgQualityPoor),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NgQualityPoor)
                        ) {
                            Text("Unpair Device", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    state: NetGridUiState,
    onBlockModeChange: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NgBackground)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Text("Settings", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)
            Text("Device Control & App Preferences", fontSize = 12.sp, color = NgTextSecondary)
        }

        // Default Block Mode
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NgSurface),
                border = BorderStroke(1.dp, NgBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Default Block Method", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = state.defaultBlockMode == "InstantArp",
                            onClick = { onBlockModeChange("InstantArp") }
                        )
                        Column {
                            Text("Instant ARP (No Router Password)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = NgTextPrimary)
                            Text("Blocks device immediately on local LAN", fontSize = 11.sp, color = NgTextSecondary)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = state.defaultBlockMode == "RouterMac",
                            onClick = { onBlockModeChange("RouterMac") }
                        )
                        Column {
                            Text("Router MAC Filter (Permanent)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = NgTextPrimary)
                            Text("Uses configured router admin credentials", fontSize = 11.sp, color = NgTextSecondary)
                        }
                    }
                }
            }
        }

        // Data Management
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NgSurface),
                border = BorderStroke(1.dp, NgBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Speed Test Data", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)
                    OutlinedButton(
                        onClick = onClearHistory,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, NgBorder)
                    ) {
                        Text("Clear Speed Test History", color = NgTextPrimary)
                    }
                }
            }
        }

        // About NetGrid
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NgSurface),
                border = BorderStroke(1.dp, NgBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("About NetGrid", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)
                    Text("NetGrid — Network Monitor & Device Control", fontSize = 12.sp, color = NgTextSecondary)
                    Text("Version 1.0.0 • By Shululu TechHub", fontSize = 12.sp, color = NgQualityExcellent)
                }
            }
        }
    }
}
