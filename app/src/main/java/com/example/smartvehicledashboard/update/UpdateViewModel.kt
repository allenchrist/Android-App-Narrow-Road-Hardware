package com.example.smartvehicledashboard.update

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.smartvehicledashboard.AppConfig
import com.example.smartvehicledashboard.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class UpdateUiState(
    /** A newer version, or null. */
    val available: UpdateInfo? = null,
    /** 0..1 while downloading, null otherwise. */
    val progress: Float? = null,
    /** Android needs "Allow from this source" turned on for this app first. */
    val needsPermission: Boolean = false,
    val message: String? = null,
    /** Hidden with ✕ until the next new version. */
    val dismissed: Boolean = false,
) {
    val showBanner: Boolean get() = available != null && !dismissed
}

/** Checks GitHub for a newer Drive Pulse and installs it when the driver taps Update. */
class UpdateViewModel(application: Application) : AndroidViewModel(application) {

    private val updater = AppUpdater(application)
    private val _state = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var downloadJob: Job? = null
    private var downloaded: File? = null
    private var downloadedVersion = 0

    init {
        if (updater.enabled) {
            viewModelScope.launch {
                while (true) {
                    check()
                    delay(AppConfig.UPDATE_CHECK_MS)
                }
            }
        }
    }

    private suspend fun check() {
        try {
            val found = updater.check(BuildConfig.VERSION_CODE) ?: return
            _state.update {
                if (it.available?.versionCode == found.versionCode) it
                else it.copy(available = found, dismissed = false, message = null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // No connection or GitHub busy: try again next time, quietly
        }
    }

    /** The Update button: download, then hand it to Android's installer. */
    fun update() {
        val info = _state.value.available ?: return
        if (downloadJob?.isActive == true) return

        if (!updater.canInstall()) {
            _state.update { it.copy(needsPermission = true, message = null) }
            updater.openInstallPermission()
            return
        }
        _state.update { it.copy(needsPermission = false, message = null) }

        // Already downloaded this version: install straight away
        downloaded?.takeIf { it.exists() && downloadedVersion == info.versionCode }?.let {
            install(it)
            return
        }

        downloadJob = viewModelScope.launch {
            _state.update { it.copy(progress = 0f) }
            try {
                val file = updater.download(info) { p -> _state.update { it.copy(progress = p) } }
                downloaded = file
                downloadedVersion = info.versionCode
                _state.update { it.copy(progress = null) }
                install(file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(progress = null, message = e.message ?: "Download failed") }
            }
        }
    }

    private fun install(file: File) {
        try {
            updater.install(file)
        } catch (e: Exception) {
            _state.update { it.copy(message = e.message ?: "Couldn't open the installer") }
        }
    }

    /** Back from the settings screen: carry on if the switch is now on. */
    fun onResume() {
        if (_state.value.needsPermission && updater.canInstall()) {
            _state.update { it.copy(needsPermission = false) }
            update()
        }
    }

    fun dismiss() {
        _state.update { it.copy(dismissed = true, message = null) }
    }
}
