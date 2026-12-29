package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.GameCatalog
import com.example.data.LocalTrackRecord
import com.example.data.TrackDefinition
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

private data class PaceTarget(
    val tier: String,
    val label: String,
    val targetMs: Long,
    val accent: Color,
)

private fun targetsForTrack(track: TrackDefinition): List<PaceTarget> {
    val baseMs = (track.lengthMeters / 16.5f * 1000L).toLong()
    return listOf(
        PaceTarget("PRO", "Ritmo Pro", baseMs, RaceAmber),
        PaceTarget("ORO", "Medalla Oro", (baseMs * 1.14f).toLong(), Color(0xFFFFD166)),
        PaceTarget("PLATA", "Medalla Plata", (baseMs * 1.32f).toLong(), Color(0xFFCBD5E1)),
        PaceTarget("BRONCE", "Medalla Bronce", (baseMs * 1.54f).toLong(), Color(0xFFD97706)),
    )
}

@Composable
fun LeaderboardScreen(
    selectedTrackId: String,
    records: Map<String, LocalTrackRecord>,
    totalRuns: Long,
    onSelectTrack: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeTrack = GameCatalog.trackById(selectedTrackId)
    val record = records[selectedTrackId]
    val targets = targetsForTrack(activeTrack)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("MIS RÉCORDS", style = MaterialTheme.typography.headlineMedium, color = RaceAmber)
                    Text("Mejores bajadas guardadas en el dispositivo", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = AsphaltSlate,
                    modifier = Modifier.border(1.dp, AsphaltStroke, RoundedCornerShape(999.dp)),
                ) {
                    Text(
                        text = "$totalRuns bajadas",
                        style = MaterialTheme.typography.labelMedium,
                        color = ArgentinaSky,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // Track filter tabs
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(GameCatalog.tracks, key = { it.id }) { track ->
                    val active = track.id == selectedTrackId
                    val hasPb = records.containsKey(track.id)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) RaceAmber else AsphaltSlate,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, if (active) RaceAmber else AsphaltStroke, RoundedCornerShape(12.dp))
                            .clickable { onSelectTrack(track.id) }
                            .testTag("ranking_track_${track.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = track.name.uppercase(),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) AsphaltObsidian else TextPrimary,
                            )
                            if (hasPb) {
                                Icon(
                                    Icons.Rounded.EmojiEvents,
                                    contentDescription = "Récord registrado",
                                    tint = if (active) AsphaltObsidian else RaceAmber,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Personal best hero card
        item {
            if (record == null) {
                Surface(
                    color = AsphaltSlate,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, AsphaltStroke, RoundedCornerShape(18.dp)),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Flag, contentDescription = null, tint = RaceAmber, modifier = Modifier.size(38.dp))
                        Text(
                            text = "Sin marca en ${activeTrack.name}",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Completá una bajada para registrar tu mejor tiempo y desbloquear medallas.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = AsphaltRaised,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, RaceAmber.copy(alpha = 0.7f), RoundedCornerShape(20.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("RÉCORD PERSONAL", style = MaterialTheme.typography.labelSmall, color = RaceAmber)
                                Text(
                                    text = GameCatalog.formatTimeMs(record.bestTimeMs),
                                    style = MaterialTheme.typography.displayMedium,
                                    color = TextPrimary,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = TurfGreen.copy(alpha = 0.16f),
                                modifier = Modifier.border(1.dp, TurfGreen.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                            ) {
                                Text(
                                    text = "${record.bestScore} PTS",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TurfGreen,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RecordMetric(Icons.Rounded.Speed, "VEL. MÁX", "${record.maxSpeedKmh} km/h", Modifier.weight(1f))
                            RecordMetric(Icons.Rounded.Air, "AIRE", "%.1fs".format(record.airTimeMs / 1000f), Modifier.weight(1f))
                            RecordMetric(Icons.Rounded.Timer, "CAÍDAS", "${record.crashes}", Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Clearly labeled benchmark pace targets
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 6.dp)) {
                Text("TIEMPOS OBJETIVO", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Text("Referencias de medalla para ${activeTrack.name}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }

        items(targets, key = { it.tier }) { target ->
            val achieved = record != null && record.bestTimeMs <= target.targetMs
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (achieved) AsphaltRaised else AsphaltNight,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, if (achieved) TurfGreen.copy(alpha = 0.65f) else AsphaltStroke, RoundedCornerShape(16.dp)),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(target.accent.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                            .border(1.dp, target.accent.copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (achieved) Icons.Rounded.CheckCircle else Icons.Rounded.EmojiEvents,
                            contentDescription = target.label,
                            tint = if (achieved) TurfGreen else target.accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(target.label, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(
                            text = if (achieved) "Objetivo superado" else "Objetivo ${target.tier}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (achieved) TurfGreen else TextSecondary,
                        )
                    }
                    Text(
                        text = GameCatalog.formatTimeMs(target.targetMs),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (achieved) TurfGreen else target.accent,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordMetric(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.border(1.dp, AsphaltStroke, RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp),
        color = AsphaltObsidian,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(icon, contentDescription = null, tint = RaceAmber, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(value, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
        }
    }
}
