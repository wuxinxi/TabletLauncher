package cn.xxstudy.launcher.utils

import android.util.Log
import kotlinx.coroutines.*
import java.io.FileOutputStream

object LEDManager {
    private const val TAG = "LEDManager"
    private const val LED_DEV = "/sys/bus/platform/drivers/led_key/brightness"

    data class LEDColor(val r: Int, val g: Int, val b: Int) {
        override fun toString() = "$r $g $b"
    }

    val COLOR_BLACK = LEDColor(0, 0, 0)
    val COLOR_WHITE = LEDColor(255, 255, 255)
    val COLOR_GREEN = LEDColor(0, 255, 0)
    val COLOR_RED = LEDColor(255, 0, 0)
    val COLOR_BLUE = LEDColor(0, 0, 255)
    val COLOR_YELLOW = LEDColor(255, 255, 0)
    val COLOR_PINK = LEDColor(255, 105, 180)
    val COLOR_CYAN = LEDColor(0, 255, 255)
    val COLOR_ICE_BLUE = LEDColor(100, 200, 255)
    val COLOR_DEEP_BLUE = LEDColor(0, 20, 100)

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var currentJob: Job? = null
    
    var isEnabled: Boolean = true
    var idleMode: Int = 2 // 0: OFF, 1: BREATHING, 2: CYBERPUNK_FLOW
    var interactionMode: Int = 1 // 0: OFF, 1: SMOOTH_WAKE
    var appSync: Boolean = true
    
    // Track the current color to avoid redundant IO writes which cause flickering
    private var currentColorValue = COLOR_BLACK

    /**
     * Get the designated LED color for a specific app package
     */
    fun getAppColor(packageName: String): LEDColor {
        val lowerPkg = packageName.lowercase()
        return when {
            lowerPkg.contains("video") || lowerPkg.contains("player") || lowerPkg.contains("media") -> COLOR_CYAN
            lowerPkg.contains("gallery") || lowerPkg.contains("photo") || lowerPkg.contains("image") -> COLOR_YELLOW
            lowerPkg.contains("settings") -> COLOR_BLUE
            else -> COLOR_GREEN
        }
    }

    private fun writeColor(color: LEDColor) {
        if (!isEnabled) return
        if (currentColorValue == color) return // Skip redundant writes
        try {
            FileOutputStream(LED_DEV).use {
                it.write(color.toString().toByteArray())
            }
            currentColorValue = color
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write LED color: $color to $LED_DEV", e)
        }
    }
    
    private suspend fun fadeTo(target: LEDColor, durationMs: Long = 200) {
        val start = currentColorValue
        val steps = (durationMs / 30).toInt().coerceAtLeast(1)
        val stepMs = durationMs / steps
        for (i in 1..steps) {
            if (!currentCoroutineContext().isActive) break
            val fraction = i.toFloat() / steps
            val r = start.r + ((target.r - start.r) * fraction).toInt()
            val g = start.g + ((target.g - start.g) * fraction).toInt()
            val b = start.b + ((target.b - start.b) * fraction).toInt()
            writeColor(LEDColor(r, g, b))
            delay(stepMs)
        }
        writeColor(target)
    }

    /**
     * Plays a short flash for knob rotation feedback.
     * With Smooth Wake, it stays on for 3 seconds of interaction before fading out.
     */
    fun playKnobTick() {
        if (!isEnabled) return
        currentJob?.cancel()
        currentJob = scope.launch {
            if (interactionMode == 1) {
                // Smooth wake up
                fadeTo(COLOR_ICE_BLUE, 100)
                delay(3000) // Keep alive for 3 seconds
                startIdleAnimation()
            } else {
                writeColor(COLOR_WHITE)
                delay(150)
                startIdleAnimation()
            }
        }
    }
    
    /**
     * Shows a specific color when hovering over an app for a while.
     */
    fun playAppHover(packageName: String) {
        if (!isEnabled || !appSync) return
        currentJob?.cancel()
        currentJob = scope.launch {
            delay(500) // Wait for 0.5s of focus before glowing
            fadeTo(getAppColor(packageName), 300)
        }
    }

    /**
     * Plays an emphasis flash for app launch confirmation and keeps the color on.
     */
    fun playAppLaunch(packageName: String) {
        if (!isEnabled || !appSync) return
        currentJob?.cancel()
        currentJob = scope.launch {
            val appColor = getAppColor(packageName)
            fadeTo(COLOR_WHITE, 50)
            delay(50) 
            fadeTo(appColor, 200) 
            // Persistent color will be kept on until turnOff() or setIdle() is called
        }
    }
    
