package cn.xxstudy.launcher.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import cn.xxstudy.launcher.data.db.entity.BlacklistEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BlacklistDao {
    @Query("SELECT * FROM video_blacklist ORDER BY addedTime DESC")
    fun getAllBlacklist(): Flow<List<BlacklistEntity>>

    @Query("SELECT * FROM video_blacklist ORDER BY addedTime DESC")
    suspend fun getAllBlacklistDirect(): List<BlacklistEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM video_blacklist WHERE packageName = :packageName LIMIT 1)")
    suspend fun isBlacklisted(packageName: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: BlacklistEntity)

    @Delete
    suspend fun delete(entity: BlacklistEntity)

    @Query("DELETE FROM video_blacklist WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)
}
