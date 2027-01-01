package com.shululutechhub.netgrid.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import android.util.Xml
import com.shululutechhub.netgrid.models.LanDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.StringReader
import java.net.ConnectException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import kotlin.coroutines.resume

enum class IdentificationConfidence(val label: String, val rank: Int) {
    CONFIRMED("Confirmed", 4),
    HIGH("High", 3),
    MEDIUM("Medium", 2),
    LOW("Low", 1)
}

enum class NameSource(val rank: Int) {
    USER_CUSTOM(8),
    LOCAL_API(7),
    UPNP_XML(6),
    NETBIOS(5),
    MDNS_PTR(4),
    MDNS_SERVICE(3),
    REVERSE_DNS(2),
    HTTP_TLS_BANNER(1),
    FALLBACK(0)
}

data class IdentifiedDeviceMetadata(
    val ip: String,
    val displayName: String,
    val nameSource: NameSource = NameSource.FALLBACK,
    val serviceName: String? = null,
    val hostname: String? = null,
    val manufacturer: String? = null,
    val modelName: String? = null,
    val category: String = "Network Device",
    val macAddress: String? = null,
    val isLocalDevice: Boolean = false,
    val connectionType: String = "Wi-Fi LAN",
    val discoveryMethods: Set<String> = emptySet(),
    val openPorts: List<Int> = emptyList(),
    val confidence: IdentificationConfidence = IdentificationConfidence.LOW,
    val lastUpdatedMs: Long = System.currentTimeMillis()
)

object DeviceIdentityRegistry {
    val metadataByIp = ConcurrentHashMap<String, IdentifiedDeviceMetadata>()
    @Volatile
    var lastDiagnosticSummary: String = ""
}

object OuiDatabase {
    private val loaded = AtomicBoolean(false)
    private val map = ConcurrentHashMap<String, String>()

    private val fallbackPrefixes = mapOf(
        "00:1C:B3" to "Apple", "3C:15:C2" to "Apple", "A4:83:E7" to "Apple",
        "F0:18:98" to "Apple", "DC:A9:04" to "Apple", "28:CF:E9" to "Apple",
        "F8:FF:C2" to "Apple", "D0:D2:B0" to "Apple", "AC:BC:32" to "Apple",
        "00:1A:8A" to "Samsung", "50:01:BB" to "Samsung", "8C:77:12" to "Samsung",
        "CC:07:AB" to "Samsung", "F4:09:D8" to "Samsung", "B4:3A:28" to "Samsung",
        "28:6C:07" to "Xiaomi", "64:CC:2E" to "Xiaomi", "F8:A4:5F" to "Xiaomi",
        "34:CE:00" to "Xiaomi", "00:E0:FC" to "Huawei", "48:46:FB" to "Huawei",
        "88:CE:FA" to "Huawei", "50:C7:BF" to "TP-Link", "C0:25:E9" to "TP-Link",
        "98:DA:C4" to "TP-Link", "3C:5A:B4" to "Google", "F4:F5:D8" to "Google",
        "AC:15:A2" to "Tenda", "C8:3A:35" to "Tenda", "B8:27:EB" to "Raspberry Pi",
        "3C:D9:2B" to "HP", "00:1B:78" to "HP", "D4:C9:EF" to "HP",
        "00:14:22" to "Dell", "F8:BC:12" to "Dell", "B8:AC:6F" to "Dell",
        "54:EE:75" to "Lenovo", "98:FA:9B" to "Lenovo"
    )

