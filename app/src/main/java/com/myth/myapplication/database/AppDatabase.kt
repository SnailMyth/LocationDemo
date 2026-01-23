package com.myth.myapplication.database

// database/AppDatabase.kt


import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.myth.myapplication.model.LocationPoint


// 在 AppDatabase 中添加迁移脚本
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // 添加 uploadStatus 字段
        database.execSQL("ALTER TABLE location_points ADD COLUMN uploadStatus INTEGER DEFAULT 0 NOT NULL")
    }
}

@Database(
    entities = [LocationPoint::class],
    version = 2, // 必须是 2
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun locationPointDao(): LocationPointDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "location_database"
                )
                    .addMigrations(MIGRATION_1_2) // 确保添加迁移
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
