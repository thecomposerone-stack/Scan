package com.example.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

data class DiscoveredHost(
    val ip: String,
    val openPorts: List<Int>,
    val isSuspiciousCameraPort: Boolean,
    val noteAr: String
)

data class NetworkInfoSummary(
    val isOnWifi: Boolean,
    val localIp: String?,
    val subnetPrefix: String?
)

object LanCameraScanner {

    private val probePorts = listOf(554, 80, 8080, 8000, 37777, 1935)
    private val highRiskPorts = setOf(554, 8000, 37777, 1935)

    fun readNetworkSummary(context: Context): NetworkInfoSummary {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = cm.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val localIp = findLocalIpv4()
        val prefix = localIp?.substringBeforeLast('.', "")?.takeIf { it.count { c -> c == '.' } == 2 }
        return NetworkInfoSummary(
            isOnWifi = isWifi,
            localIp = localIp,
            subnetPrefix = prefix
        )
    }

    private fun findLocalIpv4(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in intf.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        return addr.hostAddress
                    }
                }
            }
            null
        }.getOrNull()
    }

    suspend fun scanSubnet(
        subnetPrefix: String,
        selfIp: String?,
        onProgress: (Float) -> Unit
    ): List<DiscoveredHost> = withContext(Dispatchers.IO) {
        val semaphore = Semaphore(24)
        var completed = 0
        val total = 254

        val results = coroutineScope {
            (1..total).map { host ->
                async {
                    val ip = "$subnetPrefix.$host"
                    val open = mutableListOf<Int>()
                    semaphore.withPermit {
                        if (ip != selfIp) {
                            for (port in probePorts) {
                                if (isPortOpen(ip, port, timeoutMs = 180)) {
                                    open.add(port)
                                }
                            }
                        }
                    }
                    completed++
                    if (completed % 6 == 0 || completed == total) {
                        onProgress(completed.toFloat() / total.toFloat())
                    }
                    if (open.isNotEmpty()) {
                        val isCam = open.any { it in highRiskPorts }
                        val note = when {
                            554 in open -> "منفذ بث فيديو RTSP نشط (كاميرا IP محتملة)"
                            37777 in open || 8000 in open -> "منفذ جهاز DVR أو كاميرا مراقبة شائع"
                            1935 in open -> "منفذ بث RTMP مفتوح"
                            8080 in open -> "واجهة ويب بديلة (قد تكون كاميرا أو راوتر)"
                            else -> "جهاز متصل بمنفذ ويب قياسي (راوتر أو جهاز منزلي)"
                        }
                        DiscoveredHost(ip, open, isCam, note)
                    } else null
                }
            }.awaitAll().filterNotNull()
        }
        results.sortedWith(compareByDescending<DiscoveredHost> { it.isSuspiciousCameraPort }.thenBy { it.ip })
    }

    private fun isPortOpen(ip: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }
}
