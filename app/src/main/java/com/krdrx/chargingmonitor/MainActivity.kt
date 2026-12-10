package com.krdrx.chargingmonitor

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.krdrx.chargingmonitor.monitoring.ChargingMonitorService
import com.krdrx.chargingmonitor.ui.ChargingMonitorTheme
import com.krdrx.chargingmonitor.ui.ThreeTabBatteryApp
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    private val shizukuListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        val msg = if (grantResult == PackageManager.PERMISSION_GRANTED) {
            "Izin Shizuku diaktifkan"
        } else {
            "Izin Shizuku ditolak"
        }
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addRequestPermissionResultListener(shizukuListener)

        val svcIntent = Intent(this, ChargingMonitorService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(svcIntent)
        } else {
            startService(svcIntent)
        }

        val prefs = getSharedPreferences(ChargingMonitorService.PREFS_NAME, Context.MODE_PRIVATE)

        setContent {
            var darkTheme by remember {
                mutableStateOf(prefs.getBoolean("ui_dark_theme_v2", false))
            }

            ChargingMonitorTheme(darkTheme = darkTheme) {
                ThreeTabBatteryApp(
                    darkTheme = darkTheme,
                    onToggleDarkTheme = { next ->
                        darkTheme = next
                        prefs.edit().putBoolean("ui_dark_theme_v2", next).apply()
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Shizuku.removeRequestPermissionResultListener(shizukuListener)
    }
}
