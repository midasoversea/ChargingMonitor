package com.krdrx.chargingmonitor.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.os.Build
import android.os.Process
import com.krdrx.chargingmonitor.monitoring.ShizukuBatteryBridge
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

data class BatterySampleRecord(
    val timestampMs: Long,
    val level: Int,
    val isCharging: Boolean,
    val temperatureC: Float,
    val voltageMv: Int,
    val currentMa: Float,
    val powerWatt: Float,
    val foregroundPackage: String?
)

data class PeriodStatsSummary(
    val days: Int,
    val sampleCount: Int,
    val chargingSessions: Int,
    val estimatedCycles: Float,
    val avgTempC: Float,
    val maxTempC: Float,
    val avgChargeCurrentMa: Float,
    val peakChargeWatt: Float,
    val totalChargedPercent: Int,
    val totalDischargedPercent: Int,
    val dailyLevels: List<Pair<String, Float>>
)

data class AppBatteryUsageItem(
    val packageName: String,
    val appName: String,
    val icon: Drawable?,
    val isSystemApp: Boolean,
    val foregroundTimeMs: Long,
    val recordedDrainPercent: Float,
    val shizukuDrainMah: Double?,
    val isShizukuSourced: Boolean
)

class BatteryAnalyticsRepository(private val context: Context) {
    private val logFile = File(context.filesDir, "battery_history_30d.jsonl")

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun captureAndPersistSample() {
        val now = System.currentTimeMillis()
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val pct = ((level * 100f) / scale).toInt().coerceIn(0, 100)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val tempC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        val voltMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)

        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val rawCurrent = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
        val currentMa = if (abs(rawCurrent) > 10000) rawCurrent / 1000f else rawCurrent.toFloat()
        val watt = abs((voltMv / 1000f) * (currentMa / 1000f))
        val fgPkg = detectForegroundPackage(now)

