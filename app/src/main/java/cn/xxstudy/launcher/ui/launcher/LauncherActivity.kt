package cn.xxstudy.launcher.ui.launcher

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import cn.xxstudy.launcher.databinding.ActivityLauncherBinding
import cn.xxstudy.launcher.service.FloatWindowService
import cn.xxstudy.launcher.utils.SystemStatusManager
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import android.view.View
import android.graphics.Canvas
import android.net.Uri
import cn.xxstudy.launcher.data.repository.SettingsRepository

class LauncherActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLauncherBinding
    private val viewModel: LauncherViewModel by viewModels()
    private lateinit var appAdapter: AppAdapter
    private lateinit var settingsRepository: SettingsRepository

    private var lastGridColumns = -1
    private var lastShowLabels = false
    private var lastThemeMode = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLauncherBinding.inflate(layoutInflater)
        setContentView(binding.root)

        settingsRepository = SettingsRepository(this.applicationContext)
        lastGridColumns = settingsRepository.gridColumns
        lastShowLabels = settingsRepository.showAppLabels
        lastThemeMode = settingsRepository.themeMode

        setupRecyclerView()
        setupListeners()
        observeViewModel()

        // Start Float Window Service overlay
        FloatWindowService.startService(this)
        
        SystemStatusManager.init(this.applicationContext)
        cn.xxstudy.launcher.utils.VendorLedGuard.init(this.applicationContext)
        
        // Initial load of apps
        viewModel.loadInstalledApps()
    }

    override fun onResume() {
        super.onResume()
        
        // Sync LED settings
        cn.xxstudy.launcher.utils.LEDManager.idleMode = settingsRepository.ledIdleMode
        cn.xxstudy.launcher.utils.LEDManager.interactionMode = settingsRepository.ledInteractionMode
        cn.xxstudy.launcher.utils.LEDManager.appSync = settingsRepository.ledAppSync
        
        cn.xxstudy.launcher.utils.LEDManager.setIdle()
        
        // Apply grid settings only if they changed
        val columns = settingsRepository.gridColumns
        val showLabels = settingsRepository.showAppLabels
        
        if (lastGridColumns != columns || lastShowLabels != showLabels) {
            lastGridColumns = columns
            lastShowLabels = showLabels
            
            appAdapter.updateConfig(columns, showLabels)
            
            if (binding.rvApps.layoutManager is GridLayoutManager) {
                val lm = binding.rvApps.layoutManager as GridLayoutManager
                if (lm.spanCount != columns) {
                    lm.spanCount = columns
                }
            }
        }
        
        // 外观切换后重新取设置图标，避免仍用切换前的颜色
        val themeMode = settingsRepository.themeMode
        if (lastThemeMode != themeMode) {
            lastThemeMode = themeMode
            viewModel.loadInstalledApps()
        }

        // Fallback: If apps list is totally empty for some reason, reload it
        if (appAdapter.itemCount == 0) {
            viewModel.loadInstalledApps()
        }
    }

    private fun setupRecyclerView() {
        appAdapter = AppAdapter(
            gridColumns = settingsRepository.gridColumns,
            showLabels = settingsRepository.showAppLabels,
            onAppClickListener = { appInfo ->
                val success = viewModel.launchApp(appInfo)
                if (!success) {
                    Toast.makeText(this, "无法启动应用: ${appInfo.label}", Toast.LENGTH_SHORT).show()
                }
            },
            onAppMovedListener = { updatedList ->
                viewModel.saveAppOrder(updatedList)
            }
        )

        // Vertical grid layout for natural wrap
        val gridLayoutManager = GridLayoutManager(this, settingsRepository.gridColumns, GridLayoutManager.VERTICAL, false)
        binding.rvApps.layoutManager = gridLayoutManager
        binding.rvApps.adapter = appAdapter

        // System Status Flow Collection
        lifecycleScope.launch {
            SystemStatusManager.statusFlow.collectLatest { status ->
                binding.tvClockHour.updateText(status.hourString)
                binding.tvClockMinute.updateText(status.minuteString)
                binding.tvClockDate.text = status.dateString
            }
        }
        // Touch helper for long press drag-and-drop sorting and uninstall
        var isOverUninstallZone = false
        var draggedAppInfo: cn.xxstudy.launcher.data.model.AppInfo? = null

        val itemTouchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
            0
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val fromPos = viewHolder.adapterPosition
                val toPos = target.adapterPosition
                return appAdapter.onItemMove(fromPos, toPos)
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && settingsRepository.enableDragUninstall) {
                    binding.llUninstallZone.visibility = View.VISIBLE
                    viewHolder?.let {
                        val pos = it.adapterPosition
                        if (pos != RecyclerView.NO_POSITION) {
                            draggedAppInfo = appAdapter.getItem(pos)
                        }
                    }
                }
            }

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                binding.llUninstallZone.visibility = View.GONE
                
                if (isOverUninstallZone && draggedAppInfo != null) {
                    val app = draggedAppInfo!!
                    val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}"))
                    startActivity(intent)
                }
                
                isOverUninstallZone = false
                draggedAppInfo = null
                binding.llUninstallZone.scaleX = 1f
                binding.llUninstallZone.scaleY = 1f
                binding.tvUninstallText.text = "拖动到此处卸载"
            }

            override fun onChildDraw(
                c: Canvas, recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder,
                dX: Float, dY: Float, actionState: Int, isCurrentlyActive: Boolean
            ) {
                super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && settingsRepository.enableDragUninstall) {
                    val itemView = viewHolder.itemView
                    // Check if the center of the dragged view is inside the uninstall zone
                    val viewCenterY = itemView.top + dY + itemView.height / 2
                    
                    if (viewCenterY < binding.llUninstallZone.height) {
                        if (!isOverUninstallZone) {
                            isOverUninstallZone = true
                            binding.llUninstallZone.animate().scaleX(1.1f).scaleY(1.1f).setDuration(100).start()
                            binding.tvUninstallText.text = "松开即可卸载"
                            cn.xxstudy.launcher.utils.LEDManager.showWarning()
                        }
                    } else {
                        if (isOverUninstallZone) {
                            isOverUninstallZone = false
                            binding.llUninstallZone.animate().scaleX(1f).scaleY(1f).setDuration(100).start()
                            binding.tvUninstallText.text = "拖动到此处卸载"
                            cn.xxstudy.launcher.utils.LEDManager.setIdle()
                        }
                    }
                }
            }
        })
        itemTouchHelper.attachToRecyclerView(binding.rvApps)
    }

    private fun setupListeners() {
        // Since we removed the settings icon from SystemActionBar, we don't need a listener.
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.appListFlow.collectLatest { apps ->
                    appAdapter.submitList(apps)
                }
            }
        }
    }

    override fun onBackPressed() {
        // Intercept back key on Launcher root to prevent exiting desktop
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                android.view.KeyEvent.KEYCODE_DPAD_DOWN, android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                    val N = appAdapter.itemCount
                    if (N > 0) {
                        val focusedView = currentFocus
                        var currentPos = -1
                        if (focusedView != null && binding.rvApps.indexOfChild(focusedView) != -1) {
                            currentPos = binding.rvApps.getChildAdapterPosition(focusedView)
                        }
                        if (currentPos != RecyclerView.NO_POSITION && currentPos != -1) {
                            val nextPos = if (event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN) {
                                // Turn knob right (next)
                                (currentPos + 1) % N
                            } else {
                                // Turn knob left (prev)
                                (currentPos - 1 + N) % N
                            }
                            
                            val targetView = binding.rvApps.layoutManager?.findViewByPosition(nextPos)
                            if (targetView != null) {
                                targetView.requestFocus()
                                cn.xxstudy.launcher.utils.LEDManager.playKnobTick()
                            } else {
                                binding.rvApps.smoothScrollToPosition(nextPos)
                                binding.rvApps.postDelayed({
                                    binding.rvApps.layoutManager?.findViewByPosition(nextPos)?.requestFocus()
                                    cn.xxstudy.launcher.utils.LEDManager.playKnobTick()
                                }, 200)
                            }
                            return true
                        } else {
                            // Focus first item
                            val firstView = binding.rvApps.layoutManager?.findViewByPosition(0)
                            firstView?.requestFocus()
                            return true
                        }
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onPause() {
        super.onPause()
        // DO NOT turn off the LED here. 
        // We want the LED to persist its `playAppLaunch` color while the app is actively running.
        // It will be turned off in `onResume` when returning to the desktop.
    }

    override fun onDestroy() {
        super.onDestroy()
    }
}
