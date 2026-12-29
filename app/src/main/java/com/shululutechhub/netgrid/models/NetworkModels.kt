package com.shululutechhub.netgrid.models

import androidx.compose.ui.graphics.Color
import com.shululutechhub.netgrid.ui.theme.*
import kotlinx.serialization.Serializable

enum class NetworkQualityTier {
    Excellent, Good, Fair, Weak, Poor;

    fun color(): Color = when (this) {
        Excellent -> NgQualityExcellent
        Good -> NgQualityGood
        Fair -> NgQualityFair
        Weak -> NgQualityWeak
        Poor -> NgQualityPoor
    }

    companion object {
        fun evaluateSpeed(downloadMbps: Double, pingMs: Double): NetworkQualityTier {
            if (downloadMbps <= 0.0 || pingMs <= 0.0) return Poor
            if (downloadMbps >= 50.0 && pingMs < 25.0) return Excellent
            if (downloadMbps >= 20.0 && pingMs < 55.0) return Good
            if (downloadMbps >= 8.0 && pingMs < 100.0) return Fair
            if (downloadMbps >= 2.0 && pingMs < 200.0) return Weak
            return Poor
        }

        fun evaluatePing(pingMs: Double): NetworkQualityTier = when {
            pingMs <= 0.0 -> Poor
            pingMs < 20.0 -> Excellent
            pingMs < 50.0 -> Good
            pingMs < 100.0 -> Fair
            pingMs < 200.0 -> Weak
            else -> Poor
        }
    }
}

@Serializable
data class IspInfo(
    val isOnline: Boolean = false,
    val publicIp: String = "—",
    val displayName: String = "Detecting...",
    val rawOrg: String = "",
    val city: String = "—",
    val country: String = "Tanzania",
    val ispCode: String = "DEFAULT"
)

@Serializable
data class SpeedTestResult(
    val timestamp: String = "",
    val downloadMbps: Double = 0.0,
    val uploadMbps: Double = 0.0,
    val pingMs: Double = 0.0,
    val jitterMs: Double = 0.0,
    val serverName: String = "Cloudflare Edge",
    val quality: String = "Poor"
)

data class SpeedTestProgress(
    val isRunning: Boolean = false,
    val phase: String = "Idle",
    val currentMbps: Double = 0.0,
    val pingMs: Double = 0.0,
    val percent: Int = 0,
    val tier: NetworkQualityTier = NetworkQualityTier.Poor
)

data class WifiFactors(
    val ssid: String = "Not Connected",
    val localIp: String = "—",
    val gatewayIp: String = "—",
    val band: String = "—",
    val linkSpeedMbps: Int = 0,
    val rssiDbm: Int = -100
)

data class CellularFactors(
    val carrierName: String = "No SIM",
    val networkType: String = "—",
    val signalDbm: Int = -110
)

@Serializable
data class LanDevice(
    val mac: String,
    val ip: String,
    val name: String,
    val brand: String = "Unknown",
    val type: String = "Other",
    val status: String = "Online", // Online, Limited, Blocked, Offline
    val blockMode: String = "None", // None, InstantArp, RouterMac
    val firstSeenUtc: String = "Just now",
    val lastSeenUtc: String = "Just now",
    val rxBytes: Long = 0,
    val txBytes: Long = 0
)

@Serializable
data class AgentStatusResponse(
    val networkName: String = "Local LAN",
    val gatewayIp: String = "—",
    val agentLocalIp: String = "—",
    val isp: IspInfo? = null,
    val routerDetected: String = "Generic",
    val routerAuthConfigured: Boolean = false,
    val deviceCount: Int = 0,
    val blockedCount: Int = 0,
    val lastScanUtc: String = ""
)

@Serializable
data class DevicesResponse(
    val updatedAtUtc: String = "",
    val devices: List<LanDevice> = emptyList()
)

@Serializable
data class PairingStartResponse(
    val pairingCode: String = "",
    val expiresAtUtc: String = ""
)

@Serializable
data class PairingCompleteRequest(
    val pairingCode: String,
    val deviceName: String
)

@Serializable
data class PairingCompleteResponse(
    val token: String = "",
    val agentName: String = "",
    val paired: Boolean = false
)

@Serializable
data class BlockDeviceRequest(
    val mode: String = "InstantArp" // InstantArp or RouterMac
)

@Serializable
data class DeviceActionResponse(
    val mac: String = "",
    val status: String = "",
    val mode: String = "",
    val message: String = ""
)

data class OhlcSample(
    val label: String,
    val open: Float,
    val high: Float,
    val low: Float,
    val close: Float,
    val ma5: Float,
    val volumeMb: Float
)
