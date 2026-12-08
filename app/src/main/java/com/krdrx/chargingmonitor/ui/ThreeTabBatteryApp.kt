package com.krdrx.chargingmonitor.ui

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.provider.Settings
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.krdrx.chargingmonitor.data.AppBatteryUsageItem
import com.krdrx.chargingmonitor.data.BatteryAnalyticsRepository
import com.krdrx.chargingmonitor.data.PeriodStatsSummary
import com.krdrx.chargingmonitor.monitoring.ShizukuBatteryBridge
import com.krdrx.chargingmonitor.monitoring.ShizukuBatteryDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

enum class AppCategoryFilter(val label: String) {
    ALL("Semua"),
    USER("User"),
    SYSTEM("Sistem")
}

enum class AppSortMode(val label: String) {
    BATTERY("Paling Boros"),
    DURATION("Paling Lama")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreeTabBatteryApp(
    existingDashboardContent: (@Composable () -> Unit)? = null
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
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = when (selectedTab) {
                                0 -> "Charging Monitor"
                                1 -> "Statistik Baterai"
                                else -> "Konsumsi Aplikasi"
                            },
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = if (shizukuReady) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = if (shizukuReady) "Shizuku Aktif" else "Standard",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Outlined.BatteryChargingFull, contentDescription = "Dashboard") },
                    label = { Text("Dashboard") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Outlined.BarChart, contentDescription = "Statistik") },
                    label = { Text("Statistik") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Outlined.Apps, contentDescription = "Aplikasi") },
                    label = { Text("Aplikasi") }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> {
                    if (existingDashboardContent != null) {
                        existingDashboardContent()
                    } else {
                        LiveDashboardScreen(
                            shizukuReady = shizukuReady,
                            onRequestShizuku = {
                                ShizukuBatteryBridge.requestPermission()
                                shizukuReady = ShizukuBatteryBridge.isReady()
                            }
                        )
                    }
                }
                1 -> StatisticsScreen(repo = repo)
                2 -> AppUsageScreen(repo = repo, shizukuReady = shizukuReady)
            }
        }
    }
}

@Composable
fun LiveDashboardScreen(
    shizukuReady: Boolean,
    onRequestShizuku: () -> Unit
) {
    val context = LocalContext.current
    var levelPct by remember { mutableIntStateOf(0) }
    var statusLabel by remember { mutableStateOf("Memuat...") }
    var pluggedLabel by remember { mutableStateOf("-") }
    var tempC by remember { mutableStateOf(0f) }
    var voltageMv by remember { mutableIntStateOf(0) }
    var currentMa by remember { mutableStateOf(0f) }
    var shizukuDetails by remember { mutableStateOf<ShizukuBatteryDetails?>(null) }

    LaunchedEffect(shizukuReady) {
        while (true) {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (intent != null) {
                val lvl = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
                val scl = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                levelPct = (lvl * 100) / scl
                val st = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                statusLabel = when (st) {
                    BatteryManager.BATTERY_STATUS_CHARGING -> "Mengisi Daya (Charging)"
                    BatteryManager.BATTERY_STATUS_FULL -> "Penuh (Full)"
                    BatteryManager.BATTERY_STATUS_DISCHARGING -> "Digunakan (Discharging)"
                    else -> "Tidak Mengisi"
                }
                val pl = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                pluggedLabel = when (pl) {
                    BatteryManager.BATTERY_PLUGGED_AC -> "Adaptor AC"
                    BatteryManager.BATTERY_PLUGGED_USB -> "USB"
                    BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
                    else -> "Baterai"
                }
                tempC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
                voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
            }
            val bm = context.getSystemService(android.content.Context.BATTERY_SERVICE) as? BatteryManager
            val rawCur = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
            currentMa = if (abs(rawCur) > 10000) rawCur / 1000f else rawCur.toFloat()

            if (shizukuReady) {
                shizukuDetails = withContext(Dispatchers.IO) {
                    ShizukuBatteryBridge.readAdvancedBatteryDetails()
                }
            }
            delay(1500L)
        }
    }

    val watt = abs((voltageMv / 1000f) * (currentMa / 1000f))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$levelPct%", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Text("$statusLabel • $pluggedLabel", style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(
                    progress = { (levelPct / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp)
                )
            }
        }

        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Telemetri Real-Time", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                MetricRow("Arus Listrik", String.format(Locale.US, "%.0f mA", currentMa), "Daya", String.format(Locale.US, "%.2f W", watt))
                MetricRow("Tegangan", "$voltageMv mV", "Suhu Baterai", String.format(Locale.US, "%.1f °C", tempC))
            }
        }

        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Data Lanjutan (Shizuku Opsional)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (shizukuReady && shizukuDetails != null) {
                    val cycles = shizukuDetails?.cycleCount?.toString() ?: "N/A"
                    val fullMah = shizukuDetails?.fullCapacityUah?.let { "${it / 1000} mAh" } ?: "N/A"
                    val designMah = shizukuDetails?.designCapacityUah?.let { "${it / 1000} mAh" } ?: "N/A"
                    MetricRow("Siklus Pengisian", cycles, "Kapasitas Penuh", fullMah)
                    MetricRow("Kapasitas Desain", designMah, "Mode Akses", "Shizuku UID 2000")
                } else {
                    Text(
                        "Hubungkan Shizuku untuk membaca cycle count dan kapasitas kesehatan baterai nyata dari dumpsys battery.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(onClick = onRequestShizuku) {
                        Text("Hubungkan / Minta Izin Shizuku")
                    }
                }
            }
        }
    }
}

