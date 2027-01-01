package com.shululutechhub.netgrid.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.shululutechhub.netgrid.models.LanDevice
import com.shululutechhub.netgrid.models.NetworkQualityTier
import com.shululutechhub.netgrid.ui.theme.*
import com.shululutechhub.netgrid.utils.DeviceIdentificationEngine
import com.shululutechhub.netgrid.utils.DeviceIdentityRegistry
import com.shululutechhub.netgrid.utils.NetGridSessionCache
import com.shululutechhub.netgrid.utils.getCustomDeviceName
import com.shululutechhub.netgrid.utils.saveCustomDeviceName
import com.shululutechhub.netgrid.viewmodel.NetGridUiState
import kotlinx.coroutines.launch

@Composable
fun OverviewScreen(
    state: NetGridUiState,
    onStartSpeedTest: () -> Unit,
    onRefresh: () -> Unit
) {
    val speed = state.lastSpeedResult
    val progress = state.speedProgress
    val activeTier = if (progress.isRunning) progress.tier
    else if (speed != null) NetworkQualityTier.evaluateSpeed(speed.downloadMbps, speed.pingMs)
    else if (state.ispInfo.isOnline) NetworkQualityTier.Good else NetworkQualityTier.Poor

    val isWifiConnected = state.wifiFactors.localIp.contains(".") &&
        state.wifiFactors.ssid.isNotBlank() &&
        !state.wifiFactors.ssid.equals("Not Connected", ignoreCase = true) &&
        !state.wifiFactors.ssid.equals("<unknown ssid>", ignoreCase = true)

    var selectedTopologyNode by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NgBackground)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        // Centered Router / Network Name Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isWifiConnected) Icons.Default.Wifi else Icons.Default.Public,
                    contentDescription = "Network",
                    tint = NgQualityGood,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isWifiConnected) state.wifiFactors.ssid else state.cellularFactors.carrierName.ifBlank { "Mobile Data" },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = NgTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Network Topology Card (Wi-Fi: ISP -> Router -> Phone | Mobile Data: Globe -> Phone)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NgSurface),
                border = BorderStroke(1.dp, NgBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Network Topology", fontSize = 13.sp, color = NgTextSecondary, fontWeight = FontWeight.SemiBold)
                        Text("Tap node for details", fontSize = 10.sp, color = NgTextMuted)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. ISP (Wi-Fi) au Dunia/Internet (Mobile Data)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedTopologyNode = "ISP" }
                                .padding(vertical = 4.dp)
                        ) {
                            if (isWifiConnected) {
                                IspLogoBadge(
                                    code = state.ispInfo.ispCode,
                                    logoUrl = state.ispInfo.logoUrl
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(NgQualityExcellent.copy(alpha = 0.16f))
                                        .border(1.5.dp, NgQualityExcellent, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Public, contentDescription = "Internet", tint = NgQualityExcellent, modifier = Modifier.size(26.dp))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (isWifiConnected) state.ispInfo.displayName else "Internet",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = NgTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isWifiConnected) state.ispInfo.publicIp else state.cellularFactors.carrierName.ifBlank { state.ispInfo.publicIp },
                                fontSize = 10.sp,
                                color = NgTextMuted,
                                maxLines = 1
                            )
                        }

                        Box(
                            modifier = Modifier
                                .width(if (isWifiConnected) 28.dp else 56.dp)
                                .height(2.dp)
                                .background(activeTier.color())
                        )

                        // 2. Router (Inaonekana kwenye Wi-Fi pekee)
                        if (isWifiConnected) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { selectedTopologyNode = "ROUTER" }
                                    .padding(vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(NgElevated)
                                        .border(1.dp, NgBorder, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Router, contentDescription = "Router", tint = NgTextPrimary)
                                }
                                Spacer(Modifier.height(6.dp))
                                Text("Router", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)
                                Text(state.wifiFactors.gatewayIp, fontSize = 10.sp, color = NgTextMuted)
                            }

                            Box(
                                modifier = Modifier
                                    .width(28.dp)
                                    .height(2.dp)
                                    .background(NgQualityGood)
                            )
                        }

                        // 3. This Phone
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedTopologyNode = "PHONE" }
                                .padding(vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(NgElevated)
                                    .border(1.dp, NgBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Smartphone, contentDescription = "Phone", tint = NgTextPrimary)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = Build.MODEL ?: "This Phone",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = NgTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isWifiConnected) state.wifiFactors.localIp else state.cellularFactors.networkType,
                                fontSize = 10.sp,
                                color = NgTextMuted
                            )
                        }
                    }
                }
            }
        }

        // Real Speed Test Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NgSurface),
                border = BorderStroke(1.dp, NgBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onStartSpeedTest,
                        enabled = !progress.isRunning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NgQualityExcellent)
                    ) {
                        Text(
                            text = if (progress.isRunning) "${progress.phase}... ${progress.percent}%" else "Start Speed Test",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }

                    if (progress.isRunning) {
                        LinearProgressIndicator(
                            progress = { progress.percent / 100f },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = progress.tier.color(),
                            trackColor = NgElevated
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricBox(
                            title = "Download",
                            value = if (progress.isRunning && progress.phase == "Download") "${progress.currentMbps} Mbps"
                            else "${speed?.downloadMbps ?: 0.0} Mbps",
                            accent = NgQualityExcellent,
                            modifier = Modifier.weight(1f)
                        )
                        MetricBox(
                            title = "Upload",
                            value = if (progress.isRunning && progress.phase == "Upload") "${progress.currentMbps} Mbps"
                            else "${speed?.uploadMbps ?: 0.0} Mbps",
                            accent = NgQualityGood,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricBox(
                            title = "Ping",
                            value = "${if (progress.isRunning) progress.pingMs else speed?.pingMs ?: 0.0} ms",
                            accent = NetworkQualityTier.evaluatePing(speed?.pingMs ?: progress.pingMs).color(),
                            modifier = Modifier.weight(1f)
                        )
                        MetricBox(
                            title = "Jitter",
                            value = "${speed?.jitterMs ?: 0.0} ms",
                            accent = NgTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // WiFi Speed Factors
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NgSurface),
                border = BorderStroke(1.dp, NgBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("WiFi Speed Factors", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)
                    FactorRow("Spectrum / Band", state.wifiFactors.band, NgQualityExcellent)
                    FactorRow("Link Speed", "${state.wifiFactors.linkSpeedMbps} Mbps", NgQualityGood)
                    FactorRow(
                        "Signal Strength",
                        "${state.wifiFactors.rssiDbm} dBm",
                        if (state.wifiFactors.rssiDbm > -65) NgQualityGood else if (state.wifiFactors.rssiDbm > -80) NgQualityFair else NgQualityPoor
                    )
                }
            }
        }

        // Cellular Speed Factors
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NgSurface),
                border = BorderStroke(1.dp, NgBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Cellular Speed Factors", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)
                    FactorRow("Provider", state.cellularFactors.carrierName, NgTextPrimary)
                    FactorRow("Standard", state.cellularFactors.networkType, NgQualityExcellent)
                    FactorRow("Signal", "${state.cellularFactors.signalDbm} dBm", NgQualityFair)
                }
            }
        }
    }

    // Topology Node Details Dialog
    selectedTopologyNode?.let { node ->
        TopologyNodeDetailsDialog(
            nodeType = node,
            isWifi = isWifiConnected,
            state = state,
            onDismiss = { selectedTopologyNode = null }
        )
    }
}

