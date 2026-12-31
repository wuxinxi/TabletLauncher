package cn.xxstudy.launcher.server

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.net.NetworkInterface

object LanServerManager {
    private const val TAG = "LanServerManager"
    const val PORT = 8080

    private var server: LanFileServer? = null
    private val _runningFlow = MutableStateFlow(false)
    val runningFlow: StateFlow<Boolean> = _runningFlow.asStateFlow()

    @Synchronized
    fun startServer(context: Context): Boolean {
        if (server?.isAlive == true) {
            _runningFlow.value = true
            return true
        }
        return try {
            server?.stop()
            val next = LanFileServer(context.applicationContext, PORT)
            next.start()
            server = next
            val alive = next.isAlive
            if (alive) {
                Log.i(TAG, "LanFileServer started on port $PORT")
            } else {
                server = null
                Log.e(TAG, "LanFileServer failed to stay alive on port $PORT")
            }
            _runningFlow.value = alive
            alive
        } catch (e: Exception) {
            server = null
            _runningFlow.value = false
            Log.e(TAG, "Failed to start LanFileServer", e)
            false
        }
    }

    @Synchronized
    fun stopServer() {
        try {
            server?.stop()
            Log.i(TAG, "LanFileServer stopped")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop LanFileServer", e)
        } finally {
            server = null
            _runningFlow.value = false
        }
    }

    @Synchronized
    fun isServerRunning(): Boolean {
        return server?.isAlive == true
    }

    /**
     * 按用户偏好对齐真实运行态：希望开则拉起，希望关则停止。
     * @return 对齐后服务是否处于运行中
     */
    fun syncWithPreference(context: Context, desiredEnabled: Boolean): Boolean {
        return if (desiredEnabled) {
            startServer(context)
        } else {
            if (isServerRunning()) {
                stopServer()
            }
            false
        }
    }

    fun getLocalIpAddress(context: Context): String? {
        findIpv4FromNetworkInterfaces()?.let { return it }
        findIpv4FromWifiManager(context)?.let { return it }
        return null
    }

    fun buildAccessHint(context: Context): String {
        val ip = getLocalIpAddress(context)
        return if (ip != null) {
            "浏览器请访问: http://$ip:$PORT"
        } else {
            "已开启，但未获取到局域网地址"
        }
    }

    private fun findIpv4FromNetworkInterfaces(): String? {
        return try {
            val candidates = mutableListOf<Pair<Int, String>>()
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (networkInterface in interfaces) {
                if (!networkInterface.isUp || networkInterface.isLoopback) continue
                val priority = interfacePriority(networkInterface.name)
                for (address in networkInterface.inetAddresses) {
                    if (address is Inet4Address && !address.isLoopbackAddress) {
                        val host = address.hostAddress ?: continue
                        if (host.startsWith("169.254.")) continue
                        candidates += priority to host
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second
        } catch (e: Exception) {
            Log.e(TAG, "Error scanning network interfaces", e)
            null
        }
    }

    private fun interfacePriority(name: String): Int {
        val lower = name.lowercase()
        return when {
            lower.startsWith("wlan") || lower.startsWith("eth") || lower.startsWith("ap") -> 0
            lower.startsWith("wifi") -> 1
            else -> 2
        }
    }

    @Suppress("DEPRECATION")
    private fun findIpv4FromWifiManager(context: Context): String? {
        return try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val ipAddress = wifiManager.connectionInfo.ipAddress
            if (ipAddress == 0) {
                null
            } else {
                String.format(
                    "%d.%d.%d.%d",
                    ipAddress and 0xff,
                    ipAddress shr 8 and 0xff,
                    ipAddress shr 16 and 0xff,
                    ipAddress shr 24 and 0xff
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting IP from WifiManager", e)
            null
        }
    }
}
