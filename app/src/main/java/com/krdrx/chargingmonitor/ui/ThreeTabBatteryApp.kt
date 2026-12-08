package com.krdrx.chargingmonitor.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.RingtoneManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.krdrx.chargingmonitor.data.AppBatteryUsageItem
import com.krdrx.chargingmonitor.data.BatteryAnalyticsRepository
import com.krdrx.chargingmonitor.data.ChargingDatabase
import com.krdrx.chargingmonitor.data.PeriodStatsSummary
import com.krdrx.chargingmonitor.monitoring.ChargingMonitorService
import com.krdrx.chargingmonitor.monitoring.ShizukuBatteryBridge
import com.krdrx.chargingmonitor.monitoring.ShizukuBatteryDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class AppCategoryFilter(val label: String) {
    ALL("Semua"),
    USER("User"),
    SYSTEM("Sistem")
}

enum class AppSortMode(val label: String) {
    BATTERY("Paling Boros"),
    DURATION("Paling Lama")
}

@Composable
fun ThreeTabBatteryApp(
    darkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val repo = remember(context) { BatteryAnalyticsRepository(context.applicationContext) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var shizukuReady by remember { mutableStateOf(ShizukuBatteryBridge.isReady()) }

    LaunchedEffect(Unit) {
        while (true) {
            shizukuReady = ShizukuBatteryBridge.isReady()
            withContext(Dispatchers.IO) {
                repo.captureAndPersistSample()
            }
            delay(60_000L)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Outlined.BatteryChargingFull, contentDescription = "Dashboard") },
                        label = { Text("Dashboard") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Outlined.BarChart, contentDescription = "Statistik") },
                        label = { Text("Statistik") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Outlined.Apps, contentDescription = "Aplikasi") },
                        label = { Text("Aplikasi") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            when (selectedTab) {
                0 -> OriginalDashboardScreen(
                    darkTheme = darkTheme,
                    onToggleDarkTheme = onToggleDarkTheme,
                    shizukuReady = shizukuReady,
                    onRequestShizuku = {
                        ShizukuBatteryBridge.requestPermission()
                        shizukuReady = ShizukuBatteryBridge.isReady()
                    }
                )
                1 -> StatisticsScreen(repo = repo)
                2 -> AppUsageScreen(repo = repo, shizukuReady = shizukuReady)
            }
        }
    }
}

