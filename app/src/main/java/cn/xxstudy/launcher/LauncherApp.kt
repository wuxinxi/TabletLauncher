package cn.xxstudy.launcher

import android.app.Application
import android.content.Context
import cn.xxstudy.launcher.data.repository.SettingsRepository
import cn.xxstudy.launcher.utils.ThemeController

class LauncherApp : Application() {
    override fun attachBaseContext(base: Context) {
        val mode = base.getSharedPreferences("launcher_settings", Context.MODE_PRIVATE)
            .getInt("key_theme_mode", SettingsRepository.THEME_MODE_DARK)
        ThemeController.apply(mode)
        super.attachBaseContext(base)
    }

    override fun onCreate() {
        super.onCreate()
        ThemeController.apply(SettingsRepository(this).themeMode)
    }
}
