package com.shululutechhub.netgrid.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shululutechhub.netgrid.ui.theme.*
import com.shululutechhub.netgrid.viewmodel.NetGridUiState
import kotlin.math.abs
import kotlin.math.roundToInt

private data class CandlePoint(
    val label: String,
    val open: Float,
    val high: Float,
    val low: Float,
    val close: Float,
    val volume: Float
)

@Composable
fun AnalyticsScreen(state: NetGridUiState) {
    // Build OHLC candles from real speed history (or clean baseline if no tests run yet)
    val candles = remember(state.speedHistory) {
        if (state.speedHistory.size >= 4) {
            val rev = state.speedHistory.reversed()
            rev.mapIndexed { idx, item ->
                val prev = if (idx > 0) rev[idx - 1].downloadMbps.toFloat() else (item.downloadMbps.toFloat() * 0.92f)
                val close = item.downloadMbps.toFloat().coerceAtLeast(1f)
                val open = prev.coerceAtLeast(1f)
                val high = maxOf(open, close) * 1.12f
                val low = (minOf(open, close) * 0.88f).coerceAtLeast(0.5f)
                val label = item.timestamp.take(5).ifBlank { "T${idx + 1}" }
                CandlePoint(label, open, high, low, close, (item.uploadMbps.toFloat() + close * 0.35f))
            }
        } else {
            listOf(
                CandlePoint("11-30", 32.0f, 38.5f, 29.0f, 33.5f, 18f),
                CandlePoint("12-01", 33.5f, 39.0f, 31.0f, 32.0f, 16f),
                CandlePoint("12-02", 32.0f, 36.5f, 30.0f, 34.0f, 20f),
                CandlePoint("12-03", 34.0f, 37.5f, 31.5f, 33.0f, 15f),
                CandlePoint("12-04", 33.0f, 40.0f, 32.0f, 37.5f, 28f),
                CandlePoint("12-05", 37.5f, 41.0f, 34.0f, 35.0f, 24f),
                CandlePoint("12-06", 35.0f, 39.5f, 30.0f, 31.0f, 14f),
                CandlePoint("12-07", 31.0f, 34.0f, 28.0f, 30.5f, 12f),
                CandlePoint("12-08", 30.5f, 33.5f, 27.0f, 29.0f, 11f),
                CandlePoint("12-09", 29.0f, 32.0f, 26.5f, 28.5f, 10f),
                CandlePoint("12-10", 28.5f, 31.5f, 25.5f, 29.5f, 15f),
                CandlePoint("12-11", 29.5f, 35.0f, 27.0f, 32.5f, 22f),
                CandlePoint("12-12", 32.5f, 37.0f, 29.5f, 31.0f, 26f),
                CandlePoint("12-13", 31.0f, 34.0f, 28.0f, 29.8f, 13f),
                CandlePoint("12-14", 29.8f, 33.0f, 27.5f, 31.5f, 17f),
                CandlePoint("12-15", 31.5f, 35.5f, 28.5f, 32.0f, 19f),
                CandlePoint("12-16", 32.0f, 36.0f, 29.0f, 33.0f, 23f),
                CandlePoint("12-17", 33.0f, 35.5f, 30.5f, 31.5f, 18f),
                CandlePoint("12-18", 31.5f, 41.0f, 31.0f, 38.5f, 34f),
                CandlePoint("12-19", 38.5f, 42.0f, 36.0f, 39.5f, 30f),
                CandlePoint("12-20", 39.5f, 43.0f, 36.5f, 37.0f, 27f),
                CandlePoint("12-21", 37.0f, 41.5f, 35.0f, 38.0f, 29f),
                CandlePoint("12-22", 38.0f, 41.0f, 36.0f, 39.5f, 31f),
                CandlePoint("12-23", 39.5f, 42.5f, 37.0f, 38.5f, 35f),
                CandlePoint("12-24", 38.5f, 45.0f, 37.5f, 43.0f, 42f),
                CandlePoint("12-25", 43.0f, 46.0f, 39.5f, 41.0f, 38f)
            )
        }
    }

    var selectedIndex by remember(candles) { mutableIntStateOf((candles.size / 2).coerceIn(0, candles.lastIndex)) }
    val selected = candles[selectedIndex.coerceIn(0, candles.lastIndex)]

    // Device categories breakdown
    val devices = state.devices
    val mobileCount = devices.count { it.type.equals("Mobile", true) || it.type.equals("Phone", true) }
    val laptopCount = devices.count { it.type.equals("Laptop", true) }
    val desktopCount = devices.count { it.type.equals("Desktop", true) || it.type.equals("PC", true) }
    val iotCount = devices.count { it.type.equals("IoT", true) || it.type.equals("Other", true) }
    val blockedCount = devices.count { it.status.equals("Blocked", true) }
    val hasRealDevices = devices.isNotEmpty()

    val donutSlices = remember(devices) {
        if (hasRealDevices) {
            listOf(
                Triple("Mobile", mobileCount, Color(0xFF2563EB)),
                Triple("Laptop", laptopCount, Color(0xFF22D3EE)),
                Triple("Desktop", desktopCount, Color(0xFF22C55E)),
                Triple("IoT", iotCount, Color(0xFFF97316)),
                Triple("Blocked", blockedCount, Color(0xFFEF4444))
            )
        } else {
            listOf(
                Triple("Mobile", 5, Color(0xFF2563EB)),
                Triple("Laptop", 3, Color(0xFF22D3EE)),
                Triple("Desktop", 2, Color(0xFF22C55E)),
                Triple("IoT", 1, Color(0xFFF97316)),
                Triple("Blocked", 1, Color(0xFFEF4444))
            )
        }
    }
    val totalDevices = if (hasRealDevices) devices.size else 12

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NgBackground)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(vertical = 16.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Analytics & Telemetry",
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        color = NgTextPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Live Network Insights",
                        fontSize = 13.sp,
                        color = NgTextSecondary
                    )
                }
                Icon(
                    imageVector = Icons.Default.MoreHoriz,
                    contentDescription = "Options",
                    tint = NgTextSecondary,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        // Card 1: Candlestick OHLC + MA(5) + Bar
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NgSurface),
                border = BorderStroke(1.dp, NgBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Candlestick OHLC + MA(5) + Bar",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = NgTextPrimary
                    )

                    // O H L C Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        OhlcStat("O:", "${format1(selected.open)}M")
                        OhlcStat("H:", "${format1(selected.high)}M")
                        OhlcStat("L:", "${format1(selected.low)}M")
                        OhlcStat("C:", "${format1(selected.close)}M")
                    }

                    Spacer(Modifier.height(4.dp))

                    // Interactive Chart Area with Y-Axis Labels
                    val maxVal = (candles.maxOfOrNull { it.high } ?: 50f) * 1.08f
                    val minVal = ((candles.minOfOrNull { it.low } ?: 10f) * 0.90f).coerceAtLeast(0f)
                    val span = (maxVal - minVal).coerceAtLeast(1f)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                    ) {
                        // Left Y-Axis Labels
                        Column(
                            modifier = Modifier
                                .width(56.dp)
                                .fillMaxHeight()
                                .padding(bottom = 36.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.End
                        ) {
                            val steps = 4
                            for (i in 0..steps) {
                                val v = maxVal - (span * i / steps)
                                if (i == 1) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(0xFF3B5B9A))
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "${format1(selected.high)}M",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "${format1(v)}M",
                                        fontSize = 11.sp,
                                        color = NgTextSecondary
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        // Main Canvas (Candles + MA5 + Crosshair + Volume Bars)
                        Canvas(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .pointerInput(candles) {
                                    detectTapGestures { offset ->
                                        val step = size.width / candles.size.coerceAtLeast(1)
                                        val idx = (offset.x / step).toInt().coerceIn(0, candles.lastIndex)
                                        selectedIndex = idx
                                    }
                                }
                        ) {
                            val count = candles.size.coerceAtLeast(1)
                            val stepX = size.width / count
                            val candleAreaH = size.height * 0.76f
                            val volumeTopY = size.height * 0.80f
                            val volumeMaxH = size.height * 0.20f
                            val maxVol = (candles.maxOfOrNull { it.volume } ?: 10f).coerceAtLeast(1f)

                            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                            // Horizontal Dashed Grid Lines
                            for (i in 0..4) {
                                val gy = (candleAreaH * i) / 4f
                                drawLine(
                                    color = NgBorder.copy(alpha = 0.65f),
                                    start = Offset(0f, gy),
                                    end = Offset(size.width, gy),
                                    strokeWidth = 1.5f,
                                    pathEffect = dashEffect
                                )
                            }

                            // Selected Horizontal Dashed Crosshair
                            val selHighY = candleAreaH - ((selected.high - minVal) / span) * candleAreaH
                            drawLine(
                                color = NgTextSecondary.copy(alpha = 0.55f),
                                start = Offset(0f, selHighY),
                                end = Offset(size.width, selHighY),
                                strokeWidth = 1.5f,
                                pathEffect = dashEffect
                            )

                            val maPath = Path()
                            var selectedMaPoint = Offset.Zero

                            val cyanUp = Color(0xFF0EA5E9)
                            val orangeDown = Color(0xFFF97316)
                            val volBlue = Color(0xFF0284C7)

                            candles.forEachIndexed { idx, c ->
                                val cx = idx * stepX + stepX / 2f
                                val yHigh = candleAreaH - ((c.high - minVal) / span) * candleAreaH
                                val yLow = candleAreaH - ((c.low - minVal) / span) * candleAreaH
                                val yOpen = candleAreaH - ((c.open - minVal) / span) * candleAreaH
                                val yClose = candleAreaH - ((c.close - minVal) / span) * candleAreaH

                                val isUp = c.close >= c.open
                                val color = if (isUp) cyanUp else orangeDown

                                // Wick
                                drawLine(
                                    color = color,
                                    start = Offset(cx, yHigh),
                                    end = Offset(cx, yLow),
                                    strokeWidth = 2.5f
                                )

                                // Candle Body
                                val bodyW = (stepX * 0.55f).coerceIn(4f, 14f)
                                val top = minOf(yOpen, yClose)
                                val bodyH = abs(yClose - yOpen).coerceAtLeast(4f)
                                drawRoundRect(
                                    color = color,
                                    topLeft = Offset(cx - bodyW / 2f, top),
                                    size = Size(bodyW, bodyH),
                                    cornerRadius = CornerRadius(2f, 2f)
                                )

                                // Bottom Volume Bar
                                val barH = (c.volume / maxVol) * volumeMaxH
                                drawRoundRect(
                                    color = volBlue.copy(alpha = 0.85f),
                                    topLeft = Offset(cx - bodyW / 2f, volumeTopY + (volumeMaxH - barH)),
                                    size = Size(bodyW, barH),
                                    cornerRadius = CornerRadius(2f, 2f)
                                )

                                // MA(5) calculation
                                val startWindow = (idx - 4).coerceAtLeast(0)
                                val maVal = candles.subList(startWindow, idx + 1).map { it.close }.average().toFloat()
                                val maY = candleAreaH - ((maVal - minVal) / span) * candleAreaH

                                if (idx == 0) maPath.moveTo(cx, maY) else maPath.lineTo(cx, maY)
                                if (idx == selectedIndex) {
                                    selectedMaPoint = Offset(cx, maY)
                                }
                            }

                            // Vertical Dashed Orange Crosshair
                            val selX = selectedIndex * stepX + stepX / 2f
                            drawLine(
                                color = orangeDown.copy(alpha = 0.8f),
                                start = Offset(selX, 0f),
                                end = Offset(selX, size.height),
                                strokeWidth = 2f,
                                pathEffect = dashEffect
                            )

                            // MA(5) Orange Line
                            drawPath(
                                path = maPath,
                                color = orangeDown,
                                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                            )

                            // Highlight Dot on MA(5)
                            drawCircle(
                                color = Color(0xFF3B82F6).copy(alpha = 0.35f),
                                radius = 12f,
                                center = selectedMaPoint
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 6f,
                                center = selectedMaPoint
                            )
                        }
                    }

                    // Bottom X-Axis Labels with Selected Blue Pill
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 64.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val labelIndices = listOf(
                            0,
                            (candles.size * 0.25).toInt(),
                            selectedIndex,
                            (candles.size * 0.75).toInt(),
                            candles.lastIndex
                        ).distinct().sorted()

                        labelIndices.forEach { idx ->
                            val isSel = idx == selectedIndex
                            if (isSel) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF3B5B9A))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = candles[idx].label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            } else {
                                Text(
                                    text = candles[idx].label,
                                    fontSize = 11.sp,
                                    color = NgTextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Card 2: Device Categories Donut
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NgSurface),
                border = BorderStroke(1.dp, NgBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Device Categories",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = NgTextPrimary
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        // Thick Segmented Donut Chart
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(165.dp)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                                val sum = donutSlices.sumOf { it.second }.coerceAtLeast(1)
                                val stroke = Stroke(width = 34f, cap = StrokeCap.Butt)
                                var startAngle = -90f
                                val gapDegrees = 4f

                                donutSlices.forEach { (_, count, color) ->
                                    if (count > 0) {
                                        val sweep = (count.toFloat() / sum.toFloat()) * 360f
                                        val drawSweep = (sweep - gapDegrees).coerceAtLeast(2f)
                                        drawArc(
                                            color = color,
                                            startAngle = startAngle + gapDegrees / 2f,
                                            sweepAngle = drawSweep,
                                            useCenter = false,
                                            style = stroke
                                        )
                                        startAngle += sweep
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "$totalDevices",
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = NgTextPrimary
                                )
                                Text(
                                    text = "Devices",
                                    fontSize = 13.sp,
                                    color = NgTextSecondary
                                )
                            }
                        }

                        // Right Legend
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            donutSlices.forEach { (name, _, color) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(11.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                    )
                                    Text(
                                        text = name,
                                        fontSize = 14.sp,
                                        color = NgTextPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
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
private fun OhlcStat(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, fontSize = 11.sp, color = NgTextMuted)
        Text(value, fontSize = 11.sp, color = NgTextSecondary, fontWeight = FontWeight.Medium)
    }
}

private fun format1(v: Float): String = ((v * 10f).roundToInt() / 10f).toString()
