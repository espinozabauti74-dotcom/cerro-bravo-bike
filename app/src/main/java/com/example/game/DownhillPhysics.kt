package com.example.game

import com.example.data.BikeLoadout
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class RiderControls(
    val steer: Float = 0f,          // -1 (left) to +1 (right)
    val frontBrake: Float = 0f,     // 0 to 1
    val rearBrake: Float = 0f,      // 0 to 1
    val boostHeld: Boolean = false,
    val jumpHeld: Boolean = false,
    val tuckHeld: Boolean = false,
    val throttleHeld: Boolean = false,
)

enum class RacePhase {
    COUNTDOWN,
    RACING,
    FINISHED,
    CRASHED,
    REPLAY,
}

data class ReplayFrame(
    val elapsedMs: Long,
    val s: Float,
    val lateral: Float,
    val altitude: Float,
    val yaw: Float,
    val pitch: Float,
    val roll: Float,
    val speedKmh: Int,
    val steer: Float,
    val forkCompression: Float,
    val airborne: Boolean,
    val crashing: Boolean,
    val highlightTag: String = "",
    val stairBounceY: Float = 0f,
    val stairPitchKick: Float = 0f,
    val stairRollFlutter: Float = 0f,
    val driftSlipAngle: Float = 0f,
    val driftAmount: Float = 0f,
    val handlebarAngle: Float = 0f,
)

data class PhysicsFeedback(
    val eventText: String = "",
    val eventToken: Int = 0,
    val hapticBumpStrength: Float = 0f,
)

