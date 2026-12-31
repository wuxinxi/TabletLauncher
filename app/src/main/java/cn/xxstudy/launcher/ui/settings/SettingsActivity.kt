package cn.xxstudy.launcher.ui.settings

import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import cn.xxstudy.launcher.R
import cn.xxstudy.launcher.data.repository.AppRepository
import cn.xxstudy.launcher.databinding.ActivitySettingsBinding
import cn.xxstudy.launcher.server.LanServerManager
import cn.xxstudy.launcher.service.FloatWindowService
import cn.xxstudy.launcher.service.KnobAccessibilityService
import cn.xxstudy.launcher.ui.hiddenapps.HiddenAppsActivity
import cn.xxstudy.launcher.utils.LEDManager
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private val viewModel: SettingsViewModel by viewModels()
    private val appRepository by lazy { AppRepository(this) }
    private lateinit var adapter: BlacklistAdapter
    private lateinit var pickerAdapter: BlacklistPickerAdapter
    private var syncingLanSwitch = false
    private var currentBlacklistPackages = emptySet<String>()

    private val ledIdleModes = arrayOf("关闭", "深海呼吸", "霓虹流转", "赛博脉冲", "极光漫步", "熔岩涌动")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupUI()
        setupNav()
        setupListeners()
        observeViewModel()
    }

    private fun setupUI() {
        binding.switchFloatBall.isChecked = viewModel.isFloatBallEnabled
        binding.switchShowLabels.isChecked = viewModel.showAppLabels
        binding.switchDragUninstall.isChecked = viewModel.enableDragUninstall
        renderColumnCount()

        adapter = BlacklistAdapter { entity ->
            viewModel.removeBlacklist(entity.packageName)
            Toast.makeText(this, "已移除 ${entity.appName}", Toast.LENGTH_SHORT).show()
        }
        binding.rvBlacklist.layoutManager = LinearLayoutManager(this)
        binding.rvBlacklist.adapter = adapter

        pickerAdapter = BlacklistPickerAdapter()
        binding.rvBlacklistPicker.layoutManager = LinearLayoutManager(this)
        binding.rvBlacklistPicker.adapter = pickerAdapter

        binding.switchLedInteractionMode.isChecked = viewModel.ledInteractionMode == 1
        binding.switchLedAppSync.isChecked = viewModel.ledAppSync
        setupLedChips()
        refreshLanServerUi()
        refreshKnobState()
    }

    private fun setupNav() {
        val items = listOf(
            binding.navHome to binding.panelHome,
            binding.navBall to binding.panelBall,
            binding.navLed to binding.panelLed,
            binding.navLan to binding.panelLan,
            binding.navBlock to binding.panelBlock
        )
        items.forEach { (nav, panel) ->
            nav.setOnClickListener { showPanel(items, nav, panel) }
        }
        showPanel(items, binding.navHome, binding.panelHome)
    }

    private fun showPanel(
        items: List<Pair<View, View>>,
        selectedNav: View,
        selectedPanel: View
    ) {
        closePicker()
        val selectedColor = ContextCompat.getColor(this, R.color.settings_accent)
        val normalColor = ContextCompat.getColor(this, R.color.settings_text)
        items.forEach { (nav, panel) ->
            val selected = nav === selectedNav
            nav.isSelected = selected
            panel.visibility = if (panel === selectedPanel) View.VISIBLE else View.GONE
            tintNav(nav, if (selected) selectedColor else normalColor)
        }
    }

    private fun tintNav(nav: View, color: Int) {
        if (nav !is android.view.ViewGroup) return
        for (index in 0 until nav.childCount) {
            val child = nav.getChildAt(index)
            if (child is android.widget.ImageView) {
                child.imageTintList = ColorStateList.valueOf(color)
            }
        }
    }

    private fun setupListeners() {
        binding.systemActionBar.onBackClickListener = { finish() }

        binding.btnHiddenApps.setOnClickListener {
            startActivity(Intent(this, HiddenAppsActivity::class.java))
        }

        bindSwitchRow(binding.llShowLabels, binding.switchShowLabels) { checked ->
            viewModel.showAppLabels = checked
        }
        bindSwitchRow(binding.llDragUninstall, binding.switchDragUninstall) { checked ->
            viewModel.enableDragUninstall = checked
        }
        bindSwitchRow(binding.llFloatBall, binding.switchFloatBall) { checked ->
            viewModel.isFloatBallEnabled = checked
            if (checked) FloatWindowService.startService(this) else FloatWindowService.stopService(this)
        }
        bindSwitchRow(binding.llLedInteractionMode, binding.switchLedInteractionMode) { checked ->
            viewModel.ledInteractionMode = if (checked) 1 else 0
            LEDManager.interactionMode = viewModel.ledInteractionMode
        }
        bindSwitchRow(binding.llLedAppSync, binding.switchLedAppSync) { checked ->
            viewModel.ledAppSync = checked
            LEDManager.appSync = checked
        }

        binding.btnColsMinus.setOnClickListener { changeColumns(-1) }
        binding.btnColsPlus.setOnClickListener { changeColumns(1) }

        binding.btnKnobSettings.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        binding.llLanServer.setOnClickListener { binding.switchLanServer.toggle() }
        binding.switchLanServer.setOnCheckedChangeListener { _, isChecked ->
            if (syncingLanSwitch) return@setOnCheckedChangeListener
            applyLanServerDesiredState(isChecked, fromUser = true)
        }

        binding.btnAddBlacklist.setOnClickListener { openPicker() }
        binding.btnCancelPick.setOnClickListener { closePicker() }
        binding.btnConfirmPick.setOnClickListener { confirmPicker() }
    }

    private fun bindSwitchRow(
        row: View,
        switch: androidx.appcompat.widget.SwitchCompat,
        onChanged: (Boolean) -> Unit
    ) {
        row.setOnClickListener { switch.toggle() }
        switch.setOnCheckedChangeListener { _, isChecked -> onChanged(isChecked) }
    }

    private fun changeColumns(delta: Int) {
        val next = (viewModel.gridColumns + delta).coerceIn(3, 10)
        viewModel.gridColumns = next
        renderColumnCount()
    }

    private fun renderColumnCount() {
        binding.tvColsCount.text = viewModel.gridColumns.toString()
        binding.btnColsMinus.alpha = if (viewModel.gridColumns > 3) 1f else 0.4f
        binding.btnColsPlus.alpha = if (viewModel.gridColumns < 10) 1f else 0.4f
    }

    private fun setupLedChips() {
        binding.ledChipGroup.removeAllViews()
        ledIdleModes.forEachIndexed { index, name ->
            val chip = TextView(this).apply {
                text = name
                setTextAppearance(0)
                setBackgroundResource(R.drawable.bg_settings_chip)
                setTextColor(ContextCompat.getColorStateList(this@SettingsActivity, R.color.settings_chip_text))
                textSize = 16f
                gravity = android.view.Gravity.CENTER
                minHeight = (40 * resources.displayMetrics.density).toInt()
                setPadding(
                    (12 * resources.displayMetrics.density).toInt(),
                    0,
                    (12 * resources.displayMetrics.density).toInt(),
                    0
                )
                isClickable = true
                isFocusable = true
                isSelected = index == viewModel.ledIdleMode
                setOnClickListener { selectLedMode(index) }
            }
            val spacing = (8 * resources.displayMetrics.density).toInt()
            chip.layoutParams = ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = spacing
                bottomMargin = spacing
            }
            binding.ledChipGroup.addView(chip)
        }
    }

    private fun selectLedMode(mode: Int) {
        viewModel.ledIdleMode = mode
        LEDManager.idleMode = mode
        LEDManager.setIdle()
        for (index in 0 until binding.ledChipGroup.childCount) {
            binding.ledChipGroup.getChildAt(index).isSelected = index == mode
        }
    }

    private fun refreshKnobState() {
        val enabled = isKnobServiceEnabled()
        binding.tvKnobState.text = if (enabled) "无障碍服务已开启" else "无障碍服务未开启"
        binding.btnKnobSettings.text = if (enabled) "去设置" else "去开启"
    }

    private fun isKnobServiceEnabled(): Boolean {
        val expected = ComponentName(this, KnobAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    override fun onResume() {
        super.onResume()
        refreshLanServerUi()
        refreshKnobState()
        LEDManager.idleMode = viewModel.ledIdleMode
        LEDManager.interactionMode = viewModel.ledInteractionMode
        LEDManager.appSync = viewModel.ledAppSync
        cn.xxstudy.launcher.utils.VendorLedGuard.init(applicationContext)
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
        if (running) {
            binding.tvLanServerIp.text = LanServerManager.buildAccessHint(this)
            binding.tvLanServerIp.setTextColor(ContextCompat.getColor(this, R.color.settings_accent))
        } else {
            binding.tvLanServerIp.text = "同一局域网的电脑可用浏览器访问"
            binding.tvLanServerIp.setTextColor(ContextCompat.getColor(this, R.color.settings_muted))
        }
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.blacklistFlow.collectLatest { list ->
                    currentBlacklistPackages = list.map { it.packageName }.toSet()
                    adapter.submitList(list)
                    val empty = list.isEmpty()
                    binding.tvBlacklistEmpty.visibility =
                        if (empty && binding.pickerPanel.visibility != View.VISIBLE) View.VISIBLE else View.GONE
                    binding.rvBlacklist.visibility =
                        if (!empty && binding.pickerPanel.visibility != View.VISIBLE) View.VISIBLE else View.GONE
                }
            }
        }
    }

    private fun openPicker() {
        lifecycleScope.launch {
            val apps = appRepository.getAllAppsForManager()
                .filter { it.packageName !in currentBlacklistPackages }
            pickerAdapter.submitList(apps)
            binding.rvBlacklist.visibility = View.GONE
            binding.tvBlacklistEmpty.visibility = View.GONE
            binding.btnAddBlacklist.visibility = View.GONE
            binding.tvBlockLead.visibility = View.GONE
            binding.pickerPanel.visibility = View.VISIBLE
        }
    }

    private fun closePicker() {
        if (binding.pickerPanel.visibility != View.VISIBLE) return
        binding.pickerPanel.visibility = View.GONE
        binding.btnAddBlacklist.visibility = View.VISIBLE
        binding.tvBlockLead.visibility = View.VISIBLE
        val empty = adapter.itemCount == 0
        binding.tvBlacklistEmpty.visibility = if (empty) View.VISIBLE else View.GONE
        binding.rvBlacklist.visibility = if (empty) View.GONE else View.VISIBLE
    }

    private fun confirmPicker() {
        val picked = pickerAdapter.selectedApps()
        if (picked.isEmpty()) {
            Toast.makeText(this, "请先选择应用", Toast.LENGTH_SHORT).show()
            return
        }
        picked.forEach { viewModel.addBlacklist(it.packageName, it.label) }
        closePicker()
        Toast.makeText(this, "已添加 ${picked.size} 个应用", Toast.LENGTH_SHORT).show()
    }
}
