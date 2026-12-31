package cn.xxstudy.launcher.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.xxstudy.launcher.data.db.entity.BlacklistEntity
import cn.xxstudy.launcher.data.repository.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SettingsRepository(application)

    val blacklistFlow: StateFlow<List<BlacklistEntity>> = repository.getBlacklistFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    var isFloatBallEnabled: Boolean
        get() = repository.isFloatBallEnabled
        set(value) {
            repository.isFloatBallEnabled = value
        }

    var isEdgeBackEnabled: Boolean
        get() = repository.isEdgeBackEnabled
        set(value) {
            repository.isEdgeBackEnabled = value
        }

    var themeMode: Int
        get() = repository.themeMode
        set(value) {
            repository.themeMode = value
        }

    var edgeBackPullDp: Int
        get() = repository.edgeBackPullDp
        set(value) {
            repository.edgeBackPullDp = value
        }

    var edgeBackHeightDp: Int
        get() = repository.edgeBackHeightDp
        set(value) {
            repository.edgeBackHeightDp = value
        }

    var gridRows: Int
        get() = repository.gridRows
        set(value) {
            repository.gridRows = value
        }

    var gridColumns: Int
        get() = repository.gridColumns
        set(value) {
            if (repository.gridColumns != value) {
                repository.gridColumns = value
            }
        }

    var showAppLabels: Boolean
        get() = repository.showAppLabels
        set(value) {
            repository.showAppLabels = value
        }

    var enableDragUninstall: Boolean
        get() = repository.enableDragUninstall
        set(value) {
            repository.enableDragUninstall = value
        }
        
    var ledIdleMode: Int
        get() = repository.ledIdleMode
        set(value) {
            repository.ledIdleMode = value
        }

    var ledInteractionMode: Int
        get() = repository.ledInteractionMode
        set(value) {
            repository.ledInteractionMode = value
        }

    var ledAppSync: Boolean
        get() = repository.ledAppSync
        set(value) {
            repository.ledAppSync = value
        }
        
    var lanServerEnabled: Boolean
        get() = repository.lanServerEnabled
        set(value) {
            repository.lanServerEnabled = value
        }

    fun addBlacklist(packageName: String, appName: String) {
        viewModelScope.launch {
            repository.addBlacklist(packageName, appName)
        }
    }

    fun removeBlacklist(packageName: String) {
        viewModelScope.launch {
            repository.removeBlacklist(packageName)
        }
    }
}
