package com.example.smartvehicledashboard.ui.gatt

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.smartvehicledashboard.AppConfig
import com.example.smartvehicledashboard.gatt.BleState
import com.example.smartvehicledashboard.gatt.GattUiState
import com.example.smartvehicledashboard.gatt.VehicleData
import com.example.smartvehicledashboard.ui.components.Banner
import com.example.smartvehicledashboard.ui.components.BigValue
import com.example.smartvehicledashboard.ui.components.InfoRow
import com.example.smartvehicledashboard.ui.components.LevelBar
import com.example.smartvehicledashboard.ui.components.Panel
import com.example.smartvehicledashboard.ui.components.RingGauge
import com.example.smartvehicledashboard.ui.components.RowDivider
import com.example.smartvehicledashboard.ui.components.SectionLabel
import com.example.smartvehicledashboard.ui.components.StatusChip
import com.example.smartvehicledashboard.ui.theme.Palette
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs

/** The GATT tab: the vehicle's battery and fuel, live over Bluetooth or from the server. */
@Composable
fun GattScreen(state: GattUiState, onRefresh: () -> Unit, onAllowBluetooth: () -> Unit) {
    val context = LocalContext.current
    val data = state.vehicle

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { StatusRow(state) }

        // Problems the driver can fix, with the fix as a button
        when (state.bleState) {
            BleState.NoPermission -> item {
                Banner(
                    "Bluetooth permission is needed to read the health unit.",
                    Palette.Warning, Icons.Filled.Bluetooth,
                    actionLabel = "Allow", onAction = onAllowBluetooth,
                )
            }
            BleState.BluetoothOff -> item {
                Banner(
                    "Bluetooth is off. Turn it on to get live readings.",
                    Palette.Warning, Icons.Filled.Bluetooth,
                    actionLabel = "Settings",
                    onAction = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                )
            }
            BleState.Unsupported -> item {
                Banner("This phone has no Bluetooth LE. Showing server data only.", Palette.TextMuted, Icons.Filled.Bluetooth)
            }
            else -> Unit
        }
        if (!state.isLive && !state.serverOnline && state.serverMessage != null) {
            item { Banner(state.serverMessage, Palette.Danger, Icons.Filled.CloudOff, actionLabel = "Retry", onAction = onRefresh) }
        }

        item { BatteryHero(data) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                FuelTile(data, Modifier.weight(1f))
                CurrentTile(data, Modifier.weight(1f))
            }
        }
        item { DetailsPanel(data) }
        item { SourcePanel(state, onRefresh) }
    }
}

@Composable
private fun StatusRow(state: GattUiState) {
    val bleColor = when (state.bleState) {
        BleState.Connected -> if (state.liveFresh) Palette.Success else Palette.Warning
        BleState.Scanning, BleState.Connecting -> Palette.Primary
        BleState.Stopped -> Palette.TextMuted
        else -> Palette.Warning
    }
    val bleText = if (state.bleState == BleState.Connected && !state.liveFresh) "Waiting for data" else state.bleState.label
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { StatusChip(bleText, bleColor, icon = Icons.Filled.Bluetooth) }
        item {
            if (state.serverOnline) {
                StatusChip("Server online", Palette.Success, icon = Icons.Filled.CloudDone)
            } else {
                StatusChip("Server offline", Palette.Danger, icon = Icons.Filled.CloudOff)
            }
        }
        item { StatusChip(AppConfig.VEHICLE_ID.replace('_', ' '), Palette.TextMuted) }
    }
}

