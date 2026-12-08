package com.krdrx.chargingmonitor

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import com.krdrx.chargingmonitor.monitoring.ChargingMonitorService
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

        setContent {
            MaterialTheme {
                ThreeTabBatteryApp()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Shizuku.removeRequestPermissionResultListener(shizukuListener)
    }
}
