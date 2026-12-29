package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ControlMode(val labelEs: String, val subtitleEs: String) {
    BUTTONS("Botones táctiles", "Izq / Der + freno y salto precisos"),
    SLIDER("Manubrio deslizable", "Arrastrá para dirección analógica suave"),
    TILT("Giroscopio", "Incliná el teléfono para doblar"),
}

@Keep
@IgnoreExtraProperties
data class RiderProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Rider AR",
    val countryCode: String = "AR",
    val bikeFrameId: String = "frame_enduro_alu",
    val bikeForkId: String = "fork_dual_180",
    val bikeBrakesId: String = "brakes_hydro_2p",
    val bikeWheelsId: String = "wheels_dh_29",
    val bikeCockpitId: String = "cockpit_alloy_780",
    val bikeLiveryId: String = "livery_sol_patagonia",
    val bestRankPoints: Long = 0L,
    val totalRuns: Long = 0L,
    val coins: Long = 1500L,
    val controlMode: String = "BUTTONS",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun safeControlMode(): ControlMode =
        enumValues<ControlMode>().firstOrNull { it.name == controlMode } ?: ControlMode.BUTTONS
}

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val riderName: String = "",
    val countryCode: String = "AR",
    val trackId: String = "villa_31",
    val bikeLabel: String = "",
    val timeMs: Long = 0L,
    val maxSpeedKmh: Long = 0L,
    val airTimeMs: Long = 0L,
    val crashes: Long = 0L,
    val score: Long = 0L,
    val liveryHex: String = "#FFB703",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RaceRoom(
    @DocumentId val id: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val name: String = "",
    val trackId: String = "villa_31",
    val status: String = "waiting",
    val maxPlayers: Long = 6L,
    val memberUids: List<String> = emptyList(),
    val playerCount: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RacerState(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val userId: String = "",
    val riderName: String = "",
    val liveryHex: String = "#FFB703",
    val progress: Double = 0.0,
    val lateralOffset: Double = 0.0,
    val altitude: Double = 0.0,
    val speedKmh: Long = 0L,
    val elapsedMs: Long = 0L,
    val airborne: Boolean = false,
    val finished: Boolean = false,
    val speaking: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class VoiceClip(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val audioEncoding: String = "mulaw8k",
    val durationMs: Long = 0L,
    val audioBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)