class DownhillPhysics(
    val track: DownhillTrack,
    var loadout: BikeLoadout,
) {
    // Kinematic state
    var s = 4f
    var lateral = 0f
    var latVel = 0f
    var altitude = 0f
    var vertVel = 0f
    var speed = 0f // m/s
    var yaw = 0f
    var pitch = 0f
    var roll = 0f

    // Suspension spring-damper state
    var forkCompression = 0f // 0..1
    var forkVel = 0f
    var cameraShake = 0f

    // Real step-by-step stair bouncing physics
    var stairBounceY = 0f
    var stairBounceVel = 0f
    var stairPitchKick = 0f
    var stairPitchVel = 0f
    var stairRollFlutter = 0f
    var stairHitToken = 0
    private var lastStairStepIndex = -1

    // Realistic cornering, lean inertia, counter-steer & rear-wheel drift state
    var rollVel = 0f
    var yawOffset = 0f
    var steerSmoothed = 0f
    var counterSteerPulse = 0f
    var handlebarAngle = 0f
    var driftAmount = 0f
    var driftSlipAngle = 0f
    private var prevSteerInput = 0f

    // Airborne & crash states
    var airborne = false
    var airStartMs = 0L
    var totalAirTimeMs = 0L
    var currentAirMs = 0L
    var crashTimer = 0f
    var crashes = 0
    var maxSpeedKmh = 0
    var score = 0
    var boostEnergy = 1.0f // 0..1
    var boostFlash = 0f
    var lastRampExitS = -100f
    var lastPadS = -100f
    var lastObstacleS = -100f
    var jumpBuffer = 0f
    var elapsedMs = 0L
    var countdownRemaining = 2.6f
    var phase = RacePhase.COUNTDOWN
    var currentSurface = SurfaceType.ASPHALT
    var wheelSpin = 0f
    var brakeAmount = 0f
    var finishSettled = false
    var finishAutoBrakeTime = 0f

    // High-speed crash & short rider ejection state
    var ejectX = 0f
    var ejectY = 0f
    var ejectZ = 0f
    var ejectVelX = 0f
    var ejectVelY = 0f
    var ejectVelZ = 0f
    var ejectPitch = 0f
    var ejectRoll = 0f
    var ejectPitchVel = 0f
    var ejectRollVel = 0f
    var ejectTimer = 0f
    var bikeTipRoll = 0f
    var bikeTipTarget = 0f
    var crashSpeedKmh = 0
    var showCrashCard = false

    // Event banner
    var feedback = PhysicsFeedback()
    private var eventCounter = 0

    // Slow-motion Replay Buffer (up to 4500 frames @ 30ms = 2m+ of race!)
    val replayFrames = ArrayList<ReplayFrame>(1200)
    private var replaySampleAccum = 0f

    init {
        reset()
    }

    fun reset() {
        s = 4f
        lateral = 0f
        latVel = 0f
        val (h, surf) = track.surfaceHeightAt(s, lateral)
        altitude = h
        currentSurface = surf
        vertVel = 0f
        speed = 0f
        val smp = track.sampleAt(s)
        yaw = atan2(smp.tx, -smp.tz)
        pitch = smp.slope * 0.7f
        roll = 0f
        forkCompression = 0.08f
        forkVel = 0f
        cameraShake = 0f
        stairBounceY = 0f
        stairBounceVel = 0f
        stairPitchKick = 0f
        stairPitchVel = 0f
        stairRollFlutter = 0f
        stairHitToken = 0
        lastStairStepIndex = -1
        rollVel = 0f
        yawOffset = 0f
        steerSmoothed = 0f
        counterSteerPulse = 0f
        handlebarAngle = 0f
        driftAmount = 0f
        driftSlipAngle = 0f
        prevSteerInput = 0f
        ejectX = 0f
        ejectY = 0f
        ejectZ = 0f
        ejectVelX = 0f
        ejectVelY = 0f
        ejectVelZ = 0f
        ejectPitch = 0f
        ejectRoll = 0f
        ejectPitchVel = 0f
        ejectRollVel = 0f
        ejectTimer = 0f
        bikeTipRoll = 0f
        bikeTipTarget = 0f
        crashSpeedKmh = 0
        showCrashCard = false
        airborne = false
        currentAirMs = 0L
        totalAirTimeMs = 0L
        crashTimer = 0f
        crashes = 0
        maxSpeedKmh = 0
        score = 0
        boostEnergy = 1.0f
        boostFlash = 0f
        lastRampExitS = -100f
        lastPadS = -100f
        lastObstacleS = -100f
        jumpBuffer = 0f
        elapsedMs = 0L
        countdownRemaining = 2.6f
        phase = RacePhase.COUNTDOWN
        wheelSpin = 0f
        brakeAmount = 0f
        finishSettled = false
        finishAutoBrakeTime = 0f
        feedback = PhysicsFeedback()
        replayFrames.clear()
        replaySampleAccum = 0f
    }

    private fun emitEvent(text: String, haptic: Float = 0.4f, replayTag: String = "") {
        eventCounter++
        feedback = PhysicsFeedback(text, eventCounter, haptic)
        if (replayTag.isNotEmpty() && replayFrames.isNotEmpty()) {
            val last = replayFrames.last()
            replayFrames[replayFrames.lastIndex] = last.copy(highlightTag = replayTag)
        }
    }

    fun step(dtRaw: Float, controls: RiderControls) {
        val dt = dtRaw.coerceIn(0.001f, 0.04f)
        if (phase == RacePhase.REPLAY) {
            speed = (speed * (1f - dt * 1.4f)).coerceAtLeast(0f)
            return
        }

        if (phase == RacePhase.CRASHED) {
            ejectTimer += dt
            cameraShake = (cameraShake - dt * 2.4f).coerceAtLeast(0f)
            driftAmount = 0f
            stairBounceY = 0f
            stairPitchKick = 0f
            stairRollFlutter = 0f

            // Bike skids briefly and tips sideways onto the street
            speed = (speed - 11.5f * dt).coerceAtLeast(0f)
            s = (s + speed * dt).coerceAtMost(track.trackEndS)
            val (groundY, surf) = track.surfaceHeightAt(s, lateral)
            currentSurface = surf
            altitude = groundY
            bikeTipRoll += (bikeTipTarget - bikeTipRoll) * (dt * 7.5f).coerceAtMost(1f)
            forkCompression += (0.10f - forkCompression) * (dt * 6f).coerceAtMost(1f)

            // Rider flies off the handlebars a short distance (~55-70 cm high, ~1.2-1.7 m forward)
            ejectVelY -= 11.5f * dt
            ejectX += ejectVelX * dt
            ejectY += ejectVelY * dt
            ejectZ += ejectVelZ * dt
            ejectPitch += ejectPitchVel * dt
            ejectRoll += ejectRollVel * dt

            if (ejectY <= 0f) {
                ejectY = 0f
                if (abs(ejectVelY) > 1.05f) {
                    ejectVelY = -ejectVelY * 0.26f
                    ejectVelX *= 0.56f
                    ejectVelZ *= 0.56f
                    ejectPitchVel *= 0.45f
                    ejectRollVel *= 0.45f
                    cameraShake = maxOf(cameraShake, 0.34f)
                } else {
                    ejectVelY = 0f
                    ejectVelX *= (1f - dt * 9f).coerceAtLeast(0f)
                    ejectVelZ *= (1f - dt * 9f).coerceAtLeast(0f)
                    ejectPitchVel *= (1f - dt * 9f).coerceAtLeast(0f)
                    ejectRollVel *= (1f - dt * 9f).coerceAtLeast(0f)
                }
            }
            if (!showCrashCard && ejectTimer >= 0.72f) {
                showCrashCard = true
            }
            return
        }

        if (phase == RacePhase.FINISHED) {
            // Smooth automatic deceleration straight through the entrance corridor into the center of the 500-person ring!
            finishAutoBrakeTime += dt
            val targetS = track.plazaCenterS
            val remainingDist = (targetS - s).coerceAtLeast(0f)
            val smp = track.sampleAt(s)
            val (groundY, surf) = track.surfaceHeightAt(s, lateral)
            currentSurface = surf
            stairBounceY *= (1f - dt * 10f).coerceAtLeast(0f)
            stairPitchKick *= (1f - dt * 10f).coerceAtLeast(0f)
            stairRollFlutter *= (1f - dt * 10f).coerceAtLeast(0f)
            driftAmount *= (1f - dt * 10f).coerceAtLeast(0f)
            driftSlipAngle *= (1f - dt * 10f).coerceAtLeast(0f)
            handlebarAngle *= (1f - dt * 10f).coerceAtLeast(0f)

            if (remainingDist > 0.4f && speed > 0.15f) {
                // Compute deceleration needed to stop smoothly right at plazaCenterS
                val idealDecel = (speed * speed) / (2f * remainingDist.coerceAtLeast(2.2f))
                val decel = idealDecel.coerceIn(4.8f, 15.5f)
                speed = (speed - decel * dt).coerceAtLeast(0f)
                brakeAmount += (0.85f - brakeAmount) * (dt * 8f)
                s = (s + speed * dt).coerceAtMost(track.plazaCenterS + 1.5f)
                wheelSpin += speed * dt * 2.2f

                // Gently auto-center rider straight through the entrance gap
                lateral += (0f - lateral) * (dt * 4.5f)
                latVel = 0f
                val targetYaw = atan2(smp.tx, -smp.tz)
                yaw = targetYaw
                pitch += ((-brakeAmount * 0.06f) - pitch) * (dt * 7f)
                roll += (0f - roll) * (dt * 8f)

                if (airborne) {
                    vertVel -= 15.8f * dt
                    altitude += vertVel * dt
                    if (altitude <= groundY) {
                        altitude = groundY
                        vertVel = 0f
                        airborne = false
                    }
                } else {
                    altitude = groundY
                    val targetComp = (0.14f + brakeAmount * 0.34f).coerceIn(0f, 0.8f)
                    forkCompression += (targetComp - forkCompression) * (dt * 10f)
                }

                // Keep recording replay frames through the celebration entrance!
                replaySampleAccum += dt
                if (replaySampleAccum >= 0.03f && replayFrames.size < 4500) {
                    replaySampleAccum = 0f
                    replayFrames.add(
                        ReplayFrame(
                            elapsedMs = elapsedMs,
                            s = s,
                            lateral = lateral,
                            altitude = altitude,
                            yaw = yaw,
                            pitch = pitch,
                            roll = roll,
                            speedKmh = (speed * 3.6f).toInt(),
                            steer = 0f,
                            forkCompression = forkCompression,
                            airborne = airborne,
                            crashing = false,
                        )
                    )
                }
            } else {
                speed = 0f
                brakeAmount += (0f - brakeAmount) * (dt * 5f)
                forkCompression += (0.08f - forkCompression) * (dt * 6f)
                pitch += (0f - pitch) * (dt * 6f)
                roll += (0f - roll) * (dt * 6f)
                altitude = groundY
                airborne = false
                if (!finishSettled && finishAutoBrakeTime >= 0.8f) {
                    finishSettled = true
                    emitEvent("¡OVACIÓN EN LA PLAZA!", 0.45f)
                }
            }
            return
        }

        if (phase == RacePhase.COUNTDOWN) {
            countdownRemaining -= dt
            // Anticipation bike idle wobble
            val smp = track.sampleAt(s)
            yaw = atan2(smp.tx, -smp.tz)
            pitch = smp.slope * 0.65f
            forkCompression = 0.08f + sin(countdownRemaining * 10f) * 0.02f
            if (countdownRemaining <= 0f) {
                phase = RacePhase.RACING
                speed = 6.5f
                emitEvent("¡LARGADA!", 0.65f, "START")
            }
            return
        }

        elapsedMs += (dt * 1000f).toLong()

        val smp = track.sampleAt(s)
        val (groundY, surface) = track.surfaceHeightAt(s, lateral)
        currentSurface = surface

        // Bike stats influence physical capabilities
        val topSpeed = 24.5f + loadout.speedRating * 9.5f // m/s (~88 to 122 km/h downhill peaks)
        val gripFactor = 0.72f + loadout.gripRating * 0.55f
        val brakePower = 11.5f + loadout.brakeRating * 11.5f
        val agility = 7.8f + loadout.agilityRating * 6.0f
        val suspStiffness = 58f + loadout.suspensionRating * 26f
        val suspDamping = 7.5f + loadout.suspensionRating * 4.5f

        val wasCrashing = crashTimer > 0f
        if (crashTimer > 0f) {
            crashTimer -= dt
            speed = (speed - 14f * dt).coerceAtLeast(2.5f)
            if (crashTimer <= 0f) {
                emitEvent("EN CARRERA", 0.2f)
            }
        }

        // Jump buffer for crisp bunny-hop feel
        if (controls.jumpHeld) jumpBuffer = 0.14f else jumpBuffer = (jumpBuffer - dt).coerceAtLeast(0f)

        // Combined brake input
        val braking = maxOf(controls.frontBrake, controls.rearBrake).coerceIn(0f, 1f)
        brakeAmount = brakeAmount + (braking - brakeAmount) * (dt * 14f)

        // Boost / Pedal sprint
        val usingBoost = controls.boostHeld && boostEnergy > 0.05f && !wasCrashing
        if (usingBoost) {
            boostEnergy = (boostEnergy - dt * 0.34f).coerceAtLeast(0f)
            boostFlash = (boostFlash + dt * 6f).coerceAtMost(1f)
        } else {
            val regen = if (airborne) 0.22f else 0.14f
            boostEnergy = (boostEnergy + dt * regen).coerceAtMost(1.0f)
            boostFlash = (boostFlash - dt * 3f).coerceAtLeast(0f)
        }

        // Gravity acceleration down the hillside (slightly punchier momentum drop on stairs)
        val stairBoost = if (!airborne && surface == SurfaceType.STAIRS) 2.2f else 0f
        val gravityAlongSlope = -smp.slope * 26.5f + 5.8f + stairBoost
        val aeroDrag = (if (controls.tuckHeld) 0.011f else 0.019f) * speed * speed
        val throttleAccel = if (controls.throttleHeld && !wasCrashing && !airborne) (6.2f + loadout.speedRating * 2.5f) else 0f
        val boostAccel = if (usingBoost) (9.5f + loadout.speedRating * 4.5f) else 0f
        val surfaceDrag = if (airborne) 0f else (1.0f - surface.friction) * 2.4f
        val brakeDecel = if (airborne) 0f else braking * brakePower * surface.friction

        val netAccel = gravityAlongSlope + throttleAccel + boostAccel - aeroDrag - surfaceDrag - brakeDecel
        speed = (speed + netAccel * dt).coerceIn(if (wasCrashing) 2f else 4.5f, topSpeed)
        wheelSpin += speed * dt * 2.2f

        // Advance orientation ONLY from player steering — ZERO automatic curve turning!
        val steerInput = controls.steer.coerceIn(-1f, 1f)
        val steerDelta = steerInput - prevSteerInput
        prevSteerInput = steerInput
        if (abs(steerDelta) > 0.08f && !airborne) {
            counterSteerPulse = (counterSteerPulse + steerDelta * 0.65f).coerceIn(-1f, 1f)
        }
        counterSteerPulse *= (1f - dt * 7.8f).coerceAtLeast(0f)
        steerSmoothed += (steerInput - steerSmoothed) * (dt * (if (airborne) 5.5f else 11.5f)).coerceAtMost(1f)

        val speedRatio = (speed / 24f).coerceIn(0.32f, 1.38f)
        val highSpeedWeight = (1.12f - (speed / 40f) * 0.22f).coerceIn(0.84f, 1.12f)
        val airControl = if (airborne) 0.28f else 1.0f

        // Real manual angular turn rate: if steer == 0, yaw does NOT turn around curves!
        val maxTurnRate = 0.96f + gripFactor * 0.28f + loadout.agilityRating * 0.16f
        val yawTurnRate = steerSmoothed * maxTurnRate * highSpeedWeight * airControl
        yaw = wrapAngle(yaw + yawTurnRate * dt)

        // Compare bike's real world heading against the road tangent at current position
        val baseYawHere = atan2(smp.tx, -smp.tz)
        var headingErr = wrapAngle(yaw - baseYawHere)
        // Guard against spinning completely backwards uphill
        if (abs(headingErr) > 1.25f) {
            headingErr = if (headingErr > 0f) 1.25f else -1.25f
            yaw = wrapAngle(baseYawHere + headingErr)
        }

        // True forward/lateral velocity projected onto the curving road frame
        val forwardAlongRoad = speed * cos(headingErr)
        val crossRoadVel = speed * sin(headingErr)
        val latGripRate = if (airborne) {
            2.6f
        } else {
            ((7.8f + surface.friction * 3.2f) * gripFactor - controls.rearBrake * 1.4f).coerceAtLeast(3.8f)
        }
        latVel += (crossRoadVel - latVel) * (dt * latGripRate).coerceAtMost(1f)

        // Advance along course spline using the component of velocity pointing down the street
        s += forwardAlongRoad.coerceAtLeast(speed * 0.20f) * dt
        lateral += latVel * dt
        val nextSmp = track.sampleAt(s)
        val nextBaseYaw = atan2(nextSmp.tx, -nextSmp.tz)
        val nextHeadingErr = wrapAngle(yaw - nextBaseYaw)

        // Realistic rear-wheel traction limit & drift driven by ACTUAL turning load (not road curve!)
        val gripLimit = (6.8f + loadout.gripRating * 3.8f) * surface.friction
        val cornerLoad = abs(yawTurnRate) * speed * 0.52f + abs(steerSmoothed) * controls.rearBrake * 5.2f
        val targetDrift = if (!airborne && speed > 6.5f) {
            ((cornerLoad - gripLimit * 0.52f) / (gripLimit * 0.72f)).coerceIn(0f, 1f)
        } else {
            0f
        }
        driftAmount += (targetDrift - driftAmount) * (dt * (if (targetDrift > driftAmount) 8.5f else 5.8f)).coerceAtMost(1f)
        val driftDir = if (abs(steerSmoothed) > 0.05f) (if (steerSmoothed > 0f) 1f else -1f) else 0f
        val targetSlip = driftDir * driftAmount * (0.12f + controls.rearBrake * 0.14f)
        driftSlipAngle += (targetSlip - driftSlipAngle) * (dt * 9.0f).coerceAtMost(1f)

        // Subtle realistic speed scrub while drifting sideways
        if (driftAmount > 0.15f && !airborne) {
            speed = (speed - driftAmount * (1.8f + controls.rearBrake * 1.4f) * dt).coerceAtLeast(4.5f)
        }

        // Front wheel & handlebar angle (shows counter-steer pulse + stabilizing counter-steer during drift!)
        val targetBarAngle = if (airborne) {
            steerSmoothed * 0.32f
        } else {
            (steerSmoothed * 0.24f * highSpeedWeight - counterSteerPulse * 0.18f - driftSlipAngle * 0.88f)
                .coerceIn(-0.42f, 0.42f)
        }
        handlebarAngle += (targetBarAngle - handlebarAngle) * (dt * 14f).coerceAtMost(1f)

        // Tight barrier collision: if the rider didn't steer into the curve, they crash into the wall!
        val maxLat = (nextSmp.halfWidth - 0.48f).coerceAtLeast(1.35f)
        if (abs(lateral) > maxLat) {
            val sideSign = if (lateral > 0f) 1f else -1f
            val wallImpactSpeed = abs(latVel)
            val wallAngle = abs(nextHeadingErr)
            lateral = lateral.coerceIn(-maxLat, maxLat)

            val intoWall = (sideSign > 0f && nextHeadingErr > 0.04f) || (sideSign < 0f && nextHeadingErr < -0.04f)
            if (speed >= 12.5f && intoWall && (wallImpactSpeed >= 2.6f || wallAngle >= 0.16f)) {
                triggerHighSpeedCrash(sideSign = -sideSign, eventText = "¡CHOCASTE EN LA CURVA!")
                return
            }

            // Shallow scrape or slow bump: harsh slowdown + tiny unstick without auto-steering the curve
            latVel = -sideSign * (wallImpactSpeed * 0.28f).coerceAtMost(2.5f)
            if (intoWall) {
                yaw = wrapAngle(yaw - sideSign * 0.08f)
            }
            rollVel *= -0.4f
            driftAmount *= 0.4f
            speed = (speed * 0.72f).coerceAtLeast(3.5f)
            cameraShake = (cameraShake + 0.42f).coerceAtMost(1f)
            emitEvent("¡ROCE DE VALLA!", 0.45f)
        }

        // Wooden ramp launch detection
        val onRamp = track.ramps.firstOrNull {
            s in it.sStart..it.sEnd && abs(lateral - it.lateralCenter) <= it.halfWidth + 0.35f
        }
        val justLeftRamp = track.ramps.firstOrNull {
            s > it.sEnd && s < it.sEnd + 3.5f && abs(lateral - it.lateralCenter) <= it.halfWidth + 0.5f &&
                it.sEnd > lastRampExitS + 4f
        }

        val (targetGroundY, nextSurf) = track.surfaceHeightAt(s, lateral)
        currentSurface = nextSurf

        if (!airborne && justLeftRamp != null) {
            lastRampExitS = justLeftRamp.sEnd
            airborne = true
            airStartMs = elapsedMs
            vertVel = (speed * 0.25f + justLeftRamp.launchHeight * 1.45f).coerceIn(4.6f, 8.2f)
            speed = (speed + 2.2f).coerceAtMost(topSpeed)
            score += 200
            emitEvent("¡GRAN SALTO!", 0.45f, "JUMP")
        } else if (!airborne && jumpBuffer > 0f && !wasCrashing) {
            jumpBuffer = 0f
            airborne = true
            airStartMs = elapsedMs
            vertVel = if (onRamp != null) 6.2f else 5.0f
            forkVel -= 2.4f
            emitEvent("BUNNY HOP", 0.25f, "HOP")
        }

        if (airborne) {
            vertVel -= 24.8f * dt // strong crisp gravity so jumps feel punchy & never floaty!
            altitude += vertVel * dt
            currentAirMs = elapsedMs - airStartMs
            // Mid-air fork & stair bounce relax smoothly
            forkCompression += (0.0f - forkCompression) * dt * 10f
            stairBounceY = (stairBounceY - dt * 1.4f).coerceAtLeast(0f)
            stairBounceVel = 0f
            stairPitchKick *= (1f - dt * 8f).coerceAtLeast(0f)
            stairPitchVel = 0f
            stairRollFlutter *= (1f - dt * 8f).coerceAtLeast(0f)
            lastStairStepIndex = -1
            if (altitude <= targetGroundY && vertVel < 0f) {
                altitude = targetGroundY
                airborne = false
                val airDuration = elapsedMs - airStartMs
                totalAirTimeMs += airDuration
                val impact = abs(vertVel)
                forkVel += (impact * 0.44f).coerceAtMost(4.2f)
                cameraShake = (impact / 16f).coerceAtMost(0.85f).coerceAtLeast(0.16f)
                if (airDuration >= 240L) {
                    val bonus = (airDuration / 6L).toInt().coerceIn(50, 800)
                    score += bonus
                    boostEnergy = (boostEnergy + 0.20f).coerceAtMost(1f)
                    if (impact < 11.2f + loadout.suspensionRating * 4.5f) {
                        speed = (speed + 2.0f).coerceAtMost(topSpeed)
                        emitEvent("¡ATERRIZAJE LIMPIO! +$bonus", 0.5f, "LAND")
                    } else {
                        speed *= 0.84f
                        emitEvent("IMPACTO FUERTE", 0.72f)
                    }
                }
                currentAirMs = 0L
                vertVel = 0f
            }
        } else {
            // Track terrain elevation smoothly on concrete treads & road surface
            altitude = targetGroundY
            vertVel = 0f

            // Physical step-by-step bike bouncing over real 3D stairs!
            val suspSoft = (1.28f - loadout.suspensionRating * 0.45f).coerceIn(0.68f, 1.15f)
            if (nextSurf == SurfaceType.STAIRS) {
                val stepIndex = (s / track.stairStepPitch).toInt()
                if (stepIndex != lastStairStepIndex) {
                    lastStairStepIndex = stepIndex
                    stairHitToken++
                    val speedFactor = (speed / 21f).coerceIn(0.32f, 1.38f)
                    val altStep = if (stepIndex % 2 == 0) 1.0f else 0.84f
                    // Tire bounces off each concrete step lip and slams the dual-crown fork!
                    val bounceImpulse = (1.72f * altStep + (stepIndex % 3) * 0.22f) * speedFactor * suspSoft
                    stairBounceVel = maxOf(stairBounceVel, bounceImpulse)
                    forkVel += (2.55f + (stepIndex % 3) * 0.36f) * speedFactor * suspSoft
                    // Front wheel drops off edge -> nose kicks up on contact, rocks back & forth
                    stairPitchVel += (if (stepIndex % 2 == 0) 1.48f else -1.12f) * speedFactor * suspSoft
                    stairRollFlutter = ((((stepIndex * 37) % 11) - 5) / 5f) * 0.036f * speedFactor * suspSoft
                    cameraShake = maxOf(cameraShake, (0.16f + 0.14f * speedFactor) * suspSoft)
                }
            } else {
                lastStairStepIndex = -1
            }

            // Integrate realistic rubber tire vertical hop with tiny secondary rebound on contact
            stairBounceVel -= 19.5f * dt
            stairBounceY += stairBounceVel * dt
            if (stairBounceY <= 0f) {
                stairBounceY = 0f
                stairBounceVel = if (abs(stairBounceVel) > 0.95f && nextSurf == SurfaceType.STAIRS) {
                    (-stairBounceVel * 0.24f).coerceAtMost(0.95f)
                } else {
                    0f
                }
            } else if (stairBounceY > 0.24f) {
                stairBounceY = 0.24f
                stairBounceVel = minOf(stairBounceVel, 0f)
            }

            // Spring-damper nose pitch kick & roll chatter decay
            val pitchSpring = -stairPitchKick * 82f - stairPitchVel * 10.5f
            stairPitchVel += pitchSpring * dt
            stairPitchKick = (stairPitchKick + stairPitchVel * dt).coerceIn(-0.14f, 0.14f)
            stairRollFlutter *= (1f - dt * 11f).coerceAtLeast(0f)

            // Real suspension chatter over stairs, cobblestones & dirt
            val stairImpulse = if (nextSurf == SurfaceType.STAIRS) {
                (0.24f + sin(s * PI * 3.0).toFloat() * 0.22f) * suspSoft
            } else {
                sin(s * 3.1f) * nextSurf.bumpiness * 0.08f
            }
            val brakeDive = brakeAmount * 0.42f * (1.15f - loadout.suspensionRating * 0.35f)
            val cornerGLoad = (abs(roll) / 0.52f).coerceIn(0f, 1f) * 0.22f
            val restComp = (0.14f + brakeDive + cornerGLoad + stairImpulse).coerceIn(0f, 0.95f)
            val springForce = (restComp - forkCompression) * suspStiffness - forkVel * suspDamping
            forkVel += springForce * dt
            forkCompression = (forkCompression + forkVel * dt).coerceIn(0f, 1.0f)
            if (driftAmount > 0.28f) {
                cameraShake = maxOf(cameraShake, driftAmount * 0.14f)
            }
        }

        // Boost pad check
        val hitPad = track.boostPads.firstOrNull {
            abs(s - it.s) < 3.0f && abs(lateral - it.lateralCenter) < it.halfWidth + 0.7f &&
                abs(it.s - lastPadS) > 10f
        }
        if (hitPad != null && !airborne) {
            lastPadS = hitPad.s
            speed = (speed + 6.5f).coerceAtMost(topSpeed + 2.5f)
            boostEnergy = (boostEnergy + 0.35f).coerceAtMost(1f)
            boostFlash = 1f
            score += 250
            emitEvent("¡TURBO URBANO!", 0.55f, "BOOST")
        }

        // Obstacle collision check (low timber logs kind == 2 clear easily with a bunny-hop!)
        val hitObs = track.obstacles.firstOrNull {
            val clearHeight = if (it.kind == 2) 0.46f else 0.95f
            val hitLen = if (it.kind == 2) 0.85f else 1.35f
            abs(s - it.s) < hitLen && abs(lateral - it.lateralCenter) < it.radius + 0.52f &&
                (altitude - targetGroundY) < clearHeight && abs(it.s - lastObstacleS) > 5f
        }
        if (hitObs != null && !wasCrashing) {
            lastObstacleS = hitObs.s
            if (speed >= 12.5f) { // >= 45 km/h -> dramatic short rider ejection + "Perdiste" card!
                triggerHighSpeedCrash(
                    sideSign = if (lateral >= 0f) -1f else 1f,
                    eventText = "¡CHOQUE FUERTE!",
                )
                return
            } else {
                crashes++
                cameraShake = 1.0f
                forkVel += 4.2f
                score = (score - 120).coerceAtLeast(0)
                crashTimer = 0.85f
                speed = (speed * 0.42f).coerceAtLeast(3.2f)
                emitEvent("¡GOLPE!", 1.0f, "CRASH")
            }
        }

        // Smooth bike visual slip/lean (yaw itself is 100% manual — NEVER snapped to baseYawHere!)
        val targetYawOffset = driftSlipAngle
        yawOffset += (targetYawOffset - yawOffset) * (dt * 11f).coerceAtMost(1f)

        val airPitch = if (airborne) (vertVel * 0.032f).coerceIn(-0.24f, 0.28f) else 0f
        val targetPitch = nextSmp.slope * 0.78f - brakeAmount * 0.09f + airPitch + (if (wasCrashing) sin(crashTimer * 18f) * 0.14f else 0f)
        pitch += (targetPitch - pitch) * (dt * 9f)

        // Authentic downhill bike lean driven by ACTUAL manual turning rate (upright when not turning!)
        val targetRoll = (
            (-yawTurnRate * 0.34f - steerSmoothed * 0.14f) * (0.72f + speedRatio * 0.36f) +
                (if (wasCrashing) sin(crashTimer * 22f) * 0.32f else 0f)
            ).coerceIn(-0.54f, 0.54f)
        val rollSpring = (targetRoll - roll) * 58f - rollVel * 8.6f
        rollVel += rollSpring * dt
        roll = (roll + rollVel * dt).coerceIn(-0.58f, 0.58f)
        cameraShake = (cameraShake - dt * 2.8f).coerceAtLeast(0f)

        val kmh = (speed * 3.6f).toInt()
        if (kmh > maxSpeedKmh) maxSpeedKmh = kmh

        // Record replay keyframe every ~30ms
        replaySampleAccum += dt
        if (replaySampleAccum >= 0.03f && replayFrames.size < 4500) {
            replaySampleAccum = 0f
            replayFrames.add(
                ReplayFrame(
                    elapsedMs = elapsedMs,
                    s = s,
                    lateral = lateral,
                    altitude = altitude,
                    yaw = yaw,
                    pitch = pitch,
                    roll = roll,
                    speedKmh = kmh,
                    steer = steerSmoothed,
                    forkCompression = forkCompression,
                    airborne = airborne,
                    crashing = wasCrashing,
                    stairBounceY = stairBounceY,
                    stairPitchKick = stairPitchKick,
                    stairRollFlutter = stairRollFlutter,
                    driftSlipAngle = driftSlipAngle,
                    driftAmount = driftAmount,
                    handlebarAngle = handlebarAngle,
                )
            )
        }

        // Finish arch crossing check (starts automatic braking down the flat plaza runoff!)
        if (s >= track.totalLength) {
            phase = RacePhase.FINISHED
            finishSettled = false
            finishAutoBrakeTime = 0f
            val timeScore = (16000L - elapsedMs / 8L).coerceIn(500L, 12000L).toInt()
            score = (score + timeScore + (if (crashes == 0) 1500 else 0)).coerceIn(200, 50000)
            emitEvent("¡META! FRENANDO EN LA PLAZA", 0.9f, "FINISH")
        }
    }

    fun worldPosition(): FloatArray {
        val smp = track.sampleAt(s)
        return floatArrayOf(
            smp.x + smp.nx * lateral,
            altitude,
            smp.z + smp.nz * lateral,
        )
    }

    fun progress(): Float = (s / track.totalLength).coerceIn(0f, 1f)
    fun speedKmh(): Int = (speed * 3.6f).toInt()

    private fun triggerHighSpeedCrash(sideSign: Float, eventText: String) {
        crashes++
        cameraShake = 1.0f
        forkVel += 4.2f
        score = (score - 120).coerceAtLeast(0)
        crashSpeedKmh = (speed * 3.6f).toInt()
        phase = RacePhase.CRASHED
        showCrashCard = false
        ejectTimer = 0f
        val speedScale = ((speed - 11f) / 18f).coerceIn(0.42f, 1.0f)
        ejectX = 0f
        ejectY = 0.22f
        ejectZ = -0.18f
        // Apex height ~55–72 cm above ground and ~1.2–1.6 m forward!
        ejectVelY = 3.15f + speedScale * 0.85f
        ejectVelZ = -(2.35f + speedScale * 1.35f)
        ejectVelX = sideSign * (0.55f + speedScale * 0.45f)
        ejectPitch = 0f
        ejectRoll = 0f
        ejectPitchVel = -3.8f - speedScale * 1.6f
        ejectRollVel = sideSign * (2.1f + speedScale * 1.2f)
        bikeTipRoll = roll
        bikeTipTarget = -sideSign * 1.18f
        speed = (speed * 0.24f).coerceAtMost(4.2f)
        airborne = false
        emitEvent(eventText, 1.0f, "CRASH")
    }

    private fun wrapAngle(angle: Float): Float {
        var a = angle
        while (a > PI.toFloat()) a -= (2f * PI.toFloat())
        while (a < -PI.toFloat()) a += (2f * PI.toFloat())
        return a
    }
}
