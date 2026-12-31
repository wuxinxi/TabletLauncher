package cn.xxstudy.launcher.data.repository

import android.content.Context
import android.content.SharedPreferences
import cn.xxstudy.launcher.data.db.AppDatabase
import cn.xxstudy.launcher.data.db.entity.BlacklistEntity
import kotlinx.coroutines.flow.Flow

class SettingsRepository(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("launcher_settings", Context.MODE_PRIVATE)
    private val db = AppDatabase.getInstance(context)
    private val blacklistDao = db.blacklistDao()
    private val appOrderDao = db.appOrderDao()

    companion object {
        private const val KEY_FLOAT_BALL_ENABLED = "key_float_ball_enabled"
        private const val KEY_EDGE_BACK_ENABLED = "key_edge_back_enabled"
        private const val KEY_EDGE_BACK_PULL_DP = "key_edge_back_pull_dp"
        private const val KEY_EDGE_BACK_HEIGHT_DP = "key_edge_back_height_dp"
        private const val KEY_THEME_MODE = "key_theme_mode"
        private const val KEY_BLACKLIST_SEEDED = "key_blacklist_seeded"
        const val EDGE_BACK_PULL_MIN_DP = 24
        const val EDGE_BACK_PULL_MAX_DP = 80
        const val EDGE_BACK_PULL_DEFAULT_DP = 48
        const val EDGE_BACK_HEIGHT_MIN_DP = 120
        const val EDGE_BACK_HEIGHT_MAX_DP = 280
        const val EDGE_BACK_HEIGHT_DEFAULT_DP = 200
        const val THEME_MODE_DARK = 0
        const val THEME_MODE_LIGHT = 1
        const val THEME_MODE_SYSTEM = 2
        private const val KEY_GRID_ROWS = "key_grid_rows"
        private const val KEY_GRID_COLUMNS = "key_grid_columns"
        private const val KEY_SHOW_APP_LABELS = "key_show_app_labels"
        private const val KEY_ENABLE_DRAG_UNINSTALL = "key_enable_drag_uninstall"

        // Default video app blacklist
        private val DEFAULT_BLACKLIST = listOf(
            BlacklistEntity("com.tencent.qqlive", "腾讯视频"),
            BlacklistEntity("com.qiyi.video", "爱奇艺"),
            BlacklistEntity("com.youku.phone", "优酷视频"),
            BlacklistEntity("tv.danmaku.bili", "哔哩哔哩"),
            BlacklistEntity("com.google.android.youtube", "YouTube")
        )
    }

    var isFloatBallEnabled: Boolean
        get() = prefs.getBoolean(KEY_FLOAT_BALL_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_FLOAT_BALL_ENABLED, value).apply()

    var isEdgeBackEnabled: Boolean
        get() = prefs.getBoolean(KEY_EDGE_BACK_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_EDGE_BACK_ENABLED, value).apply()

    var edgeBackPullDp: Int
        get() = prefs.getInt(KEY_EDGE_BACK_PULL_DP, EDGE_BACK_PULL_DEFAULT_DP)
            .coerceIn(EDGE_BACK_PULL_MIN_DP, EDGE_BACK_PULL_MAX_DP)
        set(value) = prefs.edit()
            .putInt(KEY_EDGE_BACK_PULL_DP, value.coerceIn(EDGE_BACK_PULL_MIN_DP, EDGE_BACK_PULL_MAX_DP))
            .apply()

    var themeMode: Int
        get() = prefs.getInt(KEY_THEME_MODE, THEME_MODE_DARK)
            .coerceIn(THEME_MODE_DARK, THEME_MODE_SYSTEM)
        set(value) = prefs.edit()
            .putInt(KEY_THEME_MODE, value.coerceIn(THEME_MODE_DARK, THEME_MODE_SYSTEM))
            .apply()

    var edgeBackHeightDp: Int
        get() = prefs.getInt(KEY_EDGE_BACK_HEIGHT_DP, EDGE_BACK_HEIGHT_DEFAULT_DP)
            .coerceIn(EDGE_BACK_HEIGHT_MIN_DP, EDGE_BACK_HEIGHT_MAX_DP)
        set(value) = prefs.edit()
            .putInt(KEY_EDGE_BACK_HEIGHT_DP, value.coerceIn(EDGE_BACK_HEIGHT_MIN_DP, EDGE_BACK_HEIGHT_MAX_DP))
            .apply()

    var gridRows: Int
        get() = prefs.getInt(KEY_GRID_ROWS, 4) // Default to 4 rows for tighter spacing
        set(value) = prefs.edit().putInt(KEY_GRID_ROWS, value).apply()

    var gridColumns: Int
        get() = prefs.getInt(KEY_GRID_COLUMNS, 5) // Default to 5 columns
        set(value) = prefs.edit().putInt(KEY_GRID_COLUMNS, value).apply()

    var showAppLabels: Boolean
        get() = prefs.getBoolean(KEY_SHOW_APP_LABELS, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_APP_LABELS, value).apply()

    var enableDragUninstall: Boolean
        get() = prefs.getBoolean(KEY_ENABLE_DRAG_UNINSTALL, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLE_DRAG_UNINSTALL, value).apply()

    // LED Strategies
    var ledIdleMode: Int
        get() = prefs.getInt("key_led_idle_mode", 2) // 0: OFF, 1: BREATHING, 2: CYBERPUNK_FLOW
        set(value) = prefs.edit().putInt("key_led_idle_mode", value).apply()

    var ledInteractionMode: Int
        get() = prefs.getInt("key_led_interaction_mode", 1) // 0: OFF, 1: SMOOTH_WAKE
        set(value) = prefs.edit().putInt("key_led_interaction_mode", value).apply()

    var ledAppSync: Boolean
        get() = prefs.getBoolean("key_led_app_sync", true) // true: Sync with specific apps
        set(value) = prefs.edit().putBoolean("key_led_app_sync", value).apply()

    var lanServerEnabled: Boolean
        get() = prefs.getBoolean("key_lan_server_enabled", false)
        set(value) = prefs.edit().putBoolean("key_lan_server_enabled", value).apply()

    /**
     * Seeds the default video blacklist on first launch.
     * Must be called from a coroutine (IO dispatcher).
     */
    suspend fun seedDefaultBlacklistIfNeeded() {
        if (prefs.getBoolean(KEY_BLACKLIST_SEEDED, false)) return
        DEFAULT_BLACKLIST.forEach { blacklistDao.insert(it) }
        prefs.edit().putBoolean(KEY_BLACKLIST_SEEDED, true).apply()
    }

    fun getBlacklistFlow(): Flow<List<BlacklistEntity>> {
        return blacklistDao.getAllBlacklist()
    }

    suspend fun getBlacklistDirect(): List<BlacklistEntity> {
        return blacklistDao.getAllBlacklistDirect()
    }

    suspend fun isPackageBlacklisted(packageName: String): Boolean {
        return blacklistDao.isBlacklisted(packageName)
    }

    suspend fun addBlacklist(packageName: String, appName: String) {
        blacklistDao.insert(BlacklistEntity(packageName = packageName, appName = appName))
    }

    suspend fun removeBlacklist(packageName: String) {
        blacklistDao.deleteByPackage(packageName)
    }
}
