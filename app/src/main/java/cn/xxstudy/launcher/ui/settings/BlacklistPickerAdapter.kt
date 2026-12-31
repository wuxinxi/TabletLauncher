package cn.xxstudy.launcher.ui.settings

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import cn.xxstudy.launcher.data.model.AppInfo
import cn.xxstudy.launcher.databinding.ItemBlacklistPickBinding

class BlacklistPickerAdapter : RecyclerView.Adapter<BlacklistPickerAdapter.ViewHolder>() {

    private val apps = mutableListOf<AppInfo>()
    private val selected = linkedSetOf<String>()

    fun submitList(newApps: List<AppInfo>) {
        apps.clear()
        apps.addAll(newApps)
        selected.clear()
        notifyDataSetChanged()
    }

    fun selectedApps(): List<AppInfo> = apps.filter { it.packageName in selected }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemBlacklistPickBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(apps[position])
    }

    override fun getItemCount(): Int = apps.size

    inner class ViewHolder(private val binding: ItemBlacklistPickBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(app: AppInfo) {
            binding.ivPickIcon.setImageDrawable(app.icon)
            binding.tvPickName.text = app.label
            binding.tvPickPackage.text = app.packageName
            binding.cbPick.isChecked = app.packageName in selected
            binding.root.setOnClickListener {
                if (!selected.add(app.packageName)) {
                    selected.remove(app.packageName)
                }
                binding.cbPick.isChecked = app.packageName in selected
            }
        }
    }
}
