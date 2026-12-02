package com.krdrx.chargingmonitor.ui

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.RingtoneManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krdrx.chargingmonitor.data.ChargingDatabase
import com.krdrx.chargingmonitor.data.ChargingSessionEntity
import com.krdrx.chargingmonitor.monitoring.ChargingMonitorService
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private val TealLightColorScheme = lightColorScheme(
    primary = Color(0xFF00796B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB2DFDB),
    onPrimaryContainer = Color(0xFF00251A),
    secondary = Color(0xFF00897B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2F1),
    onSecondaryContainer = Color(0xFF003731),
    surfaceVariant = Color(0xFFE8F3F1),
    onSurfaceVariant = Color(0xFF1C3532),
    background = Color(0xFFF4F8F7),
    surface = Color(0xFFFFFFFF)
)

private val TealDarkColorScheme = darkColorScheme(
    primary = Color(0xFF4DB6AC),
    onPrimary = Color(0xFF003731),
    primaryContainer = Color(0xFF005047),
    onPrimaryContainer = Color(0xFFB2DFDB),
    secondary = Color(0xFF80CBC4),
    onSecondary = Color(0xFF003731),
    secondaryContainer = Color(0xFF132E2B),
    onSecondaryContainer = Color(0xFFB2DFDB),
    surfaceVariant = Color(0xFF172624),
    onSurfaceVariant = Color(0xFFCCE8E3),
    background = Color(0xFF0D1312),
    surface = Color(0xFF141E1C)
)

private enum class StatRange(val label: String) {
    TODAY("Hari Ini"),
    WEEK("7 Hari"),
    MONTH("30 Hari")
}

