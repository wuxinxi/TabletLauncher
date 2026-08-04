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
import cn.xxstudy.launcher.service.FloatWindowService
import cn.xxstudy.launcher.ui.hiddenapps.HiddenAppsActivity
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private val viewModel: SettingsViewModel by viewModels()
    private lateinit var adapter: BlacklistAdapter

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
        
        binding.switchLanServer.isChecked = viewModel.lanServerEnabled
        updateLanServerIpDisplay(viewModel.lanServerEnabled)
        binding.llLanServer.setOnClickListener {
            binding.switchLanServer.toggle()
        }
        binding.switchLanServer.setOnCheckedChangeListener { _, isChecked ->
            viewModel.lanServerEnabled = isChecked
            updateLanServerIpDisplay(isChecked)
            if (isChecked) {
                cn.xxstudy.launcher.server.LanServerManager.startServer(this)
                // Flash Blue to indicate server started
                cn.xxstudy.launcher.utils.LEDManager.playAppLaunch("settings")
            } else {
                cn.xxstudy.launcher.server.LanServerManager.stopServer()
            }
        }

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
    
    private fun updateLanServerIpDisplay(enabled: Boolean) {
        if (enabled) {
            val ip = cn.xxstudy.launcher.server.LanServerManager.getLocalIpAddress(this)
            binding.tvLanServerIp.text = "浏览器请访问: http://$ip:8080"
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
    
    override fun onDestroy() {
        super.onDestroy()
        // Ensure LAN server shuts down when leaving settings
        if (cn.xxstudy.launcher.server.LanServerManager.isServerRunning()) {
            cn.xxstudy.launcher.server.LanServerManager.stopServer()
            viewModel.lanServerEnabled = false
        }
    }
}
