package cn.xxstudy.launcher.ui.hiddenapps

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import cn.xxstudy.launcher.databinding.ItemHiddenAppBinding

class HiddenAppsAdapter(
    private val onHiddenChanged: (HiddenAppItem, Boolean) -> Unit
) : ListAdapter<HiddenAppItem, HiddenAppsAdapter.ViewHolder>(HiddenAppDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemHiddenAppBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemHiddenAppBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: HiddenAppItem) {
            binding.ivIcon.setImageDrawable(item.appInfo.icon)
            binding.tvAppName.text = item.appInfo.label
            binding.tvPackageName.text = item.appInfo.packageName
            
            // Remove listener before setting checked to avoid spurious calls
            binding.switchHidden.setOnCheckedChangeListener(null)
            binding.switchHidden.isChecked = item.isHidden
            binding.switchHidden.setOnCheckedChangeListener { _, isChecked ->
                onHiddenChanged(item, isChecked)
            }
            
            // Allow clicking anywhere on the row to toggle the switch
            binding.root.setOnClickListener {
                binding.switchHidden.toggle()
            }
        }
    }
}

class HiddenAppDiffCallback : DiffUtil.ItemCallback<HiddenAppItem>() {
    override fun areItemsTheSame(oldItem: HiddenAppItem, newItem: HiddenAppItem): Boolean {
        return oldItem.appInfo.packageName == newItem.appInfo.packageName
    }

    override fun areContentsTheSame(oldItem: HiddenAppItem, newItem: HiddenAppItem): Boolean {
        return oldItem.isHidden == newItem.isHidden
    }
}
