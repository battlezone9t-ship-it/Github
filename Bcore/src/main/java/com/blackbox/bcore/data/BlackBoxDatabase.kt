package com.blackbox.bcore.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities =
    [
      VirtualProfileEntity::class,
      VirtualAppEntity::class,
      VirtualSessionEntity::class,
      EngineLogEntity::class,
    ],
  version = 1,
  exportSchema = false,
)
abstract class BlackBoxDatabase : RoomDatabase() {
  abstract fun profileDao(): VirtualProfileDao

  abstract fun appDao(): VirtualAppDao

  abstract fun sessionDao(): VirtualSessionDao

  abstract fun logDao(): EngineLogDao

  companion object {
    @Volatile private var instance: BlackBoxDatabase? = null

    fun getInstance(context: Context): BlackBoxDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                BlackBoxDatabase::class.java,
                "blackbox_next.db",
              )
              .build()
              .also { instance = it }
        }
    }

    fun createInMemory(context: Context): BlackBoxDatabase {
      return Room.inMemoryDatabaseBuilder(
          context.applicationContext,
          BlackBoxDatabase::class.java,
        )
        .allowMainThreadQueries()
        .build()
    }
  }
}