    enum class IdleState {
        NORMAL, CHARGING, FULLY_CHARGED, LOW_BATTERY
    }
    
    private var currentIdleState = IdleState.NORMAL

    /**
     * Updates the global battery state to determine what the LED should do when idle.
     */
    fun updateBatteryState(isCharging: Boolean, isFull: Boolean, isLow: Boolean) {
        val newState = when {
            isFull -> IdleState.FULLY_CHARGED
            isCharging -> IdleState.CHARGING
            isLow -> IdleState.LOW_BATTERY
            else -> IdleState.NORMAL
        }
        if (currentIdleState != newState) {
            currentIdleState = newState
            setIdle()
        }
    }

    /**
     * Shows a red warning color (e.g. uninstall drop zone)
     */
    fun showWarning() {
        if (!isEnabled) return
        currentJob?.cancel()
        currentJob = scope.launch {
            fadeTo(COLOR_RED, 100)
        }
    }

    fun turnOff() {
        currentJob?.cancel()
        currentJob = scope.launch {
            fadeTo(COLOR_BLACK, 300)
        }
    }

    /**
     * Reverts to the default idle state and begins appropriate animation.
     */
    fun setIdle() {
        currentJob?.cancel()
        currentJob = scope.launch {
            startIdleAnimation()
        }
    }
    
    private suspend fun startIdleAnimation() {
        when (currentIdleState) {
            IdleState.FULLY_CHARGED -> fadeTo(COLOR_GREEN, 500)
            IdleState.CHARGING -> fadeTo(COLOR_YELLOW, 500)
            IdleState.LOW_BATTERY -> {
                while (currentCoroutineContext().isActive) {
                    fadeTo(COLOR_RED, 800)
                    delay(200)
                    fadeTo(COLOR_BLACK, 800)
                    delay(200)
                }
            }
            IdleState.NORMAL -> {
                when (idleMode) {
                    0 -> fadeTo(COLOR_BLACK, 800) // OFF
                    1 -> { // BREATHING (DEEP BLUE)
                        while (currentCoroutineContext().isActive) {
                            fadeTo(COLOR_DEEP_BLUE, 2000)
                            fadeTo(COLOR_BLACK, 2000)
                        }
                    }
                    2 -> { // CYBERPUNK FLOW
                        val flowColors = listOf(COLOR_RED, COLOR_YELLOW, COLOR_GREEN, COLOR_CYAN, COLOR_BLUE, COLOR_PINK)
                        while (currentCoroutineContext().isActive) {
                            for (c in flowColors) {
                                fadeTo(c, 2000)
                                if (!currentCoroutineContext().isActive) break
                            }
                        }
                    }
                    3 -> { // NEON PULSE (Fast pulsing Pink/Cyan/Blue)
                        val flowColors = listOf(COLOR_PINK, COLOR_CYAN, COLOR_BLUE)
                        while (currentCoroutineContext().isActive) {
                            for (c in flowColors) {
                                fadeTo(c, 400)
                                fadeTo(COLOR_BLACK, 300)
                                if (!currentCoroutineContext().isActive) break
                            }
                        }
                    }
                    4 -> { // AURORA BOREALIS (Slow fade Green/Cyan/Blue/DeepBlue)
                        val flowColors = listOf(COLOR_GREEN, COLOR_CYAN, COLOR_BLUE, COLOR_DEEP_BLUE, COLOR_CYAN)
                        while (currentCoroutineContext().isActive) {
                            for (c in flowColors) {
                                fadeTo(c, 4000) // Very slow, calming transition
                                if (!currentCoroutineContext().isActive) break
                            }
                        }
                    }
                    5 -> { // LAVA FLOW (Red/Orange/Yellow)
                        val orange = LEDColor(255, 69, 0)
                        val flowColors = listOf(COLOR_RED, orange, COLOR_YELLOW, orange)
                        while (currentCoroutineContext().isActive) {
                            for (c in flowColors) {
                                fadeTo(c, 1500)
                                if (!currentCoroutineContext().isActive) break
                            }
                        }
                    }
                    else -> fadeTo(COLOR_BLACK, 800)
                }
            }
        }
    }
}
