package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ControlMode
import com.example.data.RiderProfile
import com.example.input.GamepadInputState
import com.example.ui.theme.ArgentinaSky
import com.example.ui.theme.AsphaltNight
import com.example.ui.theme.AsphaltObsidian
import com.example.ui.theme.AsphaltRaised
import com.example.ui.theme.AsphaltSlate
import com.example.ui.theme.AsphaltStroke
import com.example.ui.theme.RaceAmber
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TurfGreen

@Composable
fun ControlsSettingsScreen(
    profile: RiderProfile?,
    gamepadState: GamepadInputState,
    onSaveSettings: (String, ControlMode) -> Unit,
    onRefreshGamepad: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var nameInput by remember { mutableStateOf(profile?.displayName ?: "") }
    var selectedMode by remember { mutableStateOf(profile?.safeControlMode() ?: ControlMode.BUTTONS) }

    LaunchedEffect(profile?.displayName, profile?.controlMode) {
        if (profile != null) {
            if (nameInput.isBlank()) nameInput = profile.displayName
            selectedMode = profile.safeControlMode()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text("MANDOS & PILOTO", style = MaterialTheme.typography.headlineMedium, color = RaceAmber)
                Text("Controles táctiles de precisión y mandos Bluetooth", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
        }

        // Live Bluetooth Gamepad Diagnostics
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = AsphaltSlate,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, if (gamepadState.connected) TurfGreen else AsphaltStroke, RoundedCornerShape(18.dp)),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(
                            Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            tint = if (gamepadState.connected) TurfGreen else ArgentinaSky,
                            modifier = Modifier.size(28.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (gamepadState.connected) stringResource(R.string.gamepad_connected) else "Mando Bluetooth",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (gamepadState.connected) TurfGreen else TextPrimary,
                            )
                            Text(
                                text = if (gamepadState.connected) gamepadState.deviceName else stringResource(R.string.gamepad_waiting),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }

                    // Live axis meters
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DiagPill("GIRO", "%.2f".format(gamepadState.steerAxis), Modifier.weight(1f))
                        DiagPill("FRENO L2", "${(gamepadState.frontBrake * 100).toInt()}%", Modifier.weight(1f))
                        DiagPill("TECLA", gamepadState.lastButtonLabel.ifBlank { "—" }, Modifier.weight(1f))
                    }

                    Text(
                        text = "Stick / D-Pad: Dirección · L2/B: Freno · R2/X: Turbo · A/✕: Salto · Y/↓: Aero",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                    OutlinedButton(
                        onClick = onRefreshGamepad,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("refresh_gamepad_button"),
                    ) {
                        Text("ACTUALIZAR MANDOS", style = MaterialTheme.typography.labelLarge, color = ArgentinaSky)
                    }
                }
            }
        }

        // Touch Control Mode Selector
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("MODO TÁCTIL", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                ControlMode.entries.forEach { mode ->
                    val selected = mode == selectedMode
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) AsphaltRaised else AsphaltNight,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .border(if (selected) 2.dp else 1.dp, if (selected) RaceAmber else AsphaltStroke, RoundedCornerShape(14.dp))
                            .clickable { selectedMode = mode }
                            .testTag("control_mode_${mode.name}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Rounded.TouchApp, contentDescription = null, tint = if (selected) RaceAmber else TextSecondary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.labelEs, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(mode.subtitleEs, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                            if (selected) Icon(Icons.Rounded.CheckCircle, contentDescription = "Activo", tint = RaceAmber)
                        }
                    }
                }
            }
        }

        // Rider nickname editor
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = AsphaltSlate,
                modifier = Modifier.fillMaxWidth().border(1.dp, AsphaltStroke, RoundedCornerShape(18.dp)),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("NOMBRE DE PILOTO", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { if (it.length <= 24) nameInput = it },
                        singleLine = true,
                        label = { Text("Apodo en tus récords") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RaceAmber,
                            unfocusedBorderColor = AsphaltStroke,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("rider_name_input"),
                    )
                    Button(
                        onClick = { onSaveSettings(nameInput, selectedMode) },
                        colors = ButtonDefaults.buttonColors(containerColor = RaceAmber, contentColor = AsphaltObsidian),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_settings_button"),
                    ) {
                        Text("GUARDAR PREFERENCIAS", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.border(1.dp, AsphaltStroke, RoundedCornerShape(10.dp)),
        shape = RoundedCornerShape(10.dp),
        color = AsphaltObsidian,
    ) {
        Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(value, style = MaterialTheme.typography.labelMedium, color = RaceAmber, maxLines = 1)
        }
    }
}
