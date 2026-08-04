package cn.xxstudy.launcher.ui.launcher

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import cn.xxstudy.launcher.data.model.AppInfo
import cn.xxstudy.launcher.databinding.ItemAppBinding
import java.util.Collections

class AppAdapter(
    private var gridColumns: Int = 5,
    private var showLabels: Boolean = true,
    private val onAppClickListener: (AppInfo) -> Unit,
    private val onAppMovedListener: (List<AppInfo>) -> Unit
) : RecyclerView.Adapter<AppAdapter.AppViewHolder>() {

    private val appList = mutableListOf<AppInfo>()

    fun updateConfig(columns: Int, labels: Boolean) {
        var changed = false
        if (this.gridColumns != columns) {
            this.gridColumns = columns
            changed = true
        }
        if (this.showLabels != labels) {
            this.showLabels = labels
            changed = true
        }
        if (changed) {
            notifyDataSetChanged()
        }
    }

    fun submitList(newList: List<AppInfo>) {
        appList.clear()
        appList.addAll(newList)
        notifyDataSetChanged()
    }

    fun getItem(position: Int): AppInfo? {
        if (position in 0 until appList.size) {
            return appList[position]
        }
        return null
    }

    fun onItemMove(fromPosition: Int, toPosition: Int): Boolean {
        if (fromPosition < toPosition) {
            for (i in fromPosition until toPosition) {
                Collections.swap(appList, i, i + 1)
            }
        } else {
            for (i in fromPosition downTo toPosition + 1) {
                Collections.swap(appList, i, i - 1)
            }
        }
        
        for (i in 0 until appList.size) {
            appList[i].orderIndex = i
        }
        notifyItemMoved(fromPosition, toPosition)
        onAppMovedListener(appList)
        return true
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val binding = ItemAppBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return AppViewHolder(binding)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        holder.bind(appList[position], showLabels)
    }

    override fun getItemCount(): Int = appList.size

    inner class AppViewHolder(private val binding: ItemAppBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(appInfo: AppInfo, showLabels: Boolean) {

            binding.root.visibility = View.VISIBLE
            binding.root.isFocusable = true
            binding.root.isClickable = true

            binding.tvAppName.text = appInfo.label
            binding.tvAppName.visibility = if (showLabels) View.VISIBLE else View.GONE
            binding.ivAppIcon.setImageDrawable(appInfo.icon)

            binding.root.setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) {
                    binding.tvAppName.setTypeface(null, android.graphics.Typeface.BOLD)
                    binding.tvAppName.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f)
                    binding.ivAppIcon.animate()
                        .scaleX(1.2f)
                        .scaleY(1.2f)
                        .setDuration(250)
                        .setInterpolator(android.view.animation.OvershootInterpolator())
                        .start()
                    
                    cn.xxstudy.launcher.utils.LEDManager.playAppHover(appInfo.packageName)
                } else {
                    binding.tvAppName.setTypeface(null, android.graphics.Typeface.NORMAL)
                    binding.tvAppName.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f)
                    binding.ivAppIcon.animate()
                        .scaleX(1.0f)
                        .scaleY(1.0f)
                        .setDuration(250)
                        .setInterpolator(android.view.animation.DecelerateInterpolator())
                        .start()
                }
            }
            
            // Initialize state
            if (binding.root.hasFocus()) {
                binding.tvAppName.setTypeface(null, android.graphics.Typeface.BOLD)
                binding.tvAppName.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f)
                binding.ivAppIcon.scaleX = 1.2f
                binding.ivAppIcon.scaleY = 1.2f
            } else {
                binding.tvAppName.setTypeface(null, android.graphics.Typeface.NORMAL)
                binding.tvAppName.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f)
                binding.ivAppIcon.scaleX = 1.0f
                binding.ivAppIcon.scaleY = 1.0f
            }

            binding.root.setOnClickListener {
                cn.xxstudy.launcher.utils.LEDManager.playAppLaunch(appInfo.packageName)
                onAppClickListener(appInfo)
            }
        }
    }
}
