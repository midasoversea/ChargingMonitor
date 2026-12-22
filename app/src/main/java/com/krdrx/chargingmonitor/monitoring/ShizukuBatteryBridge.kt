package com.krdrx.chargingmonitor.monitoring

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess
import java.io.BufferedReader
import java.io.InputStreamReader

data class ShizukuBatteryDetails(
    val cycleCount: Int?,
    val chargeCounterUah: Long?,
    val fullCapacityUah: Long?,
    val designCapacityUah: Long?
)

object ShizukuBatteryBridge {
    fun isReady(): Boolean {
        return try {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
    }

    fun requestOrOpenShizuku(context: Context, code: Int = 2001) {
        try {
            if (Shizuku.pingBinder()) {
                if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                    Shizuku.requestPermission(code)
                } else {
                    Toast.makeText(context, "Shizuku sudah aktif & diizinkan", Toast.LENGTH_SHORT).show()
                }
                return
            }
        } catch (_: Throwable) {
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            Toast.makeText(context, "Silakan jalankan layanan Shizuku terlebih dahulu", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Aplikasi Shizuku tidak ditemukan di perangkat ini", Toast.LENGTH_SHORT).show()
        }
    }

    fun requestPermission(code: Int = 2001) {
        try {
            if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(code)
            }
        } catch (_: Throwable) {
        }
    }

    fun runShell(cmd: String): String? {
        if (!isReady()) return null
        return try {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            val proc = method.invoke(null, arrayOf("sh", "-c", cmd), null, null) as ShizukuRemoteProcess
            val out = BufferedReader(InputStreamReader(proc.inputStream)).readText()
            proc.waitFor()
            out
        } catch (_: Throwable) {
            null
        }
    }

    fun readAdvancedBatteryDetails(): ShizukuBatteryDetails? {
        val raw = runShell("dumpsys battery") ?: return null
        var cycles: Int? = null
        var counter: Long? = null
        var fullCap: Long? = null
        var designCap: Long? = null

        raw.lineSequence().forEach { line ->
            val t = line.trim()
            when {
                t.startsWith("cycle count:", ignoreCase = true) ->
                    cycles = t.substringAfter(":").trim().toIntOrNull()
                t.startsWith("Charge counter:", ignoreCase = true) ->
                    counter = t.substringAfter(":").trim().toLongOrNull()
                t.startsWith("charge full:", ignoreCase = true) ->
                    fullCap = t.substringAfter(":").trim().toLongOrNull()
                t.startsWith("charge full design:", ignoreCase = true) ->
                    designCap = t.substringAfter(":").trim().toLongOrNull()
            }
        }
        return ShizukuBatteryDetails(cycles, counter, fullCap, designCap)
    }

    fun readBatteryStatsMahMap(): Map<String, Double> {
        val raw = runShell("dumpsys batterystats --charged") ?: return emptyMap()
        val result = mutableMapOf<String, Double>()
        val regex = Regex("Uid\\s+([a-zA-Z0-9_]+):\\s+([0-9.]+)")
        for (line in raw.lineSequence()) {
            val m = regex.find(line) ?: continue
            val uidStr = m.groupValues[1]
            val mah = m.groupValues[2].toDoubleOrNull() ?: continue
            if (mah > 0.0) {
                result[uidStr] = (result[uidStr] ?: 0.0) + mah
            }
        }
        return result
    }
}
