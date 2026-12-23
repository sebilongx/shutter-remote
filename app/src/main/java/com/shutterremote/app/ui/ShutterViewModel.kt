package com.shutterremote.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shutterremote.app.bluetooth.HidConnectionStatus
import com.shutterremote.app.bluetooth.HidControllerState
import com.shutterremote.app.bluetooth.HidShutterController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class ShutterMode {
    SINGLE,
    TIMELAPSE
}

data class ShutterUiState(
    val hidState: HidControllerState = HidControllerState(),
    val mode: ShutterMode = ShutterMode.SINGLE,
    val timerSeconds: Int = 0,          // 0, 3, 5, 10
    val intervalSeconds: Int = 5,       // 1..300
    val shotLimit: Int = 0,             // 0 = unlimited
    val countdownRemaining: Int? = null,
    val isTimelapseRunning: Boolean = false,
    val shotsTaken: Int = 0,
    val sessionShots: Int = 0,
    val nextShotProgress: Float = 0f,
    val nextShotRemainingSec: Int = 0,
    val elapsedSeconds: Int = 0,
    val shutterPulseId: Long = 0L,
    val countdownTickId: Long = 0L,
    val mirrorVolumeKey: Boolean = true,
    val toastMessage: String? = null
) {
    val isConnected: Boolean
        get() = hidState.status == HidConnectionStatus.CONNECTED

    val isBusy: Boolean
        get() = countdownRemaining != null || isTimelapseRunning
}

private data class SessionState(
    val mode: ShutterMode = ShutterMode.SINGLE,
    val timerSeconds: Int = 0,
    val intervalSeconds: Int = 5,
    val shotLimit: Int = 0,
    val countdownRemaining: Int? = null,
    val isTimelapseRunning: Boolean = false,
    val shotsTaken: Int = 0,
    val sessionShots: Int = 0,
    val nextShotProgress: Float = 0f,
    val nextShotRemainingSec: Int = 0,
    val elapsedSeconds: Int = 0,
    val shutterPulseId: Long = 0L,
    val countdownTickId: Long = 0L,
    val mirrorVolumeKey: Boolean = true,
    val toastMessage: String? = null
)

class ShutterViewModel(application: Application) : AndroidViewModel(application) {

    private val controller = HidShutterController(application.applicationContext)
    private val sessionState = MutableStateFlow(SessionState())

    private var activeJob: Job? = null
    private var elapsedJob: Job? = null