private data class LiveBatteryUiState(
    val percent: Int = 0,
    val isCharging: Boolean = false,
    val powerSource: String = "Standby",
    val temperatureC: Float? = null,
    val voltageMv: Int? = null
)

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val uiPrefs = remember { context.getSharedPreferences("ui_prefs", Context.MODE_PRIVATE) }
    val monitorPrefs = remember {
        context.getSharedPreferences(ChargingMonitorService.PREFS_NAME, Context.MODE_PRIVATE)
    }

    val systemDark = isSystemInDarkTheme()
    var isDarkTheme by remember {
        mutableStateOf(
            if (uiPrefs.contains("is_dark_theme")) uiPrefs.getBoolean("is_dark_theme", systemDark) else systemDark
        )
    }

    var alarmEnabled by remember {
        mutableStateOf(monitorPrefs.getBoolean(ChargingMonitorService.KEY_ALARM_ENABLED, false))
    }
    var alarmTargetSlider by remember {
        mutableFloatStateOf(monitorPrefs.getInt(ChargingMonitorService.KEY_ALARM_PERCENT, 85).toFloat())
    }
    var alarmToneTitle by remember {
        mutableStateOf(monitorPrefs.getString(ChargingMonitorService.KEY_ALARM_TITLE, "Default Sistem") ?: "Default Sistem")
    }
    var selectedRange by remember { mutableStateOf(StatRange.TODAY) }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }

            if (pickedUri != null) {
                val title = try {
                    RingtoneManager.getRingtone(context, pickedUri)?.getTitle(context) ?: "Nada Kustom"
                } catch (_: Exception) {
                    "Nada Kustom"
                }
                alarmToneTitle = title
                monitorPrefs.edit()
                    .putString(ChargingMonitorService.KEY_ALARM_URI, pickedUri.toString())
                    .putString(ChargingMonitorService.KEY_ALARM_TITLE, title)
                    .commit()
            } else {
                alarmToneTitle = "Default Sistem"
                monitorPrefs.edit()
                    .remove(ChargingMonitorService.KEY_ALARM_URI)
                    .putString(ChargingMonitorService.KEY_ALARM_TITLE, "Default Sistem")
                    .commit()
            }
        }
    }

    var liveBattery by remember { mutableStateOf(readLiveBattery(context)) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent != null) {
                    liveBattery = parseBatteryIntent(intent)
                }
            }
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        onDispose { context.unregisterReceiver(receiver) }
    }

    val dao = ChargingDatabase.get(context).chargingSessionDao()
    val sessions by dao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val active = sessions.firstOrNull { it.status == ChargingSessionEntity.STATUS_CHARGING }
    val completed = sessions.filter { it.status != ChargingSessionEntity.STATUS_CHARGING }

    var liveDurationSeconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(active?.id, active?.startElapsedRealtime) {
        if (active != null) {
            while (true) {
                liveDurationSeconds = max(0L, (SystemClock.elapsedRealtime() - active.startElapsedRealtime) / 1000L)
                delay(1000L)
            }
        } else {
            liveDurationSeconds = 0L
        }
    }

    val filteredStatsSessions = remember(completed, selectedRange) {
        val cutoff = when (selectedRange) {
            StatRange.TODAY -> startOfTodayMillis()
            StatRange.WEEK -> System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
            StatRange.MONTH -> System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        }
        completed.filter { it.startedAt >= cutoff }
    }

    val totalDurationSec = filteredStatsSessions.sumOf { it.durationSeconds ?: 0L }
    val sessionCount = filteredStatsSessions.size
    val lowestStartPercent = filteredStatsSessions.minOfOrNull { it.startPercent }
    val highestEndPercent = filteredStatsSessions.mapNotNull { it.endPercent }.maxOrNull()

    val colorScheme = if (isDarkTheme) TealDarkColorScheme else TealLightColorScheme

    MaterialTheme(colorScheme = colorScheme) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. HERO HEADER CARD
                item {
                    HeroDashboardHeader(
                        liveBattery = liveBattery,
                        activeSession = active,
                        liveDurationSeconds = liveDurationSeconds,
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = {
                            val next = !isDarkTheme
                            isDarkTheme = next
                            uiPrefs.edit().putBoolean("is_dark_theme", next).apply()
                        }
                    )
                }

                // 2. PENGATURAN ALARM PERSENTASE PENGISIAN
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Alarm Target Pengisian",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (alarmEnabled)
                                            "Berbunyi saat mencapai ${alarmTargetSlider.roundToInt()}% • Nada: $alarmToneTitle"
                                        else
                                            "Nonaktif (Notifikasi 80% & 100% tetap aktif)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = alarmEnabled,
                                    onCheckedChange = { checked ->
                                        alarmEnabled = checked
                                        monitorPrefs.edit()
                                            .putBoolean(ChargingMonitorService.KEY_ALARM_ENABLED, checked)
                                            .commit()
                                        context.startService(
                                            Intent(context, ChargingMonitorService::class.java).apply {
                                                action = ChargingMonitorService.ACTION_REFRESH_ALARM_CONFIG
                                            }
                                        )
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }

                            if (alarmEnabled) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Target: ${alarmTargetSlider.roundToInt()}%",
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val stopIntent = Intent(context, ChargingMonitorService::class.java).apply {
                                                action = ChargingMonitorService.ACTION_STOP_ALARM
                                            }
                                            context.startService(stopIntent)
                                        },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.primary
                                        )
                                    ) {
                                        Text("Matikan Alarm", style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val currentUriStr = monitorPrefs.getString(ChargingMonitorService.KEY_ALARM_URI, null)
                                            val existingUri = if (!currentUriStr.isNullOrEmpty()) {
                                                Uri.parse(currentUriStr)
                                            } else {
                                                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                                            }
                                            val pickerIntent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Pilih Nada Alarm Pengisian")
                                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
                                            }
                                            ringtonePickerLauncher.launch(pickerIntent)
                                        },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.primary
                                        )
                                    ) {
                                        Text("Ganti Nada", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Slider(
                                    value = alarmTargetSlider,
                                    onValueChange = { alarmTargetSlider = it },
                                    onValueChangeFinished = {
                                        monitorPrefs.edit()
                                            .putInt(ChargingMonitorService.KEY_ALARM_PERCENT, alarmTargetSlider.roundToInt())
                                            .commit()
                                        context.startService(
                                            Intent(context, ChargingMonitorService::class.java).apply {
                                                action = ChargingMonitorService.ACTION_REFRESH_ALARM_CONFIG
                                            }
                                        )
                                    },
                                    valueRange = 50f..100f,
                                    steps = 49,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }
                    }
                }

                // 3. STATISTIK (HARIAN, 7 HARI, 30 HARI)
                item {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Statistik",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatRange.entries.forEach { range ->
                                    FilterChip(
                                        selected = selectedRange == range,
                                        onClick = { selectedRange = range },
                                        label = { Text(range.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatGridBox(
                                title = "Total durasi charging",
                                value = formatShortDuration(totalDurationSec),
                                modifier = Modifier.weight(1f)
                            )
                            StatGridBox(
                                title = "Jumlah charging",
                                value = "$sessionCount kali",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatGridBox(
                                title = "Baterai awal",
                                value = lowestStartPercent?.let { "$it%" } ?: "-",
                                modifier = Modifier.weight(1f)
                            )
                            StatGridBox(
                                title = "Baterai akhir",
                                value = highestEndPercent?.let { "$it%" } ?: "-",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 4. HEADER RIWAYAT CHARGING
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Riwayat charging terbaru",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${completed.size} sesi",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (completed.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Text(
                                text = "Belum ada riwayat pengisian daya selesai dalam 30 hari terakhir.",
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(completed, key = { it.id }) { session ->
                        SessionCard(
                            session = session,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroDashboardHeader(
    liveBattery: LiveBatteryUiState,
    activeSession: ChargingSessionEntity?,
    liveDurationSeconds: Long,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val heroTopColor = Color(0xFF132226)
    val heroBottomColor = Color(0xFF0E171A)
    val heroCardColor = Color(0xFF1A2B30)
    val tealAccent = Color(0xFF4DB6AC)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
            .background(Brush.verticalGradient(listOf(heroTopColor, heroBottomColor)))
            .padding(16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Charging Monitor",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    onClick = onToggleTheme,
                    shape = RoundedCornerShape(20.dp),
                    color = heroCardColor
                ) {
                    Text(
                        text = if (isDarkTheme) "☀️ Terang" else "🌙 Gelap",
                        color = tealAccent,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "BATTERY LEVEL",
                    color = Color(0xFF90A4AE),
                    style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 1.2.sp
                )
                Text(
                    text = "${liveBattery.percent}%",
                    color = Color.White,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (liveBattery.isCharging) Color(0xFF1B4D3E) else Color(0xFF263238)
                ) {
                    Text(
                        text = if (liveBattery.isCharging) "Charging" else "Standby",
                        color = if (liveBattery.isCharging) Color(0xFF69F0AE) else Color(0xFFB0BEC5),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = liveBattery.powerSource,
                    color = Color(0xFFB0BEC5),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HeroMetricCard(
                    label = "Mulai charging",
                    value = activeSession?.let { formatTimeOnly(it.startedAt) } ?: "--:--:--",
                    subtext = activeSession?.let { "Battery ${it.startPercent}%" } ?: "Belum terhubung",
                    cardColor = heroCardColor,
                    modifier = Modifier.weight(1f)
                )
                HeroMetricCard(
                    label = "Durasi berjalan",
                    value = if (activeSession != null) formatClockDuration(liveDurationSeconds) else "00:00:00",
                    subtext = if (activeSession != null) formatVerboseDuration(liveDurationSeconds) else "Menunggu charger",
                    cardColor = heroCardColor,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HeroMetricCard(
                    label = "Suhu baterai",
                    value = liveBattery.temperatureC?.let { String.format(Locale.US, "%.1f°C", it) } ?: "-",
                    subtext = when {
                        (liveBattery.temperatureC ?: 0f) >= 42f -> "Suhu Tinggi"
                        (liveBattery.temperatureC ?: 0f) > 0f -> "Suhu Normal"
                        else -> "Sensor N/A"
                    },
                    cardColor = heroCardColor,
                    modifier = Modifier.weight(1f)
                )
                HeroMetricCard(
                    label = "Tegangan baterai",
                    value = liveBattery.voltageMv?.let { "$it mV" } ?: "-",
                    subtext = if (liveBattery.isCharging) "Arus Masuk Aktif" else "Siaga",
                    cardColor = heroCardColor,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HeroMetricCard(
    label: String,
    value: String,
    subtext: String,
    cardColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = cardColor
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                color = Color(0xFF90A4AE),
                style = MaterialTheme.typography.labelMedium
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtext,
                color = Color(0xFF80CBC4),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun StatGridBox(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SessionCard(
    session: ChargingSessionEntity,
    modifier: Modifier = Modifier
) {
    val startTimeStr = formatTimeOnly(session.startedAt)
    val endTimeStr = session.endedAt?.let { formatTimeOnly(it) } ?: "-"
    val deltaPercent = if (session.endPercent != null) session.endPercent - session.startPercent else null
    val isCompleted = session.status == ChargingSessionEntity.STATUS_COMPLETED

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatLongDate(session.startedAt),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isCompleted)
                        MaterialTheme.colorScheme.secondaryContainer
                    else
                        MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = if (isCompleted) "Selesai" else session.status,
                        color = if (isCompleted)
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$startTimeStr → $endTimeStr",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = session.durationSeconds?.let(::formatCompactDuration) ?: "-",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${session.startPercent}% → ${session.endPercent?.let { "$it%" } ?: "-"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (deltaPercent != null) {
                    Text(
                        text = if (deltaPercent >= 0) "+$deltaPercent%" else "$deltaPercent%",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Suhu: ${session.startTemperatureC?.let { "$it °C" } ?: "-"} → ${session.endTemperatureC?.let { "$it °C" } ?: "-"}  •  Tegangan: ${session.startVoltageMv?.let { "$it mV" } ?: "-"} → ${session.endVoltageMv?.let { "$it mV" } ?: "-"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun readLiveBattery(context: Context): LiveBatteryUiState {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    return if (intent != null) parseBatteryIntent(intent) else LiveBatteryUiState()
}

private fun parseBatteryIntent(intent: Intent): LiveBatteryUiState {
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    val percent = if (level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) else 0
    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL
    val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
    val source = when (plugged) {
        BatteryManager.BATTERY_PLUGGED_AC -> "AC Power Connected"
        BatteryManager.BATTERY_PLUGGED_USB -> "USB Power Connected"
        BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless Charging"
        else -> "Not Charging"
    }
    val temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
    val volt = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
    return LiveBatteryUiState(
        percent = percent,
        isCharging = isCharging,
        powerSource = source,
        temperatureC = if (temp >= 0) temp / 10f else null,
        voltageMv = volt.takeIf { it > 0 }
    )
}

private fun startOfTodayMillis(): Long {
    return Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun formatLongDate(timestamp: Long): String =
    SimpleDateFormat("dd MMMM yyyy", Locale("id", "ID")).format(Date(timestamp))

private fun formatTimeOnly(timestamp: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale("id", "ID")).format(Date(timestamp))

private fun formatClockDuration(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}

private fun formatVerboseDuration(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "$h jam $m menit $s detik" else "$m menit $s detik"
}

private fun formatShortDuration(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return String.format(Locale.US, "%02dj %02dm", h, m)
}

private fun formatCompactDuration(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "${h}j ${m}m ${s}s" else "${m}m ${s}s"
}
