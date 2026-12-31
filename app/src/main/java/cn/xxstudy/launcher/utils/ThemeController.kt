package cn.xxstudy.launcher.utils

import android.content.Context
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import androidx.appcompat.app.AppCompatDelegate
import cn.xxstudy.launcher.R

object ThemeController {

    const val MODE_DARK = 0
    const val MODE_LIGHT = 1
    const val MODE_SYSTEM = 2
    const val MODE_DEFAULT = MODE_DARK

    fun apply(mode: Int) {
        AppCompatDelegate.setDefaultNightMode(
            when (mode) {
                MODE_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                MODE_SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                else -> AppCompatDelegate.MODE_NIGHT_YES
            }
        )
    }

    fun isNight(context: Context): Boolean {
        val nightMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return nightMode == Configuration.UI_MODE_NIGHT_YES
    }

    /**
     * 悬浮窗不走 AppCompat 的 Activity 夜间模式，需要按应用外观单独套一层 Configuration。
     * 强制暗黑或亮色时不能跟系统日夜走，否则系统亮色时暗黑面板会仍是浅色。
     */
    fun overlayContext(base: Context, mode: Int): Context {
        val nightBits = when (mode) {
            MODE_LIGHT -> Configuration.UI_MODE_NIGHT_NO
            MODE_SYSTEM -> base.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            else -> Configuration.UI_MODE_NIGHT_YES
        }
        val config = Configuration(base.resources.configuration)
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightBits
        return ContextThemeWrapper(base.createConfigurationContext(config), R.style.Theme_Launcher)
    }
}
