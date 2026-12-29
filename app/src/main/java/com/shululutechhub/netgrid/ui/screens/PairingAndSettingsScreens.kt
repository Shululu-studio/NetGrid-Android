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
import androidx.compose.ui.text.style.TextAlign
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
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(vertical = 20.dp)
    ) {
        // Centered Header
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Pairing & Agent Sync",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = NgTextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Connect to NetGrid Windows Agent on Port 5050",
                    fontSize = 12.sp,
                    color = NgTextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Centered Endpoint & Pairing Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NgSurface),
                border = BorderStroke(1.dp, NgBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "NetGrid Agent Endpoint",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = NgTextPrimary,
                        textAlign = TextAlign.Center
                    )

                    OutlinedTextField(
                        value = state.agentEndpoint,
                        onValueChange = onEndpointChange,
                        placeholder = {
                            Text(
                                text = "http://192.168.1.29:5050",
                                color = NgTextMuted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        },
                        textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )

                    Text(
                        text = "6-Digit Pairing Code",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = NgTextPrimary,
                        textAlign = TextAlign.Center
                    )

                    OutlinedTextField(
                        value = state.pairingCodeInput,
                        onValueChange = onCodeChange,
                        placeholder = {
                            Text(
                                text = "482910",
                                color = NgTextMuted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        },
                        textStyle = LocalTextStyle.current.copy(
                            textAlign = TextAlign.Center,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 6.sp
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )

                    Button(
                        onClick = onPairConnect,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NgQualityExcellent)
                    ) {
                        Text(
                            text = "Pair & Connect",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onStartPairing,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, NgBorder),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text(
                                text = "Start Pairing",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onSyncStatus,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, NgBorder),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text(
                                text = "Sync Status",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Centered Agent Status Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NgSurface),
                border = BorderStroke(1.dp, NgBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Agent Status",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = NgTextPrimary,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = if (state.isPaired) "Paired" else "Not Paired",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (state.isPaired) NgQualityGood else NgQualityWeak,
                        textAlign = TextAlign.Center
                    )

                    val status = state.agentStatus
                    Text(
                        text = if (status != null)
                            "Network: ${status.networkName}\nRouter: ${status.routerDetected} • Devices: ${status.deviceCount}"
                        else
                            "Enter your Windows PC LAN IP (Port 5050) and tap Start Pairing.",
                        fontSize = 12.sp,
                        color = NgTextSecondary,
                        textAlign = TextAlign.Center
                    )

                    if (!state.statusMessage.isNullOrBlank()) {
                        Text(
                            text = state.statusMessage,
                            fontSize = 12.sp,
                            color = NgQualityExcellent,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (state.isPaired) {
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = onUnpair,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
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
