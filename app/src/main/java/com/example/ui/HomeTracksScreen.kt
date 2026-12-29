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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stairs
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.GameCatalog
import com.example.data.RiderProfile
import com.example.data.TrackDefinition
import com.example.input.GamepadInputState
import com.example.ui.theme.ArgentinaSky
import com.example.ui.theme.AsphaltNight
import com.example.ui.theme.AsphaltObsidian
import com.example.ui.theme.AsphaltRaised
import com.example.ui.theme.AsphaltSlate
import com.example.ui.theme.AsphaltStroke
import com.example.ui.theme.RaceAmber
import com.example.ui.theme.RaceCrimson
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TurfGreen

@Composable
fun HomeTracksScreen(
    profile: RiderProfile?,
    selectedTrackId: String,
    gamepadState: GamepadInputState,
    onSelectTrack: (String) -> Unit,
    onStartRace: (TrackDefinition) -> Unit,
    onOpenGarage: () -> Unit,
    onOpenRecords: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeTrack = GameCatalog.trackById(selectedTrackId)
    val loadout = profile?.let { GameCatalog.resolveLoadout(it) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Rider header bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "CERRO BRAVO",
                        style = MaterialTheme.typography.headlineMedium,
                        color = RaceAmber,
                    )
                    Text(
                        text = profile?.displayName ?: "Cargando piloto...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (gamepadState.connected) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = TurfGreen.copy(alpha = 0.16f),
                            modifier = Modifier.border(1.dp, TurfGreen.copy(alpha = 0.5f), RoundedCornerShape(999.dp)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.SportsEsports, contentDescription = "Mando Bluetooth", tint = TurfGreen, modifier = Modifier.size(14.dp))
                                Text("BT", style = MaterialTheme.typography.labelMedium, color = TurfGreen)
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = AsphaltSlate,
                        modifier = Modifier.border(1.dp, RaceAmber.copy(alpha = 0.45f), RoundedCornerShape(999.dp)),
                    ) {
                        Text(
                            text = "${profile?.coins ?: 1500} CR",
                            style = MaterialTheme.typography.labelMedium,
                            color = RaceAmber,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        // Featured active Argentine track hero card
        item {
            TrackHeroCard(
                track = activeTrack,
                onRaceClick = { onStartRace(activeTrack) },
            )
        }

        // Track selector carousel
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "CIRCUITOS EN ARGENTINA",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary,
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(GameCatalog.tracks, key = { it.id }) { track ->
                        TrackMiniCard(
                            track = track,
                            selected = track.id == activeTrack.id,
                            onClick = { onSelectTrack(track.id) },
                        )
                    }
                }
            }
        }

        // Quick action row: Bike setup + Online multiplayer
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                QuickSummaryTile(
                    title = "TU MOTO",
                    subtitle = loadout?.frame?.name ?: "Enduro Alu 6061",
                    meta = loadout?.fork?.name ?: "Dual Crown 180",
                    accent = RaceAmber,
                    onClick = onOpenGarage,
                    modifier = Modifier.weight(1f).testTag("home_garage_card"),
                )
                QuickSummaryTile(
                    title = "MIS RÉCORDS",
                    subtitle = "Tiempos & Medallas",
                    meta = "${profile?.totalRuns ?: 0} bajadas guardadas",
                    accent = ArgentinaSky,
                    onClick = onOpenRecords,
                    modifier = Modifier.weight(1f).testTag("home_records_card"),
                )
            }
        }
    }
}

@Composable
private fun TrackHeroCard(
    track: TrackDefinition,
    onRaceClick: () -> Unit,
) {
    val accent = runCatching { Color(android.graphics.Color.parseColor(track.palette.accentHex)) }.getOrDefault(RaceAmber)
    val previewPainter = if (LocalInspectionMode.current) painterResource(track.imageRes) else null

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = AsphaltNight,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(22.dp)),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f),
            ) {
                AsyncImage(
                    model = track.imageRes,
                    contentDescription = track.name,
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.48f to AsphaltObsidian.copy(alpha = 0.35f),
                                1.0f to AsphaltNight,
                            )
                        )
                )

                // Top difficulty badge
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (track.difficultyLevel >= 4) RaceCrimson else accent,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp),
                ) {
                    Text(
                        text = track.difficulty,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (track.difficultyLevel >= 4) TextPrimary else AsphaltObsidian,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }

                // Bottom overlaid title
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = track.location.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                    )
                    Text(
                        text = track.name.uppercase(),
                        style = MaterialTheme.typography.displayMedium,
                        color = TextPrimary,
                    )
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = track.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TrackStatChip(Icons.Rounded.Terrain, "${track.lengthMeters.toInt()}m", Modifier.weight(1f))
                    TrackStatChip(Icons.Rounded.Landscape, "-${track.dropMeters}m", Modifier.weight(1f))
                    TrackStatChip(Icons.Rounded.Stairs, "${track.stairsCount} tramos", Modifier.weight(1f))
                }

                Button(
                    onClick = onRaceClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RaceAmber,
                        contentColor = AsphaltObsidian,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("start_race_button"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_race),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 20.sp),
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackStatChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.border(1.dp, AsphaltStroke, RoundedCornerShape(10.dp)),
        color = AsphaltSlate,
        shape = RoundedCornerShape(10.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, tint = RaceAmber, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = TextPrimary, maxLines = 1)
        }
    }
}

@Composable
private fun TrackMiniCard(
    track: TrackDefinition,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val accent = runCatching { Color(android.graphics.Color.parseColor(track.palette.accentHex)) }.getOrDefault(RaceAmber)
    val previewPainter = if (LocalInspectionMode.current) painterResource(track.imageRes) else null

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) AsphaltRaised else AsphaltSlate,
        modifier = Modifier
            .width(156.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) accent else AsphaltStroke,
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .testTag("track_card_${track.id}"),
    ) {
        Column {
            AsyncImage(
                model = track.imageRes,
                contentDescription = track.name,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp),
            )
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = track.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${track.dropMeters}m desnivel · ${track.difficulty}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) accent else TextSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun QuickSummaryTile(
    title: String,
    subtitle: String,
    meta: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, AsphaltStroke, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        color = AsphaltSlate,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = accent)
            Text(subtitle, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(meta, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
