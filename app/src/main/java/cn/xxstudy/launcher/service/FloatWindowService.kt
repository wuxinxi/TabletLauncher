package cn.xxstudy.launcher.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import cn.xxstudy.launcher.R
import cn.xxstudy.launcher.data.repository.SettingsRepository
import cn.xxstudy.launcher.server.LanServerManager
import cn.xxstudy.launcher.ui.floatball.FloatBallView
import cn.xxstudy.launcher.ui.floatball.FloatMenuView
import cn.xxstudy.launcher.ui.settings.SettingsActivity
import cn.xxstudy.launcher.utils.FullscreenDetector
import cn.xxstudy.launcher.utils.SystemStatusManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class FloatWindowService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var settingsRepository: SettingsRepository

    private lateinit var fullscreenDetector: FullscreenDetector

    private var floatBallView: FloatBallView? = null
    private var floatMenuView: FloatMenuView? = null

    private lateinit var ballParams: WindowManager.LayoutParams
    private lateinit var menuParams: WindowManager.LayoutParams

    private var isMenuShowing = false
    private var isTempHidden = false

    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)

    companion object {
        private const val CHANNEL_ID = "float_ball_service_channel"
        private const val NOTIFICATION_ID = 1001

        fun startService(context: Context) {
            val intent = Intent(context, FloatWindowService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, FloatWindowService::class.java)
            context.stopService(intent)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        settingsRepository = SettingsRepository(this)
        SystemStatusManager.init(this)
        fullscreenDetector = FullscreenDetector(this, settingsRepository)

        startForegroundNotification()
        initWindowParams()
        createViews()
        observeStatusAndState()


        fullscreenDetector.startDetection()
        restoreLanServerIfNeeded()

        // Seed default video blacklist on first run (no-op after first launch)
        serviceScope.launch(Dispatchers.IO) {
            settingsRepository.seedDefaultBlacklistIfNeeded()
        }

    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        when (action) {
            "ACTION_TOGGLE_MENU" -> toggleMenu()
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun startForegroundNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "全局悬浮球服务",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("全局悬浮球正在运行")
            .setContentText("提供系统导航与状态展示")
            .setSmallIcon(R.drawable.ic_ball_logo)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        startForeground(NOTIFICATION_ID, notification)
    }

    private fun initWindowParams() {
        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        // Float Ball Window Params
        ballParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 400
        }

        // Float Menu Window Params (Focusable so Knob can navigate it)
        menuParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }
    }

    private fun createViews() {
        // Create Float Ball View
        floatBallView = FloatBallView(this).apply {
            layoutParamsSupplier = { ballParams }
            onBallClickListener = { toggleMenu() }
        }

        if (settingsRepository.isFloatBallEnabled) {
            try {
                windowManager.addView(floatBallView, ballParams)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // Create Float Menu View
        floatMenuView = FloatMenuView(this).apply {
            onDismissRequestedListener = { hideMenu() }
            onSettingsRequestedListener = {
                hideMenu()
                val intent = Intent(android.provider.Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    startActivity(intent)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    private fun observeStatusAndState() {
        // System status (Time, Battery, Wifi, Bluetooth)
        serviceScope.launch {
            SystemStatusManager.statusFlow.collectLatest { status ->
                floatMenuView?.updateStatus(status)
            }
        }

        // Fullscreen & video app blacklist detection
        serviceScope.launch {
            fullscreenDetector.shouldHideFloatBall.collectLatest { shouldHide ->
                if (!settingsRepository.isFloatBallEnabled) return@collectLatest
                if (shouldHide || isTempHidden) {
                    floatBallView?.visibility = View.GONE
                    if (isMenuShowing) hideMenu()
                } else {
                    floatBallView?.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun toggleMenu() {
        if (isMenuShowing) {
            hideMenu()
        } else {
            showMenu()
        }
    }

    private fun restoreLanServerIfNeeded() {
        val running = LanServerManager.syncWithPreference(this, settingsRepository.lanServerEnabled)
        if (settingsRepository.lanServerEnabled && !running) {
            settingsRepository.lanServerEnabled = false
        }
    }

    private fun showMenu() {
        if (isMenuShowing || floatMenuView == null) return
        try {
            restoreLanServerIfNeeded()
            windowManager.addView(floatMenuView, menuParams)
            isMenuShowing = true
            floatMenuView?.refreshToggleUi()
            floatMenuView?.startAutoDismissTimer()
            floatBallView?.restoreActiveState()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun hideMenu() {
        if (!isMenuShowing || floatMenuView == null) return
        try {
            floatMenuView?.stopAutoDismissTimer()
            windowManager.removeView(floatMenuView)
            isMenuShowing = false
            floatBallView?.resetIdleTimer()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun setTempHide(hide: Boolean) {
        isTempHidden = hide
        floatBallView?.visibility = if (hide) View.GONE else View.VISIBLE
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Ensure Float Ball stays within visible screen bounds after screen rotation
        floatBallView?.post {
            val metrics = resources.displayMetrics
            val maxY = metrics.heightPixels - (floatBallView?.height ?: 150)
            val maxX = metrics.widthPixels - (floatBallView?.width ?: 150)

            ballParams.x = ballParams.x.coerceIn(0, maxX.coerceAtLeast(0))
            ballParams.y = ballParams.y.coerceIn(0, maxY.coerceAtLeast(0))

            if (floatBallView?.isAttachedToWindow == true) {
                try {
                    windowManager.updateViewLayout(floatBallView, ballParams)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()

        fullscreenDetector.stopDetection()
        serviceJob.cancel()

        hideMenu()
        if (floatBallView != null && floatBallView?.isAttachedToWindow == true) {
            try {
                windowManager.removeView(floatBallView)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
