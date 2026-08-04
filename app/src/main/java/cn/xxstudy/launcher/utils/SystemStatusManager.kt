package cn.xxstudy.launcher.utils

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SystemStatus(
    val timeString: String = "",
    val hourString: String = "",
    val minuteString: String = "",
    val dateString: String = "",
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val isWifiConnected: Boolean = false,
    val wifiSignalLevel: Int = 0, // 0 to 4
    val isBluetoothEnabled: Boolean = false
)

object SystemStatusManager {

    private val _statusFlow = MutableStateFlow(SystemStatus())
    val statusFlow: StateFlow<SystemStatus> = _statusFlow

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val hourFormat = SimpleDateFormat("HH", Locale.getDefault())
    private val minuteFormat = SimpleDateFormat("mm", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("yyyy年M月d日EEEE", Locale.CHINESE)
    
    private var isRegistered = false
    private var appContext: Context? = null

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            intent?.action?.let { action ->
                when (action) {
                    Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                        updateTime()
                    }
                    Intent.ACTION_BATTERY_CHANGED -> {
                        updateBattery(intent)
                    }
                    ConnectivityManager.CONNECTIVITY_ACTION, WifiManager.RSSI_CHANGED_ACTION -> {
                        updateWifi()
                    }
                    BluetoothAdapter.ACTION_STATE_CHANGED -> {
                        updateBluetooth(intent)
                    }
                }
            }
        }
    }

    fun init(context: Context) {
        if (isRegistered) return
        appContext = context.applicationContext
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(ConnectivityManager.CONNECTIVITY_ACTION)
            addAction(WifiManager.RSSI_CHANGED_ACTION)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        appContext?.registerReceiver(statusReceiver, filter)
        isRegistered = true

        // Initial updates
        updateTime()
        updateWifi()
        updateBluetooth(null)
    }

    private fun updateTime() {
        val date = Date()
        val nowTime = timeFormat.format(date)
        val nowHour = hourFormat.format(date)
        val nowMinute = minuteFormat.format(date)
        val nowDate = dateFormat.format(date)
        
        _statusFlow.value = _statusFlow.value.copy(
            timeString = nowTime,
            hourString = nowHour,
            minuteString = nowMinute,
            dateString = nowDate
        )
    }

    private fun updateBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL

        val batteryPct = if (level >= 0 && scale > 0) {
            (level * 100 / scale.toFloat()).toInt()
        } else {
            100
        }
        
        val isFull = status == BatteryManager.BATTERY_STATUS_FULL || batteryPct == 100
        val isLow = batteryPct <= 15 && !isCharging

        // Update LED idle state
        cn.xxstudy.launcher.utils.LEDManager.updateBatteryState(isCharging, isFull, isLow)

        _statusFlow.value = _statusFlow.value.copy(
            batteryPercent = batteryPct,
            isCharging = isCharging
        )
    }

    private fun updateWifi() {
        val context = appContext ?: return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork: NetworkInfo? = cm?.activeNetworkInfo
        val isWifi = activeNetwork?.type == ConnectivityManager.TYPE_WIFI && activeNetwork.isConnected

        var level = 0
        if (isWifi) {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val wifiInfo = wifiManager?.connectionInfo
            if (wifiInfo != null) {
                // Calculate signal level from 0 to 4
                level = WifiManager.calculateSignalLevel(wifiInfo.rssi, 5)
            }
        }

        _statusFlow.value = _statusFlow.value.copy(
            isWifiConnected = isWifi,
            wifiSignalLevel = level
        )
    }

    private fun updateBluetooth(intent: Intent?) {
        val adapter = BluetoothAdapter.getDefaultAdapter()
        val isBtOn = adapter?.isEnabled == true
        _statusFlow.value = _statusFlow.value.copy(isBluetoothEnabled = isBtOn)
    }

    fun release() {
        if (isRegistered) {
            try {
                appContext?.unregisterReceiver(statusReceiver)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            isRegistered = false
        }
    }
}
