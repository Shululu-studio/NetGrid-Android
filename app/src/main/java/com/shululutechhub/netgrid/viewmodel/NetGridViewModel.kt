package com.shululutechhub.netgrid.viewmodel

import android.content.Context
import android.os.Build
import com.shululutechhub.netgrid.engine.IspAndTelemetryEngine
import com.shululutechhub.netgrid.engine.LocalLanScanner
import com.shululutechhub.netgrid.engine.RealSpeedTestEngine
import com.shululutechhub.netgrid.models.*
import com.shululutechhub.netgrid.network.NetGridApiClient
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class NetGridUiState(
    val ispInfo: IspInfo = IspInfo(),
    val wifiFactors: WifiFactors = WifiFactors(),
    val cellularFactors: CellularFactors = CellularFactors(),
    val speedProgress: SpeedTestProgress = SpeedTestProgress(),
    val lastSpeedResult: SpeedTestResult? = null,
    val speedHistory: List<SpeedTestResult> = emptyList(),
    val devices: List<LanDevice> = emptyList(),
    val isScanningLan: Boolean = false,
    val agentEndpoint: String = "http://192.168.1.29:5050",
    val pairingCodeInput: String = "",
    val authToken: String? = null,
    val isPaired: Boolean = false,
    val agentStatus: AgentStatusResponse? = null,
    val defaultBlockMode: String = "InstantArp",
    val statusMessage: String? = null
)

class NetGridViewModel(context: Context) {

    private val prefs = context.getSharedPreferences("netgrid_prefs", Context.MODE_PRIVATE)
    private val speedEngine = RealSpeedTestEngine()
    private val telemetryEngine = IspAndTelemetryEngine(context)
    private val lanScanner = LocalLanScanner(context.applicationContext)
    private val apiClient = NetGridApiClient()

    private val errorHandler = CoroutineExceptionHandler { _, throwable ->
        _uiState.update { it.copy(isScanningLan = false, statusMessage = "Notice: ${throwable.message}") }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main + errorHandler)

    private val _uiState = MutableStateFlow(
        NetGridUiState(
            agentEndpoint = prefs.getString("endpoint", "http://192.168.1.29:5050") ?: "http://192.168.1.29:5050",
            authToken = prefs.getString("token", null),
            isPaired = !prefs.getString("token", null).isNullOrBlank(),
            defaultBlockMode = prefs.getString("block_mode", "InstantArp") ?: "InstantArp"
        )
    )
    val uiState: StateFlow<NetGridUiState> = _uiState.asStateFlow()

    init {
        refreshLocalTelemetry(forceIsp = true)
        startAutoRefresh()
    }

