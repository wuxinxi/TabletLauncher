package cn.xxstudy.launcher.ui.hiddenapps

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.xxstudy.launcher.data.db.AppDatabase
import cn.xxstudy.launcher.data.db.entity.HiddenAppEntity
import cn.xxstudy.launcher.data.model.AppInfo
import cn.xxstudy.launcher.data.repository.AppRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class HiddenAppItem(
    val appInfo: AppInfo,
    val isHidden: Boolean
)

class HiddenAppsViewModel(application: Application) : AndroidViewModel(application) {

    private val appRepository = AppRepository(application)
    private val hiddenAppDao = AppDatabase.getInstance(application).hiddenAppDao()

    private val _installedAppsFlow = MutableStateFlow<List<AppInfo>>(emptyList())
    
    val hiddenAppsListFlow: StateFlow<List<HiddenAppItem>> = MutableStateFlow(emptyList())

    init {
        loadApps()

        viewModelScope.launch {
            combine(_installedAppsFlow, hiddenAppDao.getAllHiddenApps()) { apps, hiddenEntities ->
                val hiddenSet = hiddenEntities.map { it.packageName }.toSet()
                apps.map { app ->
                    HiddenAppItem(
                        appInfo = app,
                        isHidden = hiddenSet.contains(app.packageName)
                    )
                }
            }.collect { items ->
                (hiddenAppsListFlow as MutableStateFlow).value = items
            }
        }
    }

    private fun loadApps() {
        viewModelScope.launch {
            val apps = appRepository.getAllAppsForManager()
            _installedAppsFlow.value = apps
        }
    }

    fun setAppHidden(app: AppInfo, hidden: Boolean) {
        viewModelScope.launch {
            if (hidden) {
                hiddenAppDao.insert(HiddenAppEntity(app.packageName, app.label))
            } else {
                hiddenAppDao.deleteByPackage(app.packageName)
            }
        }
    }
}
