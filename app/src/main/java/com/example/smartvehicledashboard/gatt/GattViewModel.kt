package com.example.smartvehicledashboard.gatt

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.smartvehicledashboard.AppConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Everything the GATT screen shows. */
data class GattUiState(
    val hasPermission: Boolean = false,
    val bleState: BleState = BleState.Stopped,
    val live: HealthReading? = null,
    val liveAtIso: String = "",
    /** A Bluetooth reading arrived within [AppConfig.LIVE_TIMEOUT_MS]. */
    val liveFresh: Boolean = false,
    val server: VehicleData? = null,
    val serverOnline: Boolean = false,
    /** Why the server couldn't be read, or null. */
    val serverMessage: String? = null,
    val loading: Boolean = false,
    val uploadStatus: String = "Not uploaded yet",
) {
    /** Live from Bluetooth when it's fresh, otherwise the server's latest. */
    val vehicle: VehicleData?
        get() = if (liveFresh && live != null) live.toVehicleData(AppConfig.VEHICLE_ID, liveAtIso) else server

    val isLive: Boolean get() = liveFresh && live != null
}

/**
 * Runs the GATT side for as long as the app is open, whichever tab is
 * showing: the Bluetooth link to the health unit, uploads to the server,
 * and reading the server every few seconds.
 */
class GattViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(GattUiState())
    val state: StateFlow<GattUiState> = _state.asStateFlow()

    private var liveAtMs = 0L
    private var lastUploadMs = 0L
    private var refreshJob: Job? = null

    private val ble = BleHealthClient(
        application,
        onState = { s -> _state.update { it.copy(bleState = s) } },
        onReading = ::onReading,
    )

    init {
        // Read the server, and keep "live" honest when Bluetooth goes quiet
        viewModelScope.launch {
            while (isActive) {
                refresh()
                delay(AppConfig.SERVER_POLL_MS)
            }
        }
        viewModelScope.launch {
            while (isActive) {
                val fresh = liveAtMs > 0 && SystemClock.elapsedRealtime() - liveAtMs <= AppConfig.LIVE_TIMEOUT_MS
                if (fresh != _state.value.liveFresh) _state.update { it.copy(liveFresh = fresh) }
                delay(1_000)
            }
        }
    }

    /** The screen asked for the Bluetooth permissions; [granted] is the answer. */
    fun onPermissionResult(granted: Boolean) {
        _state.update { it.copy(hasPermission = granted) }
        if (granted) {
            ble.start()
        } else {
            _state.update { it.copy(bleState = BleState.NoPermission) }
        }
    }

    /** Read the server now (also the Refresh button). */
    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            try {
                val data = ServerApi.fetchVehicleData()
                _state.update { it.copy(server = data, serverOnline = true, serverMessage = null) }
            } catch (e: Exception) {
                val message = e.message ?: "Can't reach the server"
                // Any reply from the server (even "no reading yet") means it is up
                _state.update {
                    it.copy(serverOnline = !message.startsWith("No connection"), serverMessage = message)
                }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    private fun onReading(reading: HealthReading) {
        val now = SystemClock.elapsedRealtime()
        liveAtMs = now
        _state.update { it.copy(live = reading, liveAtIso = nowIso(), liveFresh = true) }

        // Pass it on to the server every few seconds
        if (now - lastUploadMs >= AppConfig.UPLOAD_INTERVAL_MS) {
            lastUploadMs = now
            viewModelScope.launch {
                val error = ServerApi.uploadReading(reading)
                _state.update {
                    if (error == null) {
                        it.copy(uploadStatus = "Uploaded at ${clockTime()}", serverOnline = true)
                    } else {
                        it.copy(uploadStatus = "Upload failed: $error")
                    }
                }
            }
        }
    }

    override fun onCleared() {
        ble.stop()
    }

    private companion object {
        fun nowIso(): String =
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                .format(Date())

        fun clockTime(): String = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
    }
}
