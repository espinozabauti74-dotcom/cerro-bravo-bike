package com.example.game

import com.example.data.TrackDefinition
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class SurfaceType(val friction: Float, val bumpiness: Float, val labelEs: String) {
    ASPHALT(0.95f, 0.08f, "Asfalto"),
    STAIRS(0.76f, 0.92f, "Escaleras"),
    WOOD_RAMP(0.84f, 0.16f, "Pasarela"),
    DIRT(0.70f, 0.42f, "Tierra"),
    COBBLESTONE(0.82f, 0.56f, "Adoquines"),
}

data class TrackSample(
    val s: Float,
    val x: Float,
    val y: Float,
    val z: Float,
    val tx: Float,
    val tz: Float,
    val nx: Float,
    val nz: Float,
    val slope: Float,
    val halfWidth: Float,
    val surface: SurfaceType,
)

data class TrackRamp(
    val sStart: Float,
    val sEnd: Float,
    val lateralCenter: Float,
    val halfWidth: Float,
    val launchHeight: Float,
)

data class TrackBoostPad(
    val s: Float,
    val lateralCenter: Float,
    val halfWidth: Float,
)

data class TrackObstacle(
    val s: Float,
    val lateralCenter: Float,
    val radius: Float,
    val kind: Int, // 0 = timber sawhorse, 1 = stacked logs
)

/**
 * Cheering spectator with varied clothing, skin tone, hair/cap and lively jump style.
 */
data class TrackSpectator(
    val s: Float,
    val side: Float, // -1f left, +1f right
    val x: Float,
    val y: Float,
    val z: Float,
    val faceX: Float,
    val faceZ: Float,
    val jacketR: Float,
    val jacketG: Float,
    val jacketB: Float,
    val pantsR: Float,
    val pantsG: Float,
    val pantsB: Float,
    val skinR: Float,
    val skinG: Float,
    val skinB: Float,
    val hairR: Float,
    val hairG: Float,
    val hairB: Float,
    val wearsCap: Boolean,
    val heightScale: Float,
    val phaseOffset: Float,
    val armsRaised: Boolean,
)

data class TrackFlag(
    val x: Float,
    val y: Float,
    val z: Float,
    val side: Float,
    val r: Float,
    val g: Float,
    val b: Float,
)

data class TrackTree(
    val x: Float,
    val y: Float,
    val z: Float,
    val scale: Float,
    val greenShade: Float,
    val isConifer: Boolean,
)

data class ParkedBike(
    val x: Float,
    val y: Float,
    val z: Float,
    val yawRad: Float,
    val r: Float,
    val g: Float,
    val b: Float,
)

class DownhillTrack(val definition: TrackDefinition) {
    companion object {
        /** Number of physical 3D descending steps emitted per track segment (2.0m / 3 ≈ 0.667m tread). */
        const val STAIR_STEPS_PER_SEGMENT = 3
    }

    val samples: List<TrackSample>
    val ramps: List<TrackRamp>
    val boostPads: List<TrackBoostPad>
    val obstacles: List<TrackObstacle>
    val spectators: List<TrackSpectator>
    val finishCrowdRing: List<TrackSpectator>
    val finishParkedBikes: List<ParkedBike>
    val flags: List<TrackFlag>
    val trees: List<TrackTree>
    val archDistances: List<Float>
    val stepMeters = 2.0f
    val stairStepPitch: Float get() = stepMeters / STAIR_STEPS_PER_SEGMENT

    /** Timed race distance up to the finish arch. */
    val totalLength: Float get() = definition.lengthMeters

    /** Extra flat deceleration runoff lane leading cleanly into the center of the 500-person plaza. */
    val runoffMeters = 42.0f

    /** Center distance (along spline) of the circular 500-person stadium ring. */
    val plazaCenterS: Float get() = totalLength + 24.0f

    /** Total built geometry distance including the finish runoff arena. */
    val trackEndS: Float get() = totalLength + runoffMeters

    /** Exact X/Z/Y world center of the 500-person finish plaza. */
    val plazaCenter: TrackSample

    /** Half-width of the clear entry corridor through the 500-person crowd ring. */
    val entryCorridorHalfWidth = 3.1f

