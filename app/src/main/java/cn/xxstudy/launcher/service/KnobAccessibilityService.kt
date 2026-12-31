package cn.xxstudy.launcher.service

import android.accessibilityservice.AccessibilityService
import android.app.Instrumentation
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel

class KnobAccessibilityService : AccessibilityService() {

    private var lastF5ClickTime = 0L
    private val handler = Handler(Looper.getMainLooper())

    private var currentForegroundPackage: String = ""

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i("KnobAccess", "KnobAccessibilityService connected!")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // We do not handle window events, only KeyEvents
    }

    override fun onInterrupt() {
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode

        if (keyCode == KeyEvent.KEYCODE_F5 || keyCode == KeyEvent.KEYCODE_ENTER) {
            if (event.action == KeyEvent.ACTION_UP) {
                if (event.repeatCount > 0) {
                    // Long press F5
                    return true
                }
                
                val currentTime = System.currentTimeMillis()
                if (currentTime - lastF5ClickTime < 300) {
                    // Double click
                    toggleQuickActionsMenu()
                    lastF5ClickTime = 0L
                } else {
                    // Single click
                    lastF5ClickTime = currentTime
                    handler.postDelayed({
                        if (lastF5ClickTime == currentTime) {
                            handleKnobClick()
                            lastF5ClickTime = 0L
                        }
                    }, 300)
                }
            }
            return true
        }

        if (keyCode == KeyEvent.KEYCODE_F6) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                handleKnobTurnRight()
            }
            return true
        }

        if (keyCode == KeyEvent.KEYCODE_F7) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                handleKnobTurnLeft()
            }
            return true
        }

        return super.onKeyEvent(event)
    }

    private fun handleKnobTurnRight() {
        injectKey(KeyEvent.KEYCODE_DPAD_DOWN)
    }

    private fun handleKnobTurnLeft() {
        injectKey(KeyEvent.KEYCODE_DPAD_UP)
    }

    private fun handleKnobClick() {
        injectKey(KeyEvent.KEYCODE_DPAD_CENTER)
    }

    private fun toggleQuickActionsMenu() {
        val intent = Intent(this, FloatWindowService::class.java)
        intent.action = FloatWindowService.ACTION_TOGGLE_MENU
        startService(intent)
    }

    private val serviceScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)

    private fun injectKey(keyCode: Int) {
        serviceScope.launch {
            try {
                val inst = Instrumentation()
                inst.sendKeyDownUpSync(keyCode)
            } catch (e: Exception) {
                Log.e("KnobAccess", "Failed to inject key $keyCode", e)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
