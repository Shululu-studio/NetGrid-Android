package com.shululutechhub.netgrid.engine

import com.shululutechhub.netgrid.models.NetworkQualityTier
import com.shululutechhub.netgrid.models.SpeedTestProgress
import com.shululutechhub.netgrid.models.SpeedTestResult
import kotlinx.coroutines.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

class RealSpeedTestEngine {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val downloadUrl = "https://speed.cloudflare.com/__down?bytes=15000000"
    private val uploadUrl = "https://speed.cloudflare.com/__up"

    suspend fun runSpeedTest(
        onProgress: (SpeedTestProgress) -> Unit
    ): SpeedTestResult = withContext(Dispatchers.IO) {
        // 1. Pima Ping & Jitter halisi kwenda 1.1.1.1:443
        onProgress(SpeedTestProgress(isRunning = true, phase = "Ping", percent = 5))
        val (pingMs, jitterMs) = measurePingAndJitter()
        val pingTier = NetworkQualityTier.evaluatePing(pingMs)

        onProgress(
            SpeedTestProgress(
                isRunning = true,
                phase = "Ping",
                pingMs = pingMs,
                percent = 15,
                tier = pingTier
            )
        )

        // 2. Pima Download halisi (sekunde 7, streams 2 sambamba)
        val downloadMbps = measureDownload(durationMs = 7000L, pingMs = pingMs, onProgress = onProgress)

        // 3. Pima Upload halisi (sekunde 6, data ya random isiyokandamizika)
        val uploadMbps = measureUpload(durationMs = 6000L, pingMs = pingMs, onProgress = onProgress)

        val finalTier = NetworkQualityTier.evaluateSpeed(downloadMbps, pingMs)
        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

        onProgress(
            SpeedTestProgress(
                isRunning = false,
                phase = "Done",
                currentMbps = downloadMbps,
                pingMs = pingMs,
                percent = 100,
                tier = finalTier
            )
        )

        SpeedTestResult(
            timestamp = timeStr,
            downloadMbps = downloadMbps,
            uploadMbps = uploadMbps,
            pingMs = pingMs,
            jitterMs = jitterMs,
            serverName = "Cloudflare Edge",
            quality = finalTier.name
        )
    }

    private suspend fun measurePingAndJitter(): Pair<Double, Double> {
        val samples = mutableListOf<Double>()
        repeat(5) {
            try {
                val start = System.nanoTime()
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("1.1.1.1", 443), 2000)
                }
                val elapsedMs = (System.nanoTime() - start) / 1_000_000.0
                samples.add(elapsedMs)
            } catch (_: Exception) {
            }
            delay(120)
        }
        if (samples.isEmpty()) return Pair(0.0, 0.0)
        val avg = samples.average()
        val jitter = if (samples.size > 1) {
            samples.zipWithNext { a, b -> abs(a - b) }.average()
        } else 0.0
        return Pair(round1(avg), round1(jitter))
    }

    private suspend fun measureDownload(
        durationMs: Long,
        pingMs: Double,
        onProgress: (SpeedTestProgress) -> Unit
    ): Double = coroutineScope {
        val totalBytes = AtomicLong(0L)
        val startTime = System.currentTimeMillis()
        val endTime = startTime + durationMs

        val workers = List(2) {
            async(Dispatchers.IO) {
                val buffer = ByteArray(32768)
                while (System.currentTimeMillis() < endTime && isActive) {
                    try {
                        val req = Request.Builder()
                            .url("$downloadUrl&r=${Random.nextInt()}")
                            .header("Cache-Control", "no-cache")
                            .build()
                        client.newCall(req).execute().use { resp ->
                            val stream = resp.body?.byteStream() ?: return@use
                            while (System.currentTimeMillis() < endTime && isActive) {
                                val read = stream.read(buffer)
                                if (read <= 0) break
                                totalBytes.addAndGet(read.toLong())
                            }
                        }
                    } catch (_: Exception) {
                        break
                    }
                }
            }
        }

        while (System.currentTimeMillis() < endTime && isActive) {
            delay(250)
            val elapsedSec = ((System.currentTimeMillis() - startTime).coerceAtLeast(250L)) / 1000.0
            val mbps = round2((totalBytes.get() * 8.0) / (elapsedSec * 1_000_000.0))
            val pct = 15 + (((System.currentTimeMillis() - startTime).toDouble() / durationMs).coerceIn(0.0, 1.0) * 45).toInt()
            onProgress(
                SpeedTestProgress(
                    isRunning = true,
                    phase = "Download",
                    currentMbps = mbps,
                    pingMs = pingMs,
                    percent = pct,
                    tier = NetworkQualityTier.evaluateSpeed(mbps, pingMs)
                )
            )
        }

        workers.awaitAll()
        val totalSec = ((System.currentTimeMillis() - startTime).coerceAtLeast(500L)) / 1000.0
        round2((totalBytes.get() * 8.0) / (totalSec * 1_000_000.0))
    }

    private suspend fun measureUpload(
        durationMs: Long,
        pingMs: Double,
        onProgress: (SpeedTestProgress) -> Unit
    ): Double = coroutineScope {
        val payload = ByteArray(512 * 1024).also { Random.nextBytes(it) }
        val mediaType = "application/octet-stream".toMediaType()
        val totalBytes = AtomicLong(0L)
        val startTime = System.currentTimeMillis()
        val endTime = startTime + durationMs

        val workers = List(2) {
            async(Dispatchers.IO) {
                while (System.currentTimeMillis() < endTime && isActive) {
                    try {
                        val req = Request.Builder()
                            .url(uploadUrl)
                            .post(payload.toRequestBody(mediaType))
                            .build()
                        client.newCall(req).execute().use { resp ->
                            if (resp.isSuccessful) {
                                totalBytes.addAndGet(payload.size.toLong())
                            }
                        }
                    } catch (_: Exception) {
                        break
                    }
                }
            }
        }

        while (System.currentTimeMillis() < endTime && isActive) {
            delay(250)
            val elapsedSec = ((System.currentTimeMillis() - startTime).coerceAtLeast(250L)) / 1000.0
            val mbps = round2((totalBytes.get() * 8.0) / (elapsedSec * 1_000_000.0))
            val pct = 60 + (((System.currentTimeMillis() - startTime).toDouble() / durationMs).coerceIn(0.0, 1.0) * 38).toInt()
            onProgress(
                SpeedTestProgress(
                    isRunning = true,
                    phase = "Upload",
                    currentMbps = mbps,
                    pingMs = pingMs,
                    percent = pct,
                    tier = NetworkQualityTier.evaluateSpeed(mbps, pingMs)
                )
            )
        }

        workers.awaitAll()
        val totalSec = ((System.currentTimeMillis() - startTime).coerceAtLeast(500L)) / 1000.0
        round2((totalBytes.get() * 8.0) / (totalSec * 1_000_000.0))
    }

    private fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0
    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0
}
