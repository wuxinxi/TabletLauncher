package cn.xxstudy.launcher.utils

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * 原厂设备应用会按电量每 50ms 重写 12 颗氛围灯。
 * 它的后台服务本身不写灯，只有界面起来后才会开始抢灯。
 * 桌面在前台时，停掉这次抢灯，再把后台服务拉起来。
 */
object VendorLedGuard {
    private const val TAG = "VendorLedGuard"
    private const val VENDOR_PACKAGE = "com.tecpal.device.skh"
    private const val LIFE_CYCLE_SERVICE = "com.tecpal.device.skh.service.LifeCycleService"
    private const val BLE_SERVICE = "com.tecpal.device.skh.serialport.service.BLEMasterService"
    private const val MIN_INTERVAL_MS = 2000L

    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var lastReleaseAt = 0L

    fun init(context: Context) {
        appContext = context.applicationContext
        LEDManager.onForeignLedWrite = { releaseLedToLauncher() }
    }

    fun releaseLedToLauncher() {
        val context = appContext ?: return
        val now = System.currentTimeMillis()
        if (now - lastReleaseAt < MIN_INTERVAL_MS) return
        if (isVendorInForeground(context)) return
        if (!isVendorRunning(context)) return
        lastReleaseAt = now
        try {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val forceStop = ActivityManager::class.java.getMethod("forceStopPackage", String::class.java)
            forceStop.invoke(activityManager, VENDOR_PACKAGE)
            startVendorService(context, LIFE_CYCLE_SERVICE)
            startVendorService(context, BLE_SERVICE)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to release ambient LED from vendor app", e)
        }
    }

    private fun startVendorService(context: Context, className: String) {
        val intent = Intent().setComponent(ComponentName(VENDOR_PACKAGE, className))
        try {
            context.startService(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to restart $className", e)
        }
    }

    private fun isVendorRunning(context: Context): Boolean {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return activityManager.runningAppProcesses?.any { it.processName == VENDOR_PACKAGE } == true
    }

    private fun isVendorInForeground(context: Context): Boolean {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val top = activityManager.getRunningTasks(1)?.firstOrNull()?.topActivity?.packageName
        return top == VENDOR_PACKAGE
    }
}