    fun ensureLoaded(context: Context) {
        if (!loaded.compareAndSet(false, true)) return
        map.putAll(fallbackPrefixes)
        try {
            context.assets.open("oui_prefixes.txt").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val parts = line.split("=", limit = 2)
                    if (parts.size == 2) {
                        val key = parts[0].trim().uppercase().replace("-", ":")
                        val vendor = parts[1].trim()
                        if (key.length == 8 && vendor.isNotBlank()) map[key] = vendor
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    fun lookup(mac: String?): String? {
        if (mac.isNullOrBlank()) return null
        val normalized = mac.trim().uppercase().replace("-", ":")
        if (normalized.length < 8) return null
        return map[normalized.take(8)]
    }
}

object DeviceIdentificationEngine {
    private const val TAG = "NetGridIdentity"
    private const val MAX_SWEEP_HOSTS = 512
    private const val MAX_UPNP_XML_BYTES = 16 * 1024
    private val ipRegex = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    private val mdnsServiceTypes = listOf(
        "_airplay._tcp.",
        "_companion-link._tcp.",
        "_googlecast._tcp.",
        "_http._tcp.",
        "_smb._tcp.",
        "_ipp._tcp.",
        "_hap._tcp."
    )

    private data class SubnetRange(
        val networkInt: Int,
        val maskInt: Int,
        val prefixLength: Int,
        val scanTargets: List<String>
    ) {
        fun contains(ip: String): Boolean {
            val ipInt = ipv4ToInt(ip) ?: return false
            return (ipInt and maskInt) == networkInt
        }
    }

    private class MutableDeviceRecord(val ip: String) {
        var bestName: String? = null
        var bestNameSource: NameSource = NameSource.FALLBACK
        var serviceName: String? = null
        var hostname: String? = null
        var manufacturer: String? = null
        var modelName: String? = null
        var category: String = "Network Device"
        var mac: String? = null
        var isLocalDevice: Boolean = false
        val methods: MutableSet<String> = ConcurrentHashMap.newKeySet()
        val openPorts: MutableSet<Int> = ConcurrentHashMap.newKeySet()
    }

    suspend fun runUnifiedScan(
        context: Context,
        gatewayIp: String,
        localIp: String,
        localDeviceLabel: String
    ): List<LanDevice> = withContext(Dispatchers.IO) {
        OuiDatabase.ensureLoaded(context)
        val subnet = resolveSubnetRange(context, localIp, gatewayIp)
            ?: return@withContext NetGridSessionCache.lanDevices

        val diagnostics = CopyOnWriteArrayList<String>()
        diagnostics.add("Subnet:/${subnet.prefixLength}(${subnet.scanTargets.size})")

        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = try {
            wifiManager?.createMulticastLock("NetGridDiscoveryLock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (e: SecurityException) {
            diagnostics.add("MulticastLock:denied")
            Log.w(TAG, "CHANGE_WIFI_MULTICAST_STATE missing: ${e.message}")
            null
        } catch (_: Exception) {
            diagnostics.add("MulticastLock:err")
            null
        }

        val records = ConcurrentHashMap<String, MutableDeviceRecord>()

        try {
            if (ipRegex.matches(localIp)) {
                val model = localDeviceLabel.ifBlank { "${Build.MANUFACTURER} ${Build.MODEL}".trim() }
                mergeObservation(records, localIp) { rec ->
                    rec.isLocalDevice = true
                    rec.manufacturer = Build.MANUFACTURER?.replaceFirstChar { it.uppercase() }
                    rec.modelName = Build.MODEL
                    rec.category = "Smartphone"
                    rec.methods.add("Local Android API")
                    promoteName(rec, model, NameSource.LOCAL_API)
                }
            }

            coroutineScope {
                val mdnsJob = async { collectMdnsServices(context, subnet, records, diagnostics) }
                val ssdpJob = async { collectSsdpUpnp(subnet, records, diagnostics) }
                val arpJob = async { collectArpNeighbors(subnet, records, diagnostics) }
                val sweepJob = async { sweepSubnetAndFingerprint(subnet, gatewayIp, localIp, records, diagnostics) }
                awaitAll(mdnsJob, ssdpJob, arpJob, sweepJob)
            }

            val nowStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            val finalDevices = records.values.map { rec ->
                synchronized(rec) {
                    val prev = DeviceIdentityRegistry.metadataByIp[rec.ip]
                    val customSaved = getCustomDeviceName(context, rec.ip)
                    val isGw = rec.ip == gatewayIp || (subnet.prefixLength == 24 && rec.ip.endsWith(".1"))

                    val mac = rec.mac ?: prev?.macAddress
                    val vendor = rec.manufacturer ?: OuiDatabase.lookup(mac) ?: prev?.manufacturer
                    val hostname = rec.hostname ?: prev?.hostname
                    val serviceName = rec.serviceName ?: prev?.serviceName
                    val modelName = rec.modelName ?: prev?.modelName
                    val category = if (isGw) "Router"
                    else if (rec.category != "Network Device") rec.category
                    else prev?.category ?: "Network Device"

                    var chosenName = rec.bestName
                    var chosenSource = rec.bestNameSource

                    if (!customSaved.isNullOrBlank()) {
                        chosenName = customSaved
                        chosenSource = NameSource.USER_CUSTOM
                    } else if (prev != null && prev.nameSource.rank > chosenSource.rank) {
                        chosenName = prev.displayName
                        chosenSource = prev.nameSource
                    }

                    val finalName = when {
                        !chosenName.isNullOrBlank() -> chosenName
                        isGw && !vendor.isNullOrBlank() -> "$vendor Router"
                        isGw -> "Wi-Fi Router"
                        !vendor.isNullOrBlank() -> "$vendor $category"
                        category != "Network Device" -> "$category (${rec.ip.substringAfterLast(".")})"
                        else -> "Wi-Fi Device (${rec.ip.substringAfterLast(".")})"
                    }

                    val confidence = when {
                        chosenSource == NameSource.USER_CUSTOM || chosenSource == NameSource.LOCAL_API ->
                            IdentificationConfidence.CONFIRMED
                        chosenSource.rank >= NameSource.REVERSE_DNS.rank ->
                            IdentificationConfidence.HIGH
                        !vendor.isNullOrBlank() || rec.openPorts.isNotEmpty() || isGw ->
                            IdentificationConfidence.MEDIUM
                        else -> IdentificationConfidence.LOW
                    }

                    val meta = IdentifiedDeviceMetadata(
                        ip = rec.ip,
                        displayName = finalName,
                        nameSource = chosenSource,
                        serviceName = serviceName,
                        hostname = hostname,
                        manufacturer = vendor,
                        modelName = modelName,
                        category = category,
                        macAddress = mac,
                        isLocalDevice = rec.isLocalDevice,
                        connectionType = "Wi-Fi LAN",
                        discoveryMethods = (rec.methods + prev?.discoveryMethods.orEmpty()).toSet(),
                        openPorts = (rec.openPorts + prev?.openPorts.orEmpty()).toSet().sorted(),
                        confidence = confidence,
                        lastUpdatedMs = System.currentTimeMillis()
                    )
                    DeviceIdentityRegistry.metadataByIp[rec.ip] = meta

                    LanDevice(
                        name = finalName,
                        ip = rec.ip,
                        mac = mac ?: "Unavailable",
                        type = category,
                        status = "Online",
                        firstSeenUtc = nowStr
                    )
                }
            }.sortedBy { ipv4ToInt(it.ip)?.toUInt() ?: UInt.MAX_VALUE }

            DeviceIdentityRegistry.lastDiagnosticSummary = diagnostics.joinToString(" | ")
            Log.i(TAG, "Unified scan: ${finalDevices.size} devices. ${DeviceIdentityRegistry.lastDiagnosticSummary}")
            NetGridSessionCache.lanDevices = finalDevices
            NetGridSessionCache.hasScannedOnce = true
            finalDevices
        } finally {
            try {
                if (multicastLock?.isHeld == true) multicastLock.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun mergeObservation(
        records: ConcurrentHashMap<String, MutableDeviceRecord>,
        ip: String,
        updater: (MutableDeviceRecord) -> Unit
    ) {
        val rec = records.computeIfAbsent(ip) { MutableDeviceRecord(ip) }
        synchronized(rec) { updater(rec) }
    }

    private fun promoteName(rec: MutableDeviceRecord, candidate: String?, source: NameSource) {
        val clean = candidate?.trim()?.takeIf { it.isNotBlank() && !ipRegex.matches(it) } ?: return
        if (source.rank >= rec.bestNameSource.rank) {
            rec.bestName = clean
            rec.bestNameSource = source
        }
    }

    private suspend fun collectMdnsServices(
        context: Context,
        subnet: SubnetRange,
        records: ConcurrentHashMap<String, MutableDeviceRecord>,
        diagnostics: CopyOnWriteArrayList<String>
    ) = coroutineScope {
        val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: run {
            diagnostics.add("mDNS:unavailable")
            return@coroutineScope
        }

        val active = AtomicBoolean(true)
        val foundCount = AtomicInteger(0)
        val resolveMutex = Mutex()
        val listeners = CopyOnWriteArrayList<NsdManager.DiscoveryListener>()
        val api34Callbacks = CopyOnWriteArrayList<NsdManager.ServiceInfoCallback>()
        val callbackExecutor = Executors.newSingleThreadExecutor()

        for (type in mdnsServiceTypes) {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}
                override fun onServiceFound(service: NsdServiceInfo) {
                    if (!active.get()) return
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        val cb = object : NsdManager.ServiceInfoCallback {
                            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}
                            override fun onServiceUpdated(info: NsdServiceInfo) {
                                val hostIp = info.hostAddresses.firstOrNull { it is Inet4Address }?.hostAddress ?: return
                                applyMdnsResult(hostIp, info.serviceName, type, subnet, records, foundCount)
                            }
                            override fun onServiceLost() {}
                            override fun onServiceInfoCallbackUnregistered() {}
                        }
                        try {
                            nsdManager.registerServiceInfoCallback(service, callbackExecutor, cb)
                            api34Callbacks.add(cb)
                        } catch (_: Exception) {
                        }
                    } else {
                        launch(Dispatchers.IO) {
                            resolveMutex.withLock {
                                if (!active.get()) return@withLock
                                val resolved = resolveNsdLegacy(nsdManager, service) ?: return@withLock
                                @Suppress("DEPRECATION")
                                val hostIp = resolved.host?.hostAddress ?: return@withLock
                                applyMdnsResult(hostIp, resolved.serviceName, type, subnet, records, foundCount)
                            }
                        }
                    }
                }
                override fun onServiceLost(service: NsdServiceInfo) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            }
            try {
                nsdManager.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
                listeners.add(listener)
            } catch (_: Exception) {
            }
        }

        try {
            delay(3200L)
        } finally {
            active.set(false)
            listeners.forEach { l -> try { nsdManager.stopServiceDiscovery(l) } catch (_: Exception) { } }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                api34Callbacks.forEach { cb -> try { nsdManager.unregisterServiceInfoCallback(cb) } catch (_: Exception) { } }
            }
            callbackExecutor.shutdownNow()
            diagnostics.add("mDNS:${foundCount.get()}")
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveNsdLegacy(nsdManager: NsdManager, service: NsdServiceInfo): NsdServiceInfo? =
        withTimeoutOrNull(1200L) {
            suspendCancellableCoroutine { cont ->
                try {
                    nsdManager.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                            if (cont.isActive) cont.resume(null)
                        }
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            if (cont.isActive) cont.resume(info)
                        }
                    })
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }

    private fun applyMdnsResult(
        hostIp: String,
        rawServiceName: String?,
        type: String,
        subnet: SubnetRange,
        records: ConcurrentHashMap<String, MutableDeviceRecord>,
        foundCount: AtomicInteger
    ) {
        if (!subnet.contains(hostIp)) return
        val cleanName = rawServiceName?.trim()?.takeIf { it.isNotBlank() } ?: return
        foundCount.incrementAndGet()
        mergeObservation(records, hostIp) { rec ->
            rec.serviceName = cleanName
            promoteName(rec, cleanName, NameSource.MDNS_SERVICE)
            rec.methods.add("mDNS/DNS-SD")
            when {
                type.contains("airplay") || type.contains("companion-link") || type.contains("hap") -> {
                    rec.manufacturer = rec.manufacturer ?: "Apple"
                    rec.category = if (cleanName.contains("TV", true)) "Smart TV" else "Apple Device"
                }
                type.contains("googlecast") -> {
                    rec.manufacturer = rec.manufacturer ?: "Google"
                    rec.category = "Smart TV / Cast"
                }
                type.contains("ipp") -> rec.category = "Printer"
                type.contains("smb") -> rec.category = "Computer"
            }
        }
    }

    private fun collectSsdpUpnp(
        subnet: SubnetRange,
        records: ConcurrentHashMap<String, MutableDeviceRecord>,
        diagnostics: CopyOnWriteArrayList<String>
    ) {
        var foundCount = 0
        try {
            val msg = "M-SEARCH * HTTP/1.1\r\n" +
                "HOST: 239.255.255.250:1900\r\n" +
                "MAN: \"ssdp:discover\"\r\n" +
                "MX: 2\r\n" +
                "ST: ssdp:all\r\n\r\n"

            DatagramSocket().use { socket ->
                socket.soTimeout = 1500
                val group = InetAddress.getByName("239.255.255.250")
                val bytes = msg.toByteArray()
                socket.send(DatagramPacket(bytes, bytes.size, group, 1900))

                val deadline = System.currentTimeMillis() + 2000L
                val buf = ByteArray(2048)
                val locations = linkedSetOf<Pair<String, String>>()

                while (System.currentTimeMillis() < deadline) {
                    try {
                        val packet = DatagramPacket(buf, buf.size)
                        socket.receive(packet)
                        val senderIp = packet.address?.hostAddress ?: continue
                        if (!subnet.contains(senderIp)) continue
                        val text = String(packet.data, 0, packet.length)
                        val loc = Regex("(?im)^LOCATION:\\s*(https?://\\S+)\\s*$")
                            .find(text)?.groupValues?.getOrNull(1)?.trim()
                        if (loc != null && isSafeLanLocation(loc, senderIp)) {
                            locations.add(senderIp to loc)
                        }
                    } catch (_: Exception) {
                        break
                    }
                }

                locations.take(15).forEach { (ip, locUrl) ->
                    val xml = fetchBoundedText(locUrl) ?: return@forEach
                    val parsed = parseUpnpDeviceXml(xml) ?: return@forEach
                    foundCount++
                    mergeObservation(records, ip) { rec ->
                        val label = parsed.friendlyName ?: parsed.modelName
                        promoteName(rec, label, NameSource.UPNP_XML)
                        if (!parsed.manufacturer.isNullOrBlank()) rec.manufacturer = parsed.manufacturer
                        if (!parsed.modelName.isNullOrBlank()) rec.modelName = parsed.modelName
                        rec.methods.add("SSDP/UPnP")
                    }
                }
            }
            diagnostics.add("SSDP:$foundCount")
        } catch (_: Exception) {
            diagnostics.add("SSDP:err")
        }
    }

    private fun isSafeLanLocation(urlStr: String, expectedIp: String): Boolean {
        return try {
            val u = URL(urlStr)
            (u.protocol == "http" || u.protocol == "https") && u.host == expectedIp
        } catch (_: Exception) {
            false
        }
    }

    private fun fetchBoundedText(urlStr: String): String? {
        return try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 900
                readTimeout = 900
                instanceFollowRedirects = false
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return null
            }
            val bytes = conn.inputStream.use { it.readNBytes(MAX_UPNP_XML_BYTES) }
            conn.disconnect()
            String(bytes, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private data class UpnpDeviceXml(
        val friendlyName: String?,
        val manufacturer: String?,
        val modelName: String?
    )

    private fun parseUpnpDeviceXml(xml: String): UpnpDeviceXml? {
        return try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xml))
            var friendly: String? = null
            var manufacturer: String? = null
            var model: String? = null
            var inDevice = false

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (parser.name.lowercase()) {
                        "device" -> inDevice = true
                        "friendlyname" -> if (inDevice && friendly == null) friendly = parser.nextText().trim().takeIf { it.isNotBlank() }
                        "manufacturer" -> if (inDevice && manufacturer == null) manufacturer = parser.nextText().trim().takeIf { it.isNotBlank() }
                        "modelname" -> if (inDevice && model == null) model = parser.nextText().trim().takeIf { it.isNotBlank() }
                    }
                }
                event = parser.next()
            }
            if (friendly == null && manufacturer == null && model == null) null
            else UpnpDeviceXml(friendly, manufacturer, model)
        } catch (_: Exception) {
            null
        }
    }

    private fun collectArpNeighbors(
        subnet: SubnetRange,
        records: ConcurrentHashMap<String, MutableDeviceRecord>,
        diagnostics: CopyOnWriteArrayList<String>
    ) {
        var found = 0
        try {
            val arpFile = File("/proc/net/arp")
            if (arpFile.canRead()) {
                arpFile.readLines().drop(1).forEach { line ->
                    val parts = line.trim().split(Regex("\\s+"))
                    if (parts.size >= 4) {
                        val ip = parts[0]
                        val mac = parts[3].uppercase()
                        if (subnet.contains(ip) && mac != "00:00:00:00:00:00" && mac.length == 17) {
                            found++
                            mergeObservation(records, ip) { rec ->
                                rec.mac = mac
                                rec.manufacturer = rec.manufacturer ?: OuiDatabase.lookup(mac)
                                rec.methods.add("ARP/OUI")
                            }
                        }
                    }
                }
                diagnostics.add("ARP:$found")
            } else {
                diagnostics.add("ARP:restricted(API ${Build.VERSION.SDK_INT})")
            }
        } catch (_: Exception) {
            diagnostics.add("ARP:restricted")
        }
    }

    private suspend fun sweepSubnetAndFingerprint(
        subnet: SubnetRange,
        gatewayIp: String,
        localIp: String,
        records: ConcurrentHashMap<String, MutableDeviceRecord>,
        diagnostics: CopyOnWriteArrayList<String>
    ) = coroutineScope {
        val aliveCount = AtomicInteger(0)
        subnet.scanTargets.filter { it != localIp }.chunked(32).forEach { batch ->
            batch.map { ip ->
                async(Dispatchers.IO) {
                    val isGw = ip == gatewayIp
                    val ports = if (isGw) listOf(80, 443, 53, 8080) else listOf(62078, 445, 80, 443, 5353, 8008, 5555, 9100, 139)
                    var alive = try { InetAddress.getByName(ip).isReachable(160) } catch (_: Exception) { false }
                    val open = mutableListOf<Int>()

                    for (port in ports) {
                        try {
                            Socket().use { s ->
                                s.connect(InetSocketAddress(ip, port), 150)
                                alive = true
                                open.add(port)
                            }
                        } catch (_: ConnectException) {
                            alive = true
                        } catch (_: Exception) {
                        }
                        if (alive && open.size >= 2) break
                    }

                    if (!alive) return@async
                    aliveCount.incrementAndGet()

                    val nbName = queryNetBios(ip)
                    val mdnsPtrName = queryMdnsReversePtr(ip)
                    val rdnsName = try {
                        val h = InetAddress.getByName(ip).canonicalHostName
                        if (!h.isNullOrBlank() && h != ip && !ipRegex.matches(h)) {
                            h.removeSuffix(".local").removeSuffix(".lan").removeSuffix(".home")
                        } else null
                    } catch (_: Exception) {
                        null
                    }
                    val httpBanner = if (80 in open || 8080 in open) sniffHttpBanner(ip, if (80 in open) 80 else 8080) else null
                    val tlsCn = if (443 in open) sniffTlsCommonName(ip) else null

                    mergeObservation(records, ip) { rec ->
                        rec.openPorts.addAll(open)
                        rec.methods.add("TCP/ICMP Sweep")

                        if (!nbName.isNullOrBlank()) {
                            rec.hostname = nbName
                            promoteName(rec, nbName, NameSource.NETBIOS)
                            rec.category = "Computer"
                            rec.methods.add("NetBIOS")
                        }
                        if (!mdnsPtrName.isNullOrBlank()) {
                            rec.hostname = rec.hostname ?: mdnsPtrName
                            promoteName(rec, mdnsPtrName, NameSource.MDNS_PTR)
                            rec.methods.add("mDNS PTR")
                        }
                        if (!rdnsName.isNullOrBlank()) {
                            rec.hostname = rec.hostname ?: rdnsName
                            promoteName(rec, rdnsName, NameSource.REVERSE_DNS)
                            rec.methods.add("Reverse DNS")
                        }
                        val banner = httpBanner ?: tlsCn
                        if (!banner.isNullOrBlank()) {
                            promoteName(rec, banner, NameSource.HTTP_TLS_BANNER)
                            rec.methods.add(if (httpBanner != null) "HTTP Banner" else "TLS Cert")
                        }

                        when {
                            isGw -> rec.category = "Router"
                            62078 in open -> {
                                rec.manufacturer = rec.manufacturer ?: "Apple"
                                rec.category = "iPhone / iPad"
                                rec.methods.add("Port Fingerprint")
                            }
                            445 in open || 139 in open -> {
                                rec.category = "Computer"
                                rec.methods.add("Port Fingerprint")
                            }
                            8008 in open -> {
                                rec.category = "Smart TV / Cast"
                                rec.methods.add("Port Fingerprint")
                            }
                            9100 in open -> {
                                rec.category = "Printer"
                                rec.methods.add("Port Fingerprint")
                            }
                            5555 in open -> {
                                rec.category = "Android Device"
                                rec.methods.add("Port Fingerprint")
                            }
                        }
                    }
                }
            }.awaitAll()
        }
        diagnostics.add("Sweep:${aliveCount.get()}")
    }

    // Raw mDNS Reverse PTR query (<d>.<c>.<b>.<a>.in-addr.arpa) directly to host:5353
    private fun queryMdnsReversePtr(ip: String): String? {
        val parts = ip.split(".")
        if (parts.size != 4) return null
        val labels = listOf(parts[3], parts[2], parts[1], parts[0], "in-addr", "arpa")
        return try {
            val out = ByteArrayOutputStream()
            // Header: ID=0, Flags=0, QDCOUNT=1, AN=0, NS=0, AR=0
            out.write(byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
            for (label in labels) {
                val b = label.toByteArray(Charsets.US_ASCII)
                out.write(b.size)
                out.write(b)
            }
            out.write(0x00) // Root label
            out.write(byteArrayOf(0x00, 0x0C)) // QTYPE = PTR (12)
            out.write(byteArrayOf(0x80.toByte(), 0x01)) // QCLASS = IN + QU bit (unicast reply)
            val query = out.toByteArray()

            DatagramSocket().use { socket ->
                socket.soTimeout = 280
                socket.send(DatagramPacket(query, query.size, InetAddress.getByName(ip), 5353))
                val buf = ByteArray(1024)
                val resp = DatagramPacket(buf, buf.size)
                socket.receive(resp)
                parseDnsPtrResponse(buf, resp.length)?.removeSuffix(".local")?.trim()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseDnsPtrResponse(buf: ByteArray, len: Int): String? {
        if (len < 12) return null
        val qdCount = ((buf[4].toInt() and 0xFF) shl 8) or (buf[5].toInt() and 0xFF)
        val anCount = ((buf[6].toInt() and 0xFF) shl 8) or (buf[7].toInt() and 0xFF)
        if (anCount <= 0) return null

        var offset = 12
        repeat(qdCount) {
            offset = skipDnsName(buf, len, offset)
            if (offset < 0 || offset + 4 > len) return null
            offset += 4
        }
        repeat(anCount) {
            offset = skipDnsName(buf, len, offset)
            if (offset < 0 || offset + 10 > len) return null
            val type = ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)
            val rdLen = ((buf[offset + 8].toInt() and 0xFF) shl 8) or (buf[offset + 9].toInt() and 0xFF)
            offset += 10
            if (offset + rdLen > len) return null
            if (type == 12) { // PTR
                val name = readDnsName(buf, len, offset)
                if (!name.isNullOrBlank()) return name
            }
            offset += rdLen
        }
        return null
    }

    private fun skipDnsName(buf: ByteArray, len: Int, start: Int): Int {
        var i = start
        while (i < len) {
            val b = buf[i].toInt() and 0xFF
            if (b == 0) return i + 1
            if ((b and 0xC0) == 0xC0) return i + 2
            i += b + 1
        }
        return -1
    }

    private fun readDnsName(buf: ByteArray, len: Int, start: Int): String? {
        val sb = StringBuilder()
        var i = start
        var jumps = 0
        while (i < len && jumps < 10) {
            val b = buf[i].toInt() and 0xFF
            if (b == 0) break
            if ((b and 0xC0) == 0xC0) {
                if (i + 1 >= len) break
                i = ((b and 0x3F) shl 8) or (buf[i + 1].toInt() and 0xFF)
                jumps++
            } else {
                if (i + 1 + b > len) break
                if (sb.isNotEmpty()) sb.append('.')
                sb.append(String(buf, i + 1, b, Charsets.UTF_8))
                i += 1 + b
            }
        }
        return sb.toString().takeIf { it.isNotBlank() }
    }

    private fun sniffHttpBanner(ip: String, port: Int): String? {
        return try {
            val conn = (URL("http://$ip:$port/").openConnection() as HttpURLConnection).apply {
                connectTimeout = 350
                readTimeout = 350
                instanceFollowRedirects = false
            }
            val server = conn.getHeaderField("Server")?.trim()
            val html = try { conn.inputStream.use { String(it.readNBytes(2048), Charsets.UTF_8) } } catch (_: Exception) { "" }
            conn.disconnect()

            val title = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(html)?.groupValues?.getOrNull(1)?.replace(Regex("\\s+"), " ")?.trim()
                ?.takeIf { it.length in 2..30 && !it.equals("index", true) && !it.equals("login", true) && !it.equals("404", true) }

            title ?: server?.takeIf { it.length in 2..28 && !it.equals("nginx", true) && !it.equals("apache", true) }
        } catch (_: Exception) {
            null
        }
    }

    private fun sniffTlsCommonName(ip: String): String? {
        return try {
            val trustAll = arrayOf<X509TrustManager>(object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            })
            val ctx = SSLContext.getInstance("TLS")
            ctx.init(null, trustAll, SecureRandom())
            (ctx.socketFactory.createSocket() as SSLSocket).use { s ->
                s.connect(InetSocketAddress(ip, 443), 350)
                s.soTimeout = 350
                s.startHandshake()
                val cert = s.session.peerCertificates.firstOrNull() as? X509Certificate ?: return null
                val dn = cert.subjectX500Principal.name
                Regex("CN=([^,]+)").find(dn)?.groupValues?.getOrNull(1)?.trim()
                    ?.takeIf { it.length in 2..30 && !ipRegex.matches(it) && !it.contains("*") }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveSubnetRange(context: Context, localIp: String, gatewayIp: String): SubnetRange? {
        var ipStr = localIp.takeIf { ipRegex.matches(it) }
        var prefix = 24
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val linkProps = cm?.getLinkProperties(cm.activeNetwork)
            val v4Link = linkProps?.linkAddresses?.firstOrNull { it.address is Inet4Address }
            if (v4Link != null) {
                ipStr = v4Link.address.hostAddress ?: ipStr
                prefix = v4Link.prefixLength.coerceIn(16, 30)
            }
        } catch (_: Exception) {
        }

        val effectiveIp = ipStr ?: gatewayIp.takeIf { ipRegex.matches(it) } ?: return null
        val ipInt = ipv4ToInt(effectiveIp) ?: return null
        val maskInt = if (prefix == 0) 0 else (-1 shl (32 - prefix))
        val networkInt = ipInt and maskInt
        val broadcastInt = networkInt or maskInt.inv()
        val firstHost = networkInt + 1
        val lastHost = broadcastInt - 1
        val totalHosts = (lastHost - firstHost + 1).coerceAtLeast(0)

        val targets = if (totalHosts <= MAX_SWEEP_HOSTS) {
            (firstHost..lastHost).map { intToIpv4(it) }
        } else {
            val half = MAX_SWEEP_HOSTS / 2
            val start = (ipInt - half).coerceAtLeast(firstHost)
            val end = (start + MAX_SWEEP_HOSTS - 1).coerceAtMost(lastHost)
            val set = LinkedHashSet<String>()
            if (ipRegex.matches(gatewayIp)) set.add(gatewayIp)
            for (h in start..end) set.add(intToIpv4(h))
            set.toList()
        }

        return SubnetRange(networkInt, maskInt, prefix, targets)
    }

    private fun ipv4ToInt(ip: String): Int? {
        val parts = ip.split(".")
        if (parts.size != 4) return null
        var res = 0
        for (p in parts) {
            val v = p.toIntOrNull() ?: return null
            if (v !in 0..255) return null
            res = (res shl 8) or v
        }
        return res
    }

    private fun intToIpv4(ip: Int): String =
        "${(ip ushr 24) and 0xFF}.${(ip ushr 16) and 0xFF}.${(ip ushr 8) and 0xFF}.${ip and 0xFF}"

    private fun queryNetBios(ip: String): String? {
        return try {
            val query = byteArrayOf(
                0x82.toByte(), 0x28, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                0x20, 0x43, 0x4b, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
                0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
                0x41, 0x41, 0x41, 0x41, 0x41, 0x00, 0x00, 0x21, 0x00, 0x01
            )
            DatagramSocket().use { socket ->
                socket.soTimeout = 250
                socket.send(DatagramPacket(query, query.size, InetAddress.getByName(ip), 137))
                val buf = ByteArray(512)
                val resp = DatagramPacket(buf, buf.size)
                socket.receive(resp)
                if (resp.length > 57) {
                    val count = buf[56].toInt() and 0xFF
                    if (count > 0 && resp.length >= 57 + 18) {
                        val name = String(buf, 57, 15).trim()
                        if (name.isNotBlank() && name.all { it.code in 32..126 }) return name
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }
}
