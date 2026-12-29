package com.example.game

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.RacerState

class DownhillGLSurfaceView(
    context: Context,
    val renderer: DownhillGLRenderer,
) : GLSurfaceView(context) {
    init {
        setEGLContextClientVersion(2)
        runCatching { setEGLConfigChooser(8, 8, 8, 8, 24, 0) }
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        preserveEGLContextOnPause = true
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean = false
}

@Composable
fun RaceGLView(
    physics: DownhillPhysics,
    getControls: () -> RiderControls,
    getRivals: () -> List<RacerState>,
    getReplayState: () -> Triple<Boolean, ReplayCameraMode, Float>,
    getLiveCameraMode: () -> ReplayCameraMode = { ReplayCameraMode.CHASE },
    onHudTick: () -> Unit,
    onFrameAdvanced: (Float) -> Unit,
    onRendererReady: (DownhillGLRenderer) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentGetControls by rememberUpdatedState(getControls)
    val currentGetRivals by rememberUpdatedState(getRivals)
    val currentGetReplayState by rememberUpdatedState(getReplayState)
    val currentGetLiveCameraMode by rememberUpdatedState(getLiveCameraMode)
    val currentOnHudTick by rememberUpdatedState(onHudTick)
    val currentOnFrameAdvanced by rememberUpdatedState(onFrameAdvanced)

    val renderer = remember(physics.track.definition.id) {
        DownhillGLRenderer(
            physics = physics,
            getControls = { currentGetControls() },
            getRivals = { currentGetRivals() },
            getReplayState = { currentGetReplayState() },
            getLiveCameraMode = { currentGetLiveCameraMode() },
            onHudTick = { currentOnHudTick() },
            onFrameAdvanced = { currentOnFrameAdvanced(it) },
        ).also(onRendererReady)
    }

    val glViewHolder = remember(renderer) { arrayOfNulls<DownhillGLSurfaceView>(1) }

    DisposableEffect(renderer) {
        onDispose {
            glViewHolder[0]?.onPause()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            DownhillGLSurfaceView(ctx, renderer).also { glViewHolder[0] = it }
        },
        update = { view ->
            glViewHolder[0] = view
        },
    )
}
