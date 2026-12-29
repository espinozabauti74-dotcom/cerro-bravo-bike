package com.example.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.BikeLoadout
import com.example.data.BikePart
import com.example.data.GameCatalog
import com.example.data.PartCategory
import com.example.data.RiderProfile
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
fun GarageScreen(
    profile: RiderProfile?,
    onEquipPart: (BikePart) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedCategory by remember { mutableStateOf(PartCategory.FORK) }
    val activeProfile = profile ?: RiderProfile()
    val loadout = GameCatalog.resolveLoadout(activeProfile)
    val categoryParts = remember(selectedCategory) { GameCatalog.partsFor(selectedCategory) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("TALLER / GARAJE", style = MaterialTheme.typography.headlineMedium, color = RaceAmber)
                    Text(loadout.frame.name, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = AsphaltSlate,
                    modifier = Modifier.border(1.dp, RaceAmber.copy(alpha = 0.5f), RoundedCornerShape(999.dp)),
                ) {
                    Text(
                        text = "${activeProfile.coins} CR",
                        style = MaterialTheme.typography.labelMedium,
                        color = RaceAmber,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // Live Interactive Cockpit Preview Canvas reflecting real equipped parts!
        item {
            CockpitPreviewCard(loadout = loadout)
        }

        // Real physics performance stat bars
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = AsphaltSlate,
                modifier = Modifier.fillMaxWidth().border(1.dp, AsphaltStroke, RoundedCornerShape(18.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatBar("VELOCIDAD PUNTA", loadout.speedRating, RaceAmber)
                    StatBar("SUSPENSIÓN", loadout.suspensionRating, ArgentinaSky)
                    StatBar("FRENADO", loadout.brakeRating, RaceCrimson)
                    StatBar("AGARRE", loadout.gripRating, TurfGreen)
                    StatBar("AGILIDAD", loadout.agilityRating, Color(0xFFA78BFA))
                }
            }
        }

        // Category filter chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PartCategory.entries) { category ->
                    val active = category == selectedCategory
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) RaceAmber else AsphaltSlate,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, if (active) RaceAmber else AsphaltStroke, RoundedCornerShape(12.dp))
                            .clickable { selectedCategory = category }
                            .testTag("garage_cat_${category.name}"),
                    ) {
                        Text(
                            text = category.labelEs.uppercase(),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) AsphaltObsidian else TextPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        }

        // Parts list
        items(categoryParts, key = { it.id }) { part ->
            val equippedId = when (part.category) {
                PartCategory.FRAME -> activeProfile.bikeFrameId
                PartCategory.FORK -> activeProfile.bikeForkId
                PartCategory.BRAKES -> activeProfile.bikeBrakesId
                PartCategory.WHEELS -> activeProfile.bikeWheelsId
                PartCategory.COCKPIT -> activeProfile.bikeCockpitId
                PartCategory.LIVERY -> activeProfile.bikeLiveryId
            }
            val isEquipped = equippedId == part.id
            val accent = parseHexColor(part.primaryHex, RaceAmber)

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isEquipped) AsphaltRaised else AsphaltNight,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .border(
                        width = if (isEquipped) 2.dp else 1.dp,
                        color = if (isEquipped) RaceAmber else AsphaltStroke,
                        shape = RoundedCornerShape(16.dp),
                    )
                    .clickable { onEquipPart(part) }
                    .testTag("part_card_${part.id}"),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.copy(alpha = 0.22f))
                            .border(2.dp, accent, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .background(accent, RoundedCornerShape(5.dp))
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(part.seriesBrand, style = MaterialTheme.typography.labelSmall, color = RaceAmber)
                        Text(part.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(part.spec, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                    if (isEquipped) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "Equipado",
                            tint = TurfGreen,
                            modifier = Modifier.size(26.dp),
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (part.priceCoins == 0) TurfGreen.copy(alpha = 0.16f) else RaceAmber.copy(alpha = 0.18f),
                        ) {
                            Text(
                                text = if (part.priceCoins == 0) "BASE" else "${part.priceCoins} CR",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (part.priceCoins == 0) TurfGreen else RaceAmber,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CockpitPreviewCard(loadout: BikeLoadout) {
    val forkCol = parseHexColor(loadout.fork.primaryHex, Color(0xFFD49B27))
    val barCol = parseHexColor(loadout.cockpit.primaryHex, Color(0xFF334155))
    val brakeCol = parseHexColor(loadout.brakes.primaryHex, RaceAmber)
    val livCol = parseHexColor(loadout.livery.primaryHex, RaceAmber)
    val secCol = parseHexColor(loadout.livery.secondaryHex, AsphaltSlate)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(178.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(livCol.copy(alpha = 0.28f), AsphaltObsidian),
                )
            )
            .border(1.dp, AsphaltStroke, RoundedCornerShape(20.dp)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f

            // Front tire silhouette
            drawRoundRect(
                color = Color(0xFF141820),
                topLeft = Offset(cx - 22f, h * 0.48f),
                size = Size(44f, h * 0.56f),
                cornerRadius = CornerRadius(14f, 14f),
            )
            // Dual-crown fork stanchions
            drawLine(forkCol, Offset(cx - 72f, h * 0.28f), Offset(cx - 72f, h * 0.96f), strokeWidth = 24f, cap = StrokeCap.Round)
            drawLine(forkCol, Offset(cx + 72f, h * 0.28f), Offset(cx + 72f, h * 0.96f), strokeWidth = 24f, cap = StrokeCap.Round)
            // Lower crown
            drawRoundRect(
                color = secCol,
                topLeft = Offset(cx - 96f, h * 0.40f),
                size = Size(192f, 24f),
                cornerRadius = CornerRadius(10f, 10f),
            )
            // Front racing number plate / fender
            drawRoundRect(
                color = livCol,
                topLeft = Offset(cx - 56f, h * 0.50f),
                size = Size(112f, 62f),
                cornerRadius = CornerRadius(12f, 12f),
            )
            // Wide handlebar riser
            drawLine(barCol, Offset(cx - 260f, h * 0.26f), Offset(cx + 260f, h * 0.26f), strokeWidth = 26f, cap = StrokeCap.Round)
            // Grips + anodized rings
            drawLine(Color(0xFF0E1117), Offset(cx - 290f, h * 0.26f), Offset(cx - 190f, h * 0.26f), strokeWidth = 34f, cap = StrokeCap.Round)
            drawLine(Color(0xFF0E1117), Offset(cx + 190f, h * 0.26f), Offset(cx + 290f, h * 0.26f), strokeWidth = 34f, cap = StrokeCap.Round)
            drawLine(livCol, Offset(cx - 188f, h * 0.26f), Offset(cx - 174f, h * 0.26f), strokeWidth = 38f)
            drawLine(livCol, Offset(cx + 174f, h * 0.26f), Offset(cx + 188f, h * 0.26f), strokeWidth = 38f)
            // Brake levers
            drawLine(brakeCol, Offset(cx - 155f, h * 0.34f), Offset(cx - 95f, h * 0.35f), strokeWidth = 10f, cap = StrokeCap.Round)
            drawLine(brakeCol, Offset(cx + 95f, h * 0.35f), Offset(cx + 155f, h * 0.34f), strokeWidth = 10f, cap = StrokeCap.Round)
            // Stem top cap
            drawRoundRect(
                color = secCol,
                topLeft = Offset(cx - 26f, h * 0.19f),
                size = Size(52f, 34f),
                cornerRadius = CornerRadius(10f, 10f),
            )
            drawCircle(livCol, radius = 11f, center = Offset(cx, h * 0.25f))
        }

        Surface(
            color = AsphaltObsidian.copy(alpha = 0.78f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
        ) {
            Text(
                text = "VISTA FPV EN VIVO",
                style = MaterialTheme.typography.labelSmall,
                color = RaceAmber,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Surface(
            color = AsphaltObsidian.copy(alpha = 0.78f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
        ) {
            Text(
                text = loadout.livery.name.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun StatBar(label: String, value: Float, color: Color) {
    val animated by animateFloatAsState(value.coerceIn(0f, 1f), animationSpec = spring(stiffness = 280f), label = label)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.width(114.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(AsphaltObsidian),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated)
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(color),
            )
        }
        Text("${(animated * 100).toInt()}", style = MaterialTheme.typography.labelMedium, color = TextPrimary, modifier = Modifier.width(30.dp))
    }
}

private fun parseHexColor(hex: String, fallback: Color): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
