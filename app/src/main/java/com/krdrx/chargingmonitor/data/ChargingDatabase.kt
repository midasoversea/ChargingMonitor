package com.krdrx.chargingmonitor.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [ChargingSessionEntity::class], version = 1, exportSchema = false)
abstract class ChargingDatabase : RoomDatabase() {
    abstract fun chargingSessionDao(): ChargingSessionDao

    companion object {
        @Volatile private var INSTANCE: ChargingDatabase? = null

        fun get(context: Context): ChargingDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChargingDatabase::class.java,
                    "charging_monitor.db"
                ).build().also { INSTANCE = it }
            }
    }
}
