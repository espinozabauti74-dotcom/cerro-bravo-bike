package com.example

import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.GameCatalog
import com.example.data.LocalProgressStore
import com.example.data.TrackDefinition
import com.example.input.GamepadController
import com.example.input.GamepadInputState
import com.example.ui.ControlsSettingsScreen
import com.example.ui.GarageScreen
import com.example.ui.HomeTracksScreen
import com.example.ui.LeaderboardScreen
import com.example.ui.MainViewModel
import com.example.ui.RaceScreen
import com.example.ui.theme.AsphaltNight
import com.example.ui.theme.AsphaltObsidian
import com.example.ui.theme.CerroBravoTheme
import com.example.ui.theme.RaceAmber
import com.example.ui.theme.TextSecondary

private enum class AppTab(val label: String, val icon: ImageVector, val tag: String) {
    TRACKS("Pistas", Icons.Rounded.Terrain, "nav_tracks"),
    GARAGE("Garaje", Icons.Rounded.Build, "nav_garage"),
    RECORDS("Récords", Icons.Rounded.EmojiEvents, "nav_records"),
    CONTROLS("Mandos", Icons.Rounded.SportsEsports, "nav_controls"),
}

class MainActivity : ComponentActivity() {
    private lateinit var gamepadController: GamepadController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        gamepadController = GamepadController(applicationContext)
        gamepadController.register()

        setContent {
            CerroBravoTheme {
                val gamepadState by gamepadController.state.collectAsStateWithLifecycle()
                CerroBravoApp(
                    gamepadState = gamepadState,
                    onRefreshGamepad = { gamepadController.refreshConnectedDevice() },
                )
            }
        }
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (::gamepadController.isInitialized && gamepadController.handleMotionEvent(ev)) {
            return true
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (::gamepadController.isInitialized && gamepadController.handleKeyEvent(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::gamepadController.isInitialized) gamepadController.unregister()
    }
}

@Composable
private fun CerroBravoApp(
    gamepadState: GamepadInputState,
    onRefreshGamepad: () -> Unit,
) {
    val viewModel: MainViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) { "APPLICATION_KEY missing" }
                MainViewModel(progressStore = LocalProgressStore(app.applicationContext))
            }
        }
    )

    val profile by viewModel.profileState.collectAsStateWithLifecycle()
    val records by viewModel.recordsState.collectAsStateWithLifecycle()
    val selectedTrackId by viewModel.selectedTrackId.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val lastRunSummary by viewModel.lastRunSummary.collectAsStateWithLifecycle()

    val loadout = GameCatalog.resolveLoadout(profile)

    var activeTab by remember { mutableStateOf(AppTab.TRACKS) }
    var racingTrack by remember { mutableStateOf<TrackDefinition?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearBanner()
    }

    val currentRacingTrack = racingTrack
    if (currentRacingTrack != null) {
        RaceScreen(
            track = currentRacingTrack,
            loadout = loadout,
            controlMode = profile.safeControlMode(),
            gamepadState = gamepadState,
            lastRunSummary = lastRunSummary,
            onRunFinished = { timeMs, maxSpeed, airMs, crashes, score ->
                viewModel.submitRunResult(currentRacingTrack.id, timeMs, maxSpeed, airMs, crashes, score)
            },
            onExit = {
                viewModel.clearRunSummary()
                racingTrack = null
            },
        )
        return
    }

    Scaffold(
        containerColor = AsphaltObsidian,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = AsphaltNight,
                contentColor = RaceAmber,
            ) {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        modifier = Modifier.testTag(tab.tag),
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = AsphaltObsidian,
                            selectedTextColor = RaceAmber,
                            indicatorColor = RaceAmber,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (activeTab) {
                AppTab.TRACKS -> HomeTracksScreen(
                    profile = profile,
                    selectedTrackId = selectedTrackId,
                    gamepadState = gamepadState,
                    onSelectTrack = viewModel::selectTrack,
                    onStartRace = { track ->
                        viewModel.clearRunSummary()
                        racingTrack = track
                    },
                    onOpenGarage = { activeTab = AppTab.GARAGE },
                    onOpenRecords = { activeTab = AppTab.RECORDS },
                )
                AppTab.GARAGE -> GarageScreen(
                    profile = profile,
                    onEquipPart = viewModel::equipPart,
                )
                AppTab.RECORDS -> LeaderboardScreen(
                    selectedTrackId = selectedTrackId,
                    records = records,
                    totalRuns = profile.totalRuns,
                    onSelectTrack = viewModel::selectTrack,
                )
                AppTab.CONTROLS -> ControlsSettingsScreen(
                    profile = profile,
                    gamepadState = gamepadState,
                    onSaveSettings = viewModel::saveRiderSettings,
                    onRefreshGamepad = onRefreshGamepad,
                )
            }
        }
    }
}