    init {
        val rng = Random(definition.seed)
        val totalDist = definition.lengthMeters + runoffMeters
        val count = (totalDist / stepMeters).toInt() + 1
        val raceCount = (definition.lengthMeters / stepMeters).toInt()

        val xs = FloatArray(count)
        val ys = FloatArray(count)
        val zs = FloatArray(count)
        val halfWidths = FloatArray(count)
        val surfaces = Array(count) { SurfaceType.ASPHALT }

        var x = 0f
        var z = 0f
        var y = definition.dropMeters.toFloat() + 26f
        var heading = 0f

        val isSalta = definition.id == "cerro_san_bernardo"
        val isCordoba = definition.id == "barrio_guemes"
        val isFuerte = definition.id == "fuerte_apache"

        for (i in 0 until count) {
            val sHere = i * stepMeters
            val tRace = (sHere / definition.lengthMeters).coerceIn(0f, 1f)
            val inRunoff = sHere > definition.lengthMeters
            xs[i] = x
            ys[i] = y
            zs[i] = z

            // Straighten gently approaching finish so the runoff track drives dead-straight into the 500-person ring!
            val curve = when {
                inRunoff || tRace < 0.05f || tRace > 0.90f -> 0f
                isSalta -> (sin(tRace * 18.0) * 0.019 + sin(tRace * 36.0) * 0.009).toFloat()
                isFuerte -> (sin(tRace * 15.0) * 0.017 + cos(tRace * 32.0) * 0.009).toFloat()
                else -> (sin(tRace * 17.0 + 0.4) * 0.018 + sin(tRace * 34.0) * 0.010).toFloat()
            }
            heading += curve
            heading = heading.coerceIn(-0.88f, 0.88f)
            if (tRace > 0.90f && !inRunoff) {
                // Smoothly align final approach straight ahead
                heading *= 0.92f
            }

            val baseDrop = (definition.dropMeters.toFloat() / raceCount.coerceAtLeast(1))
            val wave = when {
                inRunoff -> 0f // Completely flat braking runway & finish plaza!
                tRace > 0.94f -> (1f - (tRace - 0.94f) / 0.06f).coerceIn(0f, 1f) * 0.38f
                tRace < 0.04f -> 1.55f
                (tRace * 10f).toInt() % 3 == 1 -> 1.48f
                (tRace * 10f).toInt() % 3 == 2 -> 0.82f
                else -> 1.15f
            }
            val surface = when {
                inRunoff -> SurfaceType.ASPHALT // Clean smooth high-grip braking runway inside the plaza
                isSalta && tRace in 0.14f..0.21f || isSalta && tRace in 0.56f..0.64f -> SurfaceType.STAIRS
                isSalta -> SurfaceType.DIRT
                isCordoba && ((i / 18) % 4 == 1) -> SurfaceType.STAIRS
                isCordoba -> SurfaceType.COBBLESTONE
                isFuerte && ((i / 16) % 3 == 1) -> SurfaceType.STAIRS
                isFuerte -> SurfaceType.ASPHALT
                else -> when {
                    (i / 15) % 4 == 1 -> SurfaceType.STAIRS
                    (i / 15) % 4 == 3 -> SurfaceType.COBBLESTONE
                    else -> SurfaceType.ASPHALT
                }
            }
            surfaces[i] = surface

            val widthBase = when {
                isSalta -> 2.65f
                isFuerte -> 2.75f
                isCordoba -> 2.35f
                else -> 2.45f
            }
            // Keep the narrow street crisp until the finish arch, then flare into the braking corridor & plaza!
            val corridorOpen = when {
                sHere <= definition.lengthMeters - 10f -> 0f
                sHere < definition.lengthMeters + 6f -> ((sHere - (definition.lengthMeters - 10f)) / 16f) * 0.95f
                else -> 0.95f + ((sHere - (definition.lengthMeters + 6f)) / 14f).coerceIn(0f, 1f) * 0.35f
            }
            halfWidths[i] = widthBase + (if (inRunoff) 0f else sin(tRace * 14.0).toFloat() * 0.22f) + corridorOpen

            x += sin(heading) * stepMeters
            z -= cos(heading) * stepMeters
            y -= baseDrop * wave
        }

        val built = ArrayList<TrackSample>(count)
        for (i in 0 until count) {
            val prev = (i - 1).coerceAtLeast(0)
            val next = (i + 1).coerceAtMost(count - 1)
            var tx = xs[next] - xs[prev]
            var tz = zs[next] - zs[prev]
            val tLen = sqrt(tx * tx + tz * tz).coerceAtLeast(0.001f)
            tx /= tLen
            tz /= tLen
            val nx = -tz
            val nz = tx
            val dy = ys[next] - ys[prev]
            val ds = ((next - prev) * stepMeters).coerceAtLeast(0.001f)
            val slope = if (i * stepMeters >= definition.lengthMeters) {
                0f
            } else {
                (dy / ds).coerceIn(-0.48f, -0.02f)
            }

            built.add(
                TrackSample(
                    s = i * stepMeters,
                    x = xs[i],
                    y = ys[i],
                    z = zs[i],
                    tx = tx,
                    tz = tz,
                    nx = nx,
                    nz = nz,
                    slope = slope,
                    halfWidth = halfWidths[i],
                    surface = surfaces[i],
                )
            )
        }
        samples = built
        plazaCenter = sampleAt(plazaCenterS)

        // Wooden jump ramps sized cleanly for ultra-narrow alleys
        val rampList = ArrayList<TrackRamp>()
        val rampInterval = (totalLength * 0.84f) / (definition.rampsCount + 1)
        for (r in 1..definition.rampsCount) {
            val sStart = totalLength * 0.06f + r * rampInterval + rng.nextFloat() * 6f - 3f
            if (sStart < totalLength - 64f) {
                val side = when {
                    r % 3 == 0 -> -0.35f
                    r % 3 == 1 -> 0.35f
                    else -> 0f
                }
                rampList.add(
                    TrackRamp(
                        sStart = sStart,
                        sEnd = sStart + 11.5f,
                        lateralCenter = side,
                        halfWidth = 1.28f,
                        launchHeight = 1.75f + (r % 2) * 0.55f,
                    )
                )
            }
        }
        ramps = rampList

        // Golden speed boost pads
        val pads = ArrayList<TrackBoostPad>()
        var ps = 65f
        var pi = 0
        while (ps < totalLength - 58f) {
            val sample = sampleAt(ps)
            val lat = when (pi % 3) {
                0 -> 0f
                1 -> -sample.halfWidth * 0.28f
                else -> sample.halfWidth * 0.28f
            }
            pads.add(TrackBoostPad(s = ps, lateralCenter = lat, halfWidth = 0.92f))
            ps += 100f + rng.nextFloat() * 25f
            pi++
        }
        boostPads = pads

        // Dense slalom wooden obstacles + jumpable low timber logs along the longer downhill course
        val obs = ArrayList<TrackObstacle>()
        var os = 58f
        var oIdx = 0
        while (os < totalLength - 52f) {
            val nearRamp = rampList.any { os in (it.sStart - 16f)..(it.sEnd + 20f) }
            val nearPad = pads.any { abs(os - it.s) < 10f }
            if (!nearRamp && !nearPad) {
                val sample = sampleAt(os)
                val side = if (rng.nextBoolean()) 1f else -1f
                if (oIdx % 4 == 2) {
                    // Low horizontal timber log spanning part of the center line (great for snappy bunny-hops!)
                    obs.add(TrackObstacle(s = os, lateralCenter = 0f, radius = 0.85f, kind = 2))
                } else {
                    val lat = side * (sample.halfWidth - 0.92f).coerceAtLeast(0.55f)
                    obs.add(TrackObstacle(s = os, lateralCenter = lat, radius = 0.48f, kind = if (rng.nextBoolean()) 0 else 1))
                    // Occasional staggered opposite-side chicane pair for exciting technical weaving!
                    if (oIdx % 3 == 0 && os + 13f < totalLength - 56f) {
                        val s2 = os + 13f
                        val nearRamp2 = rampList.any { s2 in (it.sStart - 14f)..(it.sEnd + 18f) }
                        if (!nearRamp2) {
                            val smp2 = sampleAt(s2)
                            obs.add(
                                TrackObstacle(
                                    s = s2,
                                    lateralCenter = -side * (smp2.halfWidth - 0.96f).coerceAtLeast(0.55f),
                                    radius = 0.48f,
                                    kind = if (rng.nextBoolean()) 0 else 1,
                                )
                            )
                        }
                    }
                }
                oIdx++
            }
            os += 26f + rng.nextFloat() * 14f
        }
        obstacles = obs

        // Rich realistic crowd appearance palettes
        val jacketPalette = arrayOf(
            floatArrayOf(0.14f, 0.42f, 0.80f), // azul / celeste hinchada
            floatArrayOf(0.80f, 0.16f, 0.17f), // rojo racing
            floatArrayOf(0.92f, 0.68f, 0.10f), // amarillo / ámbar
            floatArrayOf(0.11f, 0.13f, 0.16f), // campera negra
            floatArrayOf(0.88f, 0.90f, 0.92f), // remera blanca
            floatArrayOf(0.88f, 0.39f, 0.12f), // naranja
            floatArrayOf(0.16f, 0.56f, 0.36f), // verde sierra
            floatArrayOf(0.28f, 0.68f, 0.92f), // celeste Argentina
            floatArrayOf(0.52f, 0.22f, 0.56f), // violeta
            floatArrayOf(0.38f, 0.42f, 0.30f), // verde oliva
        )
        val pantsPalette = arrayOf(
            floatArrayOf(0.14f, 0.22f, 0.34f), // jean azul oscuro
            floatArrayOf(0.22f, 0.34f, 0.50f), // jean gastado
            floatArrayOf(0.11f, 0.12f, 0.14f), // pantalón negro
            floatArrayOf(0.38f, 0.32f, 0.24f), // cargo beige
            floatArrayOf(0.24f, 0.25f, 0.27f), // gris urbano
        )
        val skinPalette = arrayOf(
            floatArrayOf(0.88f, 0.72f, 0.58f),
            floatArrayOf(0.80f, 0.62f, 0.48f),
            floatArrayOf(0.68f, 0.50f, 0.36f),
            floatArrayOf(0.54f, 0.37f, 0.26f),
        )
        val hairPalette = arrayOf(
            floatArrayOf(0.08f, 0.06f, 0.05f),
            floatArrayOf(0.22f, 0.14f, 0.08f),
            floatArrayOf(0.36f, 0.24f, 0.12f),
            floatArrayOf(0.58f, 0.46f, 0.26f),
        )

        fun makeSpectator(
            s: Float,
            side: Float,
            x: Float,
            y: Float,
            z: Float,
            faceX: Float,
            faceZ: Float,
            jacketIdx: Int,
            armsRaised: Boolean,
        ): TrackSpectator {
            val j = jacketPalette[jacketIdx % jacketPalette.size]
            val p = pantsPalette[rng.nextInt(pantsPalette.size)]
            val sk = skinPalette[rng.nextInt(skinPalette.size)]
            val hr = hairPalette[rng.nextInt(hairPalette.size)]
            return TrackSpectator(
                s = s,
                side = side,
                x = x,
                y = y,
                z = z,
                faceX = faceX,
                faceZ = faceZ,
                jacketR = j[0],
                jacketG = j[1],
                jacketB = j[2],
                pantsR = p[0],
                pantsG = p[1],
                pantsB = p[2],
                skinR = sk[0],
                skinG = sk[1],
                skinB = sk[2],
                hairR = hr[0],
                hairG = hr[1],
                hairB = hr[2],
                wearsCap = rng.nextFloat() < 0.42f,
                heightScale = 0.88f + rng.nextFloat() * 0.24f,
                phaseOffset = rng.nextFloat() * (2f * PI.toFloat()),
                armsRaised = armsRaised,
            )
        }

        // Dense cheering crowds lining both sides along the narrow track AND the finish corridor entry!
        val crowdList = ArrayList<TrackSpectator>(620)
        var cs = 12f
        while (cs < totalLength + 8f) {
            val smp = sampleAt(cs)
            val nearRamp = rampList.any { cs in (it.sStart - 10f)..(it.sEnd + 26f) }
            val nearFinish = cs > totalLength - 95f
            val density = when {
                nearRamp || nearFinish -> 1.55f
                else -> 2.35f
            }
            for (side in listOf(-1f, 1f)) {
                val rows = if (nearRamp || nearFinish) 2 else 1
                for (row in 0 until rows) {
                    if (row == 1 && rng.nextFloat() > 0.78f) continue
                    val offset = smp.halfWidth + 0.72f + row * 0.78f + rng.nextFloat() * 0.22f
                    val sx = smp.x + smp.nx * side * offset
                    val sz = smp.z + smp.nz * side * offset
                    crowdList.add(
                        makeSpectator(
                            s = cs,
                            side = side,
                            x = sx,
                            y = smp.y + row * 0.22f,
                            z = sz,
                            faceX = -smp.nx * side,
                            faceZ = -smp.nz * side,
                            jacketIdx = rng.nextInt(jacketPalette.size),
                            armsRaised = rng.nextFloat() < (if (nearRamp || nearFinish) 0.84f else 0.62f),
                        )
                    )
                }
            }
            cs += density + rng.nextFloat() * 0.75f
        }
        spectators = crowdList

        // Fluttering feather flags along the track AND guiding the finish braking runway entrance!
        val flagList = ArrayList<TrackFlag>(78)
        var fs = 22f
        var fi = 0
        while (fs < totalLength - 18f) {
            val smp = sampleAt(fs)
            val side = if (fi % 2 == 0) -1f else 1f
            val fx = smp.x + smp.nx * side * (smp.halfWidth + 0.44f)
            val fz = smp.z + smp.nz * side * (smp.halfWidth + 0.44f)
            val col = when (fi % 3) {
                0 -> floatArrayOf(1.0f, 0.72f, 0.05f)
                1 -> floatArrayOf(0.95f, 0.24f, 0.16f)
                else -> floatArrayOf(0.24f, 0.74f, 0.98f)
            }
            flagList.add(TrackFlag(fx, smp.y, fz, side, col[0], col[1], col[2]))
            fs += 26f + rng.nextFloat() * 12f
            fi++
        }
        // Symmetrical entry gateway flags lining both sides of the corridor into the 500-person ring!
        for (k in 0..3) {
            val es = totalLength + k * 4.5f
            val smp = sampleAt(es)
            for (side in listOf(-1f, 1f)) {
                flagList.add(
                    TrackFlag(
                        x = smp.x + smp.nx * side * (entryCorridorHalfWidth + 0.45f),
                        y = smp.y,
                        z = smp.z + smp.nz * side * (entryCorridorHalfWidth + 0.45f),
                        side = side,
                        r = if (k % 2 == 0) 0.14f else 1.0f,
                        g = if (k % 2 == 0) 0.86f else 0.72f,
                        b = if (k % 2 == 0) 0.36f else 0.05f,
                    )
                )
            }
        }
        flags = flagList

        // Hillside pines & leafy broadleaf trees sweeping up the valley sides
        val treeList = ArrayList<TrackTree>(170)
        var ts = 10f
        while (ts < trackEndS + 32f) {
            val smp = sampleAt(ts.coerceAtMost(trackEndS))
            for (side in listOf(-1f, 1f)) {
                val nearPlaza = ts > totalLength - 14f
                val distBase = if (nearPlaza) 24f else (if (isSalta) 11f else 17f)
                if (isSalta || nearPlaza || rng.nextFloat() < 0.48f) {
                    val dist = distBase + rng.nextFloat() * 34f
                    val tx = smp.x + smp.nx * side * (smp.halfWidth + dist)
                    val tz = smp.z + smp.nz * side * (smp.halfWidth + dist)
                    val slopeUp = if (nearPlaza) (dist - 20f).coerceAtLeast(0f) * 0.06f else dist * (if (side < 0) 0.16f else 0.04f)
                    treeList.add(
                        TrackTree(
                            x = tx,
                            y = smp.y + slopeUp - 0.3f,
                            z = tz,
                            scale = 0.78f + rng.nextFloat() * 0.92f,
                            greenShade = 0.78f + rng.nextFloat() * 0.42f,
                            isConifer = isSalta || rng.nextFloat() < 0.45f,
                        )
                    )
                }
            }
            ts += 13f + rng.nextFloat() * 7f
        }
        trees = treeList

        // Generate EXACTLY 500 cheering spectators arranged in a 5-row circular stadium ring
        // centered at plazaCenterS, with a CLEAR WIDE ENTRANCE CORRIDOR so the bike rolls straight inside!
        val finishRing = ArrayList<TrackSpectator>(500)
        val rows = 5
        val perRow = 100 // 5 × 100 = 500 people congratulating you!
        val baseRingRadius = 11.4f
        val rowSpacing = 1.18f

        for (row in 0 until rows) {
            val radius = baseRingRadius + row * rowSpacing
            val rowLift = row * 0.36f
            // Angular half-gap so entry aisle stays completely open across ALL 5 rows!
            val corridorGapHalfAngle = kotlin.math.asin(((entryCorridorHalfWidth + 0.65f) / radius).coerceIn(0f, 0.9f))
            // Approach direction points backward along -plazaCenter.t
            val approachAngle = kotlin.math.atan2(-plazaCenter.tz, -plazaCenter.tx)

            var placedInCorridor = 0
            for (k in 0 until perRow) {
                val rawAngle = (k.toFloat() / perRow) * (2f * PI.toFloat()) + row * 0.03f
                var diff = rawAngle - approachAngle
                while (diff > PI.toFloat()) diff -= 2f * PI.toFloat()
                while (diff < -PI.toFloat()) diff += 2f * PI.toFloat()

                if (abs(diff) < corridorGapHalfAngle) {
                    // Place these fans neatly OUTSIDE the entrance corridor walls cheering you as you roll in!
                    val side = if (placedInCorridor % 2 == 0) -1f else 1f
                    val stepAlong = (placedInCorridor / 2) * 1.15f + 0.6f
                    val flankOffset = entryCorridorHalfWidth + 1.05f + row * 0.85f
                    val entryS = (plazaCenterS - radius - stepAlong * 0.95f).coerceAtLeast(totalLength - 4f)
                    val eSmp = sampleAt(entryS)
                    val px = eSmp.x + eSmp.nx * side * flankOffset
                    val pz = eSmp.z + eSmp.nz * side * flankOffset
                    finishRing.add(
                        makeSpectator(
                            s = entryS,
                            side = side,
                            x = px,
                            y = plazaCenter.y + rowLift * 0.65f,
                            z = pz,
                            faceX = -eSmp.nx * side,
                            faceZ = -eSmp.nz * side,
                            jacketIdx = row * 7 + k,
                            armsRaised = true,
                        )
                    )
                    placedInCorridor++
                } else {
                    val dirX = cos(rawAngle)
                    val dirZ = sin(rawAngle)
                    val jitterR = (rng.nextFloat() - 0.5f) * 0.30f
                    val px = plazaCenter.x + dirX * (radius + jitterR)
                    val pz = plazaCenter.z + dirZ * (radius + jitterR)
                    finishRing.add(
                        makeSpectator(
                            s = plazaCenterS,
                            side = if (dirX >= 0f) 1f else -1f,
                            x = px,
                            y = plazaCenter.y + rowLift,
                            z = pz,
                            faceX = -dirX,
                            faceZ = -dirZ,
                            jacketIdx = row * 13 + k,
                            armsRaised = true,
                        )
                    )
                }
            }
        }
        finishCrowdRing = finishRing

        // 16 Standalone parked downhill bikes arranged in neat semicircles INSIDE the plaza flanks
        // (leaving the central braking lane 100% open!)
        val bikeColors = arrayOf(
            floatArrayOf(0.98f, 0.72f, 0.04f), // Ámbar pro
            floatArrayOf(0.92f, 0.18f, 0.18f), // Rojo racing
            floatArrayOf(0.18f, 0.72f, 0.96f), // Celeste AR
            floatArrayOf(0.14f, 0.78f, 0.38f), // Verde sierra
            floatArrayOf(0.94f, 0.94f, 0.96f), // Blanco fábrica
            floatArrayOf(0.98f, 0.42f, 0.08f), // Naranja team
        )
        val approachAngle = kotlin.math.atan2(-plazaCenter.tz, -plazaCenter.tx)
        val parkedList = ArrayList<ParkedBike>(16)
        for (b in 0 until 16) {
            val side = if (b < 8) -1f else 1f
            val slot = b % 8
            // Arc along left and right sides, keeping front entrance wide open
            val offsetAngle = 0.58f + slot * 0.25f
            val ang = approachAngle + side * offsetAngle
            val dist = if (slot % 2 == 0) 7.4f else 8.8f
            val bx = plazaCenter.x + cos(ang) * dist
            val bz = plazaCenter.z + sin(ang) * dist
            val col = bikeColors[b % bikeColors.size]
            parkedList.add(
                ParkedBike(
                    x = bx,
                    y = plazaCenter.y,
                    z = bz,
                    yawRad = ang + side * 1.15f,
                    r = col[0],
                    g = col[1],
                    b = col[2],
                )
            )
        }
        finishParkedBikes = parkedList

        // Start, checkpoints, and GREEN FINISH ARCH right at totalLength (entrance to the braking runway!)
        archDistances = listOf(10f, totalLength * 0.25f, totalLength * 0.50f, totalLength * 0.75f, totalLength)
    }

