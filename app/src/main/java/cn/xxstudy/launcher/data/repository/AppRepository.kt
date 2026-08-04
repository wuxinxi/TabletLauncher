package cn.xxstudy.launcher.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import cn.xxstudy.launcher.data.db.AppDatabase
import cn.xxstudy.launcher.data.db.entity.AppOrderEntity
import cn.xxstudy.launcher.data.model.AppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AppRepository(private val context: Context) {

    private val db = AppDatabase.getInstance(context)
    private val appOrderDao = db.appOrderDao()
    private val hiddenAppDao = db.hiddenAppDao()
    private val settingsRepository = cn.xxstudy.launcher.data.repository.SettingsRepository(context)

    suspend fun getInstalledApps(): List<AppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
        val currentPackageName = context.packageName
        
        val hiddenPackages = hiddenAppDao.getAllHiddenPackagesDirect().toSet()

        // Exclude current launcher and hidden apps from app grid list
        val installedMap = resolveInfos.filter {
            it.activityInfo.packageName != currentPackageName && 
            !hiddenPackages.contains(it.activityInfo.packageName)
        }.map { resolve ->
            AppInfo(
                packageName = resolve.activityInfo.packageName,
                className = resolve.activityInfo.name,
                label = resolve.loadLabel(pm).toString(),
                icon = resolve.loadIcon(pm)
            )
        }.associateBy { it.packageName }.toMutableMap()

        // Inject custom Settings App
        if (!hiddenPackages.contains(context.packageName)) {
            val settingsApp = AppInfo(
                packageName = context.packageName,
                className = cn.xxstudy.launcher.ui.settings.SettingsActivity::class.java.name,
                label = "桌面设置",
                icon = androidx.core.content.ContextCompat.getDrawable(context, cn.xxstudy.launcher.R.drawable.ic_settings)!!
            )
            installedMap[context.packageName] = settingsApp
        }

        // Fetch saved order from Room
        val savedOrders = appOrderDao.getAllOrdersDirect()
        val savedOrderMap = savedOrders.associate { it.packageName to it.displayOrder }

        // Gravity Grid (Auto-fill) Mode
        val sortedList = installedMap.values.sortedWith(Comparator { app1, app2 ->
            val order1 = savedOrderMap[app1.packageName] ?: Int.MAX_VALUE
            val order2 = savedOrderMap[app2.packageName] ?: Int.MAX_VALUE
            if (order1 != order2) {
                order1.compareTo(order2)
            } else {
                app1.label.compareTo(app2.label, ignoreCase = true)
            }
        }).toMutableList()

        sortedList.forEachIndexed { index, appInfo ->
            appInfo.orderIndex = index
        }

        return@withContext sortedList
    }

    suspend fun saveAppOrders(apps: List<AppInfo>) = withContext(Dispatchers.IO) {
        val entities = apps.mapIndexed { index, appInfo ->
            AppOrderEntity(appInfo.packageName, index)
        }
        appOrderDao.saveOrders(entities)
    }

    fun launchApp(appInfo: AppInfo): Boolean {
        return try {
            if (appInfo.className == cn.xxstudy.launcher.ui.settings.SettingsActivity::class.java.name) {
                val intent = Intent(context, cn.xxstudy.launcher.ui.settings.SettingsActivity::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            }
            
            val intent = context.packageManager.getLaunchIntentForPackage(appInfo.packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            } else {
                false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun getAllAppsForManager(): List<AppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
        val currentPackageName = context.packageName

        resolveInfos.filter {
            it.activityInfo.packageName != currentPackageName
        }.map { resolve ->
            AppInfo(
                packageName = resolve.activityInfo.packageName,
                className = resolve.activityInfo.name,
                label = resolve.loadLabel(pm).toString(),
                icon = resolve.loadIcon(pm)
            )
        }.sortedBy { it.label }
    }
}
