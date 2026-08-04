package cn.xxstudy.launcher.server

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log

object LanServerManager {
    private const val TAG = "LanServerManager"
    private var server: LanFileServer? = null

    fun startServer(context: Context) {
        if (server != null && server!!.isAlive) return
        try {
            server = LanFileServer(context.applicationContext)
            server?.start()
            Log.i(TAG, "LanFileServer started on port 8080")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start LanFileServer", e)
        }
    }

    fun stopServer() {
        try {
            server?.stop()
            server = null
            Log.i(TAG, "LanFileServer stopped")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop LanFileServer", e)
        }
    }

    fun isServerRunning(): Boolean {
        return server?.isAlive == true
    }

    fun getLocalIpAddress(context: Context): String {
        try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val ipAddress = wifiManager.connectionInfo.ipAddress
            if (ipAddress != 0) {
                return String.format(
                    "%d.%d.%d.%d",
                    ipAddress and 0xff,
                    ipAddress shr 8 and 0xff,
                    ipAddress shr 16 and 0xff,
                    ipAddress shr 24 and 0xff
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting IP", e)
        }
        return "127.0.0.1"
    }
}
