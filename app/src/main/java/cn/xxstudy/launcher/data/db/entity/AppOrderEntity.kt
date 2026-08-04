package cn.xxstudy.launcher.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_order")
data class AppOrderEntity(
    @PrimaryKey
    val packageName: String,
    val displayOrder: Int
)
