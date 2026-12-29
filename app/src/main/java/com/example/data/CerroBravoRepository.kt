package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class CerroBravoRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Iniciá sesión con Google antes de acceder a la nube.")

    private fun Flow<*>.logAndRethrowFirestoreErrors(op: OperationType, path: String, expectedUid: String) = this

    // 1. Rider Profile & Garage
    fun observeProfile(userId: String): Flow<RiderProfile?> = flow {
        val docRef = db.collection("users").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(RiderProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureProfileExists(displayNameHint: String?): Result<RiderProfile> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                val parsed = existing.toObject(RiderProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (parsed != null) return Result.success(parsed)
            }
            val safeName = (displayNameHint?.trim().takeUnless { it.isNullOrBlank() } ?: "Rider_${uid.take(5)}")
                .take(30)
                .let { if (it.length < 2) "RiderAR" else it }
            val payload = mapOf(
                "userId" to uid,
                "displayName" to safeName,
                "countryCode" to "AR",
                "bikeFrameId" to "frame_enduro_alu",
                "bikeForkId" to "fork_dual_180",
                "bikeBrakesId" to "brakes_hydro_2p",
                "bikeWheelsId" to "wheels_dh_29",
                "bikeCockpitId" to "cockpit_alloy_780",
                "bikeLiveryId" to "livery_sol_patagonia",
                "bestRankPoints" to 0L,
                "totalRuns" to 0L,
                "coins" to 1500L,
                "controlMode" to "BUTTONS",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(RiderProfile(id = uid, userId = uid, displayName = safeName, coins = 1500L))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBikePart(part: BikePart, newCoins: Long? = null): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val fieldKey = when (part.category) {
                PartCategory.FRAME -> "bikeFrameId"
                PartCategory.FORK -> "bikeForkId"
                PartCategory.BRAKES -> "bikeBrakesId"
                PartCategory.WHEELS -> "bikeWheelsId"
                PartCategory.COCKPIT -> "bikeCockpitId"
                PartCategory.LIVERY -> "bikeLiveryId"
            }
            val updates = mutableMapOf<String, Any>(
                fieldKey to part.id,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (newCoins != null) {
                updates["coins"] = newCoins.coerceAtLeast(0L)
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRiderSettings(displayName: String, controlMode: ControlMode): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(30)
            require(cleanName.length >= 2) { "El apodo debe tener al menos 2 caracteres." }
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            docRef.update(
                mapOf(
                    "displayName" to cleanName,
                    "controlMode" to controlMode.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordCompletedRun(
        profile: RiderProfile,
        trackId: String,
        timeMs: Long,
        maxSpeedKmh: Int,
        airTimeMs: Long,
        crashes: Int,
        score: Int,
        coinsEarned: Long,
    ): Result<Boolean> {
        var path = "leaderboard/unknown"
        return try {
            val uid = requireUserId()
            val entryId = "${uid}_${trackId}"
            val lbRef = db.collection("leaderboard").document(entryId)
            path = lbRef.path
            val loadout = GameCatalog.resolveLoadout(profile)
            val safeTime = timeMs.coerceIn(5000L, 600000L)
            val safeSpeed = maxSpeedKmh.toLong().coerceIn(1L, 180L)
            val safeAir = airTimeMs.coerceIn(0L, 120000L)
            val safeCrashes = crashes.toLong().coerceIn(0L, 50L)
            val safeScore = score.toLong().coerceIn(0L, 50000L)

            val existingSnap = lbRef.get().await()
            var isNewPersonalBest = false
            if (!existingSnap.exists()) {
                isNewPersonalBest = true
                lbRef.set(
                    mapOf(
                        "userId" to uid,
                        "riderName" to profile.displayName.take(30).ifBlank { "RiderAR" },
                        "countryCode" to profile.countryCode.take(2).ifBlank { "AR" },
                        "trackId" to trackId,
                        "bikeLabel" to loadout.summaryLabel,
                        "timeMs" to safeTime,
                        "maxSpeedKmh" to safeSpeed,
                        "airTimeMs" to safeAir,
                        "crashes" to safeCrashes,
                        "score" to safeScore,
                        "liveryHex" to loadout.livery.primaryHex,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val prevTime = existingSnap.getLong("timeMs") ?: Long.MAX_VALUE
                if (safeTime < prevTime) {
                    isNewPersonalBest = true
                    lbRef.update(
                        mapOf(
                            "riderName" to profile.displayName.take(30).ifBlank { "RiderAR" },
                            "countryCode" to profile.countryCode.take(2).ifBlank { "AR" },
                            "bikeLabel" to loadout.summaryLabel,
                            "timeMs" to safeTime,
                            "maxSpeedKmh" to safeSpeed,
                            "airTimeMs" to safeAir,
                            "crashes" to safeCrashes,
                            "score" to safeScore,
                            "liveryHex" to loadout.livery.primaryHex,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }

            // Reward rider profile
            val userRef = db.collection("users").document(uid)
            userRef.update(
                mapOf(
                    "totalRuns" to FieldValue.increment(1L),
                    "coins" to FieldValue.increment(coinsEarned.coerceIn(0L, 10000L)),
                    "bestRankPoints" to FieldValue.increment((safeScore / 10L).coerceIn(0L, 5000L)),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(isNewPersonalBest)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // 2. Global Leaderboard
    fun observeLeaderboard(trackId: String): Flow<List<LeaderboardEntry>> = flow {
        val uid = requireUserId()
        val query = db.collection("leaderboard")
            .whereEqualTo("trackId", trackId)
            .limit(50)
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(LeaderboardEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.timeMs }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, "leaderboard")
                    }
                    throw error
                }
        )
    }

    // 3. Online Multiplayer Rooms
    fun observeRooms(): Flow<List<RaceRoom>> = flow {
        val uid = requireUserId()
        val query = db.collection("rooms")
            .whereIn("status", listOf("waiting", "countdown", "racing"))
            .limit(25)
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(RaceRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, "rooms")
                    }
                    throw error
                }
        )
    }

    suspend fun createRoom(roomName: String, trackId: String, hostName: String): Result<String> {
        var path = "rooms/new"
        return try {
            val uid = requireUserId()
            val cleanName = roomName.trim().take(40).ifBlank { "Sala ${GameCatalog.trackById(trackId).name}" }
            val safeHost = hostName.trim().take(30).let { if (it.length < 2) "RiderAR" else it }
            val roomId = "r_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            val docRef = db.collection("rooms").document(roomId)
            path = docRef.path
            docRef.set(
                mapOf(
                    "hostUid" to uid,
                    "hostName" to safeHost,
                    "name" to cleanName,
                    "trackId" to trackId,
                    "status" to "waiting",
                    "maxPlayers" to 6L,
                    "memberUids" to listOf(uid),
                    "playerCount" to 1L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinRoom(room: RaceRoom): Result<Unit> {
        val path = "rooms/${room.id}"
        return try {
            val uid = requireUserId()
            if (uid in room.memberUids) return Result.success(Unit)
            val newMembers = (room.memberUids + uid).distinct()
            if (newMembers.size > room.maxPlayers.toInt()) {
                return Result.failure(IllegalStateException("La sala está llena."))
            }
            db.collection("rooms").document(room.id).update(
                mapOf(
                    "memberUids" to newMembers,
                    "playerCount" to newMembers.size.toLong(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(room: RaceRoom): Result<Unit> {
        val path = "rooms/${room.id}"
        return try {
            val uid = requireUserId()
            if (room.hostUid == uid && room.memberUids.size <= 1) {
                db.collection("rooms").document(room.id).delete().await()
                return Result.success(Unit)
            }
            val remaining = room.memberUids.filterNot { it == uid }
            if (remaining.isEmpty()) {
                db.collection("rooms").document(room.id).delete().await()
            } else {
                db.collection("rooms").document(room.id).update(
                    mapOf(
                        "memberUids" to remaining,
                        "playerCount" to remaining.size.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun startRoomRace(roomId: String, status: String): Result<Unit> {
        val path = "rooms/$roomId"
        return try {
            requireUserId()
            db.collection("rooms").document(roomId).update(
                mapOf(
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeRoom(roomId: String): Flow<RaceRoom?> = flow {
        val uid = requireUserId()
        val ref = db.collection("rooms").document(roomId)
        emitAll(
            ref.snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(RaceRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, ref.path)
                    }
                    throw error
                }
        )
    }

    fun observeRoomRacers(roomId: String): Flow<List<RacerState>> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomId/racers"
        emitAll(
            db.collection("rooms").document(roomId).collection("racers")
                .whereEqualTo("roomId", roomId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RacerState::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.progress }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun publishRacerState(
        roomId: String,
        riderName: String,
        liveryHex: String,
        progress: Float,
        lateralOffset: Float,
        altitude: Float,
        speedKmh: Int,
        elapsedMs: Long,
        airborne: Boolean,
        finished: Boolean,
        speaking: Boolean,
    ): Result<Unit> {
        var path = "rooms/$roomId/racers/unknown"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("rooms").document(roomId).collection("racers").document(uid)
            path = docRef.path
            docRef.set(
                mapOf(
                    "roomId" to roomId,
                    "userId" to uid,
                    "riderName" to riderName.take(30).let { if (it.length < 2) "RiderAR" else it },
                    "liveryHex" to liveryHex.take(7).ifBlank { "#FFB703" },
                    "progress" to progress.toDouble().coerceIn(0.0, 1.0),
                    "lateralOffset" to lateralOffset.toDouble().coerceIn(-20.0, 20.0),
                    "altitude" to altitude.toDouble().coerceIn(-500.0, 2500.0),
                    "speedKmh" to speedKmh.toLong().coerceIn(0L, 180L),
                    "elapsedMs" to elapsedMs.coerceIn(0L, 600000L),
                    "airborne" to airborne,
                    "finished" to finished,
                    "speaking" to speaking,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // 4. Push-to-Talk Voice Radio Clips
    fun observeVoiceClips(roomId: String): Flow<List<VoiceClip>> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomId/voice"
        emitAll(
            db.collection("rooms").document(roomId).collection("voice")
                .whereEqualTo("roomId", roomId)
                .limit(20)
                .snapshots()
                .map { snap ->
                    snap.toObjects(VoiceClip::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun sendVoiceClip(roomId: String, senderName: String, durationMs: Long, audioBase64: String): Result<Unit> {
        var path = "rooms/$roomId/voice/new"
        return try {
            val uid = requireUserId()
            val clipId = "v_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val ref = db.collection("rooms").document(roomId).collection("voice").document(clipId)
            path = ref.path
            ref.set(
                mapOf(
                    "roomId" to roomId,
                    "senderUid" to uid,
                    "senderName" to senderName.take(30).let { if (it.length < 2) "RiderAR" else it },
                    "audioEncoding" to "mulaw8k",
                    "durationMs" to durationMs.coerceIn(200L, 6500L),
                    "audioBase64" to audioBase64,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
