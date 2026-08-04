package cn.xxstudy.launcher.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import cn.xxstudy.launcher.data.db.dao.AppOrderDao
import cn.xxstudy.launcher.data.db.dao.BlacklistDao
import cn.xxstudy.launcher.data.db.dao.HiddenAppDao
import cn.xxstudy.launcher.data.db.entity.AppOrderEntity
import cn.xxstudy.launcher.data.db.entity.BlacklistEntity
import cn.xxstudy.launcher.data.db.entity.HiddenAppEntity
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [BlacklistEntity::class, AppOrderEntity::class, HiddenAppEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun blacklistDao(): BlacklistDao
    abstract fun appOrderDao(): AppOrderDao
    abstract fun hiddenAppDao(): HiddenAppDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `hidden_apps` (`packageName` TEXT NOT NULL, `appName` TEXT NOT NULL, `hiddenAt` INTEGER NOT NULL, PRIMARY KEY(`packageName`))"
                )
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "launcher_database.db"
                ).addMigrations(MIGRATION_1_2)
                .build().also { INSTANCE = it }
            }
        }
    }
}
