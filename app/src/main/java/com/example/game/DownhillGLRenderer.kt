package com.example.game

import android.graphics.Color
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.data.BikeLoadout
import com.example.data.RacerState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class ReplayCameraMode(val labelEs: String) {
    FPV("Primera Persona"),
    CHASE("Persecución"),
    DRONE("Dron Aéreo"),
}

data class CockpitVisualColors(
    val forkRgb: FloatArray,
    val cockpitRgb: FloatArray,
    val brakeRgb: FloatArray,
    val liveryRgb: FloatArray,
    val liverySecRgb: FloatArray,
)

class DownhillGLRenderer(
    private val physics: DownhillPhysics,
    private val getControls: () -> RiderControls,
    private val getRivals: () -> List<RacerState>,
    private val getReplayState: () -> Triple<Boolean, ReplayCameraMode, Float>,
    private val getLiveCameraMode: () -> ReplayCameraMode = { ReplayCameraMode.CHASE },
    private val onHudTick: () -> Unit,
    private val onFrameAdvanced: (Float) -> Unit,
) : GLSurfaceView.Renderer {

    private var worldProgram = 0
    private var skyProgram = 0

    private var uMvp = 0
    private var uModel = 0
    private var uSunDir = 0
    private var uSunColor = 0
    private var uSkyColor = 0
    private var uGroundAmbient = 0
    private var uFogColor = 0
    private var uFogDensity = 0
    private var uCameraPos = 0
    private var uTime = 0
    private var uIsDusk = 0

    private var aPos = 0
    private var aNormal = 0
    private var aColor = 0
    private var aMatId = 0

    private var skyPosAttr = 0
    private var skyTopUni = 0
    private var skyHorizonUni = 0
    private var skySunUni = 0

    private lateinit var skyQuad: FloatBuffer
    private var trackBuffer: FloatBuffer? = null
    private var trackVertexCount = 0
    private var finishCrowdShadowBuffer: FloatBuffer? = null
    private var finishCrowdShadowCount = 0
    private val finishCrowdBodyBuffers = arrayOfNulls<FloatBuffer>(4)
    private val finishCrowdBodyCounts = IntArray(4)
    private val finishCrowdArmsBuffers = arrayOfNulls<FloatBuffer>(4)
    private val finishCrowdArmsCounts = IntArray(4)
    private var bikeModelBuffer: FloatBuffer? = null
    private var bikeModelVertexCount = 0

    // Textured waving flags (Independiente Rivadavia Mendoza + Argentina)
    private var flagProgram = 0
    private var flagMvpUni = 0
    private var flagTimeUni = 0
    private var flagTexUni = 0
    private var flagFogColorUni = 0
    private var flagFogDensityUni = 0
    private var flagCamPosUni = 0
    private var flagPosAttr = 0
    private var flagUvAttr = 0
    private var flagWaveAttr = 0
    private var flagPhaseAttr = 0
    private var csirFlagTexId = 0
    private var argFlagTexId = 0
    private var csirFlagBuffer: FloatBuffer? = null
    private var csirFlagVertexCount = 0
    private var argFlagBuffer: FloatBuffer? = null
    private var argFlagVertexCount = 0

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    var replayFrameIndex = 0f
    var replayPaused = false
    private var lastFrameNs = 0L
    private var elapsedClock = 0f
    private var hudAccum = 0f
    private var viewWidth = 1
    private var viewHeight = 1

    private var cachedLoadoutKey = ""
    private var cockpitColors = parseLoadoutColors(physics.loadout)

    private fun parseHex(hex: String, fallback: FloatArray): FloatArray = try {
        val c = Color.parseColor(hex)
        floatArrayOf(Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
    } catch (_: Exception) {
        fallback
    }

    private fun parseLoadoutColors(loadout: BikeLoadout): CockpitVisualColors = CockpitVisualColors(
        forkRgb = parseHex(loadout.fork.primaryHex, floatArrayOf(0.85f, 0.65f, 0.18f)),
        cockpitRgb = parseHex(loadout.cockpit.primaryHex, floatArrayOf(0.18f, 0.20f, 0.24f)),
        brakeRgb = parseHex(loadout.brakes.primaryHex, floatArrayOf(0.95f, 0.62f, 0.05f)),
        liveryRgb = parseHex(loadout.livery.primaryHex, floatArrayOf(1.0f, 0.72f, 0.02f)),
        liverySecRgb = parseHex(loadout.livery.secondaryHex, floatArrayOf(0.08f, 0.10f, 0.14f)),
    )

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glDisable(GLES20.GL_CULL_FACE)

        worldProgram = createProgram(WORLD_VERT, WORLD_FRAG)
        uMvp = GLES20.glGetUniformLocation(worldProgram, "uMvp")
        uModel = GLES20.glGetUniformLocation(worldProgram, "uModel")
        uSunDir = GLES20.glGetUniformLocation(worldProgram, "uSunDir")
        uSunColor = GLES20.glGetUniformLocation(worldProgram, "uSunColor")
        uSkyColor = GLES20.glGetUniformLocation(worldProgram, "uSkyColor")
        uGroundAmbient = GLES20.glGetUniformLocation(worldProgram, "uGroundAmbient")
        uFogColor = GLES20.glGetUniformLocation(worldProgram, "uFogColor")
        uFogDensity = GLES20.glGetUniformLocation(worldProgram, "uFogDensity")
        uCameraPos = GLES20.glGetUniformLocation(worldProgram, "uCameraPos")
        uTime = GLES20.glGetUniformLocation(worldProgram, "uTime")
        uIsDusk = GLES20.glGetUniformLocation(worldProgram, "uIsDusk")

        aPos = GLES20.glGetAttribLocation(worldProgram, "aPos")
        aNormal = GLES20.glGetAttribLocation(worldProgram, "aNormal")
        aColor = GLES20.glGetAttribLocation(worldProgram, "aColor")
        aMatId = GLES20.glGetAttribLocation(worldProgram, "aMatId")

        skyProgram = createProgram(SKY_VERT, SKY_FRAG)
        skyPosAttr = GLES20.glGetAttribLocation(skyProgram, "aPos")
        skyTopUni = GLES20.glGetUniformLocation(skyProgram, "uTop")
        skyHorizonUni = GLES20.glGetUniformLocation(skyProgram, "uHorizon")
        skySunUni = GLES20.glGetUniformLocation(skyProgram, "uSunColor")

        flagProgram = createProgram(FLAG_VERT, FLAG_FRAG)
        flagMvpUni = GLES20.glGetUniformLocation(flagProgram, "uMvp")
        flagTimeUni = GLES20.glGetUniformLocation(flagProgram, "uTime")
        flagTexUni = GLES20.glGetUniformLocation(flagProgram, "uTex")
        flagFogColorUni = GLES20.glGetUniformLocation(flagProgram, "uFogColor")
        flagFogDensityUni = GLES20.glGetUniformLocation(flagProgram, "uFogDensity")
        flagCamPosUni = GLES20.glGetUniformLocation(flagProgram, "uCameraPos")
        flagPosAttr = GLES20.glGetAttribLocation(flagProgram, "aPos")
        flagUvAttr = GLES20.glGetAttribLocation(flagProgram, "aUv")
        flagWaveAttr = GLES20.glGetAttribLocation(flagProgram, "aWaveWeight")
        flagPhaseAttr = GLES20.glGetAttribLocation(flagProgram, "aPhase")

        csirFlagTexId = FlagTextureFactory.uploadTexture(FlagTextureFactory.createIndependienteRivadaviaBitmap())
        argFlagTexId = FlagTextureFactory.uploadTexture(FlagTextureFactory.createArgentinaFlagBitmap())

        val quadVerts = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, -1f, 1f, 1f, -1f, 1f, 1f)
        skyQuad = ByteBuffer.allocateDirect(quadVerts.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(quadVerts); position(0) }

        buildTrackMesh(physics.track)
        buildFinishCrowdRingBuffers(physics.track)
        buildBikeModelMesh()
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewWidth = width.coerceAtLeast(1)
        viewHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewWidth, viewHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = now
        elapsedClock += dt

        val newKey = "${physics.loadout.fork.id}_${physics.loadout.cockpit.id}_${physics.loadout.brakes.id}_${physics.loadout.livery.id}"
        if (newKey != cachedLoadoutKey) {
            cachedLoadoutKey = newKey
            cockpitColors = parseLoadoutColors(physics.loadout)
            buildBikeModelMesh()
        }

        val (inReplay, replayCam, playbackSpeed) = getReplayState()
        val controls = getControls()

        val renderS: Float
        val renderLat: Float
        val renderAlt: Float
        val renderYaw: Float
        val renderPitch: Float
        val renderRoll: Float
        val renderSteer: Float
        val renderFork: Float
        val renderSpeedKmh: Int
        val renderAir: Boolean
        val renderStairBounce: Float
        val renderStairPitch: Float
        val renderStairRoll: Float
        val renderDriftAmount: Float
        val renderDriftSlip: Float
        val renderBarAngle: Float

        if (inReplay && physics.replayFrames.isNotEmpty()) {
            if (!replayPaused) {
                replayFrameIndex += (dt / 0.03f) * playbackSpeed
                if (replayFrameIndex >= physics.replayFrames.lastIndex.toFloat()) replayFrameIndex = 0f
            }
            val i0 = replayFrameIndex.toInt().coerceIn(0, physics.replayFrames.lastIndex)
            val rf = physics.replayFrames[i0]
            renderS = rf.s; renderLat = rf.lateral; renderAlt = rf.altitude
            renderYaw = rf.yaw; renderPitch = rf.pitch; renderRoll = rf.roll
            renderSteer = rf.steer; renderFork = rf.forkCompression
            renderSpeedKmh = rf.speedKmh; renderAir = rf.airborne
            renderStairBounce = rf.stairBounceY
            renderStairPitch = rf.stairPitchKick
            renderStairRoll = rf.stairRollFlutter
            renderDriftAmount = rf.driftAmount
            renderDriftSlip = rf.driftSlipAngle
            renderBarAngle = rf.handlebarAngle
        } else {
            physics.step(dt, controls)
            onFrameAdvanced(dt)
            renderS = physics.s; renderLat = physics.lateral; renderAlt = physics.altitude
            renderYaw = physics.yaw; renderPitch = physics.pitch; renderRoll = physics.roll
            renderSteer = physics.steerSmoothed; renderFork = physics.forkCompression
            renderSpeedKmh = physics.speedKmh(); renderAir = physics.airborne
            renderStairBounce = physics.stairBounceY
            renderStairPitch = physics.stairPitchKick
            renderStairRoll = physics.stairRollFlutter
            renderDriftAmount = physics.driftAmount
            renderDriftSlip = physics.driftSlipAngle
            renderBarAngle = physics.handlebarAngle
        }

        hudAccum += dt
        if (hudAccum >= 0.06f) {
            hudAccum = 0f
            onHudTick()
        }

        val palette = physics.track.definition.palette
        GLES20.glClearColor(palette.fogColor[0], palette.fogColor[1], palette.fogColor[2], 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // 1. Sky dome atmospheric backdrop (overcast / golden alpine sky)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(skyProgram)
        GLES20.glUniform3fv(skyTopUni, 1, palette.skyTop, 0)
        GLES20.glUniform3fv(skyHorizonUni, 1, palette.skyHorizon, 0)
        GLES20.glUniform3fv(skySunUni, 1, palette.sunColor, 0)
        GLES20.glEnableVertexAttribArray(skyPosAttr)
        GLES20.glVertexAttribPointer(skyPosAttr, 2, GLES20.GL_FLOAT, false, 0, skyQuad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        GLES20.glDisableVertexAttribArray(skyPosAttr)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)

        // 2. Authentic GoPro Ultra-Wide Action Cam FOV (76° -> 94° when blasting downhill or airborne!)
        val speedNorm = (renderSpeedKmh / 100f).coerceIn(0f, 1.2f)
        val targetFov = 78f + speedNorm * 12f + physics.boostFlash * 4f + (if (renderAir) 6f else 0f)
        val aspect = viewWidth.toFloat() / viewHeight.toFloat()
        Matrix.perspectiveM(projMatrix, 0, targetFov, aspect, 0.12f, 380f)

        val smp = physics.track.sampleAt(renderS)
        val px = smp.x + smp.nx * renderLat
        val py = renderAlt
        val pz = smp.z + smp.nz * renderLat

        val fwdX = sin(renderYaw)
        val fwdZ = -cos(renderYaw)
        val shake = if (inReplay) 0f else (sin(elapsedClock * 65f) * physics.cameraShake * 0.10f)
        val shakeY = if (inReplay) 0f else (cos(elapsedClock * 78f) * physics.cameraShake * 0.08f)

        val camX: Float; val camY: Float; val camZ: Float
        val lookX: Float; val lookY: Float; val lookZ: Float
        val upX: Float; val upY: Float

        val activeMode = if (inReplay) replayCam else getLiveCameraMode()
        val isFinishCelebration = !inReplay && physics.phase == RacePhase.FINISHED && physics.finishSettled
        val isCrashView = !inReplay && physics.phase == RacePhase.CRASHED
        when {
            isFinishCelebration -> {
                // Slow triumphant orbit showing rider, full-face helmet, parked bikes & all 500 jumping fans!
                val orbitAngle = elapsedClock * 0.42f + 0.8f
                val dist = 6.8f
                camX = px + cos(orbitAngle) * dist
                camY = py + 2.65f + sin(orbitAngle * 0.6f) * 0.45f
                camZ = pz + sin(orbitAngle) * dist
                lookX = px
                lookY = py + 1.15f
                lookZ = pz
                upX = 0f; upY = 1f
            }
            isCrashView -> {
                // Pull camera smoothly to a clear side-rear angle so you watch the rider fly off the bike even from FPV!
                val rightX = cos(renderYaw)
                val rightZ = sin(renderYaw)
                camX = px - fwdX * 4.4f + rightX * 1.9f + shake * 0.45f
                camY = py + 2.35f + shakeY * 0.45f
                camZ = pz - fwdZ * 4.4f + rightZ * 1.9f
                lookX = px + fwdX * 0.9f
                lookY = py + 0.85f + physics.ejectY * 0.35f
                lookZ = pz + fwdZ * 0.9f
                upX = 0f; upY = 1f
            }
            activeMode == ReplayCameraMode.FPV -> {
                // Chest/Helmet-mount GoPro angle tilted down slightly to show front tan-wall wheel, fork, frame & cheering valley!
                val eyeHeight = 1.66f - renderFork * 0.18f + renderStairBounce * 0.72f + shakeY
                camX = px + shake
                camY = py + eyeHeight
                camZ = pz
                val fpvApexX = smp.nx * renderSteer * 1.45f
                val fpvApexZ = smp.nz * renderSteer * 1.45f
                lookX = camX + fwdX * 16f + fpvApexX
                lookY = camY + sin(renderPitch + renderStairPitch * 0.45f) * 15f - (if (renderAir) 4.1f else 2.5f)
                lookZ = camZ + fwdZ * 16f + fpvApexZ
                // Rider's head stays slightly steadier than the bike lean underneath
                val fpvRoll = renderRoll * 0.56f + renderStairRoll * 0.6f
                upX = sin(fpvRoll)
                upY = cos(fpvRoll)
            }
            activeMode == ReplayCameraMode.CHASE -> {
                // High GoPro Hero 12 third-person chase boom with apex anticipation & natural corner lean follow
                val latSwing = renderSteer * 0.72f - renderDriftSlip * 0.85f
                val apexLead = renderSteer * 1.35f
                camX = px - fwdX * 4.15f + smp.nx * latSwing + shake * 0.55f
                camY = py + 2.42f - renderFork * 0.09f + renderStairBounce * 0.28f + shakeY * 0.55f
                camZ = pz - fwdZ * 4.15f + smp.nz * latSwing
                lookX = px + fwdX * 13.5f + smp.nx * apexLead
                lookY = py + 0.52f + renderStairBounce * 0.18f + sin(renderPitch) * 6f
                lookZ = pz + fwdZ * 13.5f + smp.nz * apexLead
                val chaseRoll = renderRoll * 0.42f
                upX = sin(chaseRoll)
                upY = cos(chaseRoll)
            }
            else -> {
                val orbitAngle = elapsedClock * 0.65f
                val dist = 8.4f
                camX = px + cos(orbitAngle) * dist
                camY = py + 4.4f + sin(orbitAngle * 0.7f) * 1.1f
                camZ = pz + sin(orbitAngle) * dist
                lookX = px + fwdX * 2.5f
                lookY = py + 1.1f
                lookZ = pz + fwdZ * 2.5f
                upX = 0f; upY = 1f
            }
        }

        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, lookX, lookY, lookZ, upX, upY, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glUseProgram(worldProgram)
        GLES20.glUniform3fv(uSunDir, 1, palette.sunDir, 0)
        GLES20.glUniform3fv(uSunColor, 1, palette.sunColor, 0)
        GLES20.glUniform3fv(uSkyColor, 1, palette.skyTop, 0)
        GLES20.glUniform3fv(uGroundAmbient, 1, palette.groundTint, 0)
        GLES20.glUniform3fv(uFogColor, 1, palette.fogColor, 0)
        GLES20.glUniform1f(uFogDensity, if (palette.isDusk) 0.0072f else 0.0054f)
        GLES20.glUniform3f(uCameraPos, camX, camY, camZ)
        GLES20.glUniform1f(uTime, elapsedClock)
        GLES20.glUniform1f(uIsDusk, if (palette.isDusk) 1f else 0f)

        // 3. Draw terrain, jumps, tire walls, ropes, flags, trees & buildings
        Matrix.setIdentityM(modelMatrix, 0)
        drawBuffer(trackBuffer, trackVertexCount, modelMatrix, vpMatrix)

        // 3b. Draw textured waving Independiente Rivadavia (CSIR) & Argentina flags on buildings
        drawTexturedFlags(camX, camY, camZ, palette.fogColor, if (palette.isDusk) 0.0072f else 0.0054f)

        // Restore world program for dynamic crowd & rider
        GLES20.glUseProgram(worldProgram)

        // 4. Draw animated cheering crowd (jumping bounce wave + ground shadows!)
        buildAndDrawDynamicCrowd(renderS)

        // 4b. Draw massive 500-person circular celebration ring with 4 staggered JUMPING wave groups!
        if (renderS > physics.track.totalLength - 230f || activeMode == ReplayCameraMode.DRONE || isFinishCelebration) {
            Matrix.setIdentityM(modelMatrix, 0)
            drawBuffer(finishCrowdShadowBuffer, finishCrowdShadowCount, modelMatrix, vpMatrix)
            val excitement = if (physics.phase == RacePhase.FINISHED) 1.0f else 0.78f
            for (g in 0 until 4) {
                val phase = elapsedClock * 6.4f + g * 1.57f
                val hopWave = sin(phase).let { if (it > 0f) it else 0f }
                val jumpY = hopWave * hopWave * 0.46f * excitement
                val armExtra = abs(sin(elapsedClock * 8.6f + g * 1.1f)) * 0.14f

                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, 0f, jumpY, 0f)
                drawBuffer(finishCrowdBodyBuffers[g], finishCrowdBodyCounts[g], modelMatrix, vpMatrix)

                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, 0f, jumpY + armExtra, 0f)
                drawBuffer(finishCrowdArmsBuffers[g], finishCrowdArmsCounts[g], modelMatrix, vpMatrix)
            }
        }

        // 5. Draw live rivals if present
        for (rival in getRivals()) {
            val rs = (rival.progress.toFloat() * physics.track.totalLength).coerceIn(0f, physics.track.totalLength)
            val rSmp = physics.track.sampleAt(rs)
            val rYaw = atan2(rSmp.tx, -rSmp.tz)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, rSmp.x + rSmp.nx * rival.lateralOffset.toFloat(), rival.altitude.toFloat(), rSmp.z + rSmp.nz * rival.lateralOffset.toFloat())
            Matrix.rotateM(modelMatrix, 0, (-rYaw * 180f / PI.toFloat()), 0f, 1f, 0f)
            drawBuffer(bikeModelBuffer, bikeModelVertexCount, modelMatrix, vpMatrix)
        }

        // 6. Draw bike-shaped projected shadow directly on the ground surface (stays grounded while jumping & bouncing!)
        val groundY = physics.track.surfaceHeightAt(renderS, renderLat).first
        val riderY = py + renderStairBounce
        if (activeMode != ReplayCameraMode.FPV || isFinishCelebration || isCrashView) {
            if (!isCrashView && !renderAir && renderDriftAmount > 0.14f) {
                drawDriftDustPuffs(
                    px = px,
                    groundY = groundY,
                    pz = pz,
                    yawRad = renderYaw,
                    driftAmount = renderDriftAmount,
                    driftSlip = renderDriftSlip,
                )
            }
            drawBikeGroundShadow(
                px = px,
                groundY = groundY,
                pz = pz,
                airHeight = (riderY - groundY).coerceAtLeast(0f),
                yawRad = renderYaw,
                steer = renderBarAngle * 1.4f,
                sunDir = palette.sunDir,
            )
            drawDetailedChaseRider(
                px = px,
                py = riderY,
                pz = pz,
                yawRad = renderYaw,
                pitchRad = renderPitch + renderStairPitch,
                rollRad = if (isCrashView) physics.bikeTipRoll else (renderRoll + renderStairRoll),
                steer = renderSteer,
                handlebarAngle = renderBarAngle,
                forkComp = renderFork,
                wheelSpin = physics.wheelSpin,
                airborne = renderAir,
                isEjected = isCrashView,
                ejectX = physics.ejectX,
                ejectY = physics.ejectY,
                ejectZ = physics.ejectZ,
                ejectPitch = physics.ejectPitch,
                ejectRoll = physics.ejectRoll,
            )
        } else {
            drawRealisticActionCamCockpit(
                steer = renderSteer,
                handlebarAngle = renderBarAngle,
                rollRad = renderRoll,
                forkCompression = renderFork,
                brakeAmount = physics.brakeAmount,
                speedKmh = renderSpeedKmh,
                wheelSpin = physics.wheelSpin,
                airborne = renderAir,
                stairBounce = renderStairBounce,
            )
        }
    }

    private fun drawDriftDustPuffs(
        px: Float,
        groundY: Float,
        pz: Float,
        yawRad: Float,
        driftAmount: Float,
        driftSlip: Float,
    ) {
        val mb = MeshBuilder(420)
        val slideDir = if (driftSlip >= 0f) -1f else 1f
        val dustCol = if (physics.currentSurface == SurfaceType.DIRT) {
            floatArrayOf(0.72f, 0.59f, 0.44f)
        } else {
            floatArrayOf(0.76f, 0.74f, 0.72f)
        }
        for (i in 0 until 6) {
            val age = ((elapsedClock * 8.5f + i * 0.41f) % 1f)
            val puffSize = (0.09f + age * 0.24f) * (0.55f + driftAmount * 0.65f)
            val backZ = 0.88f + age * 1.65f
            val sideX = slideDir * (0.06f + age * 0.55f) + sin(elapsedClock * 11f + i * 2.1f) * 0.08f
            val liftY = 0.10f + age * 0.44f
            val shade = 1.0f - age * 0.24f
            mb.box(
                sideX, liftY, backZ,
                puffSize, puffSize * 0.72f, puffSize,
                dustCol[0] * shade, dustCol[1] * shade, dustCol[2] * shade, 0f,
            )
        }
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, px, groundY, pz)
        Matrix.rotateM(modelMatrix, 0, (-yawRad * 180f / PI.toFloat()), 0f, 1f, 0f)
        drawBuffer(mb.toFloatBuffer(), mb.vertexCount, modelMatrix, vpMatrix)
    }

    /**
     * Renders realistic articulated cheering spectators within 135m of the camera with natural hang-time JUMPS,
     * varied clothing/skin tones/hair/caps, waving arms, and ground shadows that shrink as they jump!
     */
    private fun buildAndDrawDynamicCrowd(riderS: Float) {
        val visible = physics.track.spectators.filter { it.s in (riderS - 20f)..(riderS + 140f) }
        if (visible.isEmpty()) return
        val mb = MeshBuilder(visible.size * 920)
        for (sp in visible) {
            val nearBoost = (1f - (abs(sp.s - riderS) / 38f)).coerceIn(0f, 1f)
            val hopFreq = 5.4f + nearBoost * 2.8f
            val rawSin = sin(elapsedClock * hopFreq + sp.phaseOffset).let { if (it > 0f) it else 0f }
            // Realistic jump hang-time curve
            val jumpHeight = rawSin * rawSin * (0.16f + nearBoost * 0.34f)
            val wave = sin(elapsedClock * (7.2f + nearBoost * 3.8f) + sp.phaseOffset) * (0.18f + nearBoost * 0.26f)
            val hs = sp.heightScale
            val by = sp.y + jumpHeight
            val tx = -sp.faceZ
            val tz = sp.faceX
            val fx = sp.faceX
            val fz = sp.faceZ

            // Grounded contact shadow shrinking realistically when spectator jumps into the air!
            val shScale = (1.0f - jumpHeight * 0.9f).coerceIn(0.55f, 1.0f)
            val sr = 0.31f * shScale
            mb.quad(
                sp.x - sr, sp.y + 0.03f, sp.z - sr * 0.9f,
                sp.x + sr * 1.15f, sp.y + 0.03f, sp.z - sr * 0.9f,
                sp.x + sr * 1.15f, sp.y + 0.03f, sp.z + sr,
                sp.x - sr, sp.y + 0.03f, sp.z + sr,
                0.08f, 0.09f, 0.12f, 0f, 0f, 1f, 0f,
            )

            // Subtle leg tuck while mid-jump
            val legLift = jumpHeight * 0.25f
            // Shoes
            mb.box(sp.x - tx * 0.11f + fx * 0.04f, by + 0.05f + legLift, sp.z - tz * 0.11f + fz * 0.04f, 0.11f, 0.09f, 0.20f, 0.16f, 0.16f, 0.18f, 0f)
            mb.box(sp.x + tx * 0.11f + fx * 0.04f, by + 0.05f + legLift, sp.z + tz * 0.11f + fz * 0.04f, 0.11f, 0.09f, 0.20f, 0.16f, 0.16f, 0.18f, 0f)
            // Legs (varied jeans/cargo/track pants)
            mb.segment(sp.x - tx * 0.11f, by + 0.08f + legLift, sp.z - tz * 0.11f, sp.x - tx * 0.10f, by + 0.78f * hs, sp.z - tz * 0.10f, 0.072f, sp.pantsR, sp.pantsG, sp.pantsB, 0f, 5)
            mb.segment(sp.x + tx * 0.11f, by + 0.08f + legLift, sp.z + tz * 0.11f, sp.x + tx * 0.10f, by + 0.78f * hs, sp.z + tz * 0.10f, 0.072f, sp.pantsR, sp.pantsG, sp.pantsB, 0f, 5)
            // Hips / Waist
            mb.box(sp.x, by + 0.80f * hs, sp.z, 0.36f, 0.16f * hs, 0.21f, sp.pantsR * 0.9f, sp.pantsG * 0.9f, sp.pantsB * 0.9f, 0f)
            // Torso jacket/hoodie + subtle shirt chest accent
            mb.box(sp.x, by + 1.12f * hs, sp.z, 0.44f, 0.54f * hs, 0.24f, sp.jacketR, sp.jacketG, sp.jacketB, 0f)
            mb.box(sp.x + fx * 0.125f, by + 1.16f * hs, sp.z + fz * 0.125f, 0.14f, 0.36f * hs, 0.03f, sp.jacketR * 0.72f + 0.25f, sp.jacketG * 0.72f + 0.25f, sp.jacketB * 0.72f + 0.25f, 0f)
            // Neck & Head with varied realistic skin tone
            mb.cylinderY(sp.x, by + 1.38f * hs, by + 1.47f * hs, sp.z, 0.06f, sp.skinR * 0.92f, sp.skinG * 0.92f, sp.skinB * 0.92f, 0f, 5)
            mb.box(sp.x, by + 1.56f * hs, sp.z, 0.23f, 0.24f * hs, 0.23f, sp.skinR, sp.skinG, sp.skinB, 0f)
            // Hair or baseball cap with brim
            if (sp.wearsCap) {
                mb.box(sp.x, by + 1.67f * hs, sp.z, 0.25f, 0.10f * hs, 0.25f, sp.jacketR * 0.78f, sp.jacketG * 0.78f, sp.jacketB * 0.78f, 0f)
                mb.box(sp.x + fx * 0.14f, by + 1.64f * hs, sp.z + fz * 0.14f, 0.22f, 0.035f, 0.14f, sp.jacketR * 0.65f, sp.jacketG * 0.65f, sp.jacketB * 0.65f, 0f)
            } else {
                mb.box(sp.x, by + 1.66f * hs, sp.z, 0.245f, 0.10f * hs, 0.245f, sp.hairR, sp.hairG, sp.hairB, 0f)
            }

            // Articulated cheering arms & hands!
            if (sp.armsRaised || nearBoost > 0.22f) {
                val lElbowX = sp.x - tx * 0.34f + fx * 0.06f
                val lElbowZ = sp.z - tz * 0.34f + fz * 0.06f
                val lHandX = sp.x - tx * (0.38f + wave * 0.32f) + fx * 0.10f
                val lHandZ = sp.z - tz * (0.38f + wave * 0.32f) + fz * 0.10f
                val lHandY = by + (1.84f + wave * 0.16f) * hs
                mb.segment(sp.x - tx * 0.23f, by + 1.32f * hs, sp.z - tz * 0.23f, lElbowX, by + 1.54f * hs, lElbowZ, 0.056f, sp.jacketR, sp.jacketG, sp.jacketB, 0f, 4)
                mb.segment(lElbowX, by + 1.54f * hs, lElbowZ, lHandX, lHandY, lHandZ, 0.048f, sp.jacketR * 0.94f, sp.jacketG * 0.94f, sp.jacketB * 0.94f, 0f, 4)
                mb.box(lHandX, lHandY + 0.03f, lHandZ, 0.075f, 0.075f, 0.075f, sp.skinR, sp.skinG, sp.skinB, 0f)

                val rElbowX = sp.x + tx * 0.34f + fx * 0.06f
                val rElbowZ = sp.z + tz * 0.34f + fz * 0.06f
                val rHandX = sp.x + tx * (0.38f - wave * 0.32f) + fx * 0.10f
                val rHandZ = sp.z + tz * (0.38f - wave * 0.32f) + fz * 0.10f
                val rHandY = by + (1.84f - wave * 0.16f) * hs
                mb.segment(sp.x + tx * 0.23f, by + 1.32f * hs, sp.z + tz * 0.23f, rElbowX, by + 1.54f * hs, rElbowZ, 0.056f, sp.jacketR, sp.jacketG, sp.jacketB, 0f, 4)
                mb.segment(rElbowX, by + 1.54f * hs, rElbowZ, rHandX, rHandY, rHandZ, 0.048f, sp.jacketR * 0.94f, sp.jacketG * 0.94f, sp.jacketB * 0.94f, 0f, 4)
                mb.box(rHandX, rHandY + 0.03f, rHandZ, 0.075f, 0.075f, 0.075f, sp.skinR, sp.skinG, sp.skinB, 0f)
            } else {
                mb.segment(sp.x - tx * 0.24f, by + 1.30f * hs, sp.z - tz * 0.24f, sp.x - tx * 0.28f, by + 0.88f * hs, sp.z - tz * 0.28f, 0.052f, sp.jacketR, sp.jacketG, sp.jacketB, 0f, 4)
                mb.segment(sp.x + tx * 0.24f, by + 1.30f * hs, sp.z + tz * 0.24f, sp.x + tx * 0.28f, by + 0.88f * hs, sp.z + tz * 0.28f, 0.052f, sp.jacketR, sp.jacketG, sp.jacketB, 0f, 4)
            }
        }
        Matrix.setIdentityM(modelMatrix, 0)
        drawBuffer(mb.toFloatBuffer(), mb.vertexCount, modelMatrix, vpMatrix)
    }

    /**
     * Bakes the 500-person circular finish stadium celebration crowd into 4 staggered JUMPING GPU wave groups
     * + grounded static shadow discs so all 500 fans leap and cheer realistically at 60 FPS with zero allocation!
     */
    private fun buildFinishCrowdRingBuffers(track: DownhillTrack) {
        val ring = track.finishCrowdRing
        if (ring.isEmpty()) return
        val shadowMb = MeshBuilder(ring.size * 60)
        val bodyMbs = Array(4) { MeshBuilder(ring.size * 180) }
        val armsMbs = Array(4) { MeshBuilder(ring.size * 110) }

        ring.forEachIndexed { idx, sp ->
            val g = idx % 4
            val bMb = bodyMbs[g]
            val aMb = armsMbs[g]
            val hs = sp.heightScale
            val by = sp.y
            val tx = -sp.faceZ
            val tz = sp.faceX
            val fx = sp.faceX
            val fz = sp.faceZ

            // Grounded daylight contact shadow disc
            shadowMb.quad(
                sp.x - 0.30f, by + 0.035f, sp.z - 0.28f,
                sp.x + 0.36f, by + 0.035f, sp.z - 0.28f,
                sp.x + 0.36f, by + 0.035f, sp.z + 0.32f,
                sp.x - 0.30f, by + 0.035f, sp.z + 0.32f,
                0.08f, 0.09f, 0.12f, 0f, 0f, 1f, 0f,
            )

            // Distinct left/right shoes + pants legs
            bMb.box(sp.x - tx * 0.10f + fx * 0.04f, by + 0.05f, sp.z - tz * 0.10f + fz * 0.04f, 0.11f, 0.09f, 0.18f, 0.15f, 0.15f, 0.17f, 0f)
            bMb.box(sp.x + tx * 0.10f + fx * 0.04f, by + 0.05f, sp.z + tz * 0.10f + fz * 0.04f, 0.11f, 0.09f, 0.18f, 0.15f, 0.15f, 0.17f, 0f)
            bMb.box(sp.x - tx * 0.10f, by + 0.42f * hs, sp.z - tz * 0.10f, 0.15f, 0.72f * hs, 0.16f, sp.pantsR, sp.pantsG, sp.pantsB, 0f)
            bMb.box(sp.x + tx * 0.10f, by + 0.42f * hs, sp.z + tz * 0.10f, 0.15f, 0.72f * hs, 0.16f, sp.pantsR, sp.pantsG, sp.pantsB, 0f)
            // Colorful torso jacket/hoodie
            bMb.box(sp.x, by + 1.08f * hs, sp.z, 0.44f, 0.58f * hs, 0.25f, sp.jacketR, sp.jacketG, sp.jacketB, 0f)
            // Neck + Head with varied skin tones
            bMb.box(sp.x, by + 1.40f * hs, sp.z, 0.12f, 0.10f * hs, 0.12f, sp.skinR * 0.9f, sp.skinG * 0.9f, sp.skinB * 0.9f, 0f)
            bMb.box(sp.x, by + 1.54f * hs, sp.z, 0.23f, 0.24f * hs, 0.23f, sp.skinR, sp.skinG, sp.skinB, 0f)
            // Hair or cap
            if (sp.wearsCap) {
                bMb.box(sp.x, by + 1.66f * hs, sp.z, 0.25f, 0.10f * hs, 0.25f, sp.jacketR * 0.80f, sp.jacketG * 0.80f, sp.jacketB * 0.80f, 0f)
            } else {
                bMb.box(sp.x, by + 1.65f * hs, sp.z, 0.24f, 0.09f * hs, 0.24f, sp.hairR, sp.hairG, sp.hairB, 0f)
            }

            // Articulated raised cheering arms + hands in group animated buffer!
            aMb.segment(sp.x - tx * 0.24f, by + 1.32f * hs, sp.z - tz * 0.24f, sp.x - tx * 0.36f, by + 1.82f * hs, sp.z - tz * 0.36f, 0.056f, sp.jacketR, sp.jacketG, sp.jacketB, 0f, 4)
            aMb.box(sp.x - tx * 0.36f, by + 1.86f * hs, sp.z - tz * 0.36f, 0.08f, 0.08f, 0.08f, sp.skinR, sp.skinG, sp.skinB, 0f)
            aMb.segment(sp.x + tx * 0.24f, by + 1.32f * hs, sp.z + tz * 0.24f, sp.x + tx * 0.36f, by + 1.82f * hs, sp.z + tz * 0.36f, 0.056f, sp.jacketR, sp.jacketG, sp.jacketB, 0f, 4)
            aMb.box(sp.x + tx * 0.36f, by + 1.86f * hs, sp.z + tz * 0.36f, 0.08f, 0.08f, 0.08f, sp.skinR, sp.skinG, sp.skinB, 0f)
        }

        finishCrowdShadowBuffer = shadowMb.toFloatBuffer()
        finishCrowdShadowCount = shadowMb.vertexCount
        for (g in 0 until 4) {
            finishCrowdBodyBuffers[g] = bodyMbs[g].toFloatBuffer()
            finishCrowdBodyCounts[g] = bodyMbs[g].vertexCount
            finishCrowdArmsBuffers[g] = armsMbs[g].toFloatBuffer()
            finishCrowdArmsCounts[g] = armsMbs[g].vertexCount
        }
    }

    /**
     * Ultra-realistic GoPro Chest-Cam First-Person Bike inspired directly by the user's reference photo:
     * Full spinning tan-wall front wheel + spokes + brake rotor, dual-crown fork stanchions,
     * number plate (#33), curved hydraulic brake cables, top/down frame tubes, rear coil shock,
     * handlebars, pulling brake levers, AND rider's right boot on the pedal!
     */
    private fun drawRealisticActionCamCockpit(
        steer: Float,
        handlebarAngle: Float = 0f,
        rollRad: Float = 0f,
        forkCompression: Float,
        brakeAmount: Float,
        speedKmh: Int,
        wheelSpin: Float,
        airborne: Boolean,
        stairBounce: Float = 0f,
    ) {
        val mb = MeshBuilder(14000)
        val bar = cockpitColors.cockpitRgb
        val fork = cockpitColors.forkRgb
        val brk = cockpitColors.brakeRgb
        val liv = cockpitColors.liveryRgb
        val sec = cockpitColors.liverySecRgb

        val bounce = sin(wheelSpin * 0.45f) * (speedKmh / 140f) * 0.010f + stairBounce * 0.34f
        val forkDrop = -forkCompression * 0.09f + bounce
        val whipTilt = if (airborne) 0.16f + steer * 0.22f else handlebarAngle * 0.85f

        // 1. FULL EXPOSED SPINNING TAN-WALL FRONT WHEEL (Hero feature of the photo!)
        mb.bikeWheel(
            cx = 0.0f,
            cy = -0.34f + forkDrop * 0.35f,
            cz = -1.24f,
            outerRadius = 0.335f,
            tireThickness = 0.056f,
            wheelSpin = wheelSpin,
            tanSidewall = true,
            segments = 22,
        )

        // 2. Dual-crown suspension fork legs extending straight down to front wheel axle!
        val axleY = -0.34f + forkDrop * 0.35f
        val crownY = -0.25f + forkDrop * 0.7f
        // Lower thick black/dark stanchion sleeves gripping axle
        mb.segment(-0.10f, axleY, -1.24f, -0.11f, -0.28f + forkDrop * 0.55f, -0.96f, 0.025f, 0.09f, 0.10f, 0.12f, 5f, 8)
        mb.segment(0.10f, axleY, -1.24f, 0.11f, -0.28f + forkDrop * 0.55f, -0.96f, 0.025f, 0.09f, 0.10f, 0.12f, 5f, 8)
        // Upper anodized fork stanchions (Kashima Gold / Crimson USD / Black matching Garage selection!)
        mb.segment(-0.11f, -0.28f + forkDrop * 0.55f, -0.96f, -0.11f, crownY + 0.05f, -0.68f, 0.021f, fork[0], fork[1], fork[2], 5f, 8)
        mb.segment(0.11f, -0.28f + forkDrop * 0.55f, -0.96f, 0.11f, crownY + 0.05f, -0.68f, 0.021f, fork[0], fork[1], fork[2], 5f, 8)
        // Fork lower arch bridge over tire
        mb.box(0f, -0.18f + forkDrop * 0.5f, -1.04f, 0.24f, 0.028f, 0.05f, 0.08f, 0.09f, 0.11f, 5f)
        // Lower & upper dual-crown clamps
        mb.box(0f, crownY - 0.04f, -0.78f, 0.28f, 0.032f, 0.075f, 0.10f, 0.11f, 0.13f, 5f)
        mb.box(0f, crownY + 0.04f, -0.69f, 0.28f, 0.028f, 0.068f, 0.10f, 0.11f, 0.13f, 5f)

        // 3. Racing Number Plate ("33") strapped across fork crown (just like reference photo!)
        mb.box(0f, crownY + 0.01f, -0.73f, 0.21f, 0.17f, 0.02f, 0.94f, 0.95f, 0.97f, 6f)
        // Bold livery graphic stripe across bottom of plate
        mb.box(0f, crownY - 0.04f, -0.72f, 0.20f, 0.055f, 0.024f, liv[0], liv[1], liv[2], 6f)
        // Stylized "33" racing digits bars
        mb.box(-0.04f, crownY + 0.045f, -0.715f, 0.055f, 0.016f, 0.022f, 0.08f, 0.09f, 0.12f, 0f)
        mb.box(-0.04f, crownY + 0.018f, -0.715f, 0.055f, 0.016f, 0.022f, 0.08f, 0.09f, 0.12f, 0f)
        mb.box(0.04f, crownY + 0.045f, -0.715f, 0.055f, 0.016f, 0.022f, 0.08f, 0.09f, 0.12f, 0f)
        mb.box(0.04f, crownY + 0.018f, -0.715f, 0.055f, 0.016f, 0.022f, 0.08f, 0.09f, 0.12f, 0f)

        // 4. Wide Handlebar, Stem, Curved Hydraulic Brake Cables & Pulling Brake Levers
        val barY = -0.22f + forkDrop * 0.4f
        mb.segment(-0.46f, barY + 0.02f, -0.58f, 0.46f, barY + 0.02f, -0.58f, 0.019f, bar[0], bar[1], bar[2], 5f, 8)
        // Grips
        mb.segment(-0.48f, barY + 0.02f, -0.58f, -0.32f, barY + 0.02f, -0.58f, 0.026f, 0.09f, 0.09f, 0.10f, 0f, 8)
        mb.segment(0.32f, barY + 0.02f, -0.58f, 0.48f, barY + 0.02f, -0.58f, 0.026f, 0.09f, 0.09f, 0.10f, 0f, 8)
        // CNC stem
        mb.box(0f, barY - 0.01f, -0.62f, 0.075f, 0.045f, 0.095f, sec[0], sec[1], sec[2], 5f)
        // Brake levers pulling inward when braking
        val leverPull = brakeAmount * 0.042f
        mb.box(-0.27f, barY + 0.015f, -0.65f + leverPull, 0.12f, 0.015f, 0.016f, brk[0], brk[1], brk[2], 5f)
        mb.box(0.27f, barY + 0.015f, -0.65f + leverPull, 0.12f, 0.015f, 0.016f, brk[0], brk[1], brk[2], 5f)
        // Realistic curved black hydraulic brake cables arcing across fork!
        mb.segment(-0.24f, barY, -0.62f, -0.15f, crownY - 0.08f, -0.82f, 0.006f, 0.06f, 0.06f, 0.07f, 0f, 4)
        mb.segment(0.24f, barY, -0.62f, 0.12f, crownY + 0.02f, -0.80f, 0.006f, 0.06f, 0.06f, 0.07f, 0f, 4)
        mb.segment(-0.15f, crownY - 0.08f, -0.82f, -0.11f, axleY + 0.08f, -1.20f, 0.005f, 0.06f, 0.06f, 0.07f, 0f, 4)

        // 5. Visible Slanted Downhill Frame Top-Tube, Down-Tube & Rear Coil Shock Spring!
        mb.segment(0f, crownY - 0.02f, -0.64f, 0.18f, -0.44f, -0.34f, 0.026f, 0.08f, 0.09f, 0.11f, 5f, 6) // Top tube
        mb.segment(0f, crownY - 0.10f, -0.68f, 0.22f, -0.58f, -0.38f, 0.032f, 0.08f, 0.09f, 0.11f, 5f, 6) // Down tube
        // Livery brand stripe on top tube
        mb.segment(0.05f, crownY - 0.08f, -0.56f, 0.14f, -0.32f, -0.42f, 0.028f, liv[0], liv[1], liv[2], 6f, 5)
        // Visible metallic coil shock spring tucked near crank!
        mb.segment(0.18f, -0.46f, -0.38f, 0.26f, -0.52f, -0.30f, 0.032f, 0.72f, 0.72f, 0.74f, 5f, 8)
        mb.segment(0.18f, -0.46f, -0.38f, 0.26f, -0.52f, -0.30f, 0.036f, fork[0] * 0.85f, fork[1] * 0.85f, fork[2] * 0.85f, 5f, 6)

        // 6. Rider's Right Leg & MTB Riding Boot perched on pedal (iconic GoPro FPV detail!)
        val legBounce = sin(wheelSpin * 0.18f) * 0.015f
        // Right shin / black riding pants
        mb.segment(0.28f, -0.68f + legBounce, -0.18f, 0.26f, -0.50f + legBounce, -0.42f, 0.058f, 0.11f, 0.12f, 0.14f, 0f, 7)
        // MTB trail shoe/boot angled forward on flat pedal
        mb.box(0.25f, -0.47f + legBounce, -0.48f, 0.105f, 0.075f, 0.23f, 0.20f, 0.20f, 0.21f, 0f)
        mb.box(0.25f, -0.50f + legBounce, -0.48f, 0.11f, 0.022f, 0.23f, 0.36f, 0.36f, 0.34f, 0f)

        // Gloved Hands gripping the handlebar ends
        mb.box(-0.39f, barY + 0.03f, -0.56f, 0.12f, 0.07f, 0.10f, 0.14f, 0.15f, 0.18f, 0f)
        mb.box(0.39f, barY + 0.03f, -0.56f, 0.12f, 0.07f, 0.10f, 0.14f, 0.15f, 0.18f, 0f)

        // Clear depth so bike never clips into terrain
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
        val cockpitProj = FloatArray(16)
        Matrix.perspectiveM(cockpitProj, 0, 74f, viewWidth.toFloat() / viewHeight.toFloat(), 0.05f, 10f)
        Matrix.setIdentityM(modelMatrix, 0)
        // Realistic counter-steer/whip yaw + deep cornering frame lean in FPV!
        Matrix.rotateM(modelMatrix, 0, -whipTilt * 24f, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, (rollRad * 180f / PI.toFloat()) * 0.46f - steer * 4f, 0f, 0f, 1f)
        Matrix.rotateM(modelMatrix, 0, -brakeAmount * 5f + (if (airborne) 8f else 0f), 1f, 0f, 0f)
        GLES20.glUniform1f(uFogDensity, 0.0f)
        drawBuffer(mb.toFloatBuffer(), mb.vertexCount, modelMatrix, cockpitProj)
    }

    /**
     * Projects an unmistakable bicycle + rider silhouette shadow flat onto the ground surface beneath the bike.
     * Includes rear/front tires, frame tubes, fork legs, wide handlebar T-bar, crouched torso, arms & helmet!
     * Stays firmly planted on the ground even while airborne and shifts naturally with sun angle & jump height.
     */
    private fun drawBikeGroundShadow(
        px: Float,
        groundY: Float,
        pz: Float,
        airHeight: Float,
        yawRad: Float,
        steer: Float,
        sunDir: FloatArray,
    ) {
        val mb = MeshBuilder(1400)
        // Shade softens slightly the higher the bike jumps
        val shade = (0.04f + (airHeight * 0.045f)).coerceIn(0.04f, 0.16f)
        val sr = shade
        val sg = shade + 0.01f
        val sb = shade + 0.025f
        val y = 0.034f

        // Sideways projection skew simulating real low-angle sunlight (turns flat vertical profile into crisp bike shadow!)
        val sx = (if (sunDir[0] >= 0f) -0.44f else 0.44f)
        val sz = 0.10f
        val airOffX = sx * airHeight * 0.85f
        val airOffZ = sz * airHeight * 0.85f

        fun flatBar(x0: Float, z0: Float, x1: Float, z1: Float, halfW: Float) {
            val dx = x1 - x0
            val dz = z1 - z0
            val len = kotlin.math.sqrt(dx * dx + dz * dz).coerceAtLeast(0.001f)
            val nx = -dz / len * halfW
            val nz = dx / len * halfW
            mb.quad(
                x0 - nx + airOffX, y, z0 - nz + airOffZ,
                x1 - nx + airOffX, y, z1 - nz + airOffZ,
                x1 + nx + airOffX, y, z1 + nz + airOffZ,
                x0 + nx + airOffX, y, z0 + nz + airOffZ,
                sr, sg, sb, 0f, 0f, 1f, 0f,
            )
        }

        // Helper mapping vertical bike height h onto ground shadow offset (px_s, pz_s)
        fun pxAt(lx: Float, h: Float) = lx + sx * h
        fun pzAt(lz: Float, h: Float) = lz + sz * h

        // 1. Rear & Front Wheel ring silhouettes projected onto the road
        val wheelZList = floatArrayOf(0.78f, -0.80f)
        for ((wi, wz) in wheelZList.withIndex()) {
            val steerTurn = if (wi == 1) steer * 0.12f else 0f
            val r = 0.35f
            val segs = 12
            for (i in 0 until segs) {
                val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
                val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
                val h0 = 0.36f + cos(a0) * r
                val h1 = 0.36f + cos(a1) * r
                val z0 = wz + sin(a0) * r
                val z1 = wz + sin(a1) * r
                flatBar(pxAt(steerTurn * sin(a0), h0), pzAt(z0, h0), pxAt(steerTurn * sin(a1), h1), pzAt(z1, h1), 0.048f)
            }
        }

        // 2. Main frame triangle (chainstay, seatstay, down tube, top tube, seat tube)
        flatBar(pxAt(0f, 0.36f), pzAt(0.78f, 0.36f), pxAt(0f, 0.41f), pzAt(0.08f, 0.41f), 0.036f)
        flatBar(pxAt(0f, 0.36f), pzAt(0.78f, 0.36f), pxAt(0f, 0.80f), pzAt(0.10f, 0.80f), 0.032f)
        flatBar(pxAt(0f, 0.41f), pzAt(0.08f, 0.41f), pxAt(0f, 0.96f), pzAt(-0.52f, 0.96f), 0.052f)
        flatBar(pxAt(0f, 0.86f), pzAt(0.05f, 0.86f), pxAt(0f, 1.08f), pzAt(-0.54f, 1.08f), 0.045f)
        flatBar(pxAt(0f, 0.41f), pzAt(0.08f, 0.41f), pxAt(0f, 0.96f), pzAt(0.17f, 0.96f), 0.040f)

        // 3. Dual-crown suspension fork & wide handlebar T-bar silhouette!
        flatBar(pxAt(0f, 0.36f), pzAt(-0.80f, 0.36f), pxAt(0f, 1.21f), pzAt(-0.55f, 1.21f), 0.046f)
        flatBar(pxAt(-0.46f, 1.22f), pzAt(-0.54f, 1.22f), pxAt(0.46f, 1.22f), pzAt(-0.54f, 1.22f), 0.038f)

        // 4. Saddle + crouched rider legs, torso, arms & full-face helmet silhouette!
        flatBar(pxAt(0f, 0.96f), pzAt(0.05f, 0.96f), pxAt(0f, 0.96f), pzAt(0.30f, 0.96f), 0.068f)
        flatBar(pxAt(-0.14f, 0.45f), pzAt(0.04f, 0.45f), pxAt(-0.14f, 1.08f), pzAt(0.28f, 1.08f), 0.075f)
        flatBar(pxAt(0.14f, 0.45f), pzAt(-0.08f, 0.45f), pxAt(0.14f, 1.08f), pzAt(0.26f, 1.08f), 0.075f)
        // Torso & outstretched arms reaching handlebar ends
        flatBar(pxAt(0f, 1.10f), pzAt(0.28f, 1.10f), pxAt(0f, 1.56f), pzAt(-0.14f, 1.56f), 0.175f)
        flatBar(pxAt(-0.20f, 1.50f), pzAt(-0.08f, 1.50f), pxAt(-0.42f, 1.22f), pzAt(-0.52f, 1.22f), 0.055f)
        flatBar(pxAt(0.20f, 1.50f), pzAt(-0.08f, 1.50f), pxAt(0.42f, 1.22f), pzAt(-0.52f, 1.22f), 0.055f)
        // Helmet oval + visor peak shadow
        flatBar(pxAt(0f, 1.72f), pzAt(-0.10f, 1.72f), pxAt(0f, 1.72f), pzAt(-0.34f, 1.72f), 0.145f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, px, groundY, pz)
        Matrix.rotateM(modelMatrix, 0, (-yawRad * 180f / PI.toFloat()), 0f, 1f, 0f)
        drawBuffer(mb.toFloatBuffer(), mb.vertexCount, modelMatrix, vpMatrix)
    }

    /**
     * Realistic articulated downhill mountain biker with detailed full-face MTB helmet (chin guard, visor,
     * reflective goggles, goggle strap, vents & GoPro mount), knee/elbow pads, jersey stripes, hydration pack,
     * gloved hands, and full-suspension downhill bike with spinning tan-wall wheels & crisp contact shadow.
     */
    private fun drawDetailedChaseRider(
        px: Float,
        py: Float,
        pz: Float,
        yawRad: Float,
        pitchRad: Float,
        rollRad: Float,
        steer: Float,
        handlebarAngle: Float = 0f,
        forkComp: Float,
        wheelSpin: Float,
        airborne: Boolean,
        isEjected: Boolean = false,
        ejectX: Float = 0f,
        ejectY: Float = 0f,
        ejectZ: Float = 0f,
        ejectPitch: Float = 0f,
        ejectRoll: Float = 0f,
    ) {
        val mb = MeshBuilder(9500)
        val frontMb = MeshBuilder(4200)
        val riderMb = if (isEjected) MeshBuilder(6000) else mb
        val liv = cockpitColors.liveryRgb
        val sec = cockpitColors.liverySecRgb
        val fork = cockpitColors.forkRgb
        val bar = cockpitColors.cockpitRgb
        val brk = cockpitColors.brakeRgb

        val drop = forkComp * 0.08f
        // Realistic MTB bike-body separation: bike leans deep (~30°), rider counters slightly over outside pedal!
        val lean = (-rollRad * 0.34f).coerceIn(-0.22f, 0.22f)
        val hipShiftX = (-rollRad * 0.16f).coerceIn(-0.10f, 0.10f)
        val headLookX = lean + steer * 0.09f
        val leftKneeFlare = if (steer < 0f) steer * 0.14f else 0f
        val rightKneeFlare = if (steer > 0f) steer * 0.14f else 0f
        val outsideFootDropL = (rollRad * 0.06f).coerceIn(-0.04f, 0.04f)
        val outsideFootDropR = -outsideFootDropL
        val skinR = 0.84f; val skinG = 0.67f; val skinB = 0.53f
        val celebrating = physics.phase == RacePhase.FINISHED && physics.finishSettled

        // Real handlebar grip positions rotated around head-tube pivot (0, -0.54) so rider's hands stay locked!
        val pivotZ = -0.54f
        val cosB = cos(handlebarAngle)
        val sinB = sin(handlebarAngle)
        val gripLX = -0.40f * cosB
        val gripLZ = pivotZ - 0.40f * sinB
        val gripRX = 0.40f * cosB
        val gripRZ = pivotZ + 0.40f * sinB

        // Rear spinning knobby tan-wall downhill wheel (stays fixed to rear triangle)
        mb.bikeWheel(0f, 0.36f, 0.80f, 0.355f, 0.064f, wheelSpin, tanSidewall = true, segments = 18)

        // Frame: rear swingarm, chainstay, seatstay, derailleur, tapered headtube, down tube, top tube & rear coil shock
        mb.segment(-0.07f, 0.41f, 0.10f, -0.08f, 0.36f, 0.80f, 0.024f, sec[0], sec[1], sec[2], 5f, 6)
        mb.segment(0.07f, 0.41f, 0.10f, 0.08f, 0.36f, 0.80f, 0.024f, sec[0], sec[1], sec[2], 5f, 6)
        mb.segment(-0.06f, 0.78f - drop, 0.12f, -0.07f, 0.36f, 0.80f, 0.020f, sec[0], sec[1], sec[2], 5f, 6)
        mb.segment(0.06f, 0.78f - drop, 0.12f, 0.07f, 0.36f, 0.80f, 0.020f, sec[0], sec[1], sec[2], 5f, 6)
        mb.box(0.09f, 0.28f, 0.76f, 0.05f, 0.11f, 0.09f, 0.18f, 0.19f, 0.22f, 5f) // derailleur
        mb.segment(0f, 0.40f, 0.10f, 0f, 0.96f - drop, -0.52f, 0.046f, liv[0], liv[1], liv[2], 5f, 7) // down tube
        mb.segment(0f, 0.40f, 0.10f, 0f, 0.56f, -0.10f, 0.049f, 0.07f, 0.08f, 0.10f, 0f, 6) // carbon frame guard
        mb.segment(0f, 0.85f - drop, 0.05f, 0f, 1.07f - drop, -0.54f, 0.036f, liv[0], liv[1], liv[2], 5f, 7) // top tube
        mb.segment(0f, 0.92f - drop, -0.52f, 0f, 1.15f - drop, -0.57f, 0.040f, sec[0], sec[1], sec[2], 5f, 7) // head tube
        mb.segment(0f, 0.76f - drop, -0.10f, 0f, 0.60f, 0.16f, 0.036f, fork[0], fork[1], fork[2], 5f, 7) // coil shock
        mb.box(0f, 0.96f - drop, 0.17f, 0.14f, 0.055f, 0.28f, 0.07f, 0.08f, 0.10f, 0f) // sculpted saddle
        mb.box(0f, 0.93f - drop, 0.32f, 0.06f, 0.05f, 0.03f, 1.0f, 0.12f, 0.12f, 6f) // rear safety LED
        mb.box(0f, 0.78f, 0.54f, 0.12f, 0.025f, 0.38f, 0.07f, 0.08f, 0.10f, 0f) // rear mudguard

        // Front STEERABLE assembly (centered around head-tube pivot z = 0 in frontMb so it rotates cleanly!)
        frontMb.bikeWheel(0f, 0.36f, -0.26f, 0.355f, 0.064f, wheelSpin, tanSidewall = true, segments = 18)
        frontMb.segment(-0.10f, 0.36f, -0.26f, -0.105f, 0.76f - drop, -0.14f, 0.030f, 0.09f, 0.10f, 0.12f, 5f, 7)
        frontMb.segment(0.10f, 0.36f, -0.26f, 0.105f, 0.76f - drop, -0.14f, 0.030f, 0.09f, 0.10f, 0.12f, 5f, 7)
        frontMb.segment(-0.105f, 0.76f - drop, -0.14f, -0.105f, 1.20f - drop, -0.02f, 0.025f, fork[0], fork[1], fork[2], 5f, 7)
        frontMb.segment(0.105f, 0.76f - drop, -0.14f, 0.105f, 1.20f - drop, -0.02f, 0.025f, fork[0], fork[1], fork[2], 5f, 7)
        frontMb.box(0f, 0.75f - drop, -0.15f, 0.25f, 0.04f, 0.06f, 0.08f, 0.09f, 0.11f, 5f) // fork arch
        frontMb.box(0f, 1.09f - drop, -0.02f, 0.28f, 0.04f, 0.085f, 0.10f, 0.11f, 0.14f, 5f) // lower crown
        frontMb.box(0f, 1.18f - drop, -0.01f, 0.28f, 0.035f, 0.08f, 0.10f, 0.11f, 0.14f, 5f) // upper crown
        // Front number plate (#33)
        frontMb.box(0f, 1.10f - drop, -0.10f, 0.22f, 0.20f, 0.025f, 0.96f, 0.97f, 0.98f, 6f)
        frontMb.box(0f, 1.03f - drop, -0.11f, 0.21f, 0.06f, 0.028f, liv[0], liv[1], liv[2], 6f)
        // Wide riser handlebars, grips & brake levers
        frontMb.segment(-0.47f, 1.23f - drop, 0f, 0.47f, 1.23f - drop, 0f, 0.020f, bar[0], bar[1], bar[2], 5f, 7)
        frontMb.segment(-0.48f, 1.23f - drop, 0f, -0.34f, 1.23f - drop, 0f, 0.027f, 0.09f, 0.09f, 0.10f, 0f, 6)
        frontMb.segment(0.34f, 1.23f - drop, 0f, 0.48f, 1.23f - drop, 0f, 0.027f, 0.09f, 0.09f, 0.10f, 0f, 6)
        frontMb.box(-0.29f, 1.22f - drop, -0.05f, 0.11f, 0.018f, 0.02f, brk[0], brk[1], brk[2], 5f)
        frontMb.box(0.29f, 1.22f - drop, -0.05f, 0.11f, 0.018f, 0.02f, brk[0], brk[1], brk[2], 5f)

        // Crankset & flat pedals
        mb.cylinderX(0f, 0.40f, 0.06f, 0.22f, 0.036f, 0.20f, 0.22f, 0.26f, 5f, 6)

        // REALISTIC ATHLETIC DOWNHILL RIDER (upright victory pose when stopped inside the 500-person ring!)
        val torsoTopY = if (celebrating) 1.72f else 1.56f - drop
        val torsoTopZ = if (celebrating) 0.08f else -0.14f
        val hipY = if (celebrating) 1.09f else 1.10f - drop
        val hipZ = if (celebrating) 0.26f else 0.30f

        // MTB Trail Shoes + Ankle Socks (weighted outside pedal drops slightly during hard lean!)
        riderMb.box(-0.17f, 0.43f + outsideFootDropL, 0.02f, 0.11f, 0.08f, 0.24f, 0.18f, 0.18f, 0.20f, 0f)
        riderMb.box(0.17f, 0.43f + outsideFootDropR, -0.09f, 0.11f, 0.08f, 0.24f, 0.18f, 0.18f, 0.20f, 0f)
        riderMb.box(-0.17f, 0.39f + outsideFootDropL, 0.02f, 0.115f, 0.022f, 0.245f, 0.85f, 0.85f, 0.82f, 0f)
        riderMb.box(0.17f, 0.39f + outsideFootDropR, -0.09f, 0.115f, 0.022f, 0.245f, 0.85f, 0.85f, 0.82f, 0f)

        // Shins, sculpted knee guards & riding shorts/thighs (inside knee flares toward apex!)
        val lKneeX = -0.19f + leftKneeFlare
        val rKneeX = 0.19f + rightKneeFlare
        riderMb.segment(-0.17f, 0.46f + outsideFootDropL, 0.04f, lKneeX, 0.84f - drop * 0.6f, 0.13f, 0.064f, skinR * 0.85f, skinG * 0.85f, skinB * 0.85f, 0f, 7)
        riderMb.segment(0.17f, 0.46f + outsideFootDropR, -0.07f, rKneeX, 0.84f - drop * 0.6f, 0.07f, 0.064f, skinR * 0.85f, skinG * 0.85f, skinB * 0.85f, 0f, 7)
        // Molded black & accent DH knee guards
        riderMb.box(lKneeX, 0.84f - drop * 0.6f, 0.08f, 0.15f, 0.16f, 0.13f, 0.10f, 0.11f, 0.14f, 5f)
        riderMb.box(rKneeX, 0.84f - drop * 0.6f, 0.02f, 0.15f, 0.16f, 0.13f, 0.10f, 0.11f, 0.14f, 5f)
        riderMb.box(lKneeX, 0.84f - drop * 0.6f, 0.015f, 0.08f, 0.09f, 0.02f, liv[0], liv[1], liv[2], 6f)
        riderMb.box(rKneeX, 0.84f - drop * 0.6f, -0.045f, 0.08f, 0.09f, 0.02f, liv[0], liv[1], liv[2], 6f)
        // Riding shorts / thighs
        riderMb.segment(lKneeX, 0.85f - drop * 0.6f, 0.13f, hipShiftX - 0.14f, hipY, hipZ, 0.088f, 0.12f, 0.14f, 0.18f, 0f, 7)
        riderMb.segment(rKneeX, 0.85f - drop * 0.6f, 0.07f, hipShiftX + 0.14f, hipY, hipZ, 0.088f, 0.12f, 0.14f, 0.18f, 0f, 7)
        riderMb.box(hipShiftX, hipY + 0.02f, hipZ, 0.36f, 0.22f, 0.26f, 0.11f, 0.13f, 0.17f, 0f)

        // Athletic tapered torso jersey + vertical livery stripes + armored shoulders (counter-leaning over outside pedal!)
        riderMb.segment(hipShiftX, hipY + 0.06f, hipZ, lean, torsoTopY, torsoTopZ, 0.185f, liv[0], liv[1], liv[2], 0f, 9)
        riderMb.box((hipShiftX + lean) * 0.5f, (hipY + torsoTopY) * 0.5f + 0.04f, (hipZ + torsoTopZ) * 0.5f + 0.02f, 0.42f, 0.46f, 0.24f, liv[0], liv[1], liv[2], 0f)
        // Shoulder pads & contrasting racing collar
        riderMb.box(lean - 0.22f, torsoTopY - 0.04f, torsoTopZ + 0.04f, 0.18f, 0.16f, 0.22f, sec[0], sec[1], sec[2], 0f)
        riderMb.box(lean + 0.22f, torsoTopY - 0.04f, torsoTopZ + 0.04f, 0.18f, 0.16f, 0.22f, sec[0], sec[1], sec[2], 0f)
        // Dark hydration pack + crisp white rider race plate #33 on back
        val packX = (hipShiftX + lean) * 0.5f
        riderMb.box(packX, (hipY + torsoTopY) * 0.5f + 0.05f, (hipZ + torsoTopZ) * 0.5f + 0.15f, 0.25f, 0.36f, 0.11f, 0.10f, 0.11f, 0.14f, 0f)
        riderMb.box(packX, (hipY + torsoTopY) * 0.5f + 0.06f, (hipZ + torsoTopZ) * 0.5f + 0.21f, 0.20f, 0.18f, 0.02f, 0.96f, 0.97f, 0.98f, 6f)
        riderMb.box(packX, (hipY + torsoTopY) * 0.5f + 0.06f, (hipZ + torsoTopZ) * 0.5f + 0.222f, 0.11f, 0.09f, 0.015f, 0.08f, 0.10f, 0.14f, 0f)

        // Articulated arms: raise fists in victory, flail when ejected, or grip rotated handlebar ends!
        if (celebrating) {
            val pump = abs(sin(elapsedClock * 6.5f)) * 0.10f
            riderMb.segment(lean - 0.24f, torsoTopY - 0.06f, torsoTopZ + 0.04f, lean - 0.44f, torsoTopY + 0.26f, torsoTopZ + 0.02f, 0.058f, liv[0] * 0.92f, liv[1] * 0.92f, liv[2] * 0.92f, 0f, 6)
            riderMb.segment(lean - 0.44f, torsoTopY + 0.26f, torsoTopZ + 0.02f, lean - 0.38f, torsoTopY + 0.60f + pump, torsoTopZ - 0.04f, 0.050f, 0.12f, 0.13f, 0.16f, 0f, 6)
            riderMb.box(lean - 0.38f, torsoTopY + 0.64f + pump, torsoTopZ - 0.04f, 0.10f, 0.10f, 0.10f, brk[0], brk[1], brk[2], 0f)
            riderMb.segment(lean + 0.24f, torsoTopY - 0.06f, torsoTopZ + 0.04f, lean + 0.44f, torsoTopY + 0.26f, torsoTopZ + 0.02f, 0.058f, liv[0] * 0.92f, liv[1] * 0.92f, liv[2] * 0.92f, 0f, 6)
            riderMb.segment(lean + 0.44f, torsoTopY + 0.26f, torsoTopZ + 0.02f, lean + 0.38f, torsoTopY + 0.60f + pump, torsoTopZ - 0.04f, 0.050f, 0.12f, 0.13f, 0.16f, 0f, 6)
            riderMb.box(lean + 0.38f, torsoTopY + 0.64f + pump, torsoTopZ - 0.04f, 0.10f, 0.10f, 0.10f, brk[0], brk[1], brk[2], 0f)
        } else if (isEjected) {
            riderMb.segment(lean - 0.24f, torsoTopY - 0.05f, torsoTopZ + 0.04f, lean - 0.56f, torsoTopY + 0.16f, torsoTopZ - 0.26f, 0.058f, liv[0] * 0.92f, liv[1] * 0.92f, liv[2] * 0.92f, 0f, 7)
            riderMb.box(lean - 0.58f, torsoTopY + 0.18f, torsoTopZ - 0.28f, 0.10f, 0.09f, 0.10f, brk[0], brk[1], brk[2], 0f)
            riderMb.segment(lean + 0.24f, torsoTopY - 0.05f, torsoTopZ + 0.04f, lean + 0.56f, torsoTopY + 0.22f, torsoTopZ - 0.18f, 0.058f, liv[0] * 0.92f, liv[1] * 0.92f, liv[2] * 0.92f, 0f, 7)
            riderMb.box(lean + 0.58f, torsoTopY + 0.24f, torsoTopZ - 0.20f, 0.10f, 0.09f, 0.10f, brk[0], brk[1], brk[2], 0f)
        } else {
            val lElbX = (lean - 0.24f + gripLX) * 0.5f - 0.05f
            val lElbZ = (torsoTopZ + gripLZ) * 0.5f
            riderMb.segment(lean - 0.24f, torsoTopY - 0.05f, torsoTopZ + 0.04f, lElbX, 1.37f - drop, lElbZ, 0.058f, liv[0] * 0.92f, liv[1] * 0.92f, liv[2] * 0.92f, 0f, 7)
            riderMb.box(lElbX, 1.37f - drop, lElbZ, 0.12f, 0.10f, 0.12f, 0.10f, 0.11f, 0.14f, 5f)
            riderMb.segment(lElbX, 1.37f - drop, lElbZ, gripLX, 1.24f - drop, gripLZ, 0.048f, 0.13f, 0.14f, 0.17f, 0f, 6)
            riderMb.box(gripLX, 1.24f - drop, gripLZ, 0.10f, 0.08f, 0.10f, brk[0], brk[1], brk[2], 0f)

            val rElbX = (lean + 0.24f + gripRX) * 0.5f + 0.05f
            val rElbZ = (torsoTopZ + gripRZ) * 0.5f
            riderMb.segment(lean + 0.24f, torsoTopY - 0.05f, torsoTopZ + 0.04f, rElbX, 1.37f - drop, rElbZ, 0.058f, liv[0] * 0.92f, liv[1] * 0.92f, liv[2] * 0.92f, 0f, 7)
            riderMb.box(rElbX, 1.37f - drop, rElbZ, 0.12f, 0.10f, 0.12f, 0.10f, 0.11f, 0.14f, 5f)
            riderMb.segment(rElbX, 1.37f - drop, rElbZ, gripRX, 1.24f - drop, gripRZ, 0.048f, 0.13f, 0.14f, 0.17f, 0f, 6)
            riderMb.box(gripRX, 1.24f - drop, gripRZ, 0.10f, 0.08f, 0.10f, brk[0], brk[1], brk[2], 0f)
        }

        // Neck brace & visible neck skin
        val hY = torsoTopY + 0.18f
        val hZ = torsoTopZ - 0.08f
        riderMb.cylinderY(headLookX, torsoTopY + 0.02f, torsoTopY + 0.11f, torsoTopZ - 0.02f, 0.145f, 0.10f, 0.11f, 0.13f, 5f, 8)
        riderMb.cylinderY(headLookX, torsoTopY + 0.06f, hY - 0.04f, hZ + 0.04f, 0.065f, skinR * 0.9f, skinG * 0.9f, skinB * 0.9f, 0f, 6)

        // DETAILED FULL-FACE DOWNHILL MTB HELMET (looks slightly into the corner apex!)
        riderMb.box(headLookX, hY + 0.04f, hZ, 0.28f, 0.24f, 0.31f, 0.95f, 0.96f, 0.98f, 5f)
        riderMb.box(headLookX, hY + 0.15f, hZ + 0.02f, 0.23f, 0.07f, 0.26f, 0.95f, 0.96f, 0.98f, 5f)
        riderMb.box(headLookX, hY + 0.19f, hZ + 0.02f, 0.08f, 0.03f, 0.29f, liv[0], liv[1], liv[2], 6f)
        riderMb.box(headLookX, hY + 0.06f, hZ + 0.16f, 0.18f, 0.11f, 0.03f, liv[0], liv[1], liv[2], 6f)
        riderMb.segment(headLookX - 0.13f, hY - 0.06f, hZ - 0.06f, headLookX, hY - 0.08f, hZ - 0.22f, 0.048f, 0.10f, 0.11f, 0.14f, 5f, 6)
        riderMb.segment(headLookX + 0.13f, hY - 0.06f, hZ - 0.06f, headLookX, hY - 0.08f, hZ - 0.22f, 0.048f, 0.10f, 0.11f, 0.14f, 5f, 6)
        riderMb.box(headLookX, hY - 0.06f, hZ - 0.20f, 0.14f, 0.07f, 0.05f, 0.06f, 0.07f, 0.09f, 5f)
        riderMb.box(headLookX, hY + 0.14f, hZ - 0.22f, 0.26f, 0.032f, 0.18f, sec[0], sec[1], sec[2], 5f)
        riderMb.box(headLookX, hY + 0.04f, hZ - 0.165f, 0.24f, 0.10f, 0.045f, 0.12f, 0.68f, 0.96f, 5f)
        riderMb.box(headLookX, hY + 0.04f, hZ - 0.15f, 0.26f, 0.11f, 0.035f, 0.08f, 0.09f, 0.12f, 0f)
        riderMb.box(headLookX, hY + 0.04f, hZ + 0.02f, 0.295f, 0.065f, 0.29f, brk[0], brk[1], brk[2], 6f)
        riderMb.box(headLookX, hY + 0.04f, hZ + 0.165f, 0.29f, 0.065f, 0.035f, brk[0], brk[1], brk[2], 6f)
        riderMb.box(headLookX, hY + 0.22f, hZ - 0.06f, 0.07f, 0.05f, 0.05f, 0.10f, 0.11f, 0.14f, 5f)
        riderMb.box(headLookX, hY + 0.225f, hZ - 0.088f, 0.03f, 0.03f, 0.01f, 0.24f, 0.72f, 0.98f, 6f)

        // Draw rear frame (and rider together if not ejected!)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, px, py, pz)
        Matrix.rotateM(modelMatrix, 0, (-yawRad * 180f / PI.toFloat()), 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, (rollRad * 180f / PI.toFloat()), 0f, 0f, 1f)
        Matrix.rotateM(modelMatrix, 0, (pitchRad * 180f / PI.toFloat()) * 0.55f, 1f, 0f, 0f)
        drawBuffer(mb.toFloatBuffer(), mb.vertexCount, modelMatrix, vpMatrix)

        // Draw steerable front wheel, dual-crown fork & handlebars rotating around head-tube pivot!
        Matrix.translateM(modelMatrix, 0, 0f, 0f, pivotZ)
        Matrix.rotateM(modelMatrix, 0, (-handlebarAngle * 180f / PI.toFloat()), 0f, 1f, 0f)
        drawBuffer(frontMb.toFloatBuffer(), frontMb.vertexCount, modelMatrix, vpMatrix)

        // When ejected at high speed, draw the detached tumbling rider flying ahead of the bike + ground shadow!
        if (isEjected) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, px, py, pz)
            Matrix.rotateM(modelMatrix, 0, (-yawRad * 180f / PI.toFloat()), 0f, 1f, 0f)
            Matrix.translateM(modelMatrix, 0, ejectX, ejectY, ejectZ)
            Matrix.translateM(modelMatrix, 0, 0f, 0.95f, 0f)
            Matrix.rotateM(modelMatrix, 0, (ejectPitch * 180f / PI.toFloat()), 1f, 0f, 0f)
            Matrix.rotateM(modelMatrix, 0, (ejectRoll * 180f / PI.toFloat()), 0f, 0f, 1f)
            Matrix.translateM(modelMatrix, 0, 0f, -0.95f, 0f)
            drawBuffer(riderMb.toFloatBuffer(), riderMb.vertexCount, modelMatrix, vpMatrix)

            // Subtle dark shadow directly beneath the flying rider so height off the road reads unmistakably
            val shadowMb = MeshBuilder(16)
            shadowMb.box(ejectX, 0.036f, ejectZ, 0.52f, 0.01f, 0.72f, 0.06f, 0.07f, 0.09f, 0f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, px, py, pz)
            Matrix.rotateM(modelMatrix, 0, (-yawRad * 180f / PI.toFloat()), 0f, 1f, 0f)
            drawBuffer(shadowMb.toFloatBuffer(), shadowMb.vertexCount, modelMatrix, vpMatrix)
        }
    }

    private fun buildBikeModelMesh() {
        val mb = MeshBuilder(2800)
        val liv = cockpitColors.liveryRgb
        val fork = cockpitColors.forkRgb
        mb.bikeWheel(0f, 0.36f, -0.78f, 0.35f, 0.06f, 0f, tanSidewall = true, segments = 14)
        mb.bikeWheel(0f, 0.36f, 0.78f, 0.35f, 0.06f, 0f, tanSidewall = true, segments = 14)
        mb.segment(0f, 0.65f, 0.45f, 0f, 1.05f, -0.55f, 0.055f, liv[0], liv[1], liv[2], 5f, 6)
        mb.segment(-0.11f, 0.36f, -0.78f, -0.11f, 1.22f, -0.60f, 0.032f, fork[0], fork[1], fork[2], 5f, 6)
        mb.segment(0.11f, 0.36f, -0.78f, 0.11f, 1.22f, -0.60f, 0.032f, fork[0], fork[1], fork[2], 5f, 6)
        mb.cylinderX(0f, 1.24f, -0.58f, 0.88f, 0.024f, 0.18f, 0.20f, 0.24f, 5f, 6)
        mb.box(0f, 1.48f, 0.08f, 0.44f, 0.62f, 0.30f, liv[0] * 0.9f, liv[1] * 0.9f, liv[2] * 0.9f, 6f)
        mb.box(0f, 1.94f, -0.12f, 0.28f, 0.29f, 0.32f, 0.96f, 0.96f, 0.98f, 5f)
        bikeModelBuffer = mb.toFloatBuffer()
        bikeModelVertexCount = mb.vertexCount
    }

    private fun buildTrackMesh(track: DownhillTrack) {
        val def = track.definition
        val pal = def.palette
        val rng = Random(def.seed + 99)
        val mb = MeshBuilder(180000)

        val isFuerte = def.id == "fuerte_apache"
        val isSalta = def.id == "cerro_san_bernardo"
        val isCordoba = def.id == "barrio_guemes"

        val csirFlags = FlagMeshCollector()
        val argFlags = FlagMeshCollector()

        val samples = track.samples
        for (i in 0 until samples.lastIndex) {
            val a = samples[i]
            val b = samples[i + 1]
            val wA = a.halfWidth
            val wB = b.halfWidth

            // 1. Track surface ribbon (dedicated glossy cobblestone matId = 8f!)
            val matId = when (a.surface) {
                SurfaceType.STAIRS -> 1f
                SurfaceType.WOOD_RAMP -> 2f
                SurfaceType.COBBLESTONE -> 8f
                else -> 0f
            }
            val surfColor = when (a.surface) {
                SurfaceType.STAIRS -> pal.stairColor
                SurfaceType.WOOD_RAMP -> pal.rampColor
                SurfaceType.DIRT -> floatArrayOf(0.53f, 0.44f, 0.34f)
                SurfaceType.COBBLESTONE -> if (pal.isDusk) floatArrayOf(0.18f, 0.19f, 0.23f) else floatArrayOf(0.46f, 0.43f, 0.39f)
                SurfaceType.ASPHALT -> if (pal.isDusk) floatArrayOf(0.13f, 0.14f, 0.18f) else floatArrayOf(0.28f, 0.28f, 0.30f)
            }
            val tint = if (i % 2 == 0) 1.0f else 0.94f

            val axL = a.x - a.nx * wA; val azL = a.z - a.nz * wA
            val axR = a.x + a.nx * wA; val azR = a.z + a.nz * wA
            val bxL = b.x - b.nx * wB; val bzL = b.z - b.nz * wB
            val bxR = b.x + b.nx * wB; val bzR = b.z + b.nz * wB

            if (a.surface == SurfaceType.STAIRS) {
                // Real physical 3D descending concrete stairs (exact match to DownhillTrack.surfaceHeightAt!)
                val steps = DownhillTrack.STAIR_STEPS_PER_SEGMENT
                val baseR = surfColor[0]
                val baseG = surfColor[1]
                val baseB = surfColor[2]
                for (k in 0 until steps) {
                    val t0 = k.toFloat() / steps
                    val t1 = (k + 1).toFloat() / steps
                    val yTop = a.y + (b.y - a.y) * t0
                    val yNext = a.y + (b.y - a.y) * t1

                    val x0L = axL + (bxL - axL) * t0; val z0L = azL + (bzL - azL) * t0
                    val x0R = axR + (bxR - axR) * t0; val z0R = azR + (bzR - azR) * t0
                    val x1L = axL + (bxL - axL) * t1; val z1L = azL + (bzL - azL) * t1
                    val x1R = axR + (bxR - axR) * t1; val z1R = azR + (bzR - azR) * t1

                    // Slightly varied weathered concrete tread color
                    val stepShade = if ((i + k) % 2 == 0) 1.04f else 0.94f
                    mb.quad(
                        x0L, yTop, z0L,
                        x0R, yTop, z0R,
                        x1R, yTop, z1R,
                        x1L, yTop, z1L,
                        baseR * stepShade, baseG * stepShade, baseB * stepShade,
                        0f, 0f, 1f, 0f,
                    )

                    // Bright worn concrete nosing lip at every step edge (reads clearly at 70+ km/h!)
                    val nStart = (t1 - 0.055f).coerceAtLeast(t0)
                    val xnL = axL + (bxL - axL) * nStart; val znL = azL + (bzL - azL) * nStart
                    val xnR = axR + (bxR - axR) * nStart; val znR = azR + (bzR - azR) * nStart
                    val noseCol = if (pal.isDusk) 0.56f else 0.84f
                    mb.quad(
                        xnL, yTop + 0.006f, znL,
                        xnR, yTop + 0.006f, znR,
                        x1R, yTop + 0.006f, z1R,
                        x1L, yTop + 0.006f, z1L,
                        noseCol, noseCol * 0.96f, noseCol * 0.90f,
                        0f, 0f, 1f, 0f,
                    )

                    // Dark crisp vertical riser dropping straight to the next tread
                    val riserShade = 0.42f
                    mb.quad(
                        x1L, yTop, z1L,
                        x1R, yTop, z1R,
                        x1R, yNext, z1R,
                        x1L, yNext, z1L,
                        baseR * riserShade, baseG * riserShade, baseB * riserShade,
                        0f, a.tx, 0.2f, a.tz,
                    )

                    // Side concrete curb cheeks following every single step down
                    val cheekW = 0.22f
                    val cheekH = 0.16f
                    val cTone = if (pal.isDusk) 0.24f else 0.54f
                    mb.quad(
                        x0L - a.nx * cheekW, yTop + cheekH, z0L - a.nz * cheekW,
                        x0L, yTop + cheekH, z0L,
                        x1L, yTop + cheekH, z1L,
                        x1L - a.nx * cheekW, yTop + cheekH, z1L - a.nz * cheekW,
                        cTone, cTone * 0.96f, cTone * 0.92f, 0f, 0f, 1f, 0f,
                    )
                    mb.quad(
                        x0R, yTop + cheekH, z0R,
                        x0R + a.nx * cheekW, yTop + cheekH, z0R + a.nz * cheekW,
                        x1R + a.nx * cheekW, yTop + cheekH, z1R + a.nz * cheekW,
                        x1R, yTop + cheekH, z1R,
                        cTone, cTone * 0.96f, cTone * 0.92f, 0f, 0f, 1f, 0f,
                    )
                }

                // Authentic urban steel handrail running smoothly down both flanks of the staircase
                val hrOff = 0.14f
                val hrH = 0.92f
                mb.segment(
                    axL - a.nx * hrOff, a.y + hrH, azL - a.nz * hrOff,
                    bxL - b.nx * hrOff, b.y + hrH, bzL - b.nz * hrOff,
                    0.032f, 0.24f, 0.26f, 0.30f, 5f, 5,
                )
                mb.segment(
                    axR + a.nx * hrOff, a.y + hrH, azR + a.nz * hrOff,
                    bxR + b.nx * hrOff, b.y + hrH, bzR + b.nz * hrOff,
                    0.032f, 0.24f, 0.26f, 0.30f, 5f, 5,
                )
                if (i % 2 == 0) {
                    mb.cylinderY(axL - a.nx * hrOff, a.y + 0.12f, a.y + hrH, azL - a.nz * hrOff, 0.026f, 0.20f, 0.22f, 0.26f, 5f, 4)
                    mb.cylinderY(axR + a.nx * hrOff, a.y + 0.12f, a.y + hrH, azR + a.nz * hrOff, 0.026f, 0.20f, 0.22f, 0.26f, 5f, 4)
                }
            } else {
                mb.quad(
                    axL, a.y, azL, axR, a.y, azR, bxR, b.y, bzR, bxL, b.y, bzL,
                    surfColor[0] * tint, surfColor[1] * tint, surfColor[2] * tint, matId, 0f, 1f, 0f,
                )
            }

            if (a.surface != SurfaceType.STAIRS) {
                // Stone curbs lining non-stair street segments (stairs already have stepped concrete cheek curbs!)
                val curbW = 0.24f
                val curbH = 0.14f
                val curbTone = if (pal.isDusk) 0.22f else 0.56f
                mb.quad(
                    axL - a.nx * curbW, a.y + curbH, azL - a.nz * curbW,
                    axL, a.y + curbH, azL,
                    bxL, b.y + curbH, bzL,
                    bxL - b.nx * curbW, b.y + curbH, bzL - b.nz * curbW,
                    curbTone, curbTone * 0.96f, curbTone * 0.92f, 0f, 0f, 1f, 0f,
                )
                mb.quad(
                    axR, a.y + curbH, azR,
                    axR + a.nx * curbW, a.y + curbH, azR + a.nz * curbW,
                    bxR + b.nx * curbW, b.y + curbH, bzR + b.nz * curbW,
                    bxR, b.y + curbH, bzR,
                    curbTone, curbTone * 0.96f, curbTone * 0.92f, 0f, 0f, 1f, 0f,
                )
            }

            // Solid race barrier rails right at the curb (stop cleanly before the open circular finish plaza!)
            val inPlazaOpen = a.s > track.totalLength + 12f
            val railDist = 0.28f
            if (!inPlazaOpen) {
                if (i % 2 == 0) {
                    mb.cylinderY(axL - a.nx * railDist, a.y, a.y + 0.96f, azL - a.nz * railDist, 0.042f, 0.52f, 0.54f, 0.58f, 5f, 5)
                    mb.cylinderY(axR + a.nx * railDist, a.y, a.y + 0.96f, azR + a.nz * railDist, 0.042f, 0.52f, 0.54f, 0.58f, 5f, 5)
                }
                val isEntryZone = a.s >= track.totalLength - 4f
                val barColR = if (isEntryZone) 0.14f else if (i % 4 < 2) 0.96f else 0.14f
                val barColG = if (isEntryZone) 0.80f else if (i % 4 < 2) 0.72f else 0.18f
                val barColB = if (isEntryZone) 0.36f else if (i % 4 < 2) 0.08f else 0.26f
                // Lower sponsor banner skirt along barrier
                mb.quad(
                    axL - a.nx * railDist, a.y + 0.20f, azL - a.nz * railDist,
                    bxL - b.nx * railDist, b.y + 0.20f, bzL - b.nz * railDist,
                    bxL - b.nx * railDist, b.y + 0.68f, bzL - b.nz * railDist,
                    axL - a.nx * railDist, a.y + 0.68f, azL - a.nz * railDist,
                    barColR, barColG, barColB, 6f,
                )
                mb.quad(
                    bxR + b.nx * railDist, b.y + 0.20f, bzR + b.nz * railDist,
                    axR + a.nx * railDist, a.y + 0.20f, azR + a.nz * railDist,
                    axR + a.nx * railDist, a.y + 0.68f, azR + a.nz * railDist,
                    bxR + b.nx * railDist, b.y + 0.68f, bzR + b.nz * railDist,
                    barColR, barColG, barColB, 6f,
                )
                // Metallic top rail
                mb.quad(
                    axL - a.nx * railDist, a.y + 0.88f, azL - a.nz * railDist,
                    bxL - b.nx * railDist, b.y + 0.88f, bzL - b.nz * railDist,
                    bxL - b.nx * railDist, b.y + 0.96f, bzL - b.nz * railDist,
                    axL - a.nx * railDist, a.y + 0.96f, azL - a.nz * railDist,
                    0.86f, 0.88f, 0.92f, 5f,
                )
                mb.quad(
                    bxR + b.nx * railDist, b.y + 0.88f, bzR + b.nz * railDist,
                    axR + a.nx * railDist, a.y + 0.88f, azR + a.nz * railDist,
                    axR + a.nx * railDist, a.y + 0.96f, azR + a.nz * railDist,
                    bxR + b.nx * railDist, b.y + 0.96f, bzR + b.nz * railDist,
                    0.86f, 0.88f, 0.92f, 5f,
                )
            }

            // Sweeping lush rolling valley hillside terrain extending 85m out!
            val grassL = if (isSalta) floatArrayOf(0.36f, 0.44f, 0.22f) else pal.groundTint
            val grassR = if (isSalta) floatArrayOf(0.30f, 0.39f, 0.20f) else pal.groundTint
            val flatNearPlaza = a.s > track.totalLength - 8f
            val midOut = 19f
            val farOut = 84f
            val leftRise1 = if (flatNearPlaza) 0.0f else 3.2f + sin(i * 0.14f) * 1.4f
            val leftRise2 = if (flatNearPlaza) 8.5f else 22.0f + sin(i * 0.08f) * 6.5f
            val rightDrop1 = if (flatNearPlaza) 0.0f else -1.8f + cos(i * 0.11f) * 1.0f
            val rightDrop2 = if (flatNearPlaza) -3.5f else -12.5f + cos(i * 0.07f) * 4.5f

            mb.quad(
                axL - a.nx * midOut, a.y + leftRise1, azL - a.nz * midOut,
                axL, a.y - 0.04f, azL,
                bxL, b.y - 0.04f, bzL,
                bxL - b.nx * midOut, b.y + leftRise1, bzL - b.nz * midOut,
                grassL[0], grassL[1], grassL[2], 7f, 0.2f, 0.95f, 0f,
            )
            mb.quad(
                axL - a.nx * farOut, a.y + leftRise2, azL - a.nz * farOut,
                axL - a.nx * midOut, a.y + leftRise1, azL - a.nz * midOut,
                bxL - b.nx * midOut, b.y + leftRise1, bzL - b.nz * midOut,
                bxL - b.nx * farOut, b.y + leftRise2, bzL - b.nz * farOut,
                grassL[0] * 0.85f, grassL[1] * 0.92f, grassL[2] * 0.84f, 7f, 0.35f, 0.9f, 0f,
            )
            mb.quad(
                axR, a.y - 0.04f, azR,
                axR + a.nx * midOut, a.y + rightDrop1, azR + a.nz * midOut,
                bxR + b.nx * midOut, b.y + rightDrop1, bzR + b.nz * midOut,
                bxR, b.y - 0.04f, bzR,
                grassR[0], grassR[1], grassR[2], 7f, -0.15f, 0.96f, 0f,
            )
            mb.quad(
                axR + a.nx * midOut, a.y + rightDrop1, azR + a.nz * midOut,
                axR + a.nx * farOut, a.y + rightDrop2, azR + a.nz * farOut,
                bxR + b.nx * farOut, b.y + rightDrop2, bzR + b.nz * farOut,
                bxR + b.nx * midOut, b.y + rightDrop1, bzR + b.nz * midOut,
                grassR[0] * 0.78f, grassR[1] * 0.88f, grassR[2] * 0.82f, 7f, -0.25f, 0.92f, 0f,
            )

            // Salta natural rocky hillside boulders along trail edge
            if (isSalta && i % 5 == 0 && !flatNearPlaza) {
                for (side in listOf(-1f, 1f)) {
                    val rx = a.x + a.nx * side * (wA + 1.6f + rng.nextFloat() * 3.8f)
                    val rz = a.z + a.nz * side * (wA + 1.6f + rng.nextFloat() * 3.8f)
                    val rs = 0.65f + rng.nextFloat() * 1.15f
                    mb.box(rx, a.y + rs * 0.3f, rz, rs * 1.4f, rs * 0.85f, rs * 1.1f, 0.44f, 0.36f, 0.30f, 7f)
                }
            }

            // Ultra-realistic layered Argentine canyon buildings with plinths, shopfronts, awnings, wrought-iron balconies,
            // laundry/plants, rooftop parapets, blue water tanks (tinacos), antennas & daylight street lamps!
            if (!isSalta && i % 3 == 0 && i > 1 && a.s < track.totalLength - 18f) {
                for (side in listOf(-1f, 1f)) {
                    val wc = pal.wallColors[rng.nextInt(pal.wallColors.size)]
                    val distFromEdge = when {
                        isFuerte -> 3.0f + rng.nextFloat() * 1.4f
                        isCordoba -> 2.15f + rng.nextFloat() * 0.65f
                        else -> 2.25f + rng.nextFloat() * 0.85f
                    }
                    val bw = if (isFuerte) (7.4f + rng.nextFloat() * 4.2f) else (5.0f + rng.nextFloat() * 2.2f)
                    val bh = when {
                        isFuerte -> 19f + rng.nextFloat() * 14f
                        isCordoba -> 11.5f + rng.nextFloat() * 10.5f
                        else -> 7.8f + rng.nextFloat() * 9.5f
                    }
                    val bd = 6.8f + rng.nextFloat() * 1.6f
                    val cx = a.x + a.nx * side * (wA + distFromEdge + bw * 0.5f)
                    val cz = a.z + a.nz * side * (wA + distFromEdge + bw * 0.5f)
                    val roofY = a.y + bh - 1.2f

                    // Main masonry building body
                    mb.box(cx, a.y + bh * 0.5f - 1.2f, cz, bw, bh, bd, wc[0], wc[1], wc[2], 3f, pal.roofColor)

                    // Ground-floor dark concrete/stone plinth base
                    val facadeX = a.x + a.nx * side * (wA + distFromEdge - 0.14f)
                    val facadeZ = a.z + a.nz * side * (wA + distFromEdge - 0.14f)
                    mb.box(facadeX, a.y + 0.45f, facadeZ, 0.34f, 1.3f, bd * 0.88f, 0.28f, 0.27f, 0.26f, 0f)

                    // Classic shopfront awning with contrasting trim & support poles
                    val awCol = when ((i + (if (side > 0) 1 else 0)) % 3) {
                        0 -> floatArrayOf(0.76f, 0.18f, 0.16f)
                        1 -> floatArrayOf(0.14f, 0.42f, 0.30f)
                        else -> floatArrayOf(0.18f, 0.34f, 0.62f)
                    }
                    mb.box(facadeX - a.nx * side * 0.35f, a.y + 2.75f, facadeZ - a.nz * side * 0.35f, 1.15f, 0.16f, 4.2f, awCol[0], awCol[1], awCol[2], 0f)
                    mb.box(facadeX - a.nx * side * 0.88f, a.y + 2.66f, facadeZ - a.nz * side * 0.88f, 0.08f, 0.22f, 4.2f, 0.94f, 0.92f, 0.86f, 0f)

                    // Projecting upper-floor balconies with thin wrought-iron railing pickets + terracotta plant boxes!
                    val balconyFloors = if (bh > 11.5f) listOf(3.9f, 7.3f, 10.7f) else listOf(3.8f, 7.1f)
                    for ((fi, fy) in balconyFloors.withIndex()) {
                        if (fy > bh - 3.0f) continue
                        val bOutX = facadeX - a.nx * side * 0.42f
                        val bOutZ = facadeZ - a.nz * side * 0.42f
                        // Concrete slab + under-lip shadow
                        mb.box(bOutX, a.y + fy, bOutZ, 0.95f, 0.16f, 3.6f, 0.44f, 0.43f, 0.41f, 0f)
                        // Top handrail + vertical iron pickets
                        mb.box(bOutX - a.nx * side * 0.42f, a.y + fy + 0.96f, bOutZ - a.nz * side * 0.42f, 0.06f, 0.06f, 3.6f, 0.12f, 0.13f, 0.15f, 5f)
                        for (p in -2..2) {
                            val px = bOutX - a.nx * side * 0.42f + a.tx * (p * 0.72f)
                            val pz = bOutZ - a.nz * side * 0.42f + a.tz * (p * 0.72f)
                            mb.cylinderY(px, a.y + fy + 0.08f, a.y + fy + 0.96f, pz, 0.025f, 0.12f, 0.13f, 0.15f, 5f, 4)
                        }
                        // Potted plant or colorful hanging cloth towel on alternate balconies!
                        if ((i + fi) % 2 == 0) {
                            mb.box(bOutX - a.nx * side * 0.12f + a.tx * 0.9f, a.y + fy + 0.25f, bOutZ - a.nz * side * 0.12f + a.tz * 0.9f, 0.34f, 0.28f, 0.34f, 0.62f, 0.32f, 0.20f, 0f)
                            mb.box(bOutX - a.nx * side * 0.12f + a.tx * 0.9f, a.y + fy + 0.50f, bOutZ - a.nz * side * 0.12f + a.tz * 0.9f, 0.44f, 0.32f, 0.44f, 0.18f, 0.46f, 0.18f, 7f)
                        } else {
                            val clothCol = if (fi % 2 == 0) floatArrayOf(0.92f, 0.32f, 0.22f) else floatArrayOf(0.24f, 0.68f, 0.92f)
                            mb.box(bOutX - a.nx * side * 0.46f, a.y + fy + 0.62f, bOutZ - a.nz * side * 0.46f, 0.04f, 0.55f, 0.78f, clothCol[0], clothCol[1], clothCol[2], 0f)
                        }
                    }

                    // Rooftop cornice parapet + classic Argentine blue water tank (tinaco) + antenna/chimney!
                    mb.box(cx, roofY + 0.38f, cz, bw + 0.24f, 0.52f, bd + 0.24f, wc[0] * 0.78f, wc[1] * 0.78f, wc[2] * 0.78f, 0f)
                    if (rng.nextFloat() < 0.72f) {
                        val tankX = cx - a.nx * side * (bw * 0.16f)
                        val tankZ = cz - a.nz * side * (bw * 0.16f)
                        mb.box(tankX, roofY + 0.95f, tankZ, 0.9f, 0.75f, 0.9f, 0.26f, 0.26f, 0.28f, 0f) // stand
                        mb.cylinderY(tankX, roofY + 1.32f, roofY + 2.48f, tankZ, 0.58f, 0.14f, 0.46f, 0.80f, 5f, 8) // blue tinaco tank
                    }
                    if (rng.nextFloat() < 0.55f) {
                        val antX = cx + a.tx * 1.4f
                        val antZ = cz + a.tz * 1.4f
                        mb.cylinderY(antX, roofY + 0.5f, roofY + 3.8f, antZ, 0.03f, 0.40f, 0.42f, 0.45f, 5f, 4)
                        mb.segment(antX - a.nx * 0.65f, roofY + 3.4f, antZ - a.nz * 0.65f, antX + a.nx * 0.65f, roofY + 3.4f, antZ + a.nz * 0.65f, 0.02f, 0.55f, 0.56f, 0.58f, 5f, 4)
                    }

                    // Independiente Rivadavia Mendoza (CSIR) angled wall flag on EVERY building facade!
                    val outX = -a.nx * side
                    val outZ = -a.nz * side
                    emitWallFlag(
                        mb = mb,
                        flagCollector = csirFlags,
                        mountX = facadeX,
                        mountY = a.y + 4.85f,
                        mountZ = facadeZ,
                        outX = outX,
                        outZ = outZ,
                        tx = a.tx,
                        tz = a.tz,
                        side = side,
                        scale = 0.90f,
                        phase = i * 0.71f + side * 1.3f,
                    )

                    // Argentina flag flying proudly on nearby / alternating & upper-floor buildings right beside CSIR!
                    val showArgentinaHere = ((i / 3) % 2 == (if (side > 0f) 0 else 1)) || bh > 11.2f || a.s > track.totalLength - 42f
                    if (showArgentinaHere) {
                        val argY = if (bh > 11.2f) a.y + 8.10f else a.y + 5.25f
                        val shiftAlong = if (bh > 11.2f) 0.45f else 1.85f
                        emitWallFlag(
                            mb = mb,
                            flagCollector = argFlags,
                            mountX = facadeX + a.tx * shiftAlong,
                            mountY = argY,
                            mountZ = facadeZ + a.tz * shiftAlong,
                            outX = outX,
                            outZ = outZ,
                            tx = a.tx,
                            tz = a.tz,
                            side = side,
                            scale = 0.86f,
                            phase = i * 0.93f + side * 2.1f + 1.4f,
                        )
                    }
                }

                // Cast-iron daylight street lamps & utility poles lining narrow streets!
                if (i % 6 == 0) {
                    val lampSide = if ((i / 6) % 2 == 0) -1f else 1f
                    val lx = a.x + a.nx * lampSide * (wA + 0.58f)
                    val lz = a.z + a.nz * lampSide * (wA + 0.58f)
                    mb.cylinderY(lx, a.y, a.y + 5.6f, lz, 0.075f, 0.14f, 0.15f, 0.17f, 5f, 6)
                    mb.segment(lx, a.y + 5.45f, lz, lx - a.nx * lampSide * 0.90f, a.y + 5.55f, lz - a.nz * lampSide * 0.90f, 0.045f, 0.14f, 0.15f, 0.17f, 5f, 5)
                    mb.box(lx - a.nx * lampSide * 0.90f, a.y + 5.38f, lz - a.nz * lampSide * 0.90f, 0.48f, 0.18f, 0.30f, 0.72f, 0.76f, 0.80f, 5f)
                }

                // Overhead festoon pennant banners crisscrossing the narrow canyon!
                if (i % 6 == 0) {
                    val sy = a.y + 6.0f + (i % 3) * 0.55f
                    val slx = a.x - a.nx * (wA + 2.1f); val slz = a.z - a.nz * (wA + 2.1f)
                    val srx = a.x + a.nx * (wA + 2.1f); val srz = a.z + a.nz * (wA + 2.1f)
                    mb.segment(slx, sy, slz, srx, sy, srz, 0.018f, 0.08f, 0.08f, 0.10f, 0f, 4)
                    val bulbs = 6
                    for (k in 0 until bulbs) {
                        val u = (k + 0.5f) / bulbs
                        val bx = slx + (srx - slx) * u
                        val bz = slz + (srz - slz) * u
                        val sag = -sin(u * PI.toFloat()) * 0.48f
                        val pc = when (k % 3) {
                            0 -> floatArrayOf(1.0f, 0.72f, 0.08f)
                            1 -> floatArrayOf(0.24f, 0.74f, 0.96f)
                            else -> floatArrayOf(0.96f, 0.24f, 0.20f)
                        }
                        mb.box(bx, sy + sag - 0.18f, bz, 0.28f, 0.32f, 0.04f, pc[0], pc[1], pc[2], 6f)
                    }
                }
            }
        }

        // 1b. Sunlit Circular Finish Plaza Arena Pavement + Entry Corridor Braking Chevrons + Checkered Finish Line!
        val pc = track.plazaCenter
        val plazaRadius = 18.8f
        val segs = 28
        for (k in 0 until segs) {
            val a0 = (k.toFloat() / segs) * (2f * PI.toFloat())
            val a1 = ((k + 1).toFloat() / segs) * (2f * PI.toFloat())
            // Paved arena stone floor
            mb.quad(
                pc.x, pc.y - 0.01f, pc.z,
                pc.x + cos(a0) * plazaRadius, pc.y - 0.01f, pc.z + sin(a0) * plazaRadius,
                pc.x + cos(a1) * plazaRadius, pc.y - 0.01f, pc.z + sin(a1) * plazaRadius,
                pc.x, pc.y - 0.01f, pc.z,
                0.30f, 0.31f, 0.34f, 0f, 0f, 1f, 0f,
            )
            // White/amber center target ring inside the 500-person circle
            val innerR = 4.2f
            val outerR = 4.8f
            mb.quad(
                pc.x + cos(a0) * innerR, pc.y + 0.012f, pc.z + sin(a0) * innerR,
                pc.x + cos(a0) * outerR, pc.y + 0.012f, pc.z + sin(a0) * outerR,
                pc.x + cos(a1) * outerR, pc.y + 0.012f, pc.z + sin(a1) * outerR,
                pc.x + cos(a1) * innerR, pc.y + 0.012f, pc.z + sin(a1) * innerR,
                0.96f, 0.76f, 0.14f, 6f, 0f, 1f, 0f,
            )
        }
        // Crisp Black & White Checkered Finish Line across the Green Finish Arch!
        val fin = track.sampleAt(track.totalLength)
        val sqCount = 10
        val lineHalfW = fin.halfWidth
        val sqW = (lineHalfW * 2f) / sqCount
        for (row in 0..1) {
            val fsOff = row * 0.65f - 0.32f
            for (c in 0 until sqCount) {
                val lat0 = -lineHalfW + c * sqW
                val lat1 = lat0 + sqW
                val isWhite = (row + c) % 2 == 0
                val col = if (isWhite) 0.96f else 0.08f
                mb.quad(
                    fin.x + fin.nx * lat0 + fin.tx * fsOff, fin.y + 0.025f, fin.z + fin.nz * lat0 + fin.tz * fsOff,
                    fin.x + fin.nx * lat1 + fin.tx * fsOff, fin.y + 0.025f, fin.z + fin.nz * lat1 + fin.tz * fsOff,
                    fin.x + fin.nx * lat1 + fin.tx * (fsOff + 0.65f), fin.y + 0.025f, fin.z + fin.nz * lat1 + fin.tz * (fsOff + 0.65f),
                    fin.x + fin.nx * lat0 + fin.tx * (fsOff + 0.65f), fin.y + 0.025f, fin.z + fin.nz * lat0 + fin.tz * (fsOff + 0.65f),
                    col, col, col, 6f, 0f, 1f, 0f,
                )
            }
        }
        // Painted braking runway stripes leading straight through the entry corridor into the plaza center!
        for (k in 0..4) {
            val bs = track.totalLength + 2.5f + k * 4.0f
            val bsmp = track.sampleAt(bs)
            val w = 1.65f
            mb.quad(
                bsmp.x - bsmp.nx * w, bsmp.y + 0.025f, bsmp.z - bsmp.nz * w,
                bsmp.x + bsmp.nx * w, bsmp.y + 0.025f, bsmp.z + bsmp.nz * w,
                bsmp.x + bsmp.nx * w + bsmp.tx * 0.72f, bsmp.y + 0.025f, bsmp.z + bsmp.nz * w + bsmp.tz * 0.72f,
                bsmp.x - bsmp.nx * w + bsmp.tx * 0.72f, bsmp.y + 0.025f, bsmp.z - bsmp.nz * w + bsmp.tz * 0.72f,
                0.96f, 0.76f, 0.14f, 6f, 0f, 1f, 0f,
            )
        }
        // Steel barriers cleanly guiding the entry gap through the 500-person crowd ring
        for (side in listOf(-1f, 1f)) {
            val b0 = track.sampleAt(track.totalLength + 0.5f)
            val b1 = track.sampleAt(track.plazaCenterS - 10.6f)
            val cw = track.entryCorridorHalfWidth + 0.25f
            mb.quad(
                b0.x + b0.nx * side * cw, b0.y + 0.15f, b0.z + b0.nz * side * cw,
                b1.x + b1.nx * side * cw, b1.y + 0.15f, b1.z + b1.nz * side * cw,
                b1.x + b1.nx * side * cw, b1.y + 0.92f, b1.z + b1.nz * side * cw,
                b0.x + b0.nx * side * cw, b0.y + 0.92f, b0.z + b0.nz * side * cw,
                0.14f, 0.80f, 0.36f, 6f,
            )
            mb.quad(
                b1.x + b1.nx * side * cw, b1.y + 0.90f, b1.z + b1.nz * side * cw,
                b0.x + b0.nx * side * cw, b0.y + 0.90f, b0.z + b0.nz * side * cw,
                b0.x + b0.nx * side * cw, b0.y + 1.00f, b0.z + b0.nz * side * cw,
                b1.x + b1.nx * side * cw, b1.y + 1.00f, b1.z + b1.nz * side * cw,
                0.92f, 0.94f, 0.96f, 5f,
            )
        }

        // 2. Fluttering angled feather race flags along the track edges
        for (flag in track.flags) {
            mb.cylinderY(flag.x, flag.y, flag.y + 2.9f, flag.z, 0.035f, 0.18f, 0.18f, 0.20f, 5f, 4)
            mb.quad(
                flag.x, flag.y + 1.0f, flag.z,
                flag.x + flag.side * 0.65f, flag.y + 1.3f, flag.z,
                flag.x + flag.side * 0.52f, flag.y + 2.7f, flag.z,
                flag.x, flag.y + 2.9f, flag.z,
                flag.r, flag.g, flag.b, 6f,
            )
        }

        // 3. Realistic Hillside Conifers & Broadleaf Valley Trees with ground shadow discs!
        for (tree in track.trees) {
            val s = tree.scale
            val gr = 0.15f * tree.greenShade
            val gg = 0.32f * tree.greenShade
            val gb = 0.14f * tree.greenShade
            // Ground shadow
            mb.quad(
                tree.x - 1.6f * s, tree.y + 0.05f, tree.z - 1.6f * s,
                tree.x + 1.9f * s, tree.y + 0.05f, tree.z - 1.6f * s,
                tree.x + 1.9f * s, tree.y + 0.05f, tree.z + 1.9f * s,
                tree.x - 1.6f * s, tree.y + 0.05f, tree.z + 1.9f * s,
                0.08f, 0.10f, 0.10f, 0f, 0f, 1f, 0f,
            )
            mb.cylinderY(tree.x, tree.y, tree.y + 2.6f * s, tree.z, 0.28f * s, 0.34f, 0.24f, 0.16f, 2f, 6)
            if (tree.isConifer) {
                mb.cone(tree.x, tree.y + 1.6f * s, tree.z, 2.3f * s, 3.8f * s, gr * 0.85f, gg * 0.9f, gb * 0.85f, 7f, 7)
                mb.cone(tree.x, tree.y + 3.2f * s, tree.z, 1.8f * s, 3.4f * s, gr, gg, gb, 7f, 7)
                mb.cone(tree.x, tree.y + 4.8f * s, tree.z, 1.2f * s, 2.8f * s, gr * 1.15f, gg * 1.18f, gb * 1.1f, 7f, 7)
            } else {
                // Full rounded broadleaf canopy cluster
                mb.box(tree.x, tree.y + 3.2f * s, tree.z, 2.6f * s, 1.8f * s, 2.6f * s, gr, gg, gb, 7f)
                mb.box(tree.x + 0.7f * s, tree.y + 3.6f * s, tree.z + 0.5f * s, 1.8f * s, 1.5f * s, 1.8f * s, gr * 1.12f, gg * 1.15f, gb * 1.05f, 7f)
                mb.box(tree.x - 0.6f * s, tree.y + 3.0f * s, tree.z - 0.6f * s, 1.7f * s, 1.4f * s, 1.7f * s, gr * 0.88f, gg * 0.92f, gb * 0.88f, 7f)
            }
        }

        // 4. Wooden Jump Ramps + Iconic Black Rubber Tire-Wall Stacks at the Landing Zone!
        for (ramp in track.ramps) {
            val s0 = track.sampleAt(ramp.sStart)
            val s1 = track.sampleAt(ramp.sEnd)
            val hw = ramp.halfWidth
            val c0x = s0.x + s0.nx * ramp.lateralCenter; val c0z = s0.z + s0.nz * ramp.lateralCenter
            val c1x = s1.x + s1.nx * ramp.lateralCenter; val c1z = s1.z + s1.nz * ramp.lateralCenter
            val topY = s1.y + ramp.launchHeight
            mb.quad(
                c0x - s0.nx * hw, s0.y + 0.05f, c0z - s0.nz * hw,
                c0x + s0.nx * hw, s0.y + 0.05f, c0z + s0.nz * hw,
                c1x + s1.nx * hw, topY, c1z + s1.nz * hw,
                c1x - s1.nx * hw, topY, c1z - s1.nz * hw,
                0.68f, 0.50f, 0.34f, 2f,
            )
            // White/amber lip marker
            mb.quad(
                c1x - s1.nx * hw, topY - 0.22f, c1z - s1.nz * hw,
                c1x + s1.nx * hw, topY - 0.22f, c1z + s1.nz * hw,
                c1x + s1.nx * hw, topY + 0.04f, c1z + s1.nz * hw,
                c1x - s1.nx * hw, topY + 0.04f, c1z - s1.nz * hw,
                1.0f, 0.80f, 0.16f, 6f,
            )
            // Side trusses
            mb.quad(
                c0x - s0.nx * hw, s0.y, c0z - s0.nz * hw,
                c1x - s1.nx * hw, s1.y, c1z - s1.nz * hw,
                c1x - s1.nx * hw, topY, c1z - s1.nz * hw,
                c0x - s0.nx * hw, s0.y + 0.05f, c0z - s0.nz * hw,
                0.38f, 0.27f, 0.18f, 2f,
            )
            mb.quad(
                c1x + s1.nx * hw, s1.y, c1z + s1.nz * hw,
                c0x + s0.nx * hw, s0.y, c0z + s0.nz * hw,
                c0x + s0.nx * hw, s0.y + 0.05f, c0z + s0.nz * hw,
                c1x + s1.nx * hw, topY, c1z + s1.nz * hw,
                0.38f, 0.27f, 0.18f, 2f,
            )

            // Big wooden dirt-backed landing table ahead + BLACK TIRE STACKS (just like the reference photo!)
            val landS = (ramp.sEnd + 16f).coerceAtMost(track.totalLength - 10f)
            val l0 = track.sampleAt(landS)
            val l1 = track.sampleAt((landS + 14f).coerceAtMost(track.totalLength - 6f))
            val lcx = l0.x + l0.nx * ramp.lateralCenter; val lcz = l0.z + l0.nz * ramp.lateralCenter
            mb.quad(
                lcx - l0.nx * (hw + 0.4f), l0.y + 0.35f, lcz - l0.nz * (hw + 0.4f),
                lcx + l0.nx * (hw + 0.4f), l0.y + 0.35f, lcz + l0.nz * (hw + 0.4f),
                l1.x + l1.nx * (hw + 0.4f) + l1.nx * ramp.lateralCenter, l1.y + 0.05f, l1.z + l1.nz * (hw + 0.4f) + l1.nz * ramp.lateralCenter,
                l1.x - l1.nx * (hw + 0.4f) + l1.nx * ramp.lateralCenter, l1.y + 0.05f, l1.z - l1.nz * (hw + 0.4f) + l1.nz * ramp.lateralCenter,
                0.62f, 0.48f, 0.34f, 2f,
            )
            // Twin black rubber tire stacks + crisp white sponsor-style banner facing the rider!
            for (side in listOf(-1f, 1f)) {
                val tx = lcx + l0.nx * side * (hw + 0.25f)
                val tz = lcz + l0.nz * side * (hw + 0.25f)
                for (tier in 0..2) {
                    mb.cylinderY(tx, l0.y + tier * 0.36f, l0.y + tier * 0.36f + 0.32f, tz, 0.48f, 0.10f, 0.11f, 0.12f, 0f, 10)
                    mb.cylinderY(tx, l0.y + tier * 0.36f + 0.12f, l0.y + tier * 0.36f + 0.22f, tz, 0.495f, 0.72f, 0.72f, 0.72f, 6f, 10)
                }
            }
            // Crisp white/blue/amber landing banner between the tire stacks
            mb.quad(
                lcx - l0.nx * hw, l0.y + 0.1f, lcz - l0.nz * hw,
                lcx + l0.nx * hw, l0.y + 0.1f, lcz + l0.nz * hw,
                lcx + l0.nx * hw, l0.y + 0.92f, lcz + l0.nz * hw,
                lcx - l0.nx * hw, l0.y + 0.92f, lcz - l0.nz * hw,
                0.95f, 0.96f, 0.98f, 6f,
            )
            mb.quad(
                lcx - l0.nx * (hw - 0.3f), l0.y + 0.35f, lcz - l0.nz * (hw - 0.3f),
                lcx + l0.nx * (hw - 0.3f), l0.y + 0.35f, lcz + l0.nz * (hw - 0.3f),
                lcx + l0.nx * (hw - 0.3f), l0.y + 0.65f, lcz + l0.nz * (hw - 0.3f),
                lcx - l0.nx * (hw - 0.3f), l0.y + 0.65f, lcz - l0.nz * (hw - 0.3f),
                0.10f, 0.36f, 0.78f, 6f,
            )
        }

        // 5. Boost pads
        for (pad in track.boostPads) {
            val s0 = track.sampleAt(pad.s - 2.6f)
            val s1 = track.sampleAt(pad.s + 2.6f)
            val hw = pad.halfWidth
            val c0x = s0.x + s0.nx * pad.lateralCenter; val c0z = s0.z + s0.nz * pad.lateralCenter
            val c1x = s1.x + s1.nx * pad.lateralCenter; val c1z = s1.z + s1.nz * pad.lateralCenter
            mb.quad(
                c0x - s0.nx * hw, s0.y + 0.08f, c0z - s0.nz * hw,
                c0x + s0.nx * hw, s0.y + 0.08f, c0z + s0.nz * hw,
                c1x + s1.nx * hw, s1.y + 0.08f, c1z + s1.nz * hw,
                c1x - s1.nx * hw, s1.y + 0.08f, c1z - s1.nz * hw,
                1.0f, 0.72f, 0.02f, 4f, 0f, 1f, 0f,
            )
        }

        // 6. Hyper-Realistic Handcrafted Wooden Obstacles (Timber Sawhorse Barriers & Stacked Bark Log Chicanes) + Cast Shadows!
        for (obs in track.obstacles) {
            val smp = track.sampleAt(obs.s)
            val ox = smp.x + smp.nx * obs.lateralCenter
            val oz = smp.z + smp.nz * obs.lateralCenter
            val rx = smp.nx
            val rz = smp.nz
            val fx = smp.tx
            val fz = smp.tz

            // Grounded daylight shadow projected beside obstacle
            mb.quad(
                ox - rx * 0.58f + fx * 0.22f, smp.y + 0.03f, oz - rz * 0.58f + fz * 0.22f,
                ox + rx * 0.72f + fx * 0.22f, smp.y + 0.03f, oz + rz * 0.72f + fz * 0.22f,
                ox + rx * 0.72f - fx * 0.55f, smp.y + 0.03f, oz + rz * 0.72f - fz * 0.55f,
                ox - rx * 0.58f - fx * 0.55f, smp.y + 0.03f, oz - rz * 0.58f - fz * 0.55f,
                0.08f, 0.09f, 0.12f, 0f, 0f, 1f, 0f,
            )

            if (obs.kind == 0) {
                // Timber A-Frame Sawhorse Barrier with weathered cedar planks & racing caution band
                for (side in listOf(-0.42f, 0.42f)) {
                    val bx = ox + rx * side
                    val bz = oz + rz * side
                    mb.segment(bx - fx * 0.28f, smp.y, bz - fz * 0.28f, bx, smp.y + 0.92f, bz, 0.048f, 0.44f, 0.28f, 0.15f, 2f, 6)
                    mb.segment(bx + fx * 0.28f, smp.y, bz + fz * 0.28f, bx, smp.y + 0.92f, bz, 0.048f, 0.44f, 0.28f, 0.15f, 2f, 6)
                    mb.segment(bx - fx * 0.18f, smp.y + 0.32f, bz - fz * 0.18f, bx + fx * 0.18f, smp.y + 0.32f, bz + fz * 0.18f, 0.032f, 0.38f, 0.24f, 0.13f, 2f, 5)
                }
                // Upper weathered horizontal wooden plank + subtle red/white racing tape strip
                mb.box(ox, smp.y + 0.76f, oz, 1.08f, 0.20f, 0.07f, 0.62f, 0.42f, 0.22f, 2f)
                mb.box(ox, smp.y + 0.76f, oz + 0.04f, 0.38f, 0.18f, 0.02f, 0.90f, 0.22f, 0.16f, 6f)
                // Lower cross-plank
                mb.box(ox, smp.y + 0.42f, oz, 1.04f, 0.18f, 0.07f, 0.56f, 0.38f, 0.20f, 2f)
            } else if (obs.kind == 1) {
                // Stacked Rough-Cut Natural Timber Bark Logs held by iron bands
                for (row in 0..2) {
                    val count = 3 - row
                    val ly = smp.y + 0.16f + row * 0.26f
                    for (j in 0 until count) {
                        val off = (j - (count - 1) * 0.5f) * 0.30f
                        mb.segment(
                            ox - rx * 0.52f + fx * off, ly, oz - rz * 0.52f + fz * off,
                            ox + rx * 0.52f + fx * off, ly, oz + rz * 0.52f + fz * off,
                            0.145f, 0.40f + row * 0.04f, 0.27f + row * 0.03f, 0.15f, 2f, 8,
                        )
                    }
                }
                // Iron strap bands wrapping the log pile
                mb.box(ox - rx * 0.32f, smp.y + 0.34f, oz - rz * 0.32f, 0.06f, 0.62f, 0.86f, 0.14f, 0.16f, 0.19f, 5f)
                mb.box(ox + rx * 0.32f, smp.y + 0.34f, oz + rz * 0.32f, 0.06f, 0.62f, 0.86f, 0.14f, 0.16f, 0.19f, 5f)
            } else {
                // Low horizontal natural timber bunny-hop log across center lane with wooden wedge chocks!
                mb.segment(
                    ox - rx * 1.15f, smp.y + 0.19f, oz - rz * 1.15f,
                    ox + rx * 1.15f, smp.y + 0.19f, oz + rz * 1.15f,
                    0.18f, 0.45f, 0.30f, 0.16f, 2f, 8,
                )
                // Bright yellow/red caution tape collars marking the jump log clearly at high speed
                mb.segment(
                    ox - rx * 0.90f, smp.y + 0.19f, oz - rz * 0.90f,
                    ox - rx * 0.68f, smp.y + 0.19f, oz - rz * 0.68f,
                    0.19f, 0.96f, 0.72f, 0.08f, 6f, 8,
                )
                mb.segment(
                    ox + rx * 0.68f, smp.y + 0.19f, oz + rz * 0.68f,
                    ox + rx * 0.90f, smp.y + 0.19f, oz + rz * 0.90f,
                    0.19f, 0.96f, 0.72f, 0.08f, 6f, 8,
                )
                // Support wedge chocks underneath
                mb.box(ox - rx * 0.85f, smp.y + 0.08f, oz - rz * 0.85f, 0.18f, 0.16f, 0.46f, 0.34f, 0.22f, 0.12f, 2f)
                mb.box(ox + rx * 0.85f, smp.y + 0.08f, oz + rz * 0.85f, 0.18f, 0.16f, 0.46f, 0.34f, 0.22f, 0.12f, 2f)
            }
        }

        // 6b. 16 Standalone Parked Downhill Bikes encircling the sunlit finish arena!
        for (pb in track.finishParkedBikes) {
            val c = cos(pb.yawRad)
            val s = sin(pb.yawRad)
            fun wx(lx: Float, lz: Float) = pb.x + lx * c - lz * s
            fun wz(lx: Float, lz: Float) = pb.z + lx * s + lz * c

            // Cast daylight shadow under each parked bike
            mb.quad(
                wx(-0.26f, -0.95f), pb.y + 0.03f, wz(-0.26f, -0.95f),
                wx(0.32f, -0.95f), pb.y + 0.03f, wz(0.32f, -0.95f),
                wx(0.32f, 0.95f), pb.y + 0.03f, wz(0.32f, 0.95f),
                wx(-0.26f, 0.95f), pb.y + 0.03f, wz(-0.26f, 0.95f),
                0.08f, 0.09f, 0.12f, 0f, 0f, 1f, 0f,
            )
            // Front & rear tires (tan sidewall accents)
            mb.cylinderY(wx(0f, -0.74f), pb.y + 0.04f, pb.y + 0.68f, wz(0f, -0.74f), 0.11f, 0.10f, 0.10f, 0.12f, 0f, 8)
            mb.cylinderY(wx(0f, 0.74f), pb.y + 0.04f, pb.y + 0.68f, wz(0f, 0.74f), 0.11f, 0.10f, 0.10f, 0.12f, 0f, 8)
            // Bright colored frame triangle + rear swingarm
            mb.segment(wx(0f, 0.74f), pb.y + 0.36f, wz(0f, 0.74f), wx(0f, 0.06f), pb.y + 0.42f, wz(0f, 0.06f), 0.028f, pb.r, pb.g, pb.b, 5f, 5)
            mb.segment(wx(0f, 0.06f), pb.y + 0.42f, wz(0f, 0.06f), wx(0f, -0.50f), pb.y + 0.96f, wz(0f, -0.50f), 0.042f, pb.r, pb.g, pb.b, 5f, 6)
            mb.segment(wx(0f, 0.08f), pb.y + 0.86f, wz(0f, 0.08f), wx(0f, -0.52f), pb.y + 1.04f, wz(0f, -0.52f), 0.036f, pb.r, pb.g, pb.b, 5f, 6)
            // Dual-crown fork + wide handlebar + saddle + kickstand
            mb.segment(wx(0f, -0.74f), pb.y + 0.36f, wz(0f, -0.74f), wx(0f, -0.52f), pb.y + 1.18f, wz(0f, -0.52f), 0.032f, 0.82f, 0.68f, 0.24f, 5f, 6)
            mb.segment(wx(-0.42f, -0.52f), pb.y + 1.18f, wz(-0.42f, -0.52f), wx(0.42f, -0.52f), pb.y + 1.18f, wz(0.42f, -0.52f), 0.020f, 0.16f, 0.18f, 0.22f, 5f, 5)
            mb.box(wx(0f, 0.14f), pb.y + 0.94f, wz(0f, 0.14f), 0.14f, 0.06f, 0.26f, 0.09f, 0.10f, 0.12f, 0f)
            mb.segment(wx(0.05f, 0.08f), pb.y + 0.42f, wz(0.05f, 0.08f), wx(0.32f, 0.12f), pb.y, wz(0.32f, 0.12f), 0.015f, 0.32f, 0.34f, 0.38f, 5f, 4)
        }

        // 7. Championship Start / Checkpoint / Finish Arches
        track.archDistances.forEachIndexed { idx, archS ->
            val smp = track.sampleAt(archS)
            val hw = (smp.halfWidth + 0.7f).coerceAtMost(8.8f)
            val h = 6.2f
            val isFinish = idx == track.archDistances.lastIndex
            val ar = if (isFinish) 0.14f else 1.0f
            val ag = if (isFinish) 0.86f else 0.72f
            val ab = if (isFinish) 0.36f else 0.02f
            val lx = smp.x - smp.nx * hw; val lz = smp.z - smp.nz * hw
            val rx = smp.x + smp.nx * hw; val rz = smp.z + smp.nz * hw
            mb.cylinderY(lx, smp.y, smp.y + h, lz, 0.38f, 0.10f, 0.13f, 0.20f, 5f, 8)
            mb.cylinderY(rx, smp.y, smp.y + h, rz, 0.38f, 0.10f, 0.13f, 0.20f, 5f, 8)
            mb.quad(lx, smp.y + h - 1.25f, lz, rx, smp.y + h - 1.25f, rz, rx, smp.y + h + 0.15f, rz, lx, smp.y + h + 0.15f, lz, ar, ag, ab, 6f)
        }

        // On Cerro San Bernardo open hillside, mount roadside CSIR & Argentina flags on timber poles
        if (isSalta) {
            for (i in 8 until samples.lastIndex step 18) {
                val a = samples[i]
                if (a.s > track.totalLength - 12f) break
                for (side in listOf(-1f, 1f)) {
                    val px = a.x + a.nx * side * (a.halfWidth + 2.3f)
                    val pz = a.z + a.nz * side * (a.halfWidth + 2.3f)
                    mb.cylinderY(px, a.y, a.y + 4.9f, pz, 0.05f, 0.34f, 0.20f, 0.11f, 2f, 5)
                    val collector = if ((i / 18 + (if (side > 0f) 1 else 0)) % 2 == 0) csirFlags else argFlags
                    emitWallFlag(
                        mb = mb,
                        flagCollector = collector,
                        mountX = px,
                        mountY = a.y + 3.9f,
                        mountZ = pz,
                        outX = -a.nx * side,
                        outZ = -a.nz * side,
                        tx = a.tx,
                        tz = a.tz,
                        side = side,
                        scale = 0.88f,
                        phase = i * 0.67f + side * 1.1f,
                    )
                }
            }
        }

        // 8. Dramatic sweeping Andean/Valley mountain peaks in the distance
        val end = samples.last()
        val mCol = floatArrayOf(0.30f, 0.42f, 0.34f)
        for (m in -6..6) {
            val mh = 46f + abs(sin(m * 1.15f)) * 82f
            val mx = end.x + end.nx * (m * 36f) + end.tx * 105f
            val mz = end.z + end.nz * (m * 36f) + end.tz * 105f
            mb.cone(mx, end.y - 12f, mz, 62f, mh, mCol[0], mCol[1], mCol[2], 7f, 8)
        }

        trackBuffer = mb.toFloatBuffer()
        trackVertexCount = mb.vertexCount
        csirFlagBuffer = csirFlags.toFloatBuffer()
        csirFlagVertexCount = csirFlags.vertexCount
        argFlagBuffer = argFlags.toFloatBuffer()
        argFlagVertexCount = argFlags.vertexCount
    }

    private fun emitWallFlag(
        mb: MeshBuilder,
        flagCollector: FlagMeshCollector,
        mountX: Float,
        mountY: Float,
        mountZ: Float,
        outX: Float,
        outZ: Float,
        tx: Float,
        tz: Float,
        side: Float,
        scale: Float,
        phase: Float,
    ) {
        // Wrought-iron decorative wall bracket + diagonal strut
        mb.box(mountX, mountY, mountZ, 0.09f, 0.46f, 0.14f, 0.10f, 0.10f, 0.12f, 5f)
        mb.segment(
            mountX, mountY - 0.20f, mountZ,
            mountX + outX * (0.48f * scale), mountY + (0.20f * scale), mountZ + outZ * (0.48f * scale),
            0.022f * scale, 0.11f, 0.11f, 0.13f, 5f, 4,
        )

        // Angled dark wooden flagpole with golden brass finial sphere
        val tipX = mountX + outX * (1.88f * scale)
        val tipY = mountY + (1.28f * scale)
        val tipZ = mountZ + outZ * (1.88f * scale)
        mb.segment(
            mountX, mountY - 0.04f, mountZ,
            tipX, tipY, tipZ,
            0.036f * scale, 0.36f, 0.20f, 0.10f, 2f, 5,
        )
        mb.box(tipX, tipY + 0.02f, tipZ, 0.10f * scale, 0.10f * scale, 0.10f * scale, 0.92f, 0.74f, 0.24f, 5f)

        // Flag cloth hanging diagonally from the pole facing the approaching downhill rider!
        val hoistTopX = mountX + outX * (1.76f * scale)
        val hoistTopY = mountY + (1.20f * scale)
        val hoistTopZ = mountZ + outZ * (1.76f * scale)

        val hoistBotX = mountX + outX * (0.62f * scale)
        val hoistBotY = mountY + (0.42f * scale)
        val hoistBotZ = mountZ + outZ * (0.62f * scale)

        // Cloth extends downward & slightly outward from the pole, matching the reference photo angle
        val flagLen = 1.48f * scale
        val dropX = outX * (0.56f * flagLen) + tx * (0.08f * flagLen)
        val dropY = -0.82f * flagLen
        val dropZ = outZ * (0.56f * flagLen) + tz * (0.08f * flagLen)

        val cols = 5
        val mirrorU = side > 0f // keep text & star reading cleanly left-to-right on BOTH sides of the street!
        for (c in 0 until cols) {
            val w0 = c.toFloat() / cols
            val w1 = (c + 1).toFloat() / cols
            val u0 = if (mirrorU) 1f - w0 else w0
            val u1 = if (mirrorU) 1f - w1 else w1

            val t0x = hoistTopX + dropX * w0; val t0y = hoistTopY + dropY * w0; val t0z = hoistTopZ + dropZ * w0
            val b0x = hoistBotX + dropX * w0; val b0y = hoistBotY + dropY * w0; val b0z = hoistBotZ + dropZ * w0
            val t1x = hoistTopX + dropX * w1; val t1y = hoistTopY + dropY * w1; val t1z = hoistTopZ + dropZ * w1
            val b1x = hoistBotX + dropX * w1; val b1y = hoistBotY + dropY * w1; val b1z = hoistBotZ + dropZ * w1

            // Two triangles per strip (UV v=0 top, v=1 bottom)
            flagCollector.addVertex(t0x, t0y, t0z, u0, 0f, w0, phase)
            flagCollector.addVertex(b0x, b0y, b0z, u0, 1f, w0, phase)
            flagCollector.addVertex(t1x, t1y, t1z, u1, 0f, w1, phase)

            flagCollector.addVertex(t1x, t1y, t1z, u1, 0f, w1, phase)
            flagCollector.addVertex(b0x, b0y, b0z, u0, 1f, w0, phase)
            flagCollector.addVertex(b1x, b1y, b1z, u1, 1f, w1, phase)
        }
    }

    private fun drawTexturedFlags(
        camX: Float,
        camY: Float,
        camZ: Float,
        fogColor: FloatArray,
        fogDensity: Float,
    ) {
        if (csirFlagVertexCount <= 0 && argFlagVertexCount <= 0) return
        GLES20.glUseProgram(flagProgram)
        GLES20.glUniformMatrix4fv(flagMvpUni, 1, false, vpMatrix, 0)
        GLES20.glUniform1f(flagTimeUni, elapsedClock)
        GLES20.glUniform3fv(flagFogColorUni, 1, fogColor, 0)
        GLES20.glUniform1f(flagFogDensityUni, fogDensity)
        GLES20.glUniform3f(flagCamPosUni, camX, camY, camZ)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1i(flagTexUni, 0)

        if (csirFlagVertexCount > 0 && csirFlagBuffer != null) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, csirFlagTexId)
            drawFlagBuffer(csirFlagBuffer!!, csirFlagVertexCount)
        }
        if (argFlagVertexCount > 0 && argFlagBuffer != null) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, argFlagTexId)
            drawFlagBuffer(argFlagBuffer!!, argFlagVertexCount)
        }
    }

    private fun drawFlagBuffer(buffer: FloatBuffer, count: Int) {
        val stride = 28 // 7 floats * 4 bytes
        buffer.position(0)
        GLES20.glEnableVertexAttribArray(flagPosAttr)
        GLES20.glVertexAttribPointer(flagPosAttr, 3, GLES20.GL_FLOAT, false, stride, buffer)
        buffer.position(3)
        GLES20.glEnableVertexAttribArray(flagUvAttr)
        GLES20.glVertexAttribPointer(flagUvAttr, 2, GLES20.GL_FLOAT, false, stride, buffer)
        buffer.position(5)
        GLES20.glEnableVertexAttribArray(flagWaveAttr)
        GLES20.glVertexAttribPointer(flagWaveAttr, 1, GLES20.GL_FLOAT, false, stride, buffer)
        buffer.position(6)
        GLES20.glEnableVertexAttribArray(flagPhaseAttr)
        GLES20.glVertexAttribPointer(flagPhaseAttr, 1, GLES20.GL_FLOAT, false, stride, buffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count)
        GLES20.glDisableVertexAttribArray(flagPosAttr)
        GLES20.glDisableVertexAttribArray(flagUvAttr)
        GLES20.glDisableVertexAttribArray(flagWaveAttr)
        GLES20.glDisableVertexAttribArray(flagPhaseAttr)
    }

    private class FlagMeshCollector {
        private var data = FloatArray(4096)
        private var size = 0
        val vertexCount: Int get() = size / 7

        fun addVertex(x: Float, y: Float, z: Float, u: Float, v: Float, waveWeight: Float, phase: Float) {
            if (size + 7 > data.size) {
                data = data.copyOf(data.size * 2)
            }
            data[size++] = x
            data[size++] = y
            data[size++] = z
            data[size++] = u
            data[size++] = v
            data[size++] = waveWeight
            data[size++] = phase
        }

        fun toFloatBuffer(): FloatBuffer =
            ByteBuffer.allocateDirect(size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(data, 0, size)
                    position(0)
                }
    }

    private fun drawBuffer(buffer: FloatBuffer?, count: Int, model: FloatArray, vp: FloatArray) {
        if (buffer == null || count <= 0) return
        Matrix.multiplyMM(mvpMatrix, 0, vp, 0, model, 0)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, model, 0)
        val stride = 40
        buffer.position(0)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, stride, buffer)
        buffer.position(3)
        GLES20.glEnableVertexAttribArray(aNormal)
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, stride, buffer)
        buffer.position(6)
        GLES20.glEnableVertexAttribArray(aColor)
        GLES20.glVertexAttribPointer(aColor, 3, GLES20.GL_FLOAT, false, stride, buffer)
        buffer.position(9)
        GLES20.glEnableVertexAttribArray(aMatId)
        GLES20.glVertexAttribPointer(aMatId, 1, GLES20.GL_FLOAT, false, stride, buffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count)
        GLES20.glDisableVertexAttribArray(aPos)
        GLES20.glDisableVertexAttribArray(aNormal)
        GLES20.glDisableVertexAttribArray(aColor)
        GLES20.glDisableVertexAttribArray(aMatId)
    }

    private fun createProgram(vertSrc: String, fragSrc: String): Int {
        val v = compileShader(GLES20.GL_VERTEX_SHADER, vertSrc)
        val f = compileShader(GLES20.GL_FRAGMENT_SHADER, fragSrc)
        return GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, v)
            GLES20.glAttachShader(it, f)
            GLES20.glLinkProgram(it)
        }
    }

    private fun compileShader(type: Int, src: String): Int =
        GLES20.glCreateShader(type).also {
            GLES20.glShaderSource(it, src)
            GLES20.glCompileShader(it)
        }

    companion object {
        private const val SKY_VERT = """
            attribute vec2 aPos;
            varying vec2 vUv;
            void main() {
                vUv = aPos * 0.5 + 0.5;
                gl_Position = vec4(aPos, 0.999, 1.0);
            }
        """

        private const val SKY_FRAG = """
            precision mediump float;
            varying vec2 vUv;
            uniform vec3 uTop;
            uniform vec3 uHorizon;
            uniform vec3 uSunColor;
            float sHash(vec2 p) {
                return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
            }
            void main() {
                float h = clamp(vUv.y, 0.0, 1.0);
                vec3 sky = mix(uHorizon, uTop, pow(h, 0.62));
                float isNight = step(dot(uTop, vec3(0.333)), 0.14);
                // Crisp stars across deep night hillside sky
                if (isNight > 0.5 && h > 0.35) {
                    vec2 g = floor(vUv * vec2(160.0, 90.0));
                    float st = sHash(g);
                    sky += vec3(0.95, 0.96, 1.0) * smoothstep(0.992, 0.999, st) * (h - 0.3);
                }
                // Layered atmospheric clouds
                float cloud = sin(vUv.x * 10.0 + vUv.y * 5.0) * 0.035 + cos(vUv.x * 18.0 - vUv.y * 7.0) * 0.02;
                sky += vec3(cloud) * mix(1.0, 0.35, isNight);
                float sunDist = length(vUv - vec2(0.55, 0.62));
                sky += uSunColor * (exp(-sunDist * 7.0) * 0.30 + smoothstep(0.045, 0.02, sunDist) * 0.50) * mix(1.0, 0.25, isNight);
                gl_FragColor = vec4(sky, 1.0);
            }
        """

        private const val WORLD_VERT = """
            uniform mat4 uMvp;
            uniform mat4 uModel;
            attribute vec3 aPos;
            attribute vec3 aNormal;
            attribute vec3 aColor;
            attribute float aMatId;
            varying vec3 vWorldPos;
            varying vec3 vNormal;
            varying vec3 vColor;
            varying float vMatId;
            void main() {
                vec4 world = uModel * vec4(aPos, 1.0);
                vWorldPos = world.xyz;
                vNormal = mat3(uModel) * aNormal;
                vColor = aColor;
                vMatId = aMatId;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val WORLD_FRAG = """
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform vec3 uSunDir;
            uniform vec3 uSunColor;
            uniform vec3 uSkyColor;
            uniform vec3 uGroundAmbient;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform vec3 uCameraPos;
            uniform float uTime;
            uniform float uIsDusk;
            varying vec3 vWorldPos;
            varying vec3 vNormal;
            varying vec3 vColor;
            varying float vMatId;

            float hash(vec2 p) {
                return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
            }

            void main() {
                vec3 n = normalize(vNormal);
                vec3 l = normalize(-uSunDir);
                vec3 v = normalize(uCameraPos - vWorldPos);
                vec3 base = vColor;
                float emissive = 0.0;
                float grit = hash(floor(vWorldPos.xz * 4.5));

                float micro = hash(floor(vWorldPos.xz * 12.0));

                if (vMatId < 0.5) {
                    // Hyper-detailed asphalt/dirt aggregate + tire tracks + subtle weathering
                    float dRut = abs(fract(vWorldPos.x * 0.45) - 0.5) * 6.0;
                    float rut = 1.0 - 0.14 * exp(-(dRut * dRut));
                    base *= mix(0.80, 1.16, grit * 0.65 + micro * 0.35) * rut;
                } else if (vMatId > 0.5 && vMatId < 1.5) {
                    // Crisp concrete downhill stairs with bright worn nosing highlight & shadow riser
                    float stepF = fract(vWorldPos.z * 1.35 + vWorldPos.x * 0.12);
                    float nosing = smoothstep(0.08, 0.18, stepF) * (1.0 - smoothstep(0.24, 0.34, stepF));
                    float riser = step(stepF, 0.16);
                    base *= mix(0.95, 0.52, riser) * mix(0.88, 1.08, grit);
                    base += vec3(0.14) * nosing;
                } else if (vMatId > 1.5 && vMatId < 2.5) {
                    // Multi-tone cedar ramp planks with dark seams & wood grain
                    float plank = smoothstep(0.05, 0.12, fract(vWorldPos.z * 2.8));
                    float pId = floor(vWorldPos.z * 2.8);
                    float grain = hash(vec2(floor(vWorldPos.x * 3.5), pId));
                    base *= mix(0.58, 1.12, plank) * mix(0.84, 1.14, grain);
                } else if (vMatId > 2.5 && vMatId < 3.5) {
                    // Hyper-realistic daytime masonry/stucco facades with brick courses, stone sills, dark mullions, shutters & sky-reflective glass!
                    float isWall = step(abs(n.y), 0.5);
                    float brick = smoothstep(0.06, 0.16, fract(vWorldPos.y * 3.6));
                    float stucco = hash(floor(vWorldPos.xy * 4.5 + vWorldPos.zy * 4.5));
                    base *= mix(1.0, mix(0.84, 1.08, brick * 0.55 + stucco * 0.45), isWall);
                    float wx = fract((vWorldPos.x + vWorldPos.z) * 0.42);
                    float wy = fract(vWorldPos.y * 0.38);
                    float sillMask = isWall * step(0.16, wx) * step(wx, 0.82) * step(0.16, wy) * step(wy, 0.24);
                    float frameMask = isWall * step(0.18, wx) * step(wx, 0.80) * step(0.22, wy) * step(wy, 0.82);
                    float winMask = isWall * step(0.24, wx) * step(wx, 0.74) * step(0.28, wy) * step(wy, 0.76);
                    // Crossbar window mullions for crisp realistic architectural scale
                    float mullion = step(0.47, wx) * step(wx, 0.51) + step(0.50, wy) * step(wy, 0.54);
                    float glass = clamp(winMask * (1.0 - mullion), 0.0, 1.0);
                    float cellHash = hash(vec2(floor((vWorldPos.x + vWorldPos.z) * 0.42), floor(vWorldPos.y * 0.38)));
                    base = mix(base, vec3(0.56, 0.54, 0.52), sillMask * 0.90);
                    base = mix(base, vec3(0.14, 0.12, 0.11), clamp(frameMask - glass, 0.0, 1.0) * 0.88);
                    if (uIsDusk > 0.5 && cellHash > 0.25) {
                        vec3 warmGlow = mix(vec3(1.0, 0.72, 0.24), vec3(1.0, 0.92, 0.62), cellHash);
                        base = mix(base, warmGlow, glass * 0.96);
                        emissive = glass * 1.55;
                    } else {
                        // Sky-reflecting architectural window glass with subtle dark interior depth & occasional curtain glint
                        vec3 dayGlass = mix(vec3(0.08, 0.16, 0.24), uSkyColor * 0.72, clamp(v.y * 0.6 + 0.35 + cellHash * 0.25, 0.0, 1.0));
                        base = mix(base, dayGlass, glass * 0.92);
                    }
                } else if (vMatId > 3.5 && vMatId < 4.5) {
                    float wave = fract(vWorldPos.z * 0.8 + uTime * 3.5);
                    float chev = smoothstep(0.35, 0.55, wave) * (1.0 - smoothstep(0.65, 0.85, wave));
                    base = mix(vec3(0.12, 0.16, 0.24), vec3(1.0, 0.82, 0.08), chev);
                    emissive = chev * 0.95;
                } else if (vMatId > 5.5 && vMatId < 6.5) {
                    emissive = uIsDusk > 0.5 ? 0.96 : 0.24;
                } else if (vMatId > 7.5) {
                    // Hyper-realistic rounded granite cobblestones with wet lamp & window reflections!
                    float row = floor(vWorldPos.z * 3.2);
                    float cx = fract(vWorldPos.x * 3.0 + mod(row, 2.0) * 0.5);
                    float cz = fract(vWorldPos.z * 3.2);
                    float dome = sin(cx * 3.14159) * sin(cz * 3.14159);
                    float mortar = smoothstep(0.06, 0.16, cx) * smoothstep(0.06, 0.16, cz) *
                                   (1.0 - smoothstep(0.84, 0.94, cx)) * (1.0 - smoothstep(0.84, 0.94, cz));
                    float stoneTint = mix(0.66, 1.32, hash(vec2(floor(vWorldPos.x * 3.0), row)));
                    base *= mix(0.36, stoneTint * (0.78 + dome * 0.36), mortar);
                    // Subtle micro-relief bump tilt on normal for crisp specular glint
                    n = normalize(n + vec3((cx - 0.5) * 0.28, 0.0, (cz - 0.5) * 0.28) * mortar);
                    if (uIsDusk > 0.5) {
                        float lampWave = pow(max(cos(vWorldPos.z * 0.52), 0.0), 3.0);
                        float wetSheen = mortar * (0.35 + lampWave * 0.85) * (0.55 + 0.45 * micro);
                        base += vec3(0.98, 0.70, 0.28) * wetSheen * 0.46;
                        emissive = wetSheen * 0.28;
                    }
                } else if (vMatId > 6.5) {
                    // Rich hillside terrain: layered rock strata + moss/grass patches + micro grain
                    float patch = hash(floor(vWorldPos.xz * 0.55));
                    float strata = smoothstep(0.35, 0.65, fract(vWorldPos.y * 0.28 + sin(vWorldPos.x * 0.12) * 0.4));
                    base *= mix(0.70, 1.18, patch * 0.55 + strata * 0.25 + micro * 0.20);
                }

                float diff = max(dot(n, l), 0.0);
                float hemi = clamp(n.y * 0.5 + 0.5, 0.0, 1.0);
                // Cast realistic crisp daylight building/tree shadow stripes across narrow streets!
                float isGround = step(0.85, n.y);
                float shadowBand = smoothstep(0.32, 0.42, sin(vWorldPos.z * 0.22 + vWorldPos.x * 0.14));
                float sunVis = mix(1.0, mix(0.60, 1.0, shadowBand), isGround * (1.0 - step(0.5, uIsDusk)));
                float ambScale = uIsDusk > 0.5 ? 0.36 : 0.54;
                vec3 ambient = mix(uGroundAmbient * ambScale, uSkyColor * (ambScale + 0.16), hemi);
                vec3 hVec = normalize(l + v);
                float isCobbleWet = (vMatId > 7.5 && uIsDusk > 0.5) ? 1.0 : 0.0;
                float specPow = (vMatId > 4.5 && vMatId < 5.5) ? 38.0 : (isCobbleWet > 0.5 ? 24.0 : 12.0);
                float specAmt = (vMatId > 4.5 && vMatId < 5.5) ? 0.72 : (isCobbleWet > 0.5 ? 0.72 : 0.06);
                float spec = pow(max(dot(n, hVec), 0.0), specPow) * specAmt * sunVis;

                vec3 lit = base * (ambient + uSunColor * diff * sunVis * (uIsDusk > 0.5 ? 0.55 : 0.96) + vec3(emissive)) + uSunColor * spec;
                float dist = length(vWorldPos - uCameraPos);
                float fog = 1.0 - exp(-uFogDensity * dist * 0.75);
                gl_FragColor = vec4(mix(lit, uFogColor, clamp(fog, 0.0, 0.88)), 1.0);
            }
        """

        private const val FLAG_VERT = """
            uniform mat4 uMvp;
            uniform float uTime;
            attribute vec3 aPos;
            attribute vec2 aUv;
            attribute float aWaveWeight;
            attribute float aPhase;
            varying vec2 vUv;
            varying float vShade;
            varying vec3 vWorldPos;
            void main() {
                float w = aWaveWeight;
                float wave1 = sin(w * 6.2 - uTime * 3.8 + aPhase);
                float wave2 = cos(aUv.y * 4.5 - uTime * 2.6 + aPhase * 1.3);
                vec3 p = aPos;
                p.x += (wave1 * 0.13 + wave2 * 0.04) * w;
                p.z += (wave1 * 0.16 - wave2 * 0.05) * w;
                p.y += sin(w * 5.0 - uTime * 3.2 + aPhase) * 0.05 * w;
                vUv = aUv;
                vShade = 0.88 + 0.16 * wave1 * w;
                vWorldPos = p;
                gl_Position = uMvp * vec4(p, 1.0);
            }
        """

        private const val FLAG_FRAG = """
            precision highp float;
            uniform sampler2D uTex;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform vec3 uCameraPos;
            varying vec2 vUv;
            varying float vShade;
            varying vec3 vWorldPos;
            void main() {
                vec4 tex = texture2D(uTex, vUv);
                vec3 lit = tex.rgb * vShade * 1.04;
                float dist = length(vWorldPos - uCameraPos);
                float fog = 1.0 - exp(-uFogDensity * dist * 0.72);
                gl_FragColor = vec4(mix(lit, uFogColor, clamp(fog, 0.0, 0.85)), 1.0);
            }
        """
    }
}
