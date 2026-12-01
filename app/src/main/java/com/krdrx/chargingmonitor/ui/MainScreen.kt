package com.krdrx.chargingmonitor.ui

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krdrx.chargingmonitor.data.ChargingDatabase
import com.krdrx.chargingmonitor.data.ChargingSessionEntity
import androidx.compose.ui.platform.LocalContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val dao = ChargingDatabase.get(context).chargingSessionDao()
    val sessions by dao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val active = sessions.firstOrNull { it.status == ChargingSessionEntity.STATUS_CHARGING }
    val completed = sessions.filter { it.status != ChargingSessionEntity.STATUS_CHARGING }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text("Charging Monitor", style = MaterialTheme.typography.headlineMedium)
                    Text("Pencatatan pengisian daya tersimpan di perangkat.")
                }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(if (active != null) "Sedang mengisi daya" else "Tidak sedang mengisi daya",
                                style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(6.dp))
                            Text(active?.let { "Mulai: ${formatDate(it.startedAt)}" } ?: "Sesi aktif akan muncul saat charger terdeteksi.")
                            active?.let {
                                Text("Baterai saat mulai: ${it.startPercent}%")
                                Text("Suhu awal: ${it.startTemperatureC?.let { value -> "${value} °C" } ?: "-"}")
                                Text("Tegangan awal: ${it.startVoltageMv?.let { value -> "${value} mV" } ?: "-"}")
                            }
                        }
                    }
                }
                item {
                    Text("Riwayat pengisian", style = MaterialTheme.typography.titleLarge)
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
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(formatDate(session.startedAt), style = MaterialTheme.typography.titleMedium)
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

private fun formatDate(timestamp: Long): String =
    SimpleDateFormat("dd-MM-yyyy | HH:mm:ss", Locale("id", "ID")).format(Date(timestamp))

private fun formatDuration(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val remainingSeconds = seconds % 60
    return "${hours}j ${minutes}m ${remainingSeconds}d"
}
