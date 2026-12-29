package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cerroBravoDataStore: DataStore<Preferences> by preferencesDataStore(name = "cerro_bravo_local")

data class LocalTrackRecord(
    val trackId: String,
    val bestTimeMs: Long,
    val maxSpeedKmh: Int,
    val bestScore: Int,
    val airTimeMs: Long,
    val crashes: Int,
)

class LocalProgressStore(private val context: Context) {

    private val keyName = stringPreferencesKey("rider_name")
    private val keyCoins = longPreferencesKey("coins")
    private val keyTotalRuns = longPreferencesKey("total_runs")
    private val keyRankPoints = longPreferencesKey("rank_points")
    private val keyControlMode = stringPreferencesKey("control_mode")
    private val keyFrame = stringPreferencesKey("part_frame")
    private val keyFork = stringPreferencesKey("part_fork")
    private val keyBrakes = stringPreferencesKey("part_brakes")
    private val keyWheels = stringPreferencesKey("part_wheels")
    private val keyCockpit = stringPreferencesKey("part_cockpit")
    private val keyLivery = stringPreferencesKey("part_livery")

    private fun bestTimeKey(trackId: String) = longPreferencesKey("pb_time_$trackId")
    private fun bestSpeedKey(trackId: String) = intPreferencesKey("pb_speed_$trackId")
    private fun bestScoreKey(trackId: String) = intPreferencesKey("pb_score_$trackId")
    private fun bestAirKey(trackId: String) = longPreferencesKey("pb_air_$trackId")
    private fun bestCrashesKey(trackId: String) = intPreferencesKey("pb_crashes_$trackId")

    val profileFlow: Flow<RiderProfile> = context.cerroBravoDataStore.data.map { prefs ->
        RiderProfile(
            id = "local_rider",
            userId = "local_rider",
            displayName = prefs[keyName] ?: "Rider AR",
            countryCode = "AR",
            bikeFrameId = prefs[keyFrame] ?: "frame_enduro_alu",
            bikeForkId = prefs[keyFork] ?: "fork_pro_203",
            bikeBrakesId = prefs[keyBrakes] ?: "brakes_hydro_2p",
            bikeWheelsId = prefs[keyWheels] ?: "wheels_dh_29",
            bikeCockpitId = prefs[keyCockpit] ?: "cockpit_alloy_780",
            bikeLiveryId = prefs[keyLivery] ?: "livery_sol_patagonia",
            bestRankPoints = prefs[keyRankPoints] ?: 0L,
            totalRuns = prefs[keyTotalRuns] ?: 0L,
            coins = prefs[keyCoins] ?: 1800L,
            controlMode = prefs[keyControlMode] ?: "BUTTONS",
        )
    }

    val recordsFlow: Flow<Map<String, LocalTrackRecord>> = context.cerroBravoDataStore.data.map { prefs ->
        buildMap {
            for (track in GameCatalog.tracks) {
                val time = prefs[bestTimeKey(track.id)] ?: continue
                put(
                    track.id,
                    LocalTrackRecord(
                        trackId = track.id,
                        bestTimeMs = time,
                        maxSpeedKmh = prefs[bestSpeedKey(track.id)] ?: 0,
                        bestScore = prefs[bestScoreKey(track.id)] ?: 0,
                        airTimeMs = prefs[bestAirKey(track.id)] ?: 0L,
                        crashes = prefs[bestCrashesKey(track.id)] ?: 0,
                    )
                )
            }
        }
    }

    suspend fun equipPart(part: BikePart, newCoins: Long?) {
        context.cerroBravoDataStore.edit { prefs ->
            when (part.category) {
                PartCategory.FRAME -> prefs[keyFrame] = part.id
                PartCategory.FORK -> prefs[keyFork] = part.id
                PartCategory.BRAKES -> prefs[keyBrakes] = part.id
                PartCategory.WHEELS -> prefs[keyWheels] = part.id
                PartCategory.COCKPIT -> prefs[keyCockpit] = part.id
                PartCategory.LIVERY -> prefs[keyLivery] = part.id
            }
            if (newCoins != null) {
                prefs[keyCoins] = newCoins.coerceAtLeast(0L)
            }
        }
    }

    suspend fun saveSettings(displayName: String, controlMode: ControlMode) {
        val clean = displayName.trim().take(24).ifBlank { "Rider AR" }
        context.cerroBravoDataStore.edit { prefs ->
            prefs[keyName] = clean
            prefs[keyControlMode] = controlMode.name
        }
    }

    suspend fun recordRun(
        trackId: String,
        timeMs: Long,
        maxSpeedKmh: Int,
        airTimeMs: Long,
        crashes: Int,
        score: Int,
        coinsEarned: Long,
    ): Boolean {
        var isNewPB = false
        context.cerroBravoDataStore.edit { prefs ->
            val currentCoins = prefs[keyCoins] ?: 1800L
            val currentRuns = prefs[keyTotalRuns] ?: 0L
            val currentRank = prefs[keyRankPoints] ?: 0L
            prefs[keyCoins] = currentCoins + coinsEarned.coerceAtLeast(0L)
            prefs[keyTotalRuns] = currentRuns + 1L
            prefs[keyRankPoints] = currentRank + (score / 10L).coerceAtLeast(0L)

            val prevBest = prefs[bestTimeKey(trackId)] ?: Long.MAX_VALUE
            if (timeMs in 4000L until prevBest) {
                isNewPB = true
                prefs[bestTimeKey(trackId)] = timeMs
                prefs[bestSpeedKey(trackId)] = maxSpeedKmh
                prefs[bestScoreKey(trackId)] = score
                prefs[bestAirKey(trackId)] = airTimeMs
                prefs[bestCrashesKey(trackId)] = crashes
            }
        }
        return isNewPB
    }
}