@Composable
fun StatisticsScreen(repo: BatteryAnalyticsRepository) {
    var selectedDays by rememberSaveable { mutableIntStateOf(7) }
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 7, 30).forEach { d ->
                FilterChip(
                    selected = selectedDays == d,
                    onClick = { selectedDays = d },
                    label = { Text("$d Hari") }
                )
            }
        }

        val s = stats
        if (s == null || s.sampleCount == 0) {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Belum ada rekaman riwayat untuk rentang $selectedDays hari. Layanan latar belakang sedang mengumpulkan data secara berkala.",
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Ringkasan $selectedDays Hari Terakhir", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    MetricRow("Sesi Pengisian", "${s.chargingSessions} kali", "Estimasi Siklus", String.format(Locale.US, "%.2f siklus", s.estimatedCycles))
                    MetricRow("Total Terisi", "+${s.totalChargedPercent}%", "Total Terpakai", "-${s.totalDischargedPercent}%")
                    MetricRow("Rata-rata Suhu", String.format(Locale.US, "%.1f °C", s.avgTempC), "Suhu Puncak", String.format(Locale.US, "%.1f °C", s.maxTempC))
                    MetricRow("Arus Rata-rata", String.format(Locale.US, "%.0f mA", s.avgChargeCurrentMa), "Daya Puncak", String.format(Locale.US, "%.2f W", s.peakChargeWatt))
                    Text("Total titik sampel terekam: ${s.sampleCount}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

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

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        if (!hasUsagePerm) {
            Card(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Izin Akses Penggunaan Diperlukan", fontWeight = FontWeight.Bold)
                    Text(
                        "Aktifkan Usage Access agar aplikasi dapat membaca durasi pemakaian dan mencatat aplikasi aktif saat baterai berkurang.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(onClick = {
                        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }) {
                        Text("Buka Pengaturan Izin")
                    }
                }
            }
        }

        // Baris 1: Rentang 1, 7, 30 Hari
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 7, 30).forEach { d ->
                FilterChip(
                    selected = selectedDays == d,
                    onClick = { selectedDays = d },
                    label = { Text("$d Hari") }
                )
            }
        }

        // Baris 2: Kategori (Semua / User / Sistem)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppCategoryFilter.entries.forEach { cat ->
                FilterChip(
                    selected = category == cat,
                    onClick = { category = cat },
                    label = { Text(cat.label) }
                )
            }
        }

        // Baris 3: Sorting (Paling Boros vs Paling Lama)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppSortMode.entries.forEach { mode ->
                FilterChip(
                    selected = sortMode == mode,
                    onClick = { sortMode = mode },
                    label = { Text("Urut: ${mode.label}") }
                )
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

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
                            Text(app.appName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
                            if (app.isSystemApp) {
                                Spacer(Modifier.width(6.dp))
                                Text("[Sistem]", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Text(
                            text = "Dipakai: ${formatDuration(app.foregroundTimeMs)}",
                            style = MaterialTheme.typography.bodySmall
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
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun MetricRow(l1: String, v1: String, l2: String, v2: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(l1, style = MaterialTheme.typography.labelMedium)
            Text(v1, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(l2, style = MaterialTheme.typography.labelMedium)
            Text(v2, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalMin = ms / 60_000L
    val hours = totalMin / 60L
    val mins = totalMin % 60L
    return if (hours > 0) "${hours}j ${mins}m" else "${mins}m"
}
