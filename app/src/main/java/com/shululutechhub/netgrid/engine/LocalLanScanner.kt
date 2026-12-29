package com.shululutechhub.netgrid.engine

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

class LocalLanScanner {

    suspend fun scanSubnet(localIp: String, gatewayIp: String): List<LanDevice> = withContext(Dispatchers.IO) {
        val baseIp = if (localIp.contains(".")) localIp else gatewayIp
        val parts = baseIp.split(".")
        if (parts.size != 4) return@withContext emptyList()

        val prefix = "${parts[0]}.${parts[1]}.${parts[2]}"
        val nowTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val found = mutableListOf<LanDevice>()

        // Scan 1..254 in parallel chunks of 32 for fast discovery
        val allHosts = (1..254).map { "$prefix.$it" }
        allHosts.chunked(32).forEach { chunk ->
            val results = coroutineScope {
                chunk.map { ip ->
                    async(Dispatchers.IO) {
                        probeHost(ip, localIp, gatewayIp, nowTime)
                    }
                }.awaitAll()
            }
            found.addAll(results.filterNotNull())
        }

        found.sortedBy { it.ip.substringAfterLast(".").toIntOrNull() ?: 999 }
    }

    private fun probeHost(ip: String, localIp: String, gatewayIp: String, nowTime: String): LanDevice? {
        if (ip == localIp) {
            return LanDevice(
                mac = "LOCAL-PHONE",
                ip = ip,
                name = "This Phone (${android.os.Build.MODEL})",
                brand = android.os.Build.MANUFACTURER,
                type = "Mobile",
                status = "Online",
                firstSeenUtc = nowTime,
                lastSeenUtc = nowTime
            )
        }

        val reachable = try {
            val addr = InetAddress.getByName(ip)
            addr.isReachable(280) || checkCommonPorts(ip)
        } catch (_: Exception) {
            false
        }

        if (!reachable && ip != gatewayIp) return null

        val hostName = try {
            val resolved = InetAddress.getByName(ip).canonicalHostName
            if (resolved.isNotBlank() && resolved != ip) resolved else null
        } catch (_: Exception) {
            null
        }

        val isGateway = ip == gatewayIp
        val displayName = when {
            isGateway -> hostName ?: "Wi-Fi Router / Gateway"
            hostName != null -> hostName
            else -> "Device $ip"
        }

        val deviceType = when {
            isGateway -> "Router"
            displayName.contains("phone", true) || displayName.contains("android", true) || displayName.contains("iphone", true) -> "Mobile"
            displayName.contains("desktop", true) || displayName.contains("pc", true) -> "Desktop"
            displayName.contains("laptop", true) || displayName.contains("macbook", true) -> "Laptop"
            else -> "Other"
        }

        return LanDevice(
            mac = "LAN-${ip.replace(".", "-")}",
            ip = ip,
            name = displayName,
            brand = if (isGateway) "Gateway" else "LAN Host",
            type = deviceType,
            status = "Online",
            firstSeenUtc = nowTime,
            lastSeenUtc = nowTime
        )
    }

    private fun checkCommonPorts(ip: String): Boolean {
        val ports = intArrayOf(80, 443, 53, 445, 5050, 8080, 62078)
        for (port in ports) {
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(ip, port), 120)
                    return true
                }
            } catch (_: Exception) {
            }
        }
        return false
    }
}
