package cn.xxstudy.launcher.ui.hiddenapps

import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import cn.xxstudy.launcher.databinding.ActivityHiddenAppsBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class HiddenAppsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHiddenAppsBinding
    private val viewModel: HiddenAppsViewModel by viewModels()
    private lateinit var adapter: HiddenAppsAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHiddenAppsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupUI()
        observeViewModel()
    }

    private fun setupUI() {
        binding.systemActionBar.onBackClickListener = {
            finish()
        }

        adapter = HiddenAppsAdapter { item, isHidden ->
            viewModel.setAppHidden(item.appInfo, isHidden)
        }

        binding.rvHiddenApps.layoutManager = LinearLayoutManager(this)
        binding.rvHiddenApps.adapter = adapter
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.hiddenAppsListFlow.collectLatest { list ->
                    adapter.submitList(list)
                }
            }
        }
    }
}