    fun crowdIntensityAt(s: Float): Float {
        val nearRamp = ramps.any { s in (it.sStart - 16f)..(it.sEnd + 28f) }
        val nearFinish = s > totalLength - 90f
        return when {
            nearRamp || nearFinish -> 1.0f
            else -> 0.55f
        }
    }

    fun sampleAt(s: Float): TrackSample {
        val clamped = s.coerceIn(0f, trackEndS)
        val fIdx = clamped / stepMeters
        val i0 = fIdx.toInt().coerceIn(0, samples.lastIndex)
        val i1 = (i0 + 1).coerceAtMost(samples.lastIndex)
        val t = (fIdx - i0).coerceIn(0f, 1f)
        val a = samples[i0]
        val b = samples[i1]
        return TrackSample(
            s = clamped,
            x = a.x + (b.x - a.x) * t,
            y = a.y + (b.y - a.y) * t,
            z = a.z + (b.z - a.z) * t,
            tx = a.tx + (b.tx - a.tx) * t,
            tz = a.tz + (b.tz - a.tz) * t,
            nx = a.nx + (b.nx - a.nx) * t,
            nz = a.nz + (b.nz - a.nz) * t,
            slope = a.slope + (b.slope - a.slope) * t,
            halfWidth = a.halfWidth + (b.halfWidth - a.halfWidth) * t,
            surface = if (t < 0.5f) a.surface else b.surface,
        )
    }

