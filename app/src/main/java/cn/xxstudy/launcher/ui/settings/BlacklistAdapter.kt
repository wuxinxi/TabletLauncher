package cn.xxstudy.launcher.ui.settings

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import cn.xxstudy.launcher.data.db.entity.BlacklistEntity
import cn.xxstudy.launcher.databinding.ItemBlacklistBinding

class BlacklistAdapter(
    private val onDeleteClickListener: (BlacklistEntity) -> Unit
) : RecyclerView.Adapter<BlacklistAdapter.BlacklistViewHolder>() {

    private val items = mutableListOf<BlacklistEntity>()

    fun submitList(newList: List<BlacklistEntity>) {
        items.clear()
        items.addAll(newList)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BlacklistViewHolder {
        val binding = ItemBlacklistBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return BlacklistViewHolder(binding)
    }

    override fun onBindViewHolder(holder: BlacklistViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class BlacklistViewHolder(private val binding: ItemBlacklistBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(entity: BlacklistEntity) {
            binding.tvBlacklistName.text = entity.appName
            binding.tvBlacklistPkg.text = entity.packageName
            binding.ivBlacklistIcon.setImageDrawable(loadIcon(entity.packageName))
            binding.btnDeleteBlacklist.setOnClickListener {
                onDeleteClickListener(entity)
            }
        }

        private fun loadIcon(packageName: String) = try {
            binding.root.context.packageManager.getApplicationIcon(packageName)
        } catch (e: Exception) {
            binding.root.context.getDrawable(android.R.drawable.sym_def_app_icon)
        }
    }
}