@Composable
fun OriginalDashboardScreen(
    darkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    shizukuReady: Boolean,
    onRequestShizuku: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(ChargingMonitorService.PREFS_NAME, Context.MODE_PRIVATE)
    }

    var alarmEnabled by remember {
        mutableStateOf(prefs.getBoolean(ChargingMonitorService.KEY_ALARM_ENABLED, false))
    }
    var alarmPercent by remember {
        mutableFloatStateOf(prefs.getInt(ChargingMonitorService.KEY_ALARM_PERCENT, 85).toFloat())
    }
    var alarmUriString by remember {
        mutableStateOf(prefs.getString(ChargingMonitorService.KEY_ALARM_URI, null))
    }
    var alarmTitle by remember {
        mutableStateOf(prefs.getString(ChargingMonitorService.KEY_ALARM_TITLE, "Default Sistem") ?: "Default Sistem")
    }

    val ringtoneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val pickedUri: Uri? = result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            val title = if (pickedUri != null) {
                runCatching { RingtoneManager.getRingtone(context, pickedUri)?.getTitle(context) }.getOrNull()
                    ?: "Nada Kustom"
            } else {
                "Hening / Default"
            }
            alarmUriString = pickedUri?.toString()
            alarmTitle = title
            prefs.edit()
                .putString(ChargingMonitorService.KEY_ALARM_URI, alarmUriString)
                .putString(ChargingMonitorService.KEY_ALARM_TITLE, title)
                .apply()
            notifyServiceAlarmChanged(context)
        }
    }

    var levelPct by remember { mutableIntStateOf(0) }
    var isCharging by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Not Charging") }
    var tempC by remember { mutableFloatStateOf(0f) }
    var voltageMv by remember { mutableIntStateOf(0) }
    var currentMa by remember { mutableFloatStateOf(0f) }
    var startChargingText by remember { mutableStateOf("--:--:--") }
    var elapsedSec by remember { mutableLongStateOf(0L) }
    var shizukuDetails by remember { mutableStateOf<ShizukuBatteryDetails?>(null) }

    LaunchedEffect(shizukuReady) {
        val dao = ChargingDatabase.get(context).chargingSessionDao()
        val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        while (true) {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (intent != null) {
                val lvl = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
                val scl = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                levelPct = (lvl * 100) / scl
                val st = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                isCharging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
                val pl = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                statusText = when {
                    st == BatteryManager.BATTERY_STATUS_FULL -> "Full Charged"
                    isCharging && pl == BatteryManager.BATTERY_PLUGGED_AC -> "Charging (AC)"
                    isCharging && pl == BatteryManager.BATTERY_PLUGGED_USB -> "Charging (USB)"
                    isCharging && pl == BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Charging (Wireless)"
                    isCharging -> "Charging"
                    else -> "Not Charging"
                }
                tempC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
                voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
            }
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val rawCur = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
            currentMa = if (abs(rawCur) > 10000) rawCur / 1000f else rawCur.toFloat()

            val activeSession = withContext(Dispatchers.IO) { dao.getActiveSession() }
            if (activeSession != null && isCharging) {
                startChargingText = timeFmt.format(Date(activeSession.startedAt))
                elapsedSec = ((SystemClock.elapsedRealtime() - activeSession.startElapsedRealtime) / 1000L).coerceAtLeast(0L)
            } else {
                startChargingText = "--:--:--"
                elapsedSec = 0L
            }

            if (shizukuReady) {
                shizukuDetails = withContext(Dispatchers.IO) {
                    ShizukuBatteryBridge.readAdvancedBatteryDetails()
                }
            }
            delay(1000L)
        }
    }

    val tempStatus = when {
        tempC >= 43f -> "Suhu Tinggi"
        tempC >= 39f -> "Hangat"
        else -> "Suhu Normal"
    }
    val watt = abs((voltageMv / 1000f) * (currentMa / 1000f))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header: Judul + Tombol Pill Terang/Gelap
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Charging Monitor",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.weight(1f))
            Surface(
                onClick = { onToggleDarkTheme(!darkTheme) },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (darkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = "Ubah Tema",
                        tint = if (darkTheme) Color(0xFFFFD54F) else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (darkTheme) "Terang" else "Gelap",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Hero Section: BATTERY LEVEL + 67% + Badge Standby/Charging
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "BATTERY LEVEL",
                style = MaterialTheme.typography.labelMedium,
                letterSpacing = 1.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "$levelPct%",
                fontSize = 54.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Surface(
                shape = CircleShape,
                color = if (isCharging) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = if (isCharging) "Charging" else "Standby",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isCharging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Grid 2x2 Kartu Telemetri Asli
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TelemetryGridCard(
                modifier = Modifier.weight(1f),
                title = "Mulai charging",
                value = startChargingText,
                subtitle = if (isCharging) "Sesi aktif" else "Belum terhubung"
            )
            TelemetryGridCard(
                modifier = Modifier.weight(1f),
                title = "Durasi berjalan",
                value = formatHms(elapsedSec),
                subtitle = if (isCharging) "Mengisi daya" else "Menunggu charger"
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TelemetryGridCard(
                modifier = Modifier.weight(1f),
                title = "Suhu baterai",
                value = String.format(Locale.US, "%.1f°C", tempC),
                subtitle = tempStatus
            )
            TelemetryGridCard(
                modifier = Modifier.weight(1f),
                title = "Tegangan baterai",
                value = "$voltageMv mV",
                subtitle = String.format(Locale.US, "%.0f mA • %.1f W", currentMa, watt)
            )
        }

        // Kartu Alarm Target Pengisian (Persis seperti APK asli!)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Alarm Target Pengisian",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Berbunyi saat mencapai ${alarmPercent.roundToInt()}% • Nada: $alarmTitle",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = alarmEnabled,
                        onCheckedChange = { checked ->
                            alarmEnabled = checked
                            prefs.edit().putBoolean(ChargingMonitorService.KEY_ALARM_ENABLED, checked).apply()
                            notifyServiceAlarmChanged(context)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }

                Text(
                    text = "Target: ${alarmPercent.roundToInt()}%",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val stopIntent = Intent(context, ChargingMonitorService::class.java).apply {
                                action = ChargingMonitorService.ACTION_STOP_ALARM
                            }
                            context.startService(stopIntent)
                        },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Text("Matikan Alarm", color = MaterialTheme.colorScheme.primary)
                    }

                    OutlinedButton(
                        onClick = {
                            val existingUri = alarmUriString?.let { Uri.parse(it) }
                                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                            val pickerIntent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Pilih Nada Alarm Baterai")
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
                            }
                            ringtoneLauncher.launch(pickerIntent)
                        },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Text("Ganti Nada", color = MaterialTheme.colorScheme.primary)
                    }
                }

                Slider(
                    value = alarmPercent,
                    onValueChange = { newVal ->
                        alarmPercent = newVal
                    },
                    onValueChangeFinished = {
                        prefs.edit().putInt(ChargingMonitorService.KEY_ALARM_PERCENT, alarmPercent.roundToInt()).apply()
                        notifyServiceAlarmChanged(context)
                    },
                    valueRange = 50f..100f,
                    steps = 49,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            }
        }

        // Kartu Opsional Shizuku (Ringkas di bawah kartu alarm)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (shizukuReady) "Mode Lanjutan: Shizuku Aktif" else "Mode Standard (Shizuku Opsional)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (shizukuReady && shizukuDetails != null) {
                    val cycles = shizukuDetails?.cycleCount?.toString() ?: "N/A"
                    val fullMah = shizukuDetails?.fullCapacityUah?.let { "${it / 1000} mAh" } ?: "N/A"
                    val designMah = shizukuDetails?.designCapacityUah?.let { "${it / 1000} mAh" } ?: "N/A"
                    Text(
                        text = "Siklus: $cycles • Kapasitas Aktual: $fullMah • Desain: $designMah",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "Hubungkan Shizuku untuk melihat cycle count & kapasitas mAh asli baterai.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onRequestShizuku,
                        shape = CircleShape
                    ) {
                        Text("Hubungkan Shizuku", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryGridCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    subtitle: String
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(repo: BatteryAnalyticsRepository) {
    var selectedDays by rememberSaveable { mutableIntStateOf(1) }
    var stats by remember { mutableStateOf<PeriodStatsSummary?>(null) }

    LaunchedEffect(selectedDays) {
        stats = withContext(Dispatchers.IO) {
            repo.computePeriodStats(selectedDays)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Statistik",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1 to "Hari Ini", 7 to "7 Hari", 30 to "30 Hari").forEach { (d, label) ->
                    FilterChip(
                        selected = selectedDays == d,
                        onClick = { selectedDays = d },
                        label = { Text(label) },
                        shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }
        }

        val s = stats
        if (s == null || s.sampleCount == 0) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = "Belum ada rekaman riwayat untuk rentang ini. Layanan pemantau sedang mengumpulkan sampel secara berkala.",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricRow("Sesi Pengisian", "${s.chargingSessions} kali", "Estimasi Siklus", String.format(Locale.US, "%.2f siklus", s.estimatedCycles))
                    MetricRow("Total Terisi", "+${s.totalChargedPercent}%", "Total Terpakai", "-${s.totalDischargedPercent}%")
                    MetricRow("Rata-rata Suhu", String.format(Locale.US, "%.1f °C", s.avgTempC), "Suhu Puncak", String.format(Locale.US, "%.1f °C", s.maxTempC))
                    MetricRow("Arus Rata-rata", String.format(Locale.US, "%.0f mA", s.avgChargeCurrentMa), "Daya Puncak", String.format(Locale.US, "%.2f W", s.peakChargeWatt))
                    Text(
                        text = "Titik sampel terekam: ${s.sampleCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppUsageScreen(
    repo: BatteryAnalyticsRepository,
    shizukuReady: Boolean
) {
    val context = LocalContext.current
    var selectedDays by rememberSaveable { mutableIntStateOf(1) }
    var category by rememberSaveable { mutableStateOf(AppCategoryFilter.ALL) }
    var sortMode by rememberSaveable { mutableStateOf(AppSortMode.BATTERY) }
    var items by remember { mutableStateOf<List<AppBatteryUsageItem>>(emptyList()) }
    val hasUsagePerm = remember(selectedDays) { repo.hasUsageStatsPermission() }

    LaunchedEffect(selectedDays, shizukuReady) {
        items = withContext(Dispatchers.IO) {
            repo.getAppUsageBreakdown(selectedDays)
        }
    }

    val filteredAndSorted = remember(items, category, sortMode) {
        items
            .filter {
                when (category) {
                    AppCategoryFilter.ALL -> true
                    AppCategoryFilter.USER -> !it.isSystemApp
                    AppCategoryFilter.SYSTEM -> it.isSystemApp
                }
            }
            .sortedWith(
                when (sortMode) {
                    AppSortMode.BATTERY -> compareByDescending<AppBatteryUsageItem> {
                        it.shizukuDrainMah ?: (it.recordedDrainPercent * 10.0)
                    }.thenByDescending { it.foregroundTimeMs }
                    AppSortMode.DURATION -> compareByDescending<AppBatteryUsageItem> {
                        it.foregroundTimeMs
                    }
                }
            )
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(
            text = "Konsumsi Aplikasi",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(8.dp))

        if (!hasUsagePerm) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Izin Akses Penggunaan Diperlukan", fontWeight = FontWeight.Bold)
                    Text(
                        "Aktifkan Usage Access agar aplikasi dapat membaca durasi pemakaian dan mencatat aplikasi aktif saat baterai berkurang.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text("Buka Pengaturan Izin")
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1 to "Hari Ini", 7 to "7 Hari", 30 to "30 Hari").forEach { (d, label) ->
                FilterChip(
                    selected = selectedDays == d,
                    onClick = { selectedDays = d },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppCategoryFilter.entries.forEach { cat ->
                FilterChip(
                    selected = category == cat,
                    onClick = { category = cat },
                    label = { Text(cat.label) }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppSortMode.entries.forEach { mode ->
                FilterChip(
                    selected = sortMode == mode,
                    onClick = { sortMode = mode },
                    label = { Text("Urut: ${mode.label}") }
                )
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(filteredAndSorted, key = { it.packageName }) { app ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val bmp = remember(app.packageName) {
                        app.icon?.toBitmap(80, 80)?.asImageBitmap()
                    }
                    if (bmp != null) {
                        Image(bitmap = bmp, contentDescription = app.appName, modifier = Modifier.size(38.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = app.appName,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (app.isSystemApp) {
                                Spacer(Modifier.width(6.dp))
                                Text("[Sistem]", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Text(
                            text = "Dipakai: ${formatDuration(app.foregroundTimeMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        val drainText = if (app.shizukuDrainMah != null) {
                            String.format(Locale.US, "%.1f mAh", app.shizukuDrainMah)
                        } else {
                            String.format(Locale.US, "-%.0f%%", app.recordedDrainPercent)
                        }
                        Text(drainText, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = if (app.isShizukuSourced) "Shizuku" else "Tercatat",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

private fun notifyServiceAlarmChanged(context: Context) {
    val intent = Intent(context, ChargingMonitorService::class.java).apply {
        action = ChargingMonitorService.ACTION_REFRESH_ALARM_CONFIG
    }
    context.startService(intent)
}

@Composable
private fun MetricRow(l1: String, v1: String, l2: String, v2: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(l1, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(v1, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(l2, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(v2, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

private fun formatHms(totalSec: Long): String {
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}

private fun formatDuration(ms: Long): String {
    val totalMin = ms / 60_000L
    val hours = totalMin / 60L
    val mins = totalMin % 60L
    return if (hours > 0) "${hours}j ${mins}m" else "${mins}m"
}
