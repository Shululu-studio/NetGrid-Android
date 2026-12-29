package com.shululutechhub.netgrid.network

import com.shululutechhub.netgrid.models.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class NetGridApiClient {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun cleanUrl(baseUrl: String): String =
        baseUrl.trim().trimEnd('/')

    private fun Request.Builder.withAuth(token: String?): Request.Builder {
        if (!token.isNullOrBlank()) {
            header("Authorization", "Bearer $token")
        }
        return this
    }

    suspend fun checkHealth(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("${cleanUrl(baseUrl)}/api/v1/health")
                .get()
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun startPairing(baseUrl: String): Result<PairingStartResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${cleanUrl(baseUrl)}/api/v1/pairing/start")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: $body")
                json.decodeFromString<PairingStartResponse>(body)
            }
        }
    }

    suspend fun completePairing(
        baseUrl: String,
        code: String,
        deviceName: String
    ): Result<PairingCompleteResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = json.encodeToString(PairingCompleteRequest(code, deviceName))
            val req = Request.Builder()
                .url("${cleanUrl(baseUrl)}/api/v1/pairing/complete")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: $body")
                json.decodeFromString<PairingCompleteResponse>(body)
            }
        }
    }

    suspend fun unpair(baseUrl: String, token: String?): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${cleanUrl(baseUrl)}/api/v1/pairing")
                .withAuth(token)
                .delete()
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        }
    }

    suspend fun getStatus(baseUrl: String, token: String?): Result<AgentStatusResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${cleanUrl(baseUrl)}/api/v1/status")
                .withAuth(token)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                json.decodeFromString<AgentStatusResponse>(body)
            }
        }
    }

    suspend fun getDevices(baseUrl: String, token: String?): Result<DevicesResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${cleanUrl(baseUrl)}/api/v1/devices")
                .withAuth(token)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                json.decodeFromString<DevicesResponse>(body)
            }
        }
    }

    suspend fun blockDevice(
        baseUrl: String,
        token: String?,
        mac: String,
        mode: String
    ): Result<DeviceActionResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = json.encodeToString(BlockDeviceRequest(mode))
            val req = Request.Builder()
                .url("${cleanUrl(baseUrl)}/api/v1/devices/$mac/block")
                .withAuth(token)
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: $body")
                json.decodeFromString<DeviceActionResponse>(body)
            }
        }
    }

    suspend fun allowDevice(
        baseUrl: String,
        token: String?,
        mac: String
    ): Result<DeviceActionResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${cleanUrl(baseUrl)}/api/v1/devices/$mac/allow")
                .withAuth(token)
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: $body")
                json.decodeFromString<DeviceActionResponse>(body)
            }
        }
    }
}
