package com.example.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Display
import android.view.Surface as AndroidSurface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.RaceAudioEngine
import com.example.data.BikeLoadout
import com.example.data.ControlMode
import com.example.data.GameCatalog
import com.example.data.TrackDefinition
import com.example.game.DownhillGLRenderer
import com.example.game.DownhillPhysics
import com.example.game.DownhillTrack
import com.example.game.RaceGLView
import com.example.game.RacePhase
import com.example.game.ReplayCameraMode
import com.example.game.RiderControls
import com.example.game.SurfaceType
import com.example.input.GamepadInputState
import com.example.ui.theme.ArgentinaSky
import com.example.ui.theme.AsphaltNight
import com.example.ui.theme.AsphaltObsidian
import com.example.ui.theme.AsphaltSlate
import com.example.ui.theme.AsphaltStroke
import com.example.ui.theme.RaceAmber
import com.example.ui.theme.RaceCrimson
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TurfGreen
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun RaceScreen(
    track: TrackDefinition,
    loadout: BikeLoadout,
    controlMode: ControlMode,
    gamepadState: GamepadInputState,
    lastRunSummary: Pair<Boolean, Long>?,
    onRunFinished: (timeMs: Long, maxSpeedKmh: Int, airTimeMs: Long, crashes: Int, score: Int) -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    BackHandler { onExit() }

    val downhillTrack = remember(track.id) { DownhillTrack(track) }
    val physics = remember(track.id) { DownhillPhysics(downhillTrack, loadout) }
    physics.loadout = loadout

    val audioEngine = remember { RaceAudioEngine() }
    var audioMuted by remember { mutableStateOf(false) }

    DisposableEffect(audioEngine) {
        audioEngine.start()
        onDispose { audioEngine.stop() }
    }

    LaunchedEffect(audioMuted) {
        audioEngine.muted = audioMuted
    }

    var rendererRef by remember { mutableStateOf<DownhillGLRenderer?>(null) }

    // Touch inputs
    var touchLeft by remember { mutableStateOf(false) }
    var touchRight by remember { mutableStateOf(false) }
    var sliderSteer by remember { mutableFloatStateOf(0f) }
    var tiltSteer by remember { mutableFloatStateOf(0f) }
    var rawTiltAxis by remember { mutableFloatStateOf(0f) }
    var tiltZeroOffset by remember { mutableFloatStateOf(0f) }
    var touchBrake by remember { mutableStateOf(false) }
    var touchAccel by remember { mutableStateOf(false) }
    var touchBoost by remember { mutableStateOf(false) }
    var touchJump by remember { mutableStateOf(false) }
    var touchTuck by remember { mutableStateOf(false) }
    var requestedLandscape by remember { mutableStateOf<Boolean?>(null) }

    // HUD snapshots updated at ~16Hz from GL thread
    var hudPhase by remember { mutableStateOf(RacePhase.COUNTDOWN) }
    var hudCountdown by remember { mutableFloatStateOf(2.6f) }
    var hudSpeedKmh by remember { mutableIntStateOf(0) }
    var hudYawRad by remember { mutableFloatStateOf(0f) }
    var hudElapsedMs by remember { mutableLongStateOf(0L) }
    var hudProgress by remember { mutableFloatStateOf(0f) }
    var hudBoost by remember { mutableFloatStateOf(1f) }
    var hudFork by remember { mutableFloatStateOf(0f) }
    var hudSurface by remember { mutableStateOf("Asfalto") }
    var hudAirborne by remember { mutableStateOf(false) }
    var hudEventText by remember { mutableStateOf("") }
    var hudFinishSettled by remember { mutableStateOf(false) }
    var hudShowCrashCard by remember { mutableStateOf(false) }
    var hudCrashSpeedKmh by remember { mutableIntStateOf(0) }
    var lastEventToken by remember { mutableIntStateOf(0) }
    var submittedRun by remember { mutableStateOf(false) }

    // Live camera + Replay Studio state
    var liveCameraMode by remember { mutableStateOf(ReplayCameraMode.CHASE) }
    var inReplay by remember { mutableStateOf(false) }
    var replayCamera by remember { mutableStateOf(ReplayCameraMode.CHASE) }
    var replaySpeed by remember { mutableFloatStateOf(0.5f) }
    var replayPaused by remember { mutableStateOf(false) }
    var replayCursor by remember { mutableFloatStateOf(0f) }

    val activity = remember(context) { context.findActivity() }
    LaunchedEffect(requestedLandscape) {
        activity?.requestedOrientation = when (requestedLandscape) {
            true -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            false -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            null -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    DisposableEffect(activity) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val vibrator = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun triggerHaptic(strength: Float) {
        try {
            val ms = (18L + strength * 42f).toLong()
            val amp = (60 + strength * 190f).toInt().coerceIn(1, 255)
            vibrator?.vibrate(VibrationEffect.createOneShot(ms, amp))
        } catch (_: Exception) {}
    }

    LaunchedEffect(hudPhase) {
        if (hudPhase == RacePhase.FINISHED && !submittedRun) {
            submittedRun = true
            onRunFinished(
                physics.elapsedMs,
                physics.maxSpeedKmh,
                physics.totalAirTimeMs,
                physics.crashes,
                physics.score,
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(AsphaltObsidian)) {
        val isLandscape = maxWidth > maxHeight
        val tiltSteeringActive = controlMode == ControlMode.TILT || isLandscape

        // Real gravity/accelerometer tilt control remapped exclusively via DisplayManager
        DisposableEffect(tiltSteeringActive, isLandscape) {
            if (!tiltSteeringActive) {
                tiltSteer = 0f
                return@DisposableEffect onDispose {}
            }
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val dm = context.getSystemService(DisplayManager::class.java)
            val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                ?: sm?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            var filtered = 0f
            var lastRotation = -1
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val rot = dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: AndroidSurface.ROTATION_0
                    val axis = when (rot) {
                        AndroidSurface.ROTATION_90 -> event.values[1]
                        AndroidSurface.ROTATION_270 -> -event.values[1]
                        AndroidSurface.ROTATION_180 -> event.values[0]
                        else -> -event.values[0]
                    }
                    if (rot != lastRotation) {
                        lastRotation = rot
                        filtered = axis
                        tiltZeroOffset = 0f
                    } else {
                        filtered += (axis - filtered) * 0.38f
                    }
                    rawTiltAxis = filtered
                    val centered = filtered - tiltZeroOffset
                    val normalized = (centered / 3.4f).coerceIn(-1f, 1f)
                    tiltSteer = if (abs(normalized) < 0.05f) 0f else normalized
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
            if (sm != null && sensor != null) {
                sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
            }
            onDispose { sm?.unregisterListener(listener) }
        }

        // FULL-BLEED 3D OPENGL ES WORLD
        RaceGLView(
            physics = physics,
            getControls = {
                val touchSteer = when {
                    isLandscape -> tiltSteer
                    controlMode == ControlMode.SLIDER -> sliderSteer
                    controlMode == ControlMode.TILT -> tiltSteer
                    else -> (if (touchRight) 1f else 0f) - (if (touchLeft) 1f else 0f)
                }
                val combinedSteer = if (abs(gamepadState.steerAxis) > abs(touchSteer)) gamepadState.steerAxis else touchSteer
                RiderControls(
                    steer = combinedSteer.coerceIn(-1f, 1f),
                    frontBrake = maxOf(if (touchBrake) 1f else 0f, gamepadState.frontBrake),
                    rearBrake = maxOf(if (touchBrake) 0.7f else 0f, gamepadState.rearBrake),
                    boostHeld = touchBoost || touchAccel || gamepadState.boostHeld,
                    jumpHeld = touchJump || gamepadState.jumpHeld,
                    tuckHeld = touchTuck || gamepadState.tuckHeld,
                    throttleHeld = touchAccel,
                )
            },
            getRivals = { emptyList() },
            getReplayState = { Triple(inReplay, replayCamera, replaySpeed) },
            getLiveCameraMode = { liveCameraMode },
            onFrameAdvanced = { _ ->
                if (!inReplay && physics.phase == RacePhase.RACING) {
                    audioEngine.updateTelemetry(
                        speedKmh = physics.speedKmh(),
                        nearCrowd = downhillTrack.crowdIntensityAt(physics.s),
                        isAirborne = physics.airborne,
                        isOnStairs = physics.currentSurface == SurfaceType.STAIRS,
                        driftAmount = physics.driftAmount,
                    )
                } else if (!inReplay && physics.phase == RacePhase.FINISHED) {
                    audioEngine.updateTelemetry(
                        speedKmh = physics.speedKmh(),
                        nearCrowd = 1.0f,
                        isAirborne = false,
                    )
                } else {
                    audioEngine.updateTelemetry(speedKmh = 0, nearCrowd = 0.25f, isAirborne = false)
                }
            },
            onHudTick = {
                hudPhase = if (inReplay) RacePhase.REPLAY else physics.phase
                hudCountdown = physics.countdownRemaining
                hudSpeedKmh = physics.speedKmh()
                hudYawRad = physics.yaw
                hudElapsedMs = physics.elapsedMs
                hudProgress = physics.progress()
                hudBoost = physics.boostEnergy
                hudFork = physics.forkCompression
                hudSurface = physics.currentSurface.labelEs
                hudAirborne = physics.airborne
                hudFinishSettled = physics.finishSettled
                hudShowCrashCard = physics.showCrashCard
                hudCrashSpeedKmh = physics.crashSpeedKmh
                if (inReplay && physics.replayFrames.isNotEmpty()) {
                    val maxIdx = physics.replayFrames.lastIndex.coerceAtLeast(1)
                    replayCursor = ((rendererRef?.replayFrameIndex ?: 0f) / maxIdx).coerceIn(0f, 1f)
                }
                if (physics.feedback.eventToken != lastEventToken) {
                    lastEventToken = physics.feedback.eventToken
                    hudEventText = physics.feedback.eventText
                    triggerHaptic(physics.feedback.hapticBumpStrength)
                }
            },
            onRendererReady = { rendererRef = it },
            modifier = Modifier.fillMaxSize(),
        )

        // Raw GoPro high-speed road-surface motion streaks + vignette (peaks around 82+ km/h!)
        if (hudSpeedKmh > 55 && !inReplay) {
            val intensity = ((hudSpeedKmh - 55) / 45f).coerceIn(0f, 1f)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.44f
                val maxR = size.maxDimension * 0.65f
                val rayCount = 22
                for (i in 0 until rayCount) {
                    val angle = (i / rayCount.toFloat()) * (2f * PI.toFloat()) + (hudElapsedMs * 0.0004f)
                    val inner = maxR * (0.48f + (i % 3) * 0.09f)
                    val outer = maxR * (0.92f + (i % 2) * 0.14f)
                    val isWarm = i % 3 == 0 && track.palette.isDusk
                    drawLine(
                        color = if (isWarm) {
                            Color(0xFFFFC15A).copy(alpha = intensity * 0.24f)
                        } else {
                            Color.White.copy(alpha = intensity * 0.16f)
                        },
                        start = Offset(cx + cos(angle) * inner, cy + sin(angle) * inner),
                        end = Offset(cx + cos(angle) * outer, cy + sin(angle) * outer),
                        strokeWidth = if (isWarm) 2.2.dp.toPx() else 1.4.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            0.55f to Color.Transparent,
                            1.0f to Color(0xFF0A1222).copy(alpha = intensity * 0.34f),
                        )
                    )
            )
        }

        // HUD Overlay with Safe Area Insets
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            // TOP BAR: Timer + Progress Track + Audio Mute + Exit
            Column(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = AsphaltObsidian.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.border(1.dp, AsphaltStroke, RoundedCornerShape(12.dp)),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(track.name.uppercase(), style = MaterialTheme.typography.labelSmall, color = RaceAmber)
                            Text(GameCatalog.formatTimeMs(hudElapsedMs), style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (gamepadState.connected) {
                            Surface(color = TurfGreen.copy(alpha = 0.2f), shape = RoundedCornerShape(8.dp)) {
                                Icon(Icons.Rounded.SportsEsports, contentDescription = "Mando BT", tint = TurfGreen, modifier = Modifier.padding(6.dp).size(18.dp))
                            }
                        }
                        if (!inReplay) {
                            IconButton(
                                onClick = {
                                    val modes = ReplayCameraMode.entries
                                    liveCameraMode = modes[(modes.indexOf(liveCameraMode) + 1) % modes.size]
                                },
                                modifier = Modifier
                                    .background(AsphaltObsidian.copy(alpha = 0.72f), CircleShape)
                                    .border(1.dp, RaceAmber.copy(alpha = 0.65f), CircleShape)
                                    .testTag("race_camera_toggle"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Videocam,
                                    contentDescription = "Cambiar cámara: ${liveCameraMode.labelEs}",
                                    tint = RaceAmber,
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                requestedLandscape = !isLandscape
                                tiltZeroOffset = 0f
                            },
                            modifier = Modifier
                                .background(AsphaltObsidian.copy(alpha = 0.72f), CircleShape)
                                .border(1.dp, if (isLandscape) TurfGreen.copy(alpha = 0.8f) else AsphaltStroke, CircleShape)
                                .testTag("race_orientation_toggle"),
                        ) {
                            Icon(
                                imageVector = if (isLandscape) Icons.Rounded.StayCurrentPortrait else Icons.Rounded.StayCurrentLandscape,
                                contentDescription = if (isLandscape) "Cambiar a vertical" else "Jugar en horizontal",
                                tint = if (isLandscape) TurfGreen else TextPrimary,
                            )
                        }
                        IconButton(
                            onClick = { audioMuted = !audioMuted },
                            modifier = Modifier
                                .background(AsphaltObsidian.copy(alpha = 0.72f), CircleShape)
                                .border(1.dp, AsphaltStroke, CircleShape)
                                .testTag("race_audio_toggle"),
                        ) {
                            Icon(
                                imageVector = if (audioMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = if (audioMuted) "Activar sonido" else "Silenciar",
                                tint = if (audioMuted) TextSecondary else ArgentinaSky,
                            )
                        }
                        IconButton(
                            onClick = onExit,
                            modifier = Modifier
                                .background(AsphaltObsidian.copy(alpha = 0.72f), CircleShape)
                                .border(1.dp, AsphaltStroke, CircleShape)
                                .testTag("race_exit_button"),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Salir", tint = TextPrimary)
                        }
                    }
                }

                // Course progress bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(AsphaltObsidian.copy(alpha = 0.65f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(hudProgress.coerceIn(0.02f, 1f))
                            .height(6.dp)
                            .background(ArgentinaSky, RoundedCornerShape(999.dp)),
                    )
                }

                // ACTION-CAM CIRCULAR BLUE/WHITE COMPASS & SPEEDOMETER DIAL (matches reference photo!)
                if (!inReplay && (hudPhase == RacePhase.COUNTDOWN || hudPhase == RacePhase.RACING)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        ActionCamCompassDial(
                            speedKmh = hudSpeedKmh,
                            headingRad = hudYawRad,
                            surfaceLabel = if (hudAirborne) "AIRE" else hudSurface.uppercase(),
                            isAirborne = hudAirborne,
                            modifier = Modifier.padding(top = if (isLandscape) 2.dp else 6.dp),
                        )
                        if (isLandscape) {
                            TiltBalanceIndicator(
                                steer = tiltSteer,
                                onCalibrate = {
                                    tiltZeroOffset = rawTiltAxis
                                    triggerHaptic(0.25f)
                                },
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
            }

            // CENTER COUNTDOWN OR EVENT POPUP
            if (hudPhase == RacePhase.COUNTDOWN) {
                val countNum = (hudCountdown.toInt() + 1).coerceIn(1, 3)
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (hudCountdown > 0.2f) "$countNum" else "¡YA!",
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 96.sp),
                        color = RaceAmber,
                    )
                    Text(track.location.uppercase(), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                }
            } else if (hudPhase == RacePhase.RACING && hudEventText.isNotEmpty()) {
                AnimatedVisibility(
                    visible = hudEventText.isNotEmpty(),
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 86.dp),
                ) {
                    Surface(
                        color = AsphaltObsidian.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.border(1.dp, RaceAmber, RoundedCornerShape(999.dp)),
                    ) {
                        Text(
                            text = hudEventText,
                            style = MaterialTheme.typography.labelLarge,
                            color = RaceAmber,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // RACING CONTROLS: Metallic Brake/Gas Pedals in Landscape, Classic Deck in Portrait
            if (hudPhase == RacePhase.COUNTDOWN || hudPhase == RacePhase.RACING) {
                if (isLandscape) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        // LEFT: Metallic hanging brake pedal (matches reference vector!)
                        BrakePedalControl(
                            pressed = touchBrake,
                            onPressChange = { pressed ->
                                touchBrake = pressed
                                if (pressed) triggerHaptic(0.22f)
                            },
                        )

                        // RIGHT: Compact Jump + Turbo mini-bar + Metallic hanging accelerator pedal
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    color = AsphaltObsidian.copy(alpha = 0.72f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.border(1.dp, AsphaltStroke, RoundedCornerShape(10.dp)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("TURBO", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        Box(modifier = Modifier.width(52.dp).height(6.dp).clip(RoundedCornerShape(4.dp)).background(AsphaltSlate)) {
                                            Box(modifier = Modifier.fillMaxWidth(hudBoost).height(6.dp).background(RaceAmber))
                                        }
                                    }
                                }
                                HoldActionPill("SALTO", touchJump, ArgentinaSky, { touchJump = it }, "jump_button", compact = true)
                            }
                            AcceleratorPedalControl(
                                pressed = touchAccel,
                                boostActive = hudBoost > 0.08f,
                                onPressChange = { pressed ->
                                    touchAccel = pressed
                                    if (pressed) triggerHaptic(0.18f)
                                },
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Minimal telemetry bar right above buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Surface(
                                color = AsphaltObsidian.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.border(1.dp, AsphaltStroke, RoundedCornerShape(10.dp)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("TURBO", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Box(modifier = Modifier.width(58.dp).height(6.dp).clip(RoundedCornerShape(4.dp)).background(AsphaltSlate)) {
                                        Box(modifier = Modifier.fillMaxWidth(hudBoost).height(6.dp).background(RaceAmber))
                                    }
                                    Text("SUSP", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Box(modifier = Modifier.width(34.dp).height(6.dp).clip(RoundedCornerShape(4.dp)).background(AsphaltSlate)) {
                                        Box(modifier = Modifier.fillMaxWidth(hudFork.coerceIn(0f, 1f)).height(6.dp).background(ArgentinaSky))
                                    }
                                }
                            }
                        }

                        // Ergonomic Touch Control Deck
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            // Left: Steering Controls
                            when (controlMode) {
                                ControlMode.SLIDER -> {
                                    Box(
                                        modifier = Modifier
                                            .width(156.dp)
                                            .height(68.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(AsphaltObsidian.copy(alpha = 0.65f))
                                            .border(1.5.dp, RaceAmber.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                                            .pointerInput(Unit) {
                                                detectHorizontalDragGestures(
                                                    onDragEnd = { sliderSteer = 0f },
                                                    onDragCancel = { sliderSteer = 0f },
                                                ) { change, _ ->
                                                    val norm = (change.position.x / size.width) * 2f - 1f
                                                    sliderSteer = norm.coerceIn(-1f, 1f)
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("← MANUBRIO →", style = MaterialTheme.typography.labelLarge, color = RaceAmber)
                                    }
                                }
                                ControlMode.TILT -> {
                                    TiltBalanceIndicator(
                                        steer = tiltSteer,
                                        onCalibrate = {
                                            tiltZeroOffset = rawTiltAxis
                                            triggerHaptic(0.25f)
                                        },
                                    )
                                }
                                ControlMode.BUTTONS -> {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        HoldControlPad(
                                            label = "IZQ",
                                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                            active = touchLeft,
                                            accent = RaceAmber,
                                            onPressChange = { touchLeft = it },
                                            tag = "steer_left_button",
                                        )
                                        HoldControlPad(
                                            label = "DER",
                                            icon = Icons.AutoMirrored.Rounded.ArrowForward,
                                            active = touchRight,
                                            accent = RaceAmber,
                                            onPressChange = { touchRight = it },
                                            tag = "steer_right_button",
                                        )
                                    }
                                }
                            }

                            // Right: Brake / Jump / Turbo / Tuck
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                                HoldActionPill("FRENO", touchBrake, RaceCrimson, { touchBrake = it }, "brake_button")
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    HoldActionPill("SALTO", touchJump, ArgentinaSky, { touchJump = it }, "jump_button", compact = true)
                                    HoldActionPill("AERO", touchTuck, TurfGreen, { touchTuck = it }, "tuck_button", compact = true)
                                }
                                HoldControlPad(
                                    label = "TURBO",
                                    icon = Icons.Rounded.FlashOn,
                                    active = touchBoost,
                                    accent = RaceAmber,
                                    onPressChange = { touchBoost = it },
                                    tag = "boost_button",
                                )
                            }
                        }
                    }
                }
            }

            // AUTO-BRAKING RUNOFF BANNER (while rolling into the 500-person finish plaza ring!)
            if (hudPhase == RacePhase.FINISHED && !hudFinishSettled && !inReplay) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = AsphaltObsidian.copy(alpha = 0.84f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 26.dp)
                        .border(1.5.dp, TurfGreen, RoundedCornerShape(999.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("¡META! FRENANDO EN LA PLAZA", style = MaterialTheme.typography.labelLarge, color = TurfGreen)
                        Text("$hudSpeedKmh km/h", style = MaterialTheme.typography.titleMedium, color = RaceAmber)
                    }
                }
            }

            // HIGH-SPEED CRASH OVERLAY ("Perdiste, inténtalo de nuevo")
            if (hudPhase == RacePhase.CRASHED && hudShowCrashCard && !inReplay) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = AsphaltNight.copy(alpha = 0.90f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .border(2.dp, RaceCrimson, RoundedCornerShape(24.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            color = RaceCrimson.copy(alpha = 0.18f),
                            shape = CircleShape,
                            modifier = Modifier.size(58.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = "Choque fuerte",
                                    tint = RaceCrimson,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }
                        Text(
                            text = "Perdiste",
                            style = MaterialTheme.typography.displaySmall,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Inténtalo de nuevo",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextSecondary,
                        )
                        if (hudCrashSpeedKmh > 0) {
                            Surface(
                                color = RaceCrimson.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = "Choque a $hudCrashSpeedKmh km/h",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = RaceCrimson,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Button(
                            onClick = {
                                inReplay = false
                                submittedRun = false
                                hudShowCrashCard = false
                                physics.reset()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RaceCrimson,
                                contentColor = TextPrimary,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("retry_crash_button"),
                        ) {
                            Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("INTENTAR DE NUEVO", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = onExit,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("exit_crash_button"),
                        ) {
                            Text("VOLVER A PISTAS", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                        }
                    }
                }
            }

            // FINISH SUMMARY OVERLAY (appears once bike stops inside the 500 jumping fans!)
            if (hudPhase == RacePhase.FINISHED && hudFinishSettled && !inReplay) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = AsphaltNight.copy(alpha = 0.86f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .border(2.dp, RaceAmber, RoundedCornerShape(24.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("¡META ALCANZADA!", style = MaterialTheme.typography.displaySmall, color = RaceAmber)
                        Text(GameCatalog.formatTimeMs(physics.elapsedMs), style = MaterialTheme.typography.displayLarge, color = TextPrimary)
                        if (lastRunSummary?.first == true) {
                            Surface(color = TurfGreen.copy(alpha = 0.22f), shape = RoundedCornerShape(999.dp)) {
                                Text("NUEVO RÉCORD PERSONAL", style = MaterialTheme.typography.labelLarge, color = TurfGreen, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SummaryStat("VEL. MÁX", "${physics.maxSpeedKmh} km/h", Modifier.weight(1f))
                            SummaryStat("AIRE", "%.1fs".format(physics.totalAirTimeMs / 1000f), Modifier.weight(1f))
                            SummaryStat("CAÍDAS", "${physics.crashes}", Modifier.weight(1f))
                        }
                        if (lastRunSummary != null) {
                            Text("+${lastRunSummary.second} CR · ${physics.score} PTS", style = MaterialTheme.typography.labelLarge, color = RaceAmber)
                        }

                        Button(
                            onClick = {
                                inReplay = true
                                replayPaused = false
                                replaySpeed = 0.5f
                                replayCamera = ReplayCameraMode.CHASE
                                rendererRef?.replayFrameIndex = 0f
                                rendererRef?.replayPaused = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ArgentinaSky, contentColor = AsphaltObsidian),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("open_replay_button"),
                        ) {
                            Icon(Icons.Rounded.SlowMotionVideo, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("REPETICIÓN CÁMARA LENTA", style = MaterialTheme.typography.labelLarge)
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    inReplay = false
                                    submittedRun = false
                                    physics.reset()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RaceAmber, contentColor = AsphaltObsidian),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("retry_race_button"),
                            ) {
                                Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("REINTENTAR", style = MaterialTheme.typography.labelLarge)
                            }
                            OutlinedButton(
                                onClick = onExit,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Text("PISTAS", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                            }
                        }
                    }
                }
            }

            // INTERACTIVE SLOW-MOTION REPLAY STUDIO
            if (inReplay) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = AsphaltNight.copy(alpha = 0.90f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .border(1.dp, ArgentinaSky.copy(alpha = 0.6f), RoundedCornerShape(20.dp)),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.SlowMotionVideo, contentDescription = null, tint = ArgentinaSky)
                                Text("ESTUDIO REPLAY · ${(replaySpeed * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = ArgentinaSky)
                            }
                            TextButtonSmall("CERRAR") {
                                inReplay = false
                                hudPhase = RacePhase.FINISHED
                            }
                        }

                        Slider(
                            value = replayCursor,
                            onValueChange = { v ->
                                replayCursor = v
                                val maxIdx = physics.replayFrames.lastIndex.coerceAtLeast(1)
                                rendererRef?.replayFrameIndex = v * maxIdx
                            },
                            colors = SliderDefaults.colors(thumbColor = ArgentinaSky, activeTrackColor = ArgentinaSky),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    replayPaused = !replayPaused
                                    rendererRef?.replayPaused = replayPaused
                                },
                                modifier = Modifier.background(ArgentinaSky, CircleShape).testTag("replay_play_pause_button"),
                            ) {
                                Icon(
                                    if (replayPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = if (replayPaused) "Reproducir" else "Pausar",
                                    tint = AsphaltObsidian,
                                )
                            }
                            listOf(0.25f to "0.25×", 0.5f to "0.5×", 1.0f to "1×").forEach { (spd, lbl) ->
                                val active = replaySpeed == spd
                                Surface(
                                    color = if (active) RaceAmber else AsphaltSlate,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { replaySpeed = spd }
                                        .testTag("replay_speed_${lbl}"),
                                ) {
                                    Text(lbl, style = MaterialTheme.typography.labelMedium, color = if (active) AsphaltObsidian else TextPrimary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp))
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            Surface(
                                color = AsphaltSlate,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val entries = ReplayCameraMode.entries
                                        replayCamera = entries[(entries.indexOf(replayCamera) + 1) % entries.size]
                                    }
                                    .testTag("replay_camera_button"),
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.Videocam, contentDescription = null, tint = RaceAmber, modifier = Modifier.size(16.dp))
                                    Text(replayCamera.labelEs.take(6).uppercase(), style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Circular blue-and-white Action-Cam compass & speedometer overlay inspired by downhill GoPro telemetry.
 */
@Composable
private fun ActionCamCompassDial(
    speedKmh: Int,
    headingRad: Float,
    surfaceLabel: String,
    isAirborne: Boolean,
    modifier: Modifier = Modifier,
) {
    val speedFraction = (speedKmh / 105f).coerceIn(0.02f, 1f)
    val arrowDegrees = (headingRad * (180f / PI.toFloat()))
    val dialBlue = Color(0xFF1FA8F5)
    val dialRed = Color(0xFFE53935)

    Box(
        modifier = modifier.size(134.dp),
    ) {
        Canvas(modifier = Modifier.size(106.dp).align(Alignment.TopStart)) {
            val radius = size.minDimension * 0.44f
            val center = Offset(size.width / 2f, size.height / 2f)

            // Subtle translucent backing disc
            drawCircle(
                color = Color(0x5209111B),
                radius = radius + 6f,
                center = center,
            )

            // Background faint ring
            drawArc(
                color = Color.White.copy(alpha = 0.25f),
                startAngle = 120f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Butt),
            )

            // Active blue speedometer arc
            drawArc(
                color = dialBlue,
                startAngle = 90f,
                sweepAngle = (speedFraction * 270f),
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round),
            )

            // Crisp white radial degree ticks around the circle
            val tickCount = 12
            for (i in 0 until tickCount) {
                val angleDeg = i * (360f / tickCount) - 90f
                val rad = angleDeg * (PI.toFloat() / 180f)
                val inner = if (i % 3 == 0) radius - 5.dp.toPx() else radius - 2.dp.toPx()
                val outer = radius + 6.dp.toPx()
                drawLine(
                    color = Color.White.copy(alpha = if (i % 3 == 0) 0.95f else 0.72f),
                    start = Offset(center.x + cos(rad) * inner, center.y + sin(rad) * inner),
                    end = Offset(center.x + cos(rad) * outer, center.y + sin(rad) * outer),
                    strokeWidth = if (i % 3 == 0) 2.5.dp.toPx() else 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Rotating red compass arrow in center
            rotate(degrees = arrowDegrees, pivot = center) {
                val arrowPath = Path().apply {
                    moveTo(center.x, center.y - 12.dp.toPx())
                    lineTo(center.x + 9.dp.toPx(), center.y + 8.dp.toPx())
                    lineTo(center.x, center.y + 3.dp.toPx())
                    lineTo(center.x - 9.dp.toPx(), center.y + 8.dp.toPx())
                    close()
                }
                drawPath(path = arrowPath, color = dialRed)
            }
        }

        // Bold white "N" cardinal label near top of ring
        Text(
            text = "N",
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.Black),
            color = Color.White,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 47.dp, top = 16.dp),
        )

        // Speed readout nestled at bottom-right just like the GoPro HUD
        Column(
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "$speedKmh",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 30.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Black,
                ),
                color = if (speedKmh > 80) RaceAmber else Color.White,
            )
            Text(
                text = "km/h",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White.copy(alpha = 0.92f),
            )
            Text(
                text = surfaceLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp),
                color = if (isAirborne) dialBlue else Color.White.copy(alpha = 0.72f),
            )
        }
    }
}

@Composable
private fun HoldControlPad(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    accent: Color,
    onPressChange: (Boolean) -> Unit,
    tag: String,
) {
    Box(
        modifier = Modifier
            .size(68.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (active) accent.copy(alpha = 0.85f) else AsphaltObsidian.copy(alpha = 0.65f))
            .border(1.5.dp, if (active) accent else accent.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onPressChange(true)
                        tryAwaitRelease()
                        onPressChange(false)
                    }
                )
            }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = label, tint = if (active) AsphaltObsidian else accent, modifier = Modifier.size(26.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = if (active) AsphaltObsidian else TextPrimary, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun HoldActionPill(
    label: String,
    active: Boolean,
    accent: Color,
    onPressChange: (Boolean) -> Unit,
    tag: String,
    compact: Boolean = false,
) {
    Box(
        modifier = Modifier
            .width(if (compact) 74.dp else 66.dp)
            .height(if (compact) 48.dp else 68.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) accent.copy(alpha = 0.88f) else AsphaltObsidian.copy(alpha = 0.68f))
            .border(1.5.dp, accent.copy(alpha = if (active) 1f else 0.55f), RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onPressChange(true)
                        tryAwaitRelease()
                        onPressChange(false)
                    }
                )
            }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (active) AsphaltObsidian else accent)
    }
}

@Composable
private fun SummaryStat(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, color = AsphaltSlate, shape = RoundedCornerShape(12.dp)) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(value, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
    }
}

@Composable
private fun TextButtonSmall(label: String, onClick: () -> Unit) {
    Surface(
        color = AsphaltSlate,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextPrimary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

/**
 * Compact live tilt-steering balance gauge. Tap to re-center (calibrate) the phone's neutral angle.
 */
@Composable
private fun TiltBalanceIndicator(
    steer: Float,
    onCalibrate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = AsphaltObsidian.copy(alpha = 0.72f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .border(1.dp, ArgentinaSky.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onCalibrate)
            .testTag("tilt_calibrate_pill"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = "GIRO · CALIBRAR",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                ),
                color = ArgentinaSky,
            )
            Canvas(modifier = Modifier.width(86.dp).height(10.dp)) {
                val trackY = size.height * 0.5f
                val midX = size.width * 0.5f
                // Track bar
                drawLine(
                    color = Color.White.copy(alpha = 0.28f),
                    start = Offset(4.dp.toPx(), trackY),
                    end = Offset(size.width - 4.dp.toPx(), trackY),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                // Center tick
                drawLine(
                    color = Color.White.copy(alpha = 0.65f),
                    start = Offset(midX, 0f),
                    end = Offset(midX, size.height),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                // Active fill segment from center
                val clamped = steer.coerceIn(-1f, 1f)
                val dotX = midX + clamped * (size.width * 0.5f - 5.dp.toPx())
                if (abs(clamped) > 0.03f) {
                    drawLine(
                        color = RaceAmber,
                        start = Offset(midX, trackY),
                        end = Offset(dotX, trackY),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                // Live indicator dot
                drawCircle(
                    color = if (abs(clamped) > 0.05f) RaceAmber else ArgentinaSky,
                    radius = 4.5.dp.toPx(),
                    center = Offset(dotX, trackY),
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

