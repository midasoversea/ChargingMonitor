package com.krdrx.chargingmonitor.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChargingSessionDao {
    @Insert
    suspend fun insert(session: ChargingSessionEntity): Long

    @Query("UPDATE charging_sessions SET endedAt = :endedAt, endPercent = :endPercent, endTemperatureC = :temperatureC, endVoltageMv = :voltageMv, durationSeconds = :durationSeconds, status = :status WHERE id = :id")
    suspend fun finish(
        id: Long,
        endedAt: Long,
        endPercent: Int,
        temperatureC: Float?,
        voltageMv: Int?,
        durationSeconds: Long,
        status: String
    )

    @Query("SELECT * FROM charging_sessions WHERE status = 'CHARGING' ORDER BY startedAt DESC LIMIT 1")
    suspend fun getActiveSession(): ChargingSessionEntity?

    @Query("SELECT * FROM charging_sessions ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<ChargingSessionEntity>>

    @Query("SELECT * FROM charging_sessions WHERE status != 'CHARGING' ORDER BY startedAt DESC LIMIT 30")
    fun observeRecentCompleted(): Flow<List<ChargingSessionEntity>>

    @Query("DELETE FROM charging_sessions WHERE startedAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query("UPDATE charging_sessions SET status = 'INTERRUPTED', endedAt = :now WHERE status = 'CHARGING'")
    suspend fun markActiveInterrupted(now: Long)
}
