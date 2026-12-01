package com.krdrx.chargingmonitor.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krdrx.chargingmonitor.data.ChargingDatabase
import com.krdrx.chargingmonitor.data.ChargingSessionEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TealLightColorScheme = lightColorScheme(
    primary = Color(0xFF00796B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB2DFDB),
    onPrimaryContainer = Color(0xFF00251A),
    secondary = Color(0xFF00897B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2F1),
    onSecondaryContainer = Color(0xFF003731),
    surfaceVariant = Color(0xFFE0F2F1),
    onSurfaceVariant = Color(0xFF1C3532),
    background = Color(0xFFF6FBF9),
    surface = Color(0xFFF6FBF9)
)

private val TealDarkColorScheme = darkColorScheme(
    primary = Color(0xFF4DB6AC),
    onPrimary = Color(0xFF003731),
    primaryContainer = Color(0xFF005047),
    onPrimaryContainer = Color(0xFFB2DFDB),
    secondary = Color(0xFF80CBC4),
    onSecondary = Color(0xFF003731),
    secondaryContainer = Color(0xFF103A35),
    onSecondaryContainer = Color(0xFFB2DFDB),
    surfaceVariant = Color(0xFF163531),
    onSurfaceVariant = Color(0xFFCCE8E3),
    background = Color(0xFF0E1514),
    surface = Color(0xFF0E1514)
)

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ui_prefs", Context.MODE_PRIVATE) }
    val systemDark = isSystemInDarkTheme()
    var isDarkTheme by remember {
        mutableStateOf(
            if (prefs.contains("is_dark_theme")) prefs.getBoolean("is_dark_theme", systemDark) else systemDark
        )
    }

    val dao = ChargingDatabase.get(context).chargingSessionDao()
    val sessions by dao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val active = sessions.firstOrNull { it.status == ChargingSessionEntity.STATUS_CHARGING }
    val completed = sessions.filter { it.status != ChargingSessionEntity.STATUS_CHARGING }

    val colorScheme = if (isDarkTheme) TealDarkColorScheme else TealLightColorScheme

    MaterialTheme(colorScheme = colorScheme) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Charging Monitor",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text("Pencatatan pengisian daya tersimpan di perangkat.")
                        }
                        FilledTonalButton(
                            onClick = {
                                val nextTheme = !isDarkTheme
                                isDarkTheme = nextTheme
                                prefs.edit().putBoolean("is_dark_theme", nextTheme).apply()
                            }
                        ) {
                            Text(if (isDarkTheme) "☀️ Terang" else "🌙 Gelap")
                        }
                    }
                }
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (active != null)
                                MaterialTheme.colorScheme.primaryContainer
                            else
                                MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(
                                text = if (active != null) "Sedang mengisi daya" else "Tidak sedang mengisi daya",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(active?.let { "Mulai: ${formatDateTime(it.startedAt)}" } ?: "Sesi aktif akan muncul saat charger terdeteksi.")
                            active?.let {
                                Text("Baterai saat mulai: ${it.startPercent}%")
                                Text("Suhu awal: ${it.startTemperatureC?.let { value -> "${value} °C" } ?: "-"}")
                                Text("Tegangan awal: ${it.startVoltageMv?.let { value -> "${value} mV" } ?: "-"}")
                            }
                        }
                    }
                }
                item {
                    Text(
                        text = "Riwayat pengisian",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text("${completed.size} sesi tercatat")
                }
                items(completed, key = { it.id }) { session ->
                    SessionCard(session)
                }
            }
        }
    }
}

@Composable
private fun SessionCard(session: ChargingSessionEntity) {
    val startTimeStr = formatTimeOnly(session.startedAt)
    val endTimeStr = session.endedAt?.let { formatTimeOnly(it) } ?: "-"

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                text = formatDateOnly(session.startedAt),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Waktu: $startTimeStr → $endTimeStr",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(4.dp))
            Text("Baterai: ${session.startPercent}% → ${session.endPercent?.let { "${it}%" } ?: "-"}")
            Text("Durasi: ${session.durationSeconds?.let(::formatDuration) ?: "Tidak tersedia"}")
            Text("Status: ${session.status}")
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Suhu: ${session.startTemperatureC?.let { "${it} °C" } ?: "-"} → ${session.endTemperatureC?.let { "${it} °C" } ?: "-"}")
            }
            Text("Tegangan: ${session.startVoltageMv?.let { "${it} mV" } ?: "-"} → ${session.endVoltageMv?.let { "${it} mV" } ?: "-"}")
        }
    }
}

private fun formatDateTime(timestamp: Long): String =
    SimpleDateFormat("dd-MM-yyyy | HH:mm:ss", Locale("id", "ID")).format(Date(timestamp))

private fun formatDateOnly(timestamp: Long): String =
    SimpleDateFormat("dd-MM-yyyy", Locale("id", "ID")).format(Date(timestamp))

private fun formatTimeOnly(timestamp: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale("id", "ID")).format(Date(timestamp))

private fun formatDuration(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val remainingSeconds = seconds % 60
    return "${hours}j ${minutes}m ${remainingSeconds}d"
}