    private fun startAutoRefresh() {
        scope.launch {
            var lastSsid = ""
            while (isActive) {
                delay(4000L)
                try {
                    val wifi = telemetryEngine.readWifiFactors()
                    val cell = telemetryEngine.readCellularFactors()
                    _uiState.update { it.copy(wifiFactors = wifi, cellularFactors = cell) }

                    val networkChanged = wifi.ssid != lastSsid && lastSsid.isNotEmpty()
                    lastSsid = wifi.ssid
                    if (networkChanged || !_uiState.value.ispInfo.isOnline) {
                        val isp = telemetryEngine.getIspInfo(forceRefresh = true)
                        _uiState.update { it.copy(ispInfo = isp) }
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    fun refreshLocalTelemetry(forceIsp: Boolean = false) {
        try {
            val wifi = telemetryEngine.readWifiFactors()
            val cell = telemetryEngine.readCellularFactors()
            _uiState.update { it.copy(wifiFactors = wifi, cellularFactors = cell) }
        } catch (_: Exception) {
        }

        scope.launch {
            try {
                val isp = telemetryEngine.getIspInfo(forceRefresh = forceIsp)
                _uiState.update { it.copy(ispInfo = isp) }
            } catch (_: Exception) {
            }
        }
    }

    fun scanLocalDevices() {
        if (_uiState.value.isScanningLan) return
        scope.launch {
            try {
                val wifi = telemetryEngine.readWifiFactors()
                _uiState.update { it.copy(wifiFactors = wifi, isScanningLan = true, statusMessage = "Scanning local Wi-Fi...") }
                val found = lanScanner.scanSubnet(wifi.localIp, wifi.gatewayIp)
                _uiState.update {
                    it.copy(
                        devices = found,
                        isScanningLan = false,
                        statusMessage = "Found ${found.size} devices on Wi-Fi"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isScanningLan = false, statusMessage = "Scan error: ${e.message}") }
            }
        }
    }

    fun refreshDevices() {
        if (_uiState.value.isPaired) {
            syncAgentStatus()
        } else {
            scanLocalDevices()
        }
    }

    fun startSpeedTest() {
        if (_uiState.value.speedProgress.isRunning) return
        scope.launch {
            try {
                val result = speedEngine.runSpeedTest { progress ->
                    _uiState.update { it.copy(speedProgress = progress) }
                }
                _uiState.update { state ->
                    state.copy(
                        lastSpeedResult = result,
                        speedHistory = (listOf(result) + state.speedHistory).take(20)
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        speedProgress = SpeedTestProgress(isRunning = false),
                        statusMessage = "Speed test error: ${e.message}"
                    )
                }
            }
        }
    }

    fun updateEndpoint(url: String) {
        prefs.edit().putString("endpoint", url).apply()
        _uiState.update { it.copy(agentEndpoint = url) }
    }

    fun updatePairingCode(code: String) {
        _uiState.update { it.copy(pairingCodeInput = code.filter { ch -> ch.isDigit() }.take(6)) }
    }

    fun setDefaultBlockMode(mode: String) {
        prefs.edit().putString("block_mode", mode).apply()
        _uiState.update { it.copy(defaultBlockMode = mode) }
    }

    fun startPairing() {
        scope.launch {
            _uiState.update { it.copy(statusMessage = "Requesting pairing code from PC...") }
            apiClient.startPairing(_uiState.value.agentEndpoint)
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            pairingCodeInput = res.pairingCode,
                            statusMessage = "Pairing code ready: ${res.pairingCode}"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusMessage = "Agent unreachable: ${err.message}") }
                }
        }
    }

    fun completePairing() {
        val code = _uiState.value.pairingCodeInput
        if (code.length < 6) {
            _uiState.update { it.copy(statusMessage = "Enter a 6-digit pairing code") }
            return
        }
        scope.launch {
            _uiState.update { it.copy(statusMessage = "Pairing with NetGrid Agent...") }
            apiClient.completePairing(_uiState.value.agentEndpoint, code, Build.MODEL)
                .onSuccess { res ->
                    prefs.edit().putString("token", res.token).apply()
                    _uiState.update {
                        it.copy(
                            authToken = res.token,
                            isPaired = true,
                            statusMessage = "Paired with ${res.agentName}"
                        )
                    }
                    syncAgentStatus()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusMessage = "Pairing failed: ${err.message}") }
                }
        }
    }

    fun unpair() {
        scope.launch {
            apiClient.unpair(_uiState.value.agentEndpoint, _uiState.value.authToken)
            prefs.edit().remove("token").apply()
            _uiState.update {
                it.copy(
                    authToken = null,
                    isPaired = false,
                    agentStatus = null,
                    statusMessage = "Unpaired from NetGrid Agent"
                )
            }
        }
    }

    fun syncAgentStatus() {
        val state = _uiState.value
        scope.launch {
            _uiState.update { it.copy(statusMessage = "Syncing with Port 5050...") }
            apiClient.getStatus(state.agentEndpoint, state.authToken)
                .onSuccess { status ->
                    _uiState.update { it.copy(agentStatus = status, statusMessage = "Synced with ${status.networkName}") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusMessage = "Sync failed: ${err.message}") }
                }

            apiClient.getDevices(state.agentEndpoint, state.authToken)
                .onSuccess { resp ->
                    _uiState.update { it.copy(devices = resp.devices) }
                }
        }
    }

    fun blockDevice(mac: String, mode: String = _uiState.value.defaultBlockMode) {
        val state = _uiState.value
        if (!state.isPaired) return
        scope.launch {
            apiClient.blockDevice(state.agentEndpoint, state.authToken, mac, mode)
                .onSuccess {
                    _uiState.update { s ->
                        s.copy(
                            devices = s.devices.map { d ->
                                if (d.mac == mac) d.copy(status = "Blocked", blockMode = mode) else d
                            },
                            statusMessage = "Blocked $mac ($mode)"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusMessage = "Block failed: ${err.message}") }
                }
        }
    }

    fun unblockDevice(mac: String) {
        val state = _uiState.value
        if (!state.isPaired) return
        scope.launch {
            apiClient.allowDevice(state.agentEndpoint, state.authToken, mac)
                .onSuccess {
                    _uiState.update { s ->
                        s.copy(
                            devices = s.devices.map { d ->
                                if (d.mac == mac) d.copy(status = "Online", blockMode = "None") else d
                            },
                            statusMessage = "Unblocked $mac"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusMessage = "Unblock failed: ${err.message}") }
                }
        }
    }

    fun clearSpeedHistory() {
        _uiState.update { it.copy(speedHistory = emptyList(), lastSpeedResult = null, statusMessage = "History cleared") }
    }
}
