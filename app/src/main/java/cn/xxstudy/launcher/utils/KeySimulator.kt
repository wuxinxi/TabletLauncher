package cn.xxstudy.launcher.utils

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object KeySimulator {

    private val inst = Instrumentation()

    /**
     * Send Back Key event asynchronously
     */
    fun sendBackKey() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            } catch (e: Exception) {
                e.printStackTrace()
                try {
                    Runtime.getRuntime().exec("input keyevent 4")
                } catch (ex: Exception) {
                    ex.printStackTrace()
                }
            }
        }
    }

    /**
     * Send Home Key event (Primary: Intent jump to HOME category, Secondary: Keycode injection)
     */
    fun sendHomeKey(context: Context) {
        try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
            // Fallback to sending KEYCODE_HOME
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    inst.sendKeyDownUpSync(KeyEvent.KEYCODE_HOME)
                } catch (ex: Exception) {
                    ex.printStackTrace()
                    try {
                        Runtime.getRuntime().exec("input keyevent 3")
                    } catch (ex2: Exception) {
                        ex2.printStackTrace()
                    }
                }
            }
        }
    }

    /**
     * Send Recent Apps Key event (Primary: KEYCODE_APP_SWITCH injection)
     */
    fun sendRecentKey() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                inst.sendKeyDownUpSync(KeyEvent.KEYCODE_APP_SWITCH)
            } catch (e: Exception) {
                e.printStackTrace()
                try {
                    Runtime.getRuntime().exec("input keyevent 187")
                } catch (ex: Exception) {
                    ex.printStackTrace()
                }
            }
        }
    }

    /**
     * Send Power Key event to sleep/lock screen
     */
    fun sendPowerKey() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                inst.sendKeyDownUpSync(KeyEvent.KEYCODE_POWER)
            } catch (e: Exception) {
                e.printStackTrace()
                try {
                    Runtime.getRuntime().exec("input keyevent 26")
                } catch (ex: Exception) {
                    ex.printStackTrace()
                }
            }
        }
    }

    /**
     * Send Screenshot Key event
     */
    fun sendScreenshotKey() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                inst.sendKeyDownUpSync(KeyEvent.KEYCODE_SYSRQ)
            } catch (e: Exception) {
                e.printStackTrace()
                try {
                    Runtime.getRuntime().exec("input keyevent 120")
                } catch (ex: Exception) {
                    ex.printStackTrace()
                }
            }
        }
    }
}