    val uiState: StateFlow<ShutterUiState> = combine(
        controller.state,
        sessionState
    ) { hid, session ->
        ShutterUiState(
            hidState = hid,
            mode = session.mode,
            timerSeconds = session.timerSeconds,
            intervalSeconds = session.intervalSeconds,
            shotLimit = session.shotLimit,
            countdownRemaining = session.countdownRemaining,
            isTimelapseRunning = session.isTimelapseRunning,
            shotsTaken = session.shotsTaken,
            sessionShots = session.sessionShots,
            nextShotProgress = session.nextShotProgress,
            nextShotRemainingSec = session.nextShotRemainingSec,
            elapsedSeconds = session.elapsedSeconds,
            shutterPulseId = session.shutterPulseId,
            countdownTickId = session.countdownTickId,
            mirrorVolumeKey = session.mirrorVolumeKey,
            toastMessage = session.toastMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ShutterUiState()
    )

    init {
        controller.start()

        // Automatically stop any active timer or timelapse if Bluetooth disconnects
        viewModelScope.launch {
            controller.state.collect { hid ->
                if (hid.status != HidConnectionStatus.CONNECTED &&
                    (sessionState.value.countdownRemaining != null || sessionState.value.isTimelapseRunning)
                ) {
                    cancelActiveOperation("Koneksi terputus — sesi dihentikan.")
                }
            }
        }
    }

    fun onPermissionsUpdated() {
        controller.start()
    }

    fun refreshDevices() {
        controller.refreshPairedDevices()
    }

    fun connectDevice(address: String) {
        controller.connectToDevice(address)
    }

    fun disconnectDevice() {
        cancelActiveOperation()
        controller.disconnectCurrent()
    }

    fun setMode(mode: ShutterMode) {
        if (sessionState.value.isTimelapseRunning || sessionState.value.countdownRemaining != null) {
            return
        }
        sessionState.update { it.copy(mode = mode) }
    }

    fun setTimerSeconds(seconds: Int) {
        if (sessionState.value.countdownRemaining != null || sessionState.value.isTimelapseRunning) {
            return
        }
        sessionState.update { it.copy(timerSeconds = seconds.coerceIn(0, 60)) }
    }

    fun setIntervalSeconds(seconds: Int) {
        if (sessionState.value.isTimelapseRunning) return
        sessionState.update { it.copy(intervalSeconds = seconds.coerceIn(1, 300)) }
    }

    fun setShotLimit(limit: Int) {
        if (sessionState.value.isTimelapseRunning) return
        sessionState.update { it.copy(shotLimit = limit.coerceIn(0, 999)) }
    }

    fun toggleMirrorVolumeKey() {
        sessionState.update { it.copy(mirrorVolumeKey = !it.mirrorVolumeKey) }
    }

    fun clearToast() {
        sessionState.update { it.copy(toastMessage = null) }
    }

    fun onShutterPressed() {
        val current = uiState.value
        if (!current.isConnected) {
            sessionState.update {
                it.copy(toastMessage = "Hubungkan ke HP target dulu lewat Bluetooth.")
            }
            return
        }

        // If already counting down or running timelapse, pressing main button stops it
        if (current.isBusy) {
            cancelActiveOperation(
                if (current.isTimelapseRunning) {
                    "Timelapse dihentikan (${current.shotsTaken} jepretan)."
                } else {
                    "Timer dibatalkan."
                }
            )
            return
        }

        when (current.mode) {
            ShutterMode.SINGLE -> startSingleShot(current.timerSeconds)
            ShutterMode.TIMELAPSE -> startTimelapse(
                initialDelaySec = current.timerSeconds,
                intervalSec = current.intervalSeconds,
                limit = current.shotLimit
            )
        }
    }

    fun onPhysicalVolumeUpPressed(): Boolean {
        val current = uiState.value
        if (!current.mirrorVolumeKey || !current.isConnected) return false
        onShutterPressed()
        return true
    }

    private fun startSingleShot(timerSec: Int) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            if (timerSec > 0) {
                runCountdown(timerSec)
            }
            fireShutterOnce(countForTimelapse = false)
        }
    }

    private fun startTimelapse(initialDelaySec: Int, intervalSec: Int, limit: Int) {
        activeJob?.cancel()
        elapsedJob?.cancel()

        sessionState.update {
            it.copy(
                isTimelapseRunning = true,
                shotsTaken = 0,
                nextShotProgress = 0f,
                nextShotRemainingSec = intervalSec,
                elapsedSeconds = 0
            )
        }

        elapsedJob = viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                sessionState.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
            }
        }

        activeJob = viewModelScope.launch {
            if (initialDelaySec > 0) {
                runCountdown(initialDelaySec)
            }

            while (isActive) {
                val fired = fireShutterOnce(countForTimelapse = true)
                if (!fired) {
                    cancelActiveOperation("Gagal mengirim sinyal shutter.")
                    return@launch
                }

                val taken = sessionState.value.shotsTaken
                if (limit > 0 && taken >= limit) {
                    elapsedJob?.cancel()
                    sessionState.update {
                        it.copy(
                            isTimelapseRunning = false,
                            countdownRemaining = null,
                            nextShotProgress = 1f,
                            nextShotRemainingSec = 0,
                            toastMessage = "Timelapse selesai ($taken jepretan)!"
                        )
                    }
                    return@launch
                }

                // Wait for interval with smooth progress updates
                val totalMs = intervalSec * 1_000L
                val tickMs = 50L
                var elapsedMs = 0L
                while (elapsedMs < totalMs && isActive) {
                    val remainingMs = (totalMs - elapsedMs).coerceAtLeast(0L)
                    val remainingSec = ((remainingMs + 999L) / 1_000L).toInt()
                    sessionState.update {
                        it.copy(
                            nextShotProgress = (elapsedMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f),
                            nextShotRemainingSec = remainingSec
                        )
                    }
                    delay(tickMs)
                    elapsedMs += tickMs
                }
            }
        }
    }

    private suspend fun runCountdown(seconds: Int) {
        for (sec in seconds downTo 1) {
            sessionState.update {
                it.copy(
                    countdownRemaining = sec,
                    countdownTickId = it.countdownTickId + 1
                )
            }
            delay(1_000L)
        }
        sessionState.update { it.copy(countdownRemaining = null) }
    }

    private suspend fun fireShutterOnce(countForTimelapse: Boolean): Boolean {
        val ok = controller.triggerShutter()
        if (ok) {
            sessionState.update {
                it.copy(
                    shutterPulseId = it.shutterPulseId + 1,
                    sessionShots = it.sessionShots + 1,
                    shotsTaken = if (countForTimelapse) it.shotsTaken + 1 else it.shotsTaken
                )
            }
        } else {
            sessionState.update {
                it.copy(toastMessage = "Gagal mengirim sinyal. Cek koneksi Bluetooth.")
            }
        }
        return ok
    }

    fun cancelActiveOperation(message: String? = null) {
        activeJob?.cancel()
        activeJob = null
        elapsedJob?.cancel()
        elapsedJob = null
        sessionState.update {
            it.copy(
                countdownRemaining = null,
                isTimelapseRunning = false,
                nextShotProgress = 0f,
                nextShotRemainingSec = 0,
                toastMessage = message ?: it.toastMessage
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        cancelActiveOperation()
        controller.release()
    }
}
