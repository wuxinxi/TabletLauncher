package cn.xxstudy.launcher.utils

import android.app.ActivityManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import cn.xxstudy.launcher.data.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class FullscreenDetector(
    private val context: Context,
    private val settingsRepository: SettingsRepository
) {

    private val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val _shouldHideFloatBall = MutableStateFlow(false)
    val shouldHideFloatBall: StateFlow<Boolean> = _shouldHideFloatBall

    private val _topActivityClassName = MutableStateFlow<String?>(null)
    val topActivityClassName: StateFlow<String?> = _topActivityClassName

    private var detectionJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    fun startDetection() {
        if (detectionJob?.isActive == true) return
        detectionJob = scope.launch {
            while (isActive) {
                try {
                    val topActivity = getTopActivity()
                    _topActivityClassName.value = topActivity?.className
                    val isForegroundBlacklisted = checkTopAppBlacklisted(topActivity?.packageName)
                    _shouldHideFloatBall.value = isForegroundBlacklisted
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                delay(1500) // Polling interval 1.5s
            }
        }
    }

    fun stopDetection() {
        detectionJob?.cancel()
        detectionJob = null
    }

    private suspend fun checkTopAppBlacklisted(topPackage: String?): Boolean {
        if (topPackage.isNullOrEmpty()) return false
        if (topPackage == context.packageName) {
            return false // Launcher itself never hides float ball
        }
        return settingsRepository.isPackageBlacklisted(topPackage)
    }

    private fun getTopActivity(): android.content.ComponentName? {
        return try {
            @Suppress("DEPRECATION")
            val tasks = am.getRunningTasks(1)
            if (!tasks.isNullOrEmpty()) {
                tasks[0].topActivity
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}