@Composable
private fun TopologyNodeDetailsDialog(
    nodeType: String,
    isWifi: Boolean,
    state: NetGridUiState,
    onDismiss: () -> Unit
) {
    val title = when (nodeType) {
        "ISP" -> if (isWifi) "ISP Provider Details" else "Internet / Cellular Details"
        "ROUTER" -> "Router / Gateway Details"
        else -> "This Phone Details"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NgSurface,
        title = { Text(title, color = NgTextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (nodeType) {
                    "ISP" -> {
                        FactorRow("Provider", state.ispInfo.displayName.ifBlank { state.cellularFactors.carrierName }, NgTextPrimary)
                        FactorRow("Public IP", state.ispInfo.publicIp.ifBlank { "--" }, NgQualityExcellent)
                        FactorRow("Status", if (state.ispInfo.isOnline) "Online" else "Offline", if (state.ispInfo.isOnline) NgQualityGood else NgQualityPoor)
                        FactorRow("Connection", if (isWifi) "Wi-Fi Broadband" else "Mobile Data (${state.cellularFactors.networkType})", NgTextSecondary)
                    }
                    "ROUTER" -> {
                        FactorRow("SSID", state.wifiFactors.ssid, NgTextPrimary)
                        FactorRow("Gateway IP", state.wifiFactors.gatewayIp, NgQualityExcellent)
                        FactorRow("Band", state.wifiFactors.band, NgQualityGood)
                        FactorRow("Link Speed", "${state.wifiFactors.linkSpeedMbps} Mbps", NgTextPrimary)
                        FactorRow("Signal", "${state.wifiFactors.rssiDbm} dBm", NgQualityFair)
                    }
                    else -> {
                        FactorRow("Device", "${Build.MANUFACTURER} ${Build.MODEL}", NgTextPrimary)
                        FactorRow("Android", "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", NgTextSecondary)
                        FactorRow("Local IP", if (isWifi) state.wifiFactors.localIp else "Cellular NAT", NgQualityExcellent)
                        FactorRow("Active Mode", if (isWifi) "Wi-Fi" else state.cellularFactors.networkType, NgQualityGood)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = NgQualityExcellent, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun IspLogoBadge(code: String, logoUrl: String) {
    val bg = when (code) {
        "TTCL" -> Color(0xFF1D4ED8)
        "VODACOM" -> Color(0xFFDC2626)
        "YAS" -> Color(0xFFFACC15)
        "HALOTEL" -> Color(0xFFEA580C)
        "AIRTEL" -> Color(0xFFB91C1C)
        "ZANTEL" -> Color(0xFF16A34A)
        "STARLINK" -> Color(0xFF334155)
        else -> NgElevated
    }
    val textColor = if (code == "YAS") Color.Black else Color.White
    val shortLabel = if (code == "DEFAULT") "ISP" else code.take(4)

    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(if (logoUrl.isNotBlank()) Color.White else bg)
            .border(1.5.dp, NgBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (logoUrl.isNotBlank()) {
            AsyncImage(
                model = logoUrl,
                contentDescription = code,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp)
                    .clip(CircleShape)
            )
        } else {
            Text(shortLabel, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = textColor)
        }
    }
}

@Composable
private fun MetricBox(title: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(NgElevated)
            .padding(12.dp)
    ) {
        Text(title, fontSize = 11.sp, color = NgTextSecondary)
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = accent)
    }
}

@Composable
private fun FactorRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, color = NgTextSecondary)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}

@Composable
fun DevicesScreen(
    state: NetGridUiState,
    onRefresh: () -> Unit,
    onBlock: (String) -> Unit,
    onUnblock: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("All") }
    var unifiedDevices by remember { mutableStateOf(NetGridSessionCache.lanDevices) }
    var isUnifiedScanning by remember { mutableStateOf(false) }
    var selectedDevice by remember { mutableStateOf<LanDevice?>(null) }
    var renameTick by remember { mutableIntStateOf(0) }

    fun runScan() {
        onRefresh()
        if (!isUnifiedScanning) {
            scope.launch {
                isUnifiedScanning = true
                try {
                    unifiedDevices = DeviceIdentificationEngine.runUnifiedScan(
                        context = context,
                        gatewayIp = state.wifiFactors.gatewayIp,
                        localIp = state.wifiFactors.localIp,
                        localDeviceLabel = Build.MODEL ?: "This Phone"
                    )
                } finally {
                    isUnifiedScanning = false
                }
            }
        }
    }

    LaunchedEffect(state.wifiFactors.localIp) {
        if (!NetGridSessionCache.hasScannedOnce && state.wifiFactors.localIp.contains(".")) {
            runScan()
        }
    }

    val merged = remember(unifiedDevices, state.devices, renameTick) {
        val byIp = LinkedHashMap<String, LanDevice>()
        state.devices.forEach { byIp[it.ip] = it }
        unifiedDevices.forEach { byIp[it.ip] = it }
        byIp.values.map { d ->
            val custom = getCustomDeviceName(context, d.ip)
            if (!custom.isNullOrBlank()) d.copy(name = custom) else d
        }.sortedBy { it.ip.substringAfterLast(".").toIntOrNull() ?: 999 }
    }

    val filtered = remember(merged, search, statusFilter) {
        merged.filter { d ->
            val matchesSearch = search.isBlank() ||
                d.name.contains(search, ignoreCase = true) ||
                d.ip.contains(search, ignoreCase = true) ||
                d.mac.contains(search, ignoreCase = true)
            val matchesStatus = statusFilter == "All" || d.status.equals(statusFilter, ignoreCase = true)
            matchesSearch && matchesStatus
        }
    }

    val openRouterAdmin: () -> Unit = {
        val gw = state.wifiFactors.gatewayIp
        val targetUrl = if (gw.contains(".")) "http://$gw" else "http://192.168.1.1"
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
        } catch (_: Exception) {
        }
    }

    val scanningNow = isUnifiedScanning || state.isScanningLan

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NgBackground)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Devices", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)
                Text(
                    text = if (scanningNow) "Identifying Wi-Fi devices (mDNS, UPnP, NetBIOS)..."
                    else "${merged.size} discovered • ${if (state.isPaired) state.defaultBlockMode else "Unified Scan"}",
                    fontSize = 12.sp,
                    color = NgTextSecondary
                )
            }
            IconButton(onClick = { runScan() }, enabled = !scanningNow) {
                Icon(Icons.Default.Refresh, contentDescription = "Scan", tint = NgQualityExcellent)
            }
        }

        if (scanningNow) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                color = NgQualityExcellent,
                trackColor = NgElevated
            )
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search by name, IP, MAC...", color = NgTextMuted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = NgTextMuted) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        )

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All", "Online", "Blocked", "Offline").forEach { filter ->
                FilterChip(
                    selected = statusFilter == filter,
                    onClick = { statusFilter = filter },
                    label = { Text(filter, fontSize = 12.sp) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (scanningNow) "Scanning your Wi-Fi network..." else "No devices found. Tap Refresh to scan Wi-Fi.",
                    color = NgTextSecondary,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filtered, key = { it.ip }) { device ->
                    DeviceCard(
                        device = device,
                        isPaired = state.isPaired,
                        onCardClick = { selectedDevice = device },
                        onBlock = {
                            if (state.isPaired) onBlock(device.mac) else openRouterAdmin()
                        },
                        onUnblock = {
                            if (state.isPaired) onUnblock(device.mac) else openRouterAdmin()
                        }
                    )
                }
            }
        }
    }

    selectedDevice?.let { dev ->
        DeviceDetailsDialog(
            device = dev,
            onDismiss = { selectedDevice = null },
            onRename = { newName ->
                saveCustomDeviceName(context, dev.ip, newName)
                renameTick++
                selectedDevice = dev.copy(name = newName)
            }
        )
    }
}