    fun surfaceHeightAt(s: Float, lateral: Float): Pair<Float, SurfaceType> {
        val base = sampleAt(s)
        for (ramp in ramps) {
            if (s in ramp.sStart..ramp.sEnd && abs(lateral - ramp.lateralCenter) <= ramp.halfWidth + 0.35f) {
                val u = ((s - ramp.sStart) / (ramp.sEnd - ramp.sStart)).coerceIn(0f, 1f)
                val curve = u * u * 0.4f + u * 0.6f
                return (base.y + ramp.launchHeight * curve) to SurfaceType.WOOD_RAMP
            }
        }
        if (base.surface == SurfaceType.STAIRS && samples.size >= 2) {
            val segIdx = (s / stepMeters).toInt().coerceIn(0, samples.lastIndex - 1)
            val a = samples[segIdx]
            val b = samples[segIdx + 1]
            if (a.surface == SurfaceType.STAIRS) {
                val localSegT = ((s - a.s) / stepMeters).coerceIn(0f, 0.9999f)
                val stepInSeg = (localSegT * STAIR_STEPS_PER_SEGMENT).toInt()
                    .coerceIn(0, STAIR_STEPS_PER_SEGMENT - 1)
                val treadY = a.y + (b.y - a.y) * (stepInSeg.toFloat() / STAIR_STEPS_PER_SEGMENT)
                return treadY to SurfaceType.STAIRS
            }
        }
        return base.y to base.surface
    }
}
