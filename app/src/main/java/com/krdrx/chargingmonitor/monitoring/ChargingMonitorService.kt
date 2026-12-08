package com.krdrx.chargingmonitor.monitoring

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.krdrx.chargingmonitor.MainActivity
import com.krdrx.chargingmonitor.data.ChargingDatabase
import com.krdrx.chargingmonitor.data.ChargingSessionEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

class ChargingMonitorService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val eventMutex = Mutex()
    private val dao by lazy { ChargingDatabase.get(this).chargingSessionDao() }
    private var receiverRegistered = false

    private var notified80InSession = false
    private var notified100InSession = false
    private var alarmTriggeredInSession = false
    private var activeAlarmRingtone: Ringtone? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_POWER_CONNECTED -> serviceScope.launch { onPowerConnected() }
                Intent.ACTION_POWER_DISCONNECTED -> serviceScope.launch { onPowerDisconnected() }
                Intent.ACTION_BATTERY_CHANGED -> evaluateBatteryThresholds(intent)
                ACTION_STOP_ALARM -> stopAlarmSound()
                ACTION_REFRESH_ALARM_CONFIG -> {
                    alarmTriggeredInSession = false
                    refreshNotification()
                    val stickyIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                    if (stickyIntent != null) {
                        evaluateBatteryThresholds(stickyIntent)
                    }
                }
            }
        }
    }

    override fun onCreate() {
        runCatching { com.krdrx.chargingmonitor.data.BatteryAnalyticsRepository(applicationContext).captureAndPersistSample() }
        super.onCreate()
        createNotificationChannels()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            if (Build.VERSION.SDK_INT >= 34) android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(ACTION_STOP_ALARM)
            addAction(ACTION_REFRESH_ALARM_CONFIG)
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
                    initThresholdFlags(battery.percent)
                    refreshNotification()
                } else if (active != null) {
                    dao.finish(
                        active.id, System.currentTimeMillis(), battery.percent,
                        battery.temperatureC, battery.voltageMv,
                        max(0L, (SystemClock.elapsedRealtime() - active.startElapsedRealtime) / 1000L),
                        ChargingSessionEntity.STATUS_INTERRUPTED
                    )
                    refreshNotification()
                } else if (battery.isCharging) {
                    initThresholdFlags(battery.percent)
                    insertSession(battery)
                    refreshNotification()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_ALARM -> stopAlarmSound()
            ACTION_REFRESH_ALARM_CONFIG -> {
                alarmTriggeredInSession = false
                refreshNotification()
                val stickyIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                if (stickyIntent != null) {
                    evaluateBatteryThresholds(stickyIntent)
                }
            }
        }
        return START_STICKY
    }

    private fun initThresholdFlags(startPercent: Int) {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val targetPercent = prefs.getInt(KEY_ALARM_PERCENT, 85)
        notified80InSession = startPercent > 80
        notified100InSession = startPercent > 100
        alarmTriggeredInSession = startPercent > targetPercent
    }

    private suspend fun onPowerConnected() = eventMutex.withLock {
        val battery = batterySnapshot()
        if (dao.getActiveSession() == null) {
            initThresholdFlags(battery.percent)
            insertSession(battery)
        }
        refreshNotification()
        val stickyIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (stickyIntent != null) {
            evaluateBatteryThresholds(stickyIntent)
        }
    }

    private suspend fun onPowerDisconnected() = eventMutex.withLock {
        stopAlarmSound()
        notified80InSession = false
        notified100InSession = false
        alarmTriggeredInSession = false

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

    private fun evaluateBatteryThresholds(intent: Intent) {
        // Perbarui tampilan notifikasi sekilas setiap ada perubahan status/level/suhu baterai
        refreshNotification()

        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        if (!isCharging) return

        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val percent = if (level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) else return

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val alarmEnabled = prefs.getBoolean(KEY_ALARM_ENABLED, false)
        val alarmTarget = prefs.getInt(KEY_ALARM_PERCENT, 85)

        // 1. Cek Alarm Target Kustom
        if (alarmEnabled && !alarmTriggeredInSession && percent >= alarmTarget) {
            alarmTriggeredInSession = true
            triggerBatteryAlarm(percent, alarmTarget)
        }

        // 2. Cek Notifikasi 80%
        if (!notified80InSession && percent >= 80) {
            notified80InSession = true
            sendThresholdNotification(
                id = NOTIFICATION_ID_80,
                title = "Baterai Mencapai 80%",
                message = "Level baterai saat ini $percent%. Anda dapat mencabut charger untuk menjaga kesehatan baterai."
            )
        }

        // 3. Cek Notifikasi 100%
        if (!notified100InSession && (percent >= 100 || status == BatteryManager.BATTERY_STATUS_FULL)) {
            notified100InSession = true
            sendThresholdNotification(
                id = NOTIFICATION_ID_100,
                title = "Baterai Terisi Penuh (100%)",
                message = "Pengisian daya telah mencapai 100%."
            )
        }
    }

    private fun triggerBatteryAlarm(currentPercent: Int, targetPercent: Int) {
        try {
            stopAlarmSound()
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val alarmAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(alarmAttributes)
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                audioFocusRequest = focusReq
                audioManager.requestAudioFocus(focusReq)
            }

            val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedUriString = prefs.getString(KEY_ALARM_URI, null)
            val alarmUri = if (!savedUriString.isNullOrEmpty()) {
                Uri.parse(savedUriString)
            } else {
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            }

            val ringtone = RingtoneManager.getRingtone(applicationContext, alarmUri)
            ringtone?.audioAttributes = alarmAttributes
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone?.isLooping = true
            }
            ringtone?.play()
            activeAlarmRingtone = ringtone
        } catch (_: Exception) {
        }

        triggerVibration()

        val stopIntent = Intent(this, ChargingMonitorService::class.java).apply {
            action = ACTION_STOP_ALARM
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            2001,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle("Alarm Pengisian Daya: $currentPercent%")
            .setContentText("Baterai telah mencapai target alarm ($targetPercent%).")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS or NotificationCompat.DEFAULT_VIBRATE)
            .setContentIntent(openPendingIntent)
            .setDeleteIntent(stopPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Matikan Alarm", stopPendingIntent)
            .setAutoCancel(true)
            .build()

        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID_ALARM, notification)
    }

    private fun triggerVibration() {
        try {
            val pattern = longArrayOf(0, 600, 400, 600, 400, 600)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(pattern, -1)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun stopAlarmSound() {
        try {
            activeAlarmRingtone?.stop()
        } catch (_: Exception) {
        } finally {
            activeAlarmRingtone = null
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let {
                    val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    audioManager.abandonAudioFocusRequest(it)
                }
            }
        } catch (_: Exception) {
        } finally {
            audioFocusRequest = null
        }
        getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID_ALARM)
    }

    private fun sendThresholdNotification(id: Int, title: String, message: String) {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            id,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(openPendingIntent)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(id, notification)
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

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val statusChannel = NotificationChannel(
                CHANNEL_ID, "Charging monitor", NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Ongoing local battery charging monitoring" }

            val alertChannel = NotificationChannel(
                ALERT_CHANNEL_ID, "Notifikasi & Alarm Baterai", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Peringatan saat baterai mencapai 80%, 100%, atau target alarm"
                enableVibration(true)
            }

            manager.createNotificationChannel(statusChannel)
            manager.createNotificationChannel(alertChannel)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val battery = batterySnapshot()
        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val currentMicroAmps = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val currentMa = when {
            currentMicroAmps == Int.MIN_VALUE || currentMicroAmps == 0 -> null
            abs(currentMicroAmps) > 10000 -> currentMicroAmps / 1000
            else -> currentMicroAmps
        }

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val alarmEnabled = prefs.getBoolean(KEY_ALARM_ENABLED, false)
        val alarmTarget = prefs.getInt(KEY_ALARM_PERCENT, 85)

        val titleText = if (battery.isCharging) {
            val maPart = currentMa?.let { " • ${if (it > 0) "+$it" else "$it"} mA" } ?: ""
            "Charging: ${battery.percent}%$maPart"
        } else {
            val maPart = currentMa?.let { " • $it mA" } ?: ""
            "Standby: ${battery.percent}%$maPart"
        }

        val tempText = battery.temperatureC?.let { String.format(Locale.US, "%.1f°C", it) } ?: "-"
        val voltText = battery.voltageMv?.let { "$it mV" } ?: "-"
        val alarmText = if (alarmEnabled) "Alarm: Aktif ($alarmTarget%)" else "Alarm: Nonaktif (Notif 80% & 100%)"

        val summaryLine = "Suhu: $tempText • Tegangan: $voltText"
        val expandedText = buildString {
            appendLine(summaryLine)
            append(alarmText)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle(titleText)
            .setContentText(summaryLine)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(titleText)
                    .bigText(expandedText)
            )
            .setContentIntent(contentPendingIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun refreshNotification() {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
    }

    override fun onDestroy() {
        stopAlarmSound()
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
        const val ALERT_CHANNEL_ID = "charging_monitor_alerts"
        const val NOTIFICATION_ID = 1001
        const val NOTIFICATION_ID_80 = 1002
        const val NOTIFICATION_ID_100 = 1003
        const val NOTIFICATION_ID_ALARM = 1004
        const val ACTION_STOP_ALARM = "com.krdrx.chargingmonitor.ACTION_STOP_ALARM"
        const val ACTION_REFRESH_ALARM_CONFIG = "com.krdrx.chargingmonitor.ACTION_REFRESH_ALARM_CONFIG"

        const val PREFS_NAME = "charging_monitor_prefs"
        const val KEY_ALARM_ENABLED = "alarm_enabled"
        const val KEY_ALARM_PERCENT = "alarm_percent"
        const val KEY_ALARM_URI = "alarm_uri"
        const val KEY_ALARM_TITLE = "alarm_title"

        private const val RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000
    }
}
