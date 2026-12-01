package com.krdrx.chargingmonitor

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.krdrx.chargingmonitor.monitoring.ChargingMonitorService
import com.krdrx.chargingmonitor.ui.MainScreen

class MainActivity : ComponentActivity() {
    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { startMonitoring() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startMonitoring()
        }

        setContent { MainScreen() }
    }

    private fun startMonitoring() {
        val intent = Intent(this, ChargingMonitorService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }
}
