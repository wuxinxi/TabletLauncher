package cn.xxstudy.launcher.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import cn.xxstudy.launcher.data.db.entity.AppOrderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AppOrderDao {
    @Query("SELECT * FROM app_order ORDER BY displayOrder ASC")
    fun getAllOrders(): Flow<List<AppOrderEntity>>

    @Query("SELECT * FROM app_order ORDER BY displayOrder ASC")
    suspend fun getAllOrdersDirect(): List<AppOrderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveOrders(orders: List<AppOrderEntity>)

    @Query("DELETE FROM app_order WHERE packageName = :packageName")
    suspend fun deleteOrder(packageName: String)
}