@Composable
private fun BatteryHero(data: VehicleData?) {
    val soc = data?.soc
    val color = levelColor(soc)
    Panel(Modifier.fillMaxWidth(), padding = 20.dp) {
        SectionLabel("Battery", Icons.Filled.BatteryFull)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            RingGauge(fraction = soc?.let { (it / 100.0).toFloat() }, color = color, size = 150.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BigValue(soc?.let { "%.0f".format(Locale.US, it) } ?: "--", "%", size = 38)
                    Text("charge", color = Palette.TextMuted, style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.width(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                MiniStat("Voltage", data?.voltage?.let { "%.2f V".format(Locale.US, it) } ?: "--")
                MiniStat("Health", sohText(data), if (data?.soh != null && data.soh < 70) Palette.Warning else Palette.Text)
                MiniStat("State", data?.chargingStatus ?: "Unknown", chargingColor(data?.chargingStatus))
            }
        }
        if (data?.batteryAlert == "Low Battery") {
            Spacer(Modifier.height(14.dp))
            Banner("Battery is low", Palette.Danger, Icons.Filled.Warning)
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: Color = Palette.Text) {
    Column {
        Text(label, color = Palette.TextMuted, style = MaterialTheme.typography.labelMedium)
        Text(value, color = color, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun FuelTile(data: VehicleData?, modifier: Modifier) {
    val fuel = data?.fuelPercentage
    val color = levelColor(fuel?.toDouble())
    Panel(modifier) {
        SectionLabel("Fuel", Icons.Filled.LocalGasStation)
        Spacer(Modifier.height(10.dp))
        BigValue(fuel?.toString() ?: "--", "%", color = if (fuel == null) Palette.Text else color)
        Text(
            data?.fuelLitres?.let { "%.1f litres".format(Locale.US, it) } ?: "Litres unknown",
            color = Palette.TextMuted, style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(12.dp))
        LevelBar(fuel?.let { it / 100f }, color)
        if (data?.fuelAlert == "Low Fuel") {
            Spacer(Modifier.height(8.dp))
            Text("Low fuel", color = Palette.Danger, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun CurrentTile(data: VehicleData?, modifier: Modifier) {
    val amps = data?.current
    Panel(modifier) {
        SectionLabel("Current", Icons.Filled.Bolt)
        Spacer(Modifier.height(10.dp))
        BigValue(amps?.let { "%.2f".format(Locale.US, abs(it)) } ?: "--", "A")
        Text(
            data?.chargingStatus ?: "Unknown",
            color = chargingColor(data?.chargingStatus), style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            data?.minutesLeft?.let { "≈ ${formatMinutes(it)} left" } ?: "Time left: --",
            color = Palette.TextMuted, style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun DetailsPanel(data: VehicleData?) {
    Panel(Modifier.fillMaxWidth()) {
        SectionLabel("Battery details")
        Spacer(Modifier.height(6.dp))
        InfoRow("State of charge (SOC)", data?.soc?.let { "%.1f %%".format(Locale.US, it) } ?: "--")
        RowDivider()
        InfoRow("Depth of discharge (DOD)", data?.dod?.let { "%.1f %%".format(Locale.US, it) } ?: "--")
        RowDivider()
        InfoRow("State of health (SOH)", sohText(data))
        RowDivider()
        InfoRow("Battery alert", data?.batteryAlert ?: "--", alertColor(data?.batteryAlert))
        RowDivider()
        InfoRow("Fuel alert", data?.fuelAlert ?: "--", alertColor(data?.fuelAlert))
        if (data != null && data.soh != null && !data.sohMeasured) {
            Spacer(Modifier.height(6.dp))
            Text(
                "~ SOH is an estimate until the unit measures a full discharge.",
                color = Palette.TextMuted, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun SourcePanel(state: GattUiState, onRefresh: () -> Unit) {
    val data = state.vehicle
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionLabel("Data source")
                Spacer(Modifier.height(4.dp))
                Text(
                    when {
                        state.isLive -> "Live via Bluetooth"
                        data != null -> data.dataSource
                        else -> "No data yet"
                    },
                    color = if (state.isLive) Palette.Success else Palette.Text,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            OutlinedButton(onClick = onRefresh, enabled = !state.loading) {
                if (state.loading) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text("Refresh")
            }
        }
        Spacer(Modifier.height(8.dp))
        InfoRow("Last updated", formatTime(data?.lastUpdated))
        RowDivider()
        InfoRow("Upload", state.uploadStatus, if (state.uploadStatus.startsWith("Upload failed")) Palette.Danger else Palette.Text)
    }
}

// ---- Formatting --------------------------------------------------------

private fun levelColor(percent: Double?): Color = when {
    percent == null -> Palette.TextMuted
    percent <= AppConfig.LOW_PERCENT -> Palette.Danger
    percent <= 50 -> Palette.Warning
    else -> Palette.Success
}

private fun chargingColor(status: String?): Color = when (status) {
    "Charging" -> Palette.Success
    "Discharging" -> Palette.Warning
    "Idle" -> Palette.Primary
    else -> Palette.TextMuted
}

private fun alertColor(alert: String?): Color = when (alert) {
    "Normal" -> Palette.Success
    "Low Battery", "Low Fuel" -> Palette.Danger
    else -> Palette.TextMuted
}

/** "~80 %" while the SOH is still an estimate. */
private fun sohText(data: VehicleData?): String =
    data?.soh?.let { (if (data?.sohMeasured == true) "" else "~") + "$it %" } ?: "--"

private fun formatMinutes(minutes: Int): String =
    if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"

/** The server's ISO time as local "HH:mm:ss, dd MMM", or as given if it can't be read. */
private fun formatTime(iso: String?): String {
    if (iso.isNullOrBlank()) return "--"
    val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss.SSSX", "yyyy-MM-dd'T'HH:mm:ssX")
    for (pattern in patterns) {
        try {
            val date = SimpleDateFormat(pattern, Locale.US).parse(iso) ?: continue
            return SimpleDateFormat("HH:mm:ss, dd MMM", Locale.getDefault()).format(date)
        } catch (e: Exception) {
            // try the next pattern
        }
    }
    return iso
}
