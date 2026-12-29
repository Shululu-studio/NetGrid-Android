package com.shululutechhub.netgrid.engine

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.WifiManager
import android.telephony.TelephonyManager
import com.shululutechhub.netgrid.models.CellularFactors
import com.shululutechhub.netgrid.models.IspInfo
import com.shululutechhub.netgrid.models.WifiFactors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

class IspAndTelemetryEngine(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private var cachedIsp: IspInfo? = null
    private var lastFetchMs: Long = 0L

    suspend fun getIspInfo(forceRefresh: Boolean = false): IspInfo = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!forceRefresh && cachedIsp != null && (now - lastFetchMs) < 3 * 60 * 1000L) {
            return@withContext cachedIsp!!
        }

        try {
            val req = Request.Builder()
                .url("http://ip-api.com/json/?fields=status,query,isp,org,as,city,country")
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: return@withContext offlineIsp()
                val json = JSONObject(body)
                if (json.optString("status") == "success") {
                    val publicIp = json.optString("query", "—")
                    val isp = json.optString("isp", "")
                    val org = json.optString("org", "")
                    val asn = json.optString("as", "")
                    val city = json.optString("city", "—")
                    val country = json.optString("country", "Tanzania")
                    val combined = "$isp $org $asn".trim()
                    val (displayName, code, domain) = identifyIspAndDomain(combined, isp)
                    val logoUrl = if (domain.isNotBlank()) {
                        "https://www.google.com/s2/favicons?sz=128&domain=$domain"
                    } else ""

                    val info = IspInfo(
                        isOnline = true,
                        publicIp = publicIp,
                        displayName = displayName,
                        rawOrg = combined,
                        city = city,
                        country = country,
                        ispCode = code,
                        logoUrl = logoUrl
                    )
                    cachedIsp = info
                    lastFetchMs = now
                    return@withContext info
                }
            }
        } catch (_: Exception) {
        }
        offlineIsp()
    }

    private fun offlineIsp() = IspInfo(
        isOnline = false,
        publicIp = "—",
        displayName = "Offline / Local",
        ispCode = "DEFAULT",
        logoUrl = ""
    )

    private fun identifyIspAndDomain(combined: String, fallback: String): Triple<String, String, String> {
        val t = combined.lowercase(Locale.US)
        return when {
            t.contains("ttcl") || t.contains("tanzania telecommunications") ->
                Triple("TTCL", "TTCL", "ttcl.co.tz")
            t.contains("vodacom") ->
                Triple("Vodacom", "VODACOM", "vodacom.co.tz")
            t.contains("mic tanzania") || t.contains("tigo") || t.contains("yas") || t.contains("honora") ->
                Triple("Yas", "YAS", "yas.co.tz")
            t.contains("viettel") || t.contains("halotel") ->
                Triple("Halotel", "HALOTEL", "halotel.co.tz")
            t.contains("airtel") || t.contains("celtel") ->
                Triple("Airtel", "AIRTEL", "airtel.co.tz")
            t.contains("zantel") || t.contains("zanzibar telecom") ->
                Triple("Zantel", "ZANTEL", "zantel.co.tz")
            t.contains("liquid") || t.contains("raha") ->
                Triple("Liquid / Raha", "LIQUID", "liquid.tech")
            t.contains("simbanet") ->
                Triple("SimbaNet", "SIMBANET", "simbanet.co.tz")
            t.contains("starlink") || t.contains("spacex") ->
                Triple("Starlink", "STARLINK", "starlink.com")
            t.contains("safaricom") ->
                Triple("Safaricom", "SAFARICOM", "safaricom.co.ke")
            t.contains("mtn") ->
                Triple("MTN", "MTN", "mtn.com")
            else -> {
                val cleanName = fallback.ifBlank { "Unknown ISP" }
                val guessDomain = cleanName.lowercase(Locale.US)
                    .replace(Regex("[^a-z0-9]"), "")
                    .let { if (it.length >= 3) "$it.com" else "" }
                Triple(cleanName, "DEFAULT", guessDomain)
            }
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun readWifiFactors(): WifiFactors {
        return try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val info = wm.connectionInfo
            val dhcp = wm.dhcpInfo
            val rawSsid = info?.ssid?.replace("\"", "") ?: "Not Connected"
            val ssid = if (rawSsid == "<unknown ssid>") "Wi-Fi Connected" else rawSsid
            val freq = info?.frequency ?: 0
            val band = when {
                freq in 2400..2500 -> "2.4 GHz"
                freq in 4900..5900 -> "5 GHz"
                freq >= 5925 -> "6 GHz"
                else -> "—"
            }
            WifiFactors(
                ssid = ssid,
                localIp = intToIp(info?.ipAddress ?: 0),
                gatewayIp = intToIp(dhcp?.gateway ?: 0),
                band = band,
                linkSpeedMbps = info?.linkSpeed ?: 0,
                rssiDbm = info?.rssi ?: -100
            )
        } catch (_: Exception) {
            WifiFactors()
        }
    }

    @SuppressLint("MissingPermission")
    fun readCellularFactors(): CellularFactors {
        return try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            val carrier = tm.networkOperatorName.ifBlank { "No SIM" }
            val netType = when (tm.dataNetworkType) {
                TelephonyManager.NETWORK_TYPE_NR -> "5G"
                TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
                TelephonyManager.NETWORK_TYPE_HSPAP,
                TelephonyManager.NETWORK_TYPE_HSPA,
                TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
                TelephonyManager.NETWORK_TYPE_EDGE,
                TelephonyManager.NETWORK_TYPE_GPRS -> "2G"
                else -> "Cellular"
            }
            val dbm = tm.signalStrength?.cellSignalStrengths?.firstOrNull()?.dbm ?: -95
            CellularFactors(carrierName = carrier, networkType = netType, signalDbm = dbm)
        } catch (_: Exception) {
            CellularFactors()
        }
    }

    private fun intToIp(ip: Int): String {
        if (ip == 0) return "—"
        return "${ip and 0xFF}.${ip shr 8 and 0xFF}.${ip shr 16 and 0xFF}.${ip shr 24 and 0xFF}"
    }
}