        val json = JSONObject().apply {
            put("ts", now)
            put("lvl", pct)
            put("chg", isCharging)
            put("tmp", tempC.toDouble())
            put("vlt", voltMv)
            put("cur", currentMa.toDouble())
            put("w", watt.toDouble())
            if (fgPkg != null) put("fg", fgPkg)
        }
        logFile.appendText(json.toString() + "\n")
        pruneOlderThan30Days(now)
    }

    private fun detectForegroundPackage(nowMs: Long): String? {
        if (!hasUsageStatsPermission()) return null
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val events = usm.queryEvents(nowMs - 120_000L, nowMs)
        val event = UsageEvents.Event()
        var lastPkg: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                lastPkg = event.packageName
            }
        }
        return lastPkg
    }

    private fun pruneOlderThan30Days(nowMs: Long) {
        if (!logFile.exists() || logFile.length() < 512 * 1024) return
        val cutoff = nowMs - 31L * 24 * 60 * 60 * 1000L
        val kept = logFile.readLines().filter { line ->
            val ts = runCatching { JSONObject(line).optLong("ts", 0L) }.getOrDefault(0L)
            ts >= cutoff
        }
        logFile.writeText(kept.joinToString("\n") + if (kept.isNotEmpty()) "\n" else "")
    }

    fun readSamples(days: Int): List<BatterySampleRecord> {
        if (!logFile.exists()) return emptyList()
        val cutoff = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000L
        return logFile.readLines().mapNotNull { line ->
            runCatching {
                val o = JSONObject(line)
                val ts = o.getLong("ts")
                if (ts < cutoff) return@mapNotNull null
                BatterySampleRecord(
                    timestampMs = ts,
                    level = o.getInt("lvl"),
                    isCharging = o.getBoolean("chg"),
                    temperatureC = o.getDouble("tmp").toFloat(),
                    voltageMv = o.getInt("vlt"),
                    currentMa = o.getDouble("cur").toFloat(),
                    powerWatt = o.getDouble("w").toFloat(),
                    foregroundPackage = o.optString("fg", "").ifBlank { null }
                )
            }.getOrNull()
        }
    }

    fun computePeriodStats(days: Int): PeriodStatsSummary {
        val samples = readSamples(days)
        if (samples.isEmpty()) {
            return PeriodStatsSummary(days, 0, 0, 0f, 0f, 0f, 0f, 0f, 0, 0, emptyList())
        }

        var sessions = 0
        var chargedPct = 0
        var dischargedPct = 0
        var prev: BatterySampleRecord? = null

        for (s in samples) {
            if (prev != null) {
                if (!prev.isCharging && s.isCharging) sessions++
                val diff = s.level - prev.level
                if (diff > 0) chargedPct += diff
                if (diff < 0) dischargedPct += abs(diff)
            } else if (s.isCharging) {
                sessions++
            }
            prev = s
        }

        val avgTemp = samples.map { it.temperatureC }.average().toFloat()
        val maxTemp = samples.maxOf { it.temperatureC }
        val chargingSamples = samples.filter { it.isCharging && abs(it.currentMa) > 10f }
        val avgChargeMa = if (chargingSamples.isNotEmpty()) {
            chargingSamples.map { abs(it.currentMa) }.average().toFloat()
        } else 0f
        val peakWatt = chargingSamples.maxOfOrNull { it.powerWatt } ?: 0f

        val recentPoints = samples.takeLast(24).mapIndexed { idx, s ->
            "${idx + 1}" to s.level.toFloat()
        }

        return PeriodStatsSummary(
            days = days,
            sampleCount = samples.size,
            chargingSessions = sessions,
            estimatedCycles = chargedPct / 100f,
            avgTempC = avgTemp,
            maxTempC = maxTemp,
            avgChargeCurrentMa = avgChargeMa,
            peakChargeWatt = peakWatt,
            totalChargedPercent = chargedPct,
            totalDischargedPercent = dischargedPct,
            dailyLevels = recentPoints
        )
    }

    fun getAppUsageBreakdown(days: Int): List<AppBatteryUsageItem> {
        val now = System.currentTimeMillis()
        val start = now - days * 24L * 60 * 60 * 1000L
        val pm = context.packageManager

        val fgTimeMap = mutableMapOf<String, Long>()
        if (hasUsageStatsPermission()) {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            val stats = usm?.queryAndAggregateUsageStats(start, now).orEmpty()
            for ((pkg, usage) in stats) {
                if (usage.totalTimeInForeground > 0L) {
                    fgTimeMap[pkg] = usage.totalTimeInForeground
                }
            }
        }

        val samples = readSamples(days)
        val drainByPkg = mutableMapOf<String, Float>()
        for (i in 1 until samples.size) {
            val prev = samples[i - 1]
            val curr = samples[i]
            if (!curr.isCharging && curr.level < prev.level) {
                val drop = (prev.level - curr.level).toFloat()
                val activePkg = curr.foregroundPackage ?: prev.foregroundPackage
                if (!activePkg.isNullOrBlank()) {
                    drainByPkg[activePkg] = (drainByPkg[activePkg] ?: 0f) + drop
                }
            }
        }

        val shizukuActive = ShizukuBatteryBridge.isReady()
        val shizukuMahByUid = if (shizukuActive) ShizukuBatteryBridge.readBatteryStatsMahMap() else emptyMap()

        val allPackages = (fgTimeMap.keys + drainByPkg.keys).toSet()
        return allPackages.mapNotNull { pkg ->
            val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: return@mapNotNull null
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val label = pm.getApplicationLabel(appInfo).toString()
            val icon = runCatching { pm.getApplicationIcon(appInfo) }.getOrNull()
            val fgMs = fgTimeMap[pkg] ?: 0L
            val recordedDrain = drainByPkg[pkg] ?: 0f

            val uidKey = "u0a${appInfo.uid - 10000}"
            val shizukuMah = shizukuMahByUid[uidKey] ?: shizukuMahByUid[appInfo.uid.toString()]

            if (fgMs <= 0L && recordedDrain <= 0f && (shizukuMah ?: 0.0) <= 0.0) {
                return@mapNotNull null
            }

            AppBatteryUsageItem(
                packageName = pkg,
                appName = label,
                icon = icon,
                isSystemApp = isSystem,
                foregroundTimeMs = fgMs,
                recordedDrainPercent = recordedDrain,
                shizukuDrainMah = shizukuMah,
                isShizukuSourced = shizukuActive && shizukuMah != null
            )
        }
    }
}
