package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SavedSiteEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class StreamShieldDatabase : RoomDatabase() {

    abstract fun savedSiteDao(): SavedSiteDao

    companion object {
        @Volatile
        private var INSTANCE: StreamShieldDatabase? = null

        fun getInstance(context: Context): StreamShieldDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StreamShieldDatabase::class.java,
                    "streamshield_local.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
