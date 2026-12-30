package com.shululutechhub.netgrid.engine

import android.content.Context
import android.content.SharedPreferences
import com.shululutechhub.netgrid.models.LanDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class LocalLanScanner(private val context: Context? = null) {
    private val prefs: SharedPreferences? =
        context?.getSharedPreferences("netgrid_device_registry", Context.MODE_PRIVATE)

    suspend fun scanSubnet(localIp: String, gatewayIp: String): List<LanDevice> = withContext(Dispatchers.IO) {
        if (!localIp.contains(".") || localIp == "0.0.0.0") return@withContext emptyList()
        val prefix = localIp.substringBeforeLast(".")
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        val nowTime = sdf.format(Date())

        val candidates = (1..254).map { "$prefix.$it" }
        val results = coroutineScope {
            candidates.chunked(32).flatMap { chunk ->
                chunk.map { ip ->
                    async {
                        probeHost(ip, localIp, gatewayIp, nowTime)
                    }
                }.awaitAll()
            }
        }
        results.filterNotNull().sortedBy { it.ip.substringAfterLast(".").toIntOrNull() ?: 999 }
    }

    private fun probeHost(ip: String, localIp: String, gatewayIp: String, nowTime: String): LanDevice? {
        val isLocal = ip == localIp
        val openPort = if (isLocal) null else findOpenPort(ip)
        val reachable = isLocal || openPort != null || try {
            InetAddress.getByName(ip).isReachable(180)
        } catch (_: Exception) {
            false
        }

        if (!reachable) return null

        val hostName = try {
            val resolved = InetAddress.getByName(ip).canonicalHostName
            if (resolved.isNotBlank() && resolved != ip) resolved else null
        } catch (_: Exception) {
            null
        }

        val isGateway = ip == gatewayIp
        val cachedName = prefs?.getString("name_$ip", null)
        val displayName = resolveFriendlyName(ip, hostName, isGateway, openPort, cachedName)
        if (displayName != "Device $ip") {
            prefs?.edit()?.putString("name_$ip", displayName)?.apply()
        }

        val firstSeenKey = "first_seen_$ip"
        val firstSeenUtc = prefs?.getString(firstSeenKey, null) ?: nowTime.also {
            prefs?.edit()?.putString(firstSeenKey, it)?.apply()
        }

        val deviceType = when {
            isGateway -> "Router"
            displayName.contains("iPhone", true) || displayName.contains("Apple", true) ||
                displayName.contains("Phone", true) || displayName.contains("Galaxy", true) ||
                displayName.contains("Android", true) -> "Mobile"
            displayName.contains("Windows", true) || displayName.contains("Desktop", true) ||
                displayName.contains("PC", true) -> "Desktop"
            displayName.contains("Laptop", true) || displayName.contains("MacBook", true) -> "Laptop"
            else -> "Other"
        }

        return LanDevice(
            mac = "LAN-${ip.replace(".", "-")}",
            ip = ip,
            name = displayName,
            brand = if (isGateway) "Gateway" else "LAN Host",
            type = deviceType,
            status = "Online",
            firstSeenUtc = firstSeenUtc,
            lastSeenUtc = nowTime
        )
    }

    private fun resolveFriendlyName(
        ip: String,
        hostName: String?,
        isGateway: Boolean,
        openPort: Int?,
        cachedName: String?
    ): String {
        if (isGateway) return hostName ?: "Router Gateway"
        val lower = hostName?.lowercase(Locale.US).orEmpty()
        return when {
            lower.contains("iphone") || lower.contains("apple") || lower.contains("ipad") || openPort == 62078 ->
                "iPhone / Apple"
            lower.contains("infinix") -> "Infinix Phone"
            lower.contains("tecno") -> "TECNO Phone"
            lower.contains("samsung") || lower.contains("galaxy") -> "Samsung Galaxy"
            lower.contains("windows") || lower.contains("desktop") || lower.contains("pc") || openPort == 445 ->
                "Windows PC"
            !hostName.isNullOrBlank() -> hostName
            !cachedName.isNullOrBlank() -> cachedName
            else -> "Device $ip"
        }
    }

    private fun findOpenPort(ip: String): Int? {
        val ports = intArrayOf(62078, 445, 80, 443, 53, 5050, 8080)
        for (port in ports) {
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(ip, port), 120)
                    return port
                }
            } catch (_: Exception) {
            }
        }
        return null
    }
}
