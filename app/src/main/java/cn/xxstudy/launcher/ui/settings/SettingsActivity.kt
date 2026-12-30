package cn.xxstudy.launcher.ui.settings

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import cn.xxstudy.launcher.databinding.ActivitySettingsBinding
import cn.xxstudy.launcher.server.LanServerManager
import cn.xxstudy.launcher.service.FloatWindowService
import cn.xxstudy.launcher.ui.hiddenapps.HiddenAppsActivity
import cn.xxstudy.launcher.utils.LEDManager
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private val viewModel: SettingsViewModel by viewModels()
    private lateinit var adapter: BlacklistAdapter
    private var syncingLanSwitch = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupUI()
        setupListeners()
        observeViewModel()
    }

    private fun setupUI() {
        binding.switchFloatBall.isChecked = viewModel.isFloatBallEnabled
        binding.switchShowLabels.isChecked = viewModel.showAppLabels
        binding.switchDragUninstall.isChecked = viewModel.enableDragUninstall
        binding.tvColsCount.text = viewModel.gridColumns.toString()

        adapter = BlacklistAdapter { entity ->
            viewModel.removeBlacklist(entity.packageName)
            Toast.makeText(this, "已移除: ${entity.appName}", Toast.LENGTH_SHORT).show()
        }

        binding.rvBlacklist.layoutManager = LinearLayoutManager(this)
        binding.rvBlacklist.adapter = adapter
    }

    private fun setupListeners() {
        binding.llFloatBall.setOnClickListener {
            binding.switchFloatBall.toggle()
        }
        binding.switchFloatBall.setOnCheckedChangeListener { _, isChecked ->
            viewModel.isFloatBallEnabled = isChecked
            if (isChecked) {
                FloatWindowService.startService(this)
            } else {
                FloatWindowService.stopService(this)
            }
        }

        binding.llShowLabels.setOnClickListener {
            binding.switchShowLabels.toggle()
        }
        binding.switchShowLabels.setOnCheckedChangeListener { _, isChecked ->
            viewModel.showAppLabels = isChecked
        }

        binding.llDragUninstall.setOnClickListener {
            binding.switchDragUninstall.toggle()
        }
        binding.switchDragUninstall.setOnCheckedChangeListener { _, isChecked ->
            viewModel.enableDragUninstall = isChecked
        }

        binding.btnColsMinus.setOnClickListener {
            if (viewModel.gridColumns > 3) {
                viewModel.gridColumns -= 1
                binding.tvColsCount.text = viewModel.gridColumns.toString()
            }
        }

        binding.btnColsPlus.setOnClickListener {
            if (viewModel.gridColumns < 10) {
                viewModel.gridColumns += 1
                binding.tvColsCount.text = viewModel.gridColumns.toString()
            }
        }

        binding.systemActionBar.onBackClickListener = {
            finish()
        }

        binding.btnHiddenApps.setOnClickListener {
            startActivity(Intent(this, HiddenAppsActivity::class.java))
        }

        val ledIdleModes = arrayOf("关闭", "深海呼吸", "霓虹流转", "赛博脉冲", "极光漫步", "熔岩涌动")
        binding.tvLedIdleMode.text = ledIdleModes.getOrNull(viewModel.ledIdleMode) ?: "霓虹流转"
        
        binding.llLedIdleMode.setOnClickListener {
            val nextMode = (viewModel.ledIdleMode + 1) % ledIdleModes.size
            viewModel.ledIdleMode = nextMode
            binding.tvLedIdleMode.text = ledIdleModes[nextMode]
        }
        
        binding.switchLedInteractionMode.isChecked = viewModel.ledInteractionMode == 1
        binding.llLedInteractionMode.setOnClickListener {
            binding.switchLedInteractionMode.toggle()
        }
        binding.switchLedInteractionMode.setOnCheckedChangeListener { _, isChecked ->
            viewModel.ledInteractionMode = if (isChecked) 1 else 0
        }
        
        binding.switchLedAppSync.isChecked = viewModel.ledAppSync
        binding.llLedAppSync.setOnClickListener {
            binding.switchLedAppSync.toggle()
        }
        binding.switchLedAppSync.setOnCheckedChangeListener { _, isChecked ->
            viewModel.ledAppSync = isChecked
        }
        
        binding.llLanServer.setOnClickListener {
            binding.switchLanServer.toggle()
        }
        binding.switchLanServer.setOnCheckedChangeListener { _, isChecked ->
            if (syncingLanSwitch) return@setOnCheckedChangeListener
            applyLanServerDesiredState(isChecked, fromUser = true)
        }
        refreshLanServerUi()

        binding.btnAddBlacklist.setOnClickListener {
            val pkg = binding.etPackageName.text.toString().trim()
            if (pkg.isEmpty()) {
                Toast.makeText(this, "请输入正确的包名", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val appName = try {
                val info = packageManager.getApplicationInfo(pkg, 0)
                packageManager.getApplicationLabel(info).toString()
            } catch (e: Exception) {
                pkg
            }

            viewModel.addBlacklist(pkg, appName)
            binding.etPackageName.text?.clear()
            Toast.makeText(this, "已添加 $appName 至全屏避让黑名单", Toast.LENGTH_SHORT).show()
        }
    }
    
    override fun onResume() {
        super.onResume()
        refreshLanServerUi()
    }

    private fun applyLanServerDesiredState(desiredEnabled: Boolean, fromUser: Boolean) {
        val running = LanServerManager.syncWithPreference(this, desiredEnabled)
        viewModel.lanServerEnabled = running
        if (fromUser) {
            if (desiredEnabled && !running) {
                Toast.makeText(this, "局域网闪传启动失败", Toast.LENGTH_SHORT).show()
            } else if (running) {
                LEDManager.playAppLaunch("settings")
            }
        }
        renderLanServerUi(running)
    }

    private fun refreshLanServerUi() {
        applyLanServerDesiredState(viewModel.lanServerEnabled, fromUser = false)
    }

    private fun renderLanServerUi(running: Boolean) {
        syncingLanSwitch = true
        binding.switchLanServer.isChecked = running
        syncingLanSwitch = false
        updateLanServerIpDisplay(running)
    }

    private fun updateLanServerIpDisplay(enabled: Boolean) {
        if (enabled) {
            binding.tvLanServerIp.text = LanServerManager.buildAccessHint(this)
            binding.tvLanServerIp.setTextColor(android.graphics.Color.parseColor("#00e5ff"))
        } else {
            binding.tvLanServerIp.text = "允许在同一局域网下的电脑直接上传文件"
            binding.tvLanServerIp.setTextColor(android.graphics.Color.parseColor("#94A3B8"))
        }
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.blacklistFlow.collectLatest { list ->
                    adapter.submitList(list)
                }
            }
        }
    }
}
