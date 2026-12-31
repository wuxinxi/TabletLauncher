package cn.xxstudy.launcher.ui.floatball

import android.app.ActivityManager
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Toast
import cn.xxstudy.launcher.R
import cn.xxstudy.launcher.data.repository.SettingsRepository
import cn.xxstudy.launcher.databinding.ViewFloatMenuBinding
import cn.xxstudy.launcher.server.LanServerManager
import cn.xxstudy.launcher.utils.KeySimulator
import cn.xxstudy.launcher.utils.LEDManager
import cn.xxstudy.launcher.utils.SystemStatus
import androidx.core.content.ContextCompat

class FloatMenuView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    val binding = ViewFloatMenuBinding.inflate(LayoutInflater.from(context), this, true)
    
    private val ledModeNames = arrayOf("关闭", "深海呼吸", "霓虹流转", "赛博脉冲", "极光漫步", "熔岩涌动")

    private val autoDismissHandler = Handler(Looper.getMainLooper())
    private val autoDismissRunnable = Runnable {
        onDismissRequestedListener?.invoke()
    }

    var onDismissRequestedListener: (() -> Unit)? = null
    var onSettingsRequestedListener: (() -> Unit)? = null

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val settingsRepository = SettingsRepository(context)

    init {
        setupListeners()
        initSliders()
        updateToggleUI()
    }

    private fun initSliders() {
        // Initialize Volume Slider
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        binding.sbVolumeVertical.setMax(maxVolume)
        binding.sbVolumeVertical.setProgress(currentVolume)
        
        // Load icons
        binding.sbVolumeVertical.setIcon(context.getDrawable(R.drawable.ic_volume))
        binding.sbBrightnessVertical.setIcon(context.getDrawable(R.drawable.ic_brightness))

        binding.sbVolumeVertical.listener = object : cn.xxstudy.launcher.ui.widget.VerticalSliderView.OnSliderChangeListener {
            override fun onProgressChanged(slider: cn.xxstudy.launcher.ui.widget.VerticalSliderView, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0)
                    resetAutoDismissTimer()
                }
            }
            override fun onStartTrackingTouch(slider: cn.xxstudy.launcher.ui.widget.VerticalSliderView) { stopAutoDismissTimer() }
            override fun onStopTrackingTouch(slider: cn.xxstudy.launcher.ui.widget.VerticalSliderView) { startAutoDismissTimer() }
        }

        // Initialize Brightness Slider
        try {
            val maxBrightness = 255
            val currentBrightness = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
            binding.sbBrightnessVertical.setMax(maxBrightness)
            binding.sbBrightnessVertical.setProgress(currentBrightness)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        binding.sbBrightnessVertical.listener = object : cn.xxstudy.launcher.ui.widget.VerticalSliderView.OnSliderChangeListener {
            override fun onProgressChanged(slider: cn.xxstudy.launcher.ui.widget.VerticalSliderView, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    try {
                        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, progress)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    resetAutoDismissTimer()
                }
            }
            override fun onStartTrackingTouch(slider: cn.xxstudy.launcher.ui.widget.VerticalSliderView) { stopAutoDismissTimer() }
            override fun onStopTrackingTouch(slider: cn.xxstudy.launcher.ui.widget.VerticalSliderView) { startAutoDismissTimer() }
        }
    }

    private fun setupListeners() {
        // Top Actions
        binding.btnToggleWifi.setOnClickListener {
            resetAutoDismissTimer()
            toggleWifi()
        }

        binding.btnToggleBluetooth.setOnClickListener {
            resetAutoDismissTimer()
            toggleBluetooth()
        }

        binding.btnCleanRam.setOnClickListener {
            resetAutoDismissTimer()
            cleanRam()
        }

        binding.btnToggleLan.setOnClickListener {
            resetAutoDismissTimer()
            toggleLanServer()
        }

        // Bottom Actions
        binding.btnLedMode.setOnClickListener {
            resetAutoDismissTimer()
            toggleLedMode()
        }

        binding.btnHome.setOnClickListener {
            resetAutoDismissTimer()
            KeySimulator.sendHomeKey(context)
            onDismissRequestedListener?.invoke()
        }

        binding.btnRecent.setOnClickListener {
            resetAutoDismissTimer()
            KeySimulator.sendRecentKey()
            onDismissRequestedListener?.invoke()
        }

        binding.btnSettings.setOnClickListener {
            stopAutoDismissTimer()
            onSettingsRequestedListener?.invoke()
        }

        binding.btnLock.setOnClickListener {
            stopAutoDismissTimer()
            KeySimulator.sendPowerKey()
            onDismissRequestedListener?.invoke()
        }

        binding.btnScreenshot.setOnClickListener {
            stopAutoDismissTimer()
            KeySimulator.sendScreenshotKey()
            onDismissRequestedListener?.invoke()
        }

        // Reset timer on touch inside menu, or close if touched outside
        setOnTouchListener { _, event ->
            if (event.action == android.view.MotionEvent.ACTION_OUTSIDE) {
                onDismissRequestedListener?.invoke()
                return@setOnTouchListener true
            }
            resetAutoDismissTimer()
            false
        }
    }

    private fun toggleWifi() {
        try {
            val isEnabled = wifiManager.isWifiEnabled
            wifiManager.isWifiEnabled = !isEnabled
            Toast.makeText(context, if (!isEnabled) "正在开启 WLAN" else "正在关闭 WLAN", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "无法直接切换WLAN，可能是系统限制", Toast.LENGTH_SHORT).show()
        }
    }

    private fun toggleBluetooth() {
        try {
            if (bluetoothAdapter?.isEnabled == true) {
                bluetoothAdapter.disable()
                Toast.makeText(context, "已关闭蓝牙", Toast.LENGTH_SHORT).show()
            } else {
                bluetoothAdapter?.enable()
                Toast.makeText(context, "已开启蓝牙", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(context, "无法切换蓝牙状态", Toast.LENGTH_SHORT).show()
        }
    }

    private fun cleanRam() {
        try {
            val packagesToKill = mutableListOf<String>()
            val runningAppProcesses = activityManager.runningAppProcesses
            val myPackageName = context.packageName

            runningAppProcesses?.forEach { processInfo ->
                if (processInfo.processName != myPackageName && !processInfo.processName.contains("system")) {
                    processInfo.pkgList.forEach { pkg ->
                        packagesToKill.add(pkg)
                    }
                }
            }

            var killedCount = 0
            packagesToKill.distinct().forEach { pkg ->
                activityManager.killBackgroundProcesses(pkg)
                killedCount++
            }
            
            Toast.makeText(context, "一键清理完成，释放后台进程 ($killedCount)", Toast.LENGTH_SHORT).show()
            LEDManager.playAppLaunch("clean")
        } catch (e: Exception) {
            Toast.makeText(context, "清理内存失败", Toast.LENGTH_SHORT).show()
        }
    }

    private fun toggleLanServer() {
        val shouldEnable = !LanServerManager.isServerRunning()
        val running = LanServerManager.syncWithPreference(context, shouldEnable)
        settingsRepository.lanServerEnabled = running
        if (shouldEnable) {
            if (running) {
                Toast.makeText(context, "闪传已开启（${LanServerManager.buildAccessHint(context)}）", Toast.LENGTH_LONG).show()
                LEDManager.playAppLaunch("settings")
            } else {
                Toast.makeText(context, "局域网闪传启动失败", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "已关闭局域网闪传", Toast.LENGTH_SHORT).show()
        }
        updateToggleUI()
    }

    fun refreshToggleUi() {
        updateToggleUI()
    }

    private fun toggleLedMode() {
        var currentMode = settingsRepository.ledIdleMode
        currentMode = (currentMode + 1) % ledModeNames.size
        settingsRepository.ledIdleMode = currentMode
        LEDManager.idleMode = currentMode
        LEDManager.setIdle()
        
        Toast.makeText(context, "光效已切换至: ${ledModeNames[currentMode]}", Toast.LENGTH_SHORT).show()
        updateLedModeUI()
    }

    private fun updateLedModeUI() {
        val currentMode = settingsRepository.ledIdleMode
        val modeName = ledModeNames.getOrNull(currentMode) ?: "未知"
        binding.tvLedModeName.text = modeName
    }

    fun updateStatus(status: SystemStatus) {
        binding.tvMenuTime.text = status.timeString
        val batteryText = if (status.isCharging) "${status.batteryPercent}% ⚡" else "${status.batteryPercent}%"
        binding.tvBattery.text = batteryText
        
        updateToggleUI()
    }

    private fun updateToggleUI() {
        // WLAN Toggle UI
        val wifiOn = wifiManager.isWifiEnabled
        if (wifiOn) {
            binding.btnToggleWifi.setBackgroundResource(R.drawable.bg_menu_card_active)
        } else {
            binding.btnToggleWifi.setBackgroundResource(R.drawable.bg_menu_card)
        }
        tintToggle(binding.tvWifiIcon, binding.tvWifiLabel, wifiOn)

        // Bluetooth Toggle UI
        val bluetoothOn = bluetoothAdapter?.isEnabled == true
        if (bluetoothOn) {
            binding.btnToggleBluetooth.setBackgroundResource(R.drawable.bg_menu_card_active)
        } else {
            binding.btnToggleBluetooth.setBackgroundResource(R.drawable.bg_menu_card)
        }
        tintToggle(binding.tvBtIcon, binding.tvBtLabel, bluetoothOn)

        // 打开菜单时按真实运行态刷新，避免服务被外部拉起或停止后按钮仍显示旧状态
        if (LanServerManager.isServerRunning()) {
            binding.btnToggleLan.setBackgroundResource(0) // Remove any wrapper background
            binding.ivLanIcon.setBackgroundResource(R.drawable.bg_circle_button_active)
            binding.ivLanIcon.setColorFilter(android.graphics.Color.WHITE)
        } else {
            binding.btnToggleLan.setBackgroundResource(0) // Remove any wrapper background
            binding.ivLanIcon.setBackgroundResource(R.drawable.bg_circle_button)
            binding.ivLanIcon.setColorFilter(android.graphics.Color.parseColor("#3B82F6"))
        }
        
        updateLedModeUI()
    }

    private fun tintToggle(icon: android.widget.ImageView, label: android.widget.TextView, active: Boolean) {
        val color = if (active) {
            ContextCompat.getColor(context, R.color.white)
        } else {
            ContextCompat.getColor(context, R.color.overlay_text)
        }
        icon.setColorFilter(color)
        label.setTextColor(color)
    }

    fun startAutoDismissTimer() {
        stopAutoDismissTimer()
        autoDismissHandler.postDelayed(autoDismissRunnable, 8000) // 5 seconds auto-dismiss
    }

    fun stopAutoDismissTimer() {
        autoDismissHandler.removeCallbacks(autoDismissRunnable)
    }

    private fun resetAutoDismissTimer() {
        startAutoDismissTimer()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateToggleUI()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        autoDismissHandler.removeCallbacksAndMessages(null)
    }
}
