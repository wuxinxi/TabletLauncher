package cn.xxstudy.launcher.service

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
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
import cn.xxstudy.launcher.ui.gesture.EdgeBackGestureView
import cn.xxstudy.launcher.ui.gesture.EdgeBackIndicatorView
import cn.xxstudy.launcher.ui.launcher.LauncherActivity
import cn.xxstudy.launcher.utils.FullscreenDetector
import cn.xxstudy.launcher.utils.KeySimulator
import cn.xxstudy.launcher.utils.SystemStatusManager
import cn.xxstudy.launcher.utils.ThemeController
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
    private var leftEdgeView: EdgeBackGestureView? = null
    private var rightEdgeView: EdgeBackGestureView? = null
    private var edgeIndicatorView: EdgeBackIndicatorView? = null

    private lateinit var ballParams: WindowManager.LayoutParams
    private lateinit var menuParams: WindowManager.LayoutParams
    private lateinit var leftEdgeParams: WindowManager.LayoutParams
    private lateinit var rightEdgeParams: WindowManager.LayoutParams
    private lateinit var indicatorParams: WindowManager.LayoutParams

    private var isMenuShowing = false
    private var isTempHidden = false
    private var launcherForeground = true
    private var overlayWindowType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)

    private val activityLifecycleCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: Activity) {
            launcherForeground = activity is LauncherActivity
            refreshEdgeGestureWindows()
        }

        override fun onActivityPaused(activity: Activity) {
            if (activity is LauncherActivity) {
                launcherForeground = false
                refreshEdgeGestureWindows()
            }
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
        override fun onActivityStarted(activity: Activity) {}
        override fun onActivityStopped(activity: Activity) {}
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
        override fun onActivityDestroyed(activity: Activity) {}
    }

    companion object {
        private const val CHANNEL_ID = "float_ball_service_channel"
        private const val NOTIFICATION_ID = 1001
        const val ACTION_TOGGLE_MENU = "ACTION_TOGGLE_MENU"
        const val ACTION_REFRESH_OVERLAYS = "ACTION_REFRESH_OVERLAYS"
        const val ACTION_APPLY_THEME = "ACTION_APPLY_THEME"

        fun startService(context: Context) {
            val intent = Intent(context, FloatWindowService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun refreshOverlays(context: Context) {
            val intent = Intent(context, FloatWindowService::class.java).apply {
                action = ACTION_REFRESH_OVERLAYS
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun applyTheme(context: Context) {
            val intent = Intent(context, FloatWindowService::class.java).apply {
                action = ACTION_APPLY_THEME
            }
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
        application.registerActivityLifecycleCallbacks(activityLifecycleCallbacks)

        startForegroundNotification()
        initWindowParams()
        launcherForeground = isLauncherOnTop()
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
        when (intent?.action) {
            ACTION_TOGGLE_MENU -> toggleMenu()
            ACTION_REFRESH_OVERLAYS -> refreshOverlays()
            ACTION_APPLY_THEME -> recreateThemedOverlays()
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
        overlayWindowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        // Float Ball Window Params
        ballParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType,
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
            overlayWindowType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        val edgeWidth = (24 * resources.displayMetrics.density).toInt()
        val screenHeight = resources.displayMetrics.heightPixels
        leftEdgeParams = createEdgeParams(edgeWidth, screenHeight, Gravity.TOP or Gravity.START)
        rightEdgeParams = createEdgeParams(edgeWidth, screenHeight, Gravity.TOP or Gravity.END)

        indicatorParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
    }

    private fun createEdgeParams(
        width: Int,
        height: Int,
        gravity: Int
    ): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            width,
            height,
            overlayWindowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            this.gravity = gravity
            x = 0
            y = 0
        }
    }

    private fun overlayContext(): Context {
        return ThemeController.overlayContext(this, settingsRepository.themeMode)
    }

    private fun createViews() {
        createEdgeGestureViews()

        val overlayContext = overlayContext()

        // Create Float Ball View
        floatBallView = FloatBallView(overlayContext).apply {
            layoutParamsSupplier = { ballParams }
            onBallClickListener = { toggleMenu() }
        }
        syncFloatBallWindow()

        // Create Float Menu View
        floatMenuView = FloatMenuView(overlayContext).apply {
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

    private fun createEdgeGestureViews() {
        val gestureListener = object : EdgeBackGestureView.Listener {
            override fun onGestureStart(fromLeft: Boolean, rawY: Float) {
                edgeIndicatorView?.applyConfig(
                    settingsRepository.edgeBackHeightDp,
                    settingsRepository.edgeBackPullDp
                )
                edgeIndicatorView?.show(fromLeft, rawY)
            }

            override fun onGestureProgress(fromLeft: Boolean, distance: Float, rawY: Float) {
                val trigger = leftEdgeView?.triggerDistancePx() ?: return
                edgeIndicatorView?.update(fromLeft, distance, rawY, trigger)
            }

            override fun onGestureEnd(fromLeft: Boolean, triggered: Boolean) {
                if (triggered) {
                    edgeIndicatorView?.playCommitAnimation()
                    if (isMenuShowing) hideMenu()
                    KeySimulator.sendBackKey()
                } else {
                    edgeIndicatorView?.playCancelAnimation()
                }
            }
        }

        val overlayContext = overlayContext()
        leftEdgeView = EdgeBackGestureView(overlayContext).apply {
            fromLeft = true
            listener = gestureListener
        }
        rightEdgeView = EdgeBackGestureView(overlayContext).apply {
            fromLeft = false
            listener = gestureListener
        }
        edgeIndicatorView = EdgeBackIndicatorView(overlayContext).apply {
            visibility = View.GONE
            onFullyHidden = {
                if (launcherForeground || !settingsRepository.isEdgeBackEnabled) {
                    removeEdgeWindow(this)
                }
            }
        }
        refreshEdgeGestureWindows()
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

        // 桌面在前台时关掉边缘返回，避免挡住左右两侧图标
        serviceScope.launch {
            fullscreenDetector.topActivityClassName.collectLatest { className ->
                if (className.isNullOrEmpty()) return@collectLatest
                launcherForeground = className == LauncherActivity::class.java.name
                refreshEdgeGestureWindows()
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

    private fun refreshOverlays() {
        syncFloatBallWindow()
        refreshEdgeGestureWindows()
    }

    private fun syncFloatBallWindow() {
        val ball = floatBallView ?: return
        if (settingsRepository.isFloatBallEnabled) {
            if (!ball.isAttachedToWindow) {
                try {
                    windowManager.addView(ball, ballParams)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        } else if (ball.isAttachedToWindow) {
            if (isMenuShowing) hideMenu()
            try {
                windowManager.removeView(ball)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun refreshEdgeGestureWindows() {
        val shouldShow = settingsRepository.isEdgeBackEnabled && !launcherForeground
        if (shouldShow) {
            val added = addEdgeWindow(leftEdgeView, leftEdgeParams) or
                    addEdgeWindow(rightEdgeView, rightEdgeParams) or
                    addEdgeWindow(edgeIndicatorView, indicatorParams)
            if (added) {
                // 边缘条后加入会盖住贴边悬浮球，需要把球和菜单重新提到前面
                bringOverlayToFront(floatBallView, ballParams)
                if (isMenuShowing) {
                    bringOverlayToFront(floatMenuView, menuParams)
                }
            }
        } else {
            removeEdgeWindow(leftEdgeView)
            removeEdgeWindow(rightEdgeView)
            if (edgeIndicatorView?.isSettling == true) {
                // 返回桌面时先留着指示层，等收尾动画结束再移除
            } else {
                edgeIndicatorView?.hide()
                removeEdgeWindow(edgeIndicatorView)
            }
        }
    }

    private fun bringOverlayToFront(view: View?, params: WindowManager.LayoutParams) {
        if (view?.isAttachedToWindow != true) return
        try {
            windowManager.removeView(view)
            windowManager.addView(view, params)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun isLauncherOnTop(): Boolean {
        return try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            @Suppress("DEPRECATION")
            val topClass = am.getRunningTasks(1).firstOrNull()?.topActivity?.className
            topClass.isNullOrEmpty() || topClass == LauncherActivity::class.java.name
        } catch (e: Exception) {
            e.printStackTrace()
            true
        }
    }

    private fun addEdgeWindow(view: View?, params: WindowManager.LayoutParams): Boolean {
        if (view == null || view.isAttachedToWindow) return false
        return try {
            windowManager.addView(view, params)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun removeEdgeWindow(view: View?) {
        if (view == null || !view.isAttachedToWindow) return
        try {
            windowManager.removeView(view)
        } catch (e: Exception) {
            e.printStackTrace()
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
        recreateThemedOverlays()
        val metrics = resources.displayMetrics
        val edgeWidth = (24 * metrics.density).toInt()
        leftEdgeParams.width = edgeWidth
        leftEdgeParams.height = metrics.heightPixels
        rightEdgeParams.width = edgeWidth
        rightEdgeParams.height = metrics.heightPixels
        updateEdgeWindow(leftEdgeView, leftEdgeParams)
        updateEdgeWindow(rightEdgeView, rightEdgeParams)
        updateEdgeWindow(edgeIndicatorView, indicatorParams)

        // Ensure Float Ball stays within visible screen bounds after screen rotation
        floatBallView?.post {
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

    private fun recreateThemedOverlays() {
        val ballX = ballParams.x
        val ballY = ballParams.y
        hideMenu()
        removeOverlayView(floatBallView)
        removeEdgeWindow(leftEdgeView)
        removeEdgeWindow(rightEdgeView)
        edgeIndicatorView?.hide()
        removeEdgeWindow(edgeIndicatorView)
        floatBallView = null
        floatMenuView = null
        leftEdgeView = null
        rightEdgeView = null
        edgeIndicatorView = null
        createViews()
        ballParams.x = ballX
        ballParams.y = ballY
        if (floatBallView?.isAttachedToWindow == true) {
            try {
                windowManager.updateViewLayout(floatBallView, ballParams)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        refreshEdgeGestureWindows()
    }

    private fun removeOverlayView(view: View?) {
        if (view?.isAttachedToWindow != true) return
        try {
            windowManager.removeView(view)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun updateEdgeWindow(view: View?, params: WindowManager.LayoutParams) {
        if (view?.isAttachedToWindow != true) return
        try {
            windowManager.updateViewLayout(view, params)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onDestroy() {
        super.onDestroy()

        application.unregisterActivityLifecycleCallbacks(activityLifecycleCallbacks)
        fullscreenDetector.stopDetection()
        serviceJob.cancel()

        hideMenu()
        removeEdgeWindow(leftEdgeView)
        removeEdgeWindow(rightEdgeView)
        removeEdgeWindow(edgeIndicatorView)
        if (floatBallView != null && floatBallView?.isAttachedToWindow == true) {
            try {
                windowManager.removeView(floatBallView)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
