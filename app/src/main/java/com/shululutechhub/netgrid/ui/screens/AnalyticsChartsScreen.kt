package com.shululutechhub.netgrid.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shululutechhub.netgrid.ui.theme.*
import com.shululutechhub.netgrid.viewmodel.NetGridUiState

@Composable
fun AnalyticsScreen(state: NetGridUiState) {
    val downloads = if (state.speedHistory.isNotEmpty())
        state.speedHistory.reversed().map { it.downloadMbps.toFloat() }
    else listOf(18f, 24f, 32f, 28f, 41f, 38f, 45f)

    val uploads = if (state.speedHistory.isNotEmpty())
        state.speedHistory.reversed().map { it.uploadMbps.toFloat() }
    else listOf(8f, 11f, 14f, 12f, 18f, 16f, 20f)

    val pings = if (state.speedHistory.isNotEmpty())
        state.speedHistory.reversed().map { it.pingMs.toFloat() }
    else listOf(28f, 22f, 18f, 35f, 15f, 19f, 14f)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NgBackground)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Text("Analytics & Telemetry", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)
            Text("5-Color Network Quality Palette", fontSize = 12.sp, color = NgTextSecondary)
        }

        // 1. Candlestick (OHLC) + Line MA(5) + Bar
        item {
            ChartCard(title = "1. Speed Stability — Candlestick (OHLC) + MA(5) + Bar") {
                CandlestickOhlcChart(values = downloads, modifier = Modifier.fillMaxWidth().height(160.dp))
            }
        }

        // 2. Multi-Line Chart
        item {
            ChartCard(title = "2. Multi-Line — Download vs Upload vs Ping") {
                MultiLineChart(
                    series1 = downloads,
                    series2 = uploads,
                    series3 = pings,
                    modifier = Modifier.fillMaxWidth().height(140.dp)
                )
            }
        }

        // 3. Grouped Bar & Line Combo
        item {
            ChartCard(title = "3. Grouped Bar & Line Combo (Down / Up / Ping)") {
                GroupedBarLineChart(
                    bars1 = downloads,
                    bars2 = uploads,
                    line = pings,
                    modifier = Modifier.fillMaxWidth().height(140.dp)
                )
            }
        }

        // 4. Donut Chart
        item {
            val onlineCount = state.devices.count { it.status.equals("Online", true) }.coerceAtLeast(1)
            val blockedCount = state.devices.count { it.status.equals("Blocked", true) }
            val offlineCount = state.devices.count { it.status.equals("Offline", true) }
            val total = (onlineCount + blockedCount + offlineCount).coerceAtLeast(1)

            ChartCard(title = "4. Device Categories — Donut Breakdown") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(120.dp)) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = Stroke(width = 24f)
                            val slices = listOf(
                                onlineCount.toFloat() to NgQualityGood,
                                blockedCount.toFloat() to NgQualityPoor,
                                offlineCount.toFloat() to NgQualityExcellent
                            )
                            var startAngle = -90f
                            slices.forEach { (value, color) ->
                                val sweep = (value / total.toFloat()) * 360f
                                if (sweep > 0f) {
                                    drawArc(
                                        color = color,
                                        startAngle = startAngle,
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        style = stroke
                                    )
                                    startAngle += sweep
                                }
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$total", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)
                            Text("Devices", fontSize = 10.sp, color = NgTextSecondary)
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LegendDot("Online ($onlineCount)", NgQualityGood)
                        LegendDot("Blocked ($blockedCount)", NgQualityPoor)
                        LegendDot("Other/Offline ($offlineCount)", NgQualityExcellent)
                    }
                }
            }
        }

        // 5. Horizontal Progress Bars
        item {
            ChartCard(title = "5. Top Bandwidth & Quality Summary") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalBarItem("Download Peak", "${downloads.maxOrNull()?.toInt() ?: 0} Mbps", 0.85f, NgQualityExcellent)
                    HorizontalBarItem("Upload Peak", "${uploads.maxOrNull()?.toInt() ?: 0} Mbps", 0.55f, NgQualityGood)
                    HorizontalBarItem("Latency Health", "${pings.minOrNull()?.toInt() ?: 0} ms", 0.72f, NgQualityFair)
                    HorizontalBarItem("Wi-Fi Signal", "${state.wifiFactors.rssiDbm} dBm", 0.65f, NgQualityWeak)
                }
            }
        }
    }
}

