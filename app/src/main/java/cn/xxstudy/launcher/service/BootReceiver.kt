package cn.xxstudy.launcher.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            // Start the FloatWindowService when device boots
            FloatWindowService.startService(context)
            cn.xxstudy.launcher.utils.VendorLedGuard.init(context)
        }
    }
}
