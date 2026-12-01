package com.krdrx.chargingmonitor.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "charging_sessions")
data class ChargingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long? = null,
    val startElapsedRealtime: Long,
    val startPercent: Int,
    val endPercent: Int? = null,
    val startTemperatureC: Float? = null,
    val endTemperatureC: Float? = null,
    val startVoltageMv: Int? = null,
    val endVoltageMv: Int? = null,
    val durationSeconds: Long? = null,
    val status: String = STATUS_CHARGING
) {
    companion object {
        const val STATUS_CHARGING = "CHARGING"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_INTERRUPTED = "INTERRUPTED"
    }
}
