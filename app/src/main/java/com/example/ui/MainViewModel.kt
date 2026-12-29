package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BikePart
import com.example.data.ControlMode
import com.example.data.GameCatalog
import com.example.data.LocalProgressStore
import com.example.data.LocalTrackRecord
import com.example.data.PartCategory
import com.example.data.RiderProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(
    private val progressStore: LocalProgressStore,
) : ViewModel() {

    private val _selectedTrackId = MutableStateFlow("barrio_guemes")
    val selectedTrackId: StateFlow<String> = _selectedTrackId.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _lastRunSummary = MutableStateFlow<Pair<Boolean, Long>?>(null) // (isPB, coinsEarned)
    val lastRunSummary: StateFlow<Pair<Boolean, Long>?> = _lastRunSummary.asStateFlow()

    val profileState: StateFlow<RiderProfile> = progressStore.profileFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = RiderProfile(
                id = "local_rider",
                userId = "local_rider",
                displayName = "Rider AR",
                coins = 1800L,
            ),
        )

    val recordsState: StateFlow<Map<String, LocalTrackRecord>> = progressStore.recordsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyMap(),
        )

    fun selectTrack(trackId: String) {
        _selectedTrackId.value = trackId
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun equipPart(part: BikePart) {
        val currentProfile = profileState.value
        val currentlyEquipped = when (part.category) {
            PartCategory.FRAME -> currentProfile.bikeFrameId
            PartCategory.FORK -> currentProfile.bikeForkId
            PartCategory.BRAKES -> currentProfile.bikeBrakesId
            PartCategory.WHEELS -> currentProfile.bikeWheelsId
            PartCategory.COCKPIT -> currentProfile.bikeCockpitId
            PartCategory.LIVERY -> currentProfile.bikeLiveryId
        }
        if (currentlyEquipped == part.id) return

        val remainingCoins = currentProfile.coins - part.priceCoins.toLong()
        if (part.priceCoins > 0 && remainingCoins < 0L) {
            _statusBanner.value = "Necesitás ${part.priceCoins} créditos para equipar ${part.name}."
            return
        }
        viewModelScope.launch {
            progressStore.equipPart(
                part = part,
                newCoins = if (part.priceCoins > 0) remainingCoins else null,
            )
            _statusBanner.value = "${part.name} equipado en tu bici."
        }
    }

    fun saveRiderSettings(displayName: String, controlMode: ControlMode) {
        viewModelScope.launch {
            progressStore.saveSettings(displayName, controlMode)
            _statusBanner.value = "Configuración guardada."
        }
    }

    fun submitRunResult(
        trackId: String,
        timeMs: Long,
        maxSpeedKmh: Int,
        airTimeMs: Long,
        crashes: Int,
        score: Int,
    ) {
        val coinsEarned = (250L + (score / 25L)).coerceIn(200L, 1200L)
        viewModelScope.launch {
            val isNewPb = progressStore.recordRun(
                trackId = trackId,
                timeMs = timeMs,
                maxSpeedKmh = maxSpeedKmh,
                airTimeMs = airTimeMs,
                crashes = crashes,
                score = score,
                coinsEarned = coinsEarned,
            )
            _lastRunSummary.value = isNewPb to coinsEarned
        }
    }

    fun clearRunSummary() {
        _lastRunSummary.value = null
    }
}