@Composable
private fun ChartCard(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = NgSurface),
        border = BorderStroke(1.dp, NgBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)
            content()
        }
    }
}

@Composable
private fun CandlestickOhlcChart(values: List<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val maxVal = (values.maxOrNull() ?: 50f).coerceAtLeast(10f) * 1.2f
        val count = values.size.coerceAtLeast(1)
        val stepX = size.width / count
        val chartHeight = size.height * 0.75f
        val maPath = Path()

        values.forEachIndexed { idx, v ->
            val prev = if (idx > 0) values[idx - 1] else v * 0.9f
            val high = maxOf(v, prev) * 1.12f
            val low = minOf(v, prev) * 0.88f
            val cx = idx * stepX + stepX / 2f

            val yHigh = chartHeight - (high / maxVal) * chartHeight
            val yLow = chartHeight - (low / maxVal) * chartHeight
            val yOpen = chartHeight - (prev / maxVal) * chartHeight
            val yClose = chartHeight - (v / maxVal) * chartHeight
            val isUp = v >= prev
            val candleColor = if (isUp) NgQualityGood else NgQualityPoor

            // Wick
            drawLine(candleColor, Offset(cx, yHigh), Offset(cx, yLow), strokeWidth = 3f)
            // Body
            val top = minOf(yOpen, yClose)
            val bodyH = (kotlin.math.abs(yClose - yOpen)).coerceAtLeast(6f)
            drawRect(candleColor, Offset(cx - 8f, top), Size(16f, bodyH))

            // Bottom Volume Bar
            val barH = (v / maxVal) * (size.height * 0.22f)
            drawRect(
                color = NgQualityExcellent.copy(alpha = 0.55f),
                topLeft = Offset(cx - 6f, size.height - barH),
                size = Size(12f, barH)
            )

            // Moving Average Line
            val maY = (yOpen + yClose) / 2f
            if (idx == 0) maPath.moveTo(cx, maY) else maPath.lineTo(cx, maY)
        }

        drawPath(maPath, color = NgQualityFair, style = Stroke(width = 3.5f))
    }
}

@Composable
private fun MultiLineChart(
    series1: List<Float>,
    series2: List<Float>,
    series3: List<Float>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val allMax = (listOf(series1.maxOrNull() ?: 1f, series2.maxOrNull() ?: 1f, series3.maxOrNull() ?: 1f).maxOrNull() ?: 50f) * 1.15f
        fun drawSeries(data: List<Float>, color: Color) {
            if (data.size < 2) return
            val stepX = size.width / (data.size - 1)
            val path = Path()
            data.forEachIndexed { i, v ->
                val x = i * stepX
                val y = size.height - (v / allMax) * size.height
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = color, style = Stroke(width = 4f))
        }
        drawSeries(series1, NgQualityExcellent)
        drawSeries(series2, NgQualityGood)
        drawSeries(series3, NgQualityWeak)
    }
}

@Composable
private fun GroupedBarLineChart(
    bars1: List<Float>,
    bars2: List<Float>,
    line: List<Float>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val count = bars1.size.coerceAtLeast(1)
        val maxVal = ((bars1 + bars2 + line).maxOrNull() ?: 50f) * 1.15f
        val groupW = size.width / count
        val linePath = Path()

        for (i in 0 until count) {
            val baseX = i * groupW + groupW * 0.2f
            val h1 = (bars1[i] / maxVal) * size.height
            val h2 = ((bars2.getOrNull(i) ?: 0f) / maxVal) * size.height

            drawRect(NgQualityExcellent, Offset(baseX, size.height - h1), Size(groupW * 0.25f, h1))
            drawRect(NgQualityGood, Offset(baseX + groupW * 0.28f, size.height - h2), Size(groupW * 0.25f, h2))

            val ly = size.height - ((line.getOrNull(i) ?: 0f) / maxVal) * size.height
            val cx = i * groupW + groupW / 2f
            if (i == 0) linePath.moveTo(cx, ly) else linePath.lineTo(cx, ly)
        }
        drawPath(linePath, color = NgQualityFair, style = Stroke(width = 3.5f))
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Text(label, fontSize = 12.sp, color = NgTextSecondary)
    }
}

@Composable
private fun HorizontalBarItem(label: String, valueText: String, fraction: Float, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 12.sp, color = NgTextSecondary)
            Text(valueText, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NgTextPrimary)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(NgElevated)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.05f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(color)
            )
        }
    }
}
