package com.krdrx.chargingmonitor.monitoring

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.krdrx.chargingmonitor.data.ChargingDatabase
import com.krdrx.chargingmonitor.data.ChargingSessionEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.max

class ChargingMonitorService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val eventMutex = Mutex()
    private val dao by lazy { ChargingDatabase.get(this).chargingSessionDao() }
    private var receiverRegistered = false

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_POWER_CONNECTED -> serviceScope.launch { onPowerConnected() }
                Intent.ACTION_POWER_DISCONNECTED -> serviceScope.launch { onPowerDisconnected() }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            if (Build.VERSION.SDK_INT >= 34) android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(powerReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(powerReceiver, filter)
        }
        receiverRegistered = true

        serviceScope.launch {
            eventMutex.withLock {
                dao.deleteOlderThan(System.currentTimeMillis() - RETENTION_MILLIS)
                val active = dao.getActiveSession()
                val battery = batterySnapshot()
                if (active != null && battery.isCharging) {
                    // The monotonic clock remains valid across service recreation within the same boot.
                    refreshNotification()
                } else if (active != null) {
                    dao.finish(
                        active.id, System.currentTimeMillis(), battery.percent,
                        battery.temperatureC, battery.voltageMv,
                        max(0L, (SystemClock.elapsedRealtime() - active.startElapsedRealtime) / 1000L),
                        ChargingSessionEntity.STATUS_INTERRUPTED
                    )
                } else if (battery.isCharging) {
                    insertSession(battery)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    private suspend fun onPowerConnected() = eventMutex.withLock {
        if (dao.getActiveSession() == null) insertSession(batterySnapshot())
        refreshNotification()
    }

    private suspend fun onPowerDisconnected() = eventMutex.withLock {
        val active = dao.getActiveSession() ?: return@withLock
        val battery = batterySnapshot()
        val elapsed = max(0L, (SystemClock.elapsedRealtime() - active.startElapsedRealtime) / 1000L)
        dao.finish(
            active.id, System.currentTimeMillis(), battery.percent,
            battery.temperatureC, battery.voltageMv, elapsed,
            ChargingSessionEntity.STATUS_COMPLETED
        )
        refreshNotification()
    }

    private suspend fun insertSession(battery: BatterySnapshot) {
        dao.insert(
            ChargingSessionEntity(
                startedAt = System.currentTimeMillis(),
                startElapsedRealtime = SystemClock.elapsedRealtime(),
                startPercent = battery.percent,
                startTemperatureC = battery.temperatureC,
                startVoltageMv = battery.voltageMv
            )
        )
    }

    private fun batterySnapshot(): BatterySnapshot {
        val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) else 0
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val temperature = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        val voltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        return BatterySnapshot(
            percent = percent,
            isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL,
            temperatureC = if (temperature >= 0) temperature / 10f else null,
            voltageMv = voltage.takeIf { it > 0 }
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Charging monitor", NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Ongoing local battery charging monitoring" }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle("Charging Monitor aktif")
            .setContentText("Memantau sesi pengisian daya secara lokal")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

    private fun refreshNotification() {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
    }

    override fun onDestroy() {
        if (receiverRegistered) unregisterReceiver(powerReceiver)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private data class BatterySnapshot(
        val percent: Int,
        val isCharging: Boolean,
        val temperatureC: Float?,
        val voltageMv: Int?
    )

    companion object {
        const val CHANNEL_ID = "charging_monitor_status"
        const val NOTIFICATION_ID = 1001
        private const val RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000
    }
}
