package cn.xxstudy.launcher.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import cn.xxstudy.launcher.data.db.entity.HiddenAppEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HiddenAppDao {

    @Query("SELECT * FROM hidden_apps ORDER BY hiddenAt DESC")
    fun getAllHiddenApps(): Flow<List<HiddenAppEntity>>

    @Query("SELECT packageName FROM hidden_apps")
    suspend fun getAllHiddenPackagesDirect(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: HiddenAppEntity)

    @Delete
    suspend fun delete(entity: HiddenAppEntity)

    @Query("DELETE FROM hidden_apps WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)
}