@Composable
private fun DeviceCard(
    device: LanDevice,
    isPaired: Boolean,
    onCardClick: () -> Unit,
    onBlock: () -> Unit,
    onUnblock: () -> Unit
) {
    val meta = DeviceIdentityRegistry.metadataByIp[device.ip]
    val statusColor = when (device.status.lowercase()) {
        "online" -> NgQualityGood
        "limited" -> NgQualityFair
        "blocked" -> NgQualityPoor
        else -> NgTextMuted
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable { onCardClick() },
        colors = CardDefaults.cardColors(containerColor = NgSurface),
        border = BorderStroke(1.dp, NgBorder),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(device.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = NgTextPrimary)
                    Text("${device.ip} • ${device.mac}", fontSize = 11.sp, color = NgTextMuted)
                    val subtitle = buildString {
                        append(meta?.category ?: device.type)
                        meta?.manufacturer?.let { append(" • $it") }
                        meta?.confidence?.let { append(" • ${it.label}") }
                    }
                    Text(subtitle, fontSize = 11.sp, color = NgTextSecondary)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(statusColor.copy(alpha = 0.18f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(device.status, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = statusColor)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onBlock,
                    modifier = Modifier.weight(1f).height(38.dp),
                    border = BorderStroke(1.dp, NgQualityPoor.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NgQualityPoor)
                ) {
                    Text(
                        text = if (isPaired) "Block" else "Block (Router)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onUnblock,
                    modifier = Modifier.weight(1f).height(38.dp),
                    border = BorderStroke(1.dp, NgQualityExcellent.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NgQualityExcellent)
                ) {
                    Text(
                        text = if (isPaired) "Unblock" else "Router Admin",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceDetailsDialog(
    device: LanDevice,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit
) {
    val meta = DeviceIdentityRegistry.metadataByIp[device.ip]
    var nameInput by remember(device.name) { mutableStateOf(device.name) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = NgSurface),
            border = BorderStroke(1.dp, NgBorder),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Device Details", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = NgTextSecondary)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Device Name", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { onRename(nameInput) },
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(NgQualityExcellent)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = "Save", tint = Color.White)
                    }
                }

                HorizontalDivider(color = NgBorder.copy(alpha = 0.5f))
                FactorRow("IP Address", device.ip, NgQualityExcellent)
                FactorRow("MAC Address", meta?.macAddress ?: device.mac, NgTextPrimary)
                FactorRow("Hostname", meta?.hostname ?: "Unavailable", NgTextSecondary)
                FactorRow("Manufacturer", meta?.manufacturer ?: "Unknown", NgTextPrimary)
                FactorRow("Category", meta?.category ?: device.type, NgQualityGood)
                FactorRow("Confidence", meta?.confidence?.label ?: "Low", NgQualityFair)
                FactorRow(
                    "Discovery",
                    meta?.discoveryMethods?.joinToString(", ")?.ifBlank { "LAN Sweep" } ?: "LAN Sweep",
                    NgTextSecondary
                )
            }
        }
    }
}
