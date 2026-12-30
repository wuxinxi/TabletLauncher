package cn.xxstudy.launcher.ui.launcher

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.xxstudy.launcher.data.model.AppInfo
import cn.xxstudy.launcher.data.repository.AppRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val appRepository = AppRepository(application)

    private val _appListFlow = MutableStateFlow<List<AppInfo>>(emptyList())
    val appListFlow: StateFlow<List<AppInfo>> = _appListFlow

    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            appRepository.observeAppListChanges().collect { loadInstalledApps() }
        }
    }

    fun loadInstalledApps() {
        // 取消未完成的加载，避免旧结果晚到并覆盖新列表
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val apps = appRepository.getInstalledApps()
            _appListFlow.value = apps
        }
    }

    fun saveAppOrder(updatedList: List<AppInfo>) {
        viewModelScope.launch {
            appRepository.saveAppOrders(updatedList)
        }
    }

    fun launchApp(appInfo: AppInfo): Boolean {
        return appRepository.launchApp(appInfo)
    }
}
