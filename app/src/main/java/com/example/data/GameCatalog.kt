package com.example.data

import androidx.annotation.DrawableRes
import com.example.R

data class TrackPalette(
    val skyTop: FloatArray,
    val skyHorizon: FloatArray,
    val fogColor: FloatArray,
    val sunDir: FloatArray,
    val sunColor: FloatArray,
    val groundTint: FloatArray,
    val wallColors: List<FloatArray>,
    val roofColor: FloatArray,
    val stairColor: FloatArray,
    val rampColor: FloatArray,
    val accentHex: String,
    val isDusk: Boolean,
)

data class TrackDefinition(
    val id: String,
    val name: String,
    val location: String,
    val description: String,
    val difficulty: String,
    val difficultyLevel: Int,
    val lengthMeters: Float,
    val dropMeters: Int,
    val stairsCount: Int,
    val rampsCount: Int,
    val seed: Int,
    @DrawableRes val imageRes: Int,
    val palette: TrackPalette,
)

enum class PartCategory(val labelEs: String) {
    FRAME("Cuadro / Chasis"),
    FORK("Horquilla"),
    BRAKES("Frenos"),
    WHEELS("Ruedas"),
    COCKPIT("Manubrio"),
    LIVERY("Pintura"),
}

data class BikePart(
    val id: String,
    val category: PartCategory,
    val name: String,
    val seriesBrand: String,
    val spec: String,
    val priceCoins: Int,
    val speedBonus: Float = 0f,
    val suspensionBonus: Float = 0f,
    val brakeBonus: Float = 0f,
    val gripBonus: Float = 0f,
    val agilityBonus: Float = 0f,
    val primaryHex: String = "#FFB703",
    val secondaryHex: String = "#1E293E",
)

data class BikeLoadout(
    val frame: BikePart,
    val fork: BikePart,
    val brakes: BikePart,
    val wheels: BikePart,
    val cockpit: BikePart,
    val livery: BikePart,
) {
    val speedRating: Float get() = (0.58f + frame.speedBonus + wheels.speedBonus + cockpit.speedBonus).coerceIn(0.2f, 1f)
    val suspensionRating: Float get() = (0.50f + frame.suspensionBonus + fork.suspensionBonus).coerceIn(0.2f, 1f)
    val brakeRating: Float get() = (0.52f + brakes.brakeBonus + wheels.gripBonus * 0.3f).coerceIn(0.2f, 1f)
    val gripRating: Float get() = (0.54f + wheels.gripBonus + fork.suspensionBonus * 0.25f).coerceIn(0.2f, 1f)
    val agilityRating: Float get() = (0.56f + frame.agilityBonus + cockpit.agilityBonus).coerceIn(0.2f, 1f)
    val summaryLabel: String get() = "${frame.name.take(16)} · ${fork.name.take(14)}".take(40)
}

object GameCatalog {
    val tracks: List<TrackDefinition> = listOf(
        TrackDefinition(
            id = "villa_31",
            name = "Villa 31",
            location = "Retiro, Buenos Aires",
            description = "Pasillos de ladrillo a la vista, escaleras empinadas, pasarelas de madera entre techos de chapa y banderines de campeonato al atardecer.",
            difficulty = "PRO",
            difficultyLevel = 3,
            lengthMeters = 1650f,
            dropMeters = 205,
            stairsCount = 24,
            rampsCount = 14,
            seed = 3101,
            imageRes = R.drawable.img_track_villa31_1798506025655,
            palette = TrackPalette(
                skyTop = floatArrayOf(0.14f, 0.44f, 0.86f),
                skyHorizon = floatArrayOf(0.76f, 0.88f, 0.98f),
                fogColor = floatArrayOf(0.72f, 0.82f, 0.92f),
                sunDir = floatArrayOf(-0.48f, 0.72f, -0.50f),
                sunColor = floatArrayOf(1.0f, 0.96f, 0.86f),
                groundTint = floatArrayOf(0.36f, 0.39f, 0.30f),
                wallColors = listOf(
                    floatArrayOf(0.76f, 0.33f, 0.21f), // ladrillo rojo
                    floatArrayOf(0.25f, 0.56f, 0.78f), // celeste porteño
                    floatArrayOf(0.90f, 0.69f, 0.24f), // ocre solar
                    floatArrayOf(0.83f, 0.45f, 0.34f), // terracota
                    floatArrayOf(0.32f, 0.63f, 0.55f), // turquesa patio
                    floatArrayOf(0.82f, 0.79f, 0.74f), // revoque claro
                ),
                roofColor = floatArrayOf(0.45f, 0.49f, 0.53f),
                stairColor = floatArrayOf(0.58f, 0.57f, 0.55f),
                rampColor = floatArrayOf(0.64f, 0.44f, 0.25f),
                accentHex = "#FFB703",
                isDusk = false,
            ),
        ),
        TrackDefinition(
            id = "fuerte_apache",
            name = "Fuerte Apache",
            location = "Ciudadela, Buenos Aires",
            description = "Slalom vertiginoso entre los icónicos monoblocks de hormigón al crepúsculo, saltos de terraza y luminarias ámbar encendidas.",
            difficulty = "EXTREMO",
            difficultyLevel = 4,
            lengthMeters = 1820f,
            dropMeters = 228,
            stairsCount = 28,
            rampsCount = 16,
            seed = 7702,
            imageRes = R.drawable.img_track_fuerte_apache_1798506026455,
            palette = TrackPalette(
                skyTop = floatArrayOf(0.16f, 0.48f, 0.88f),
                skyHorizon = floatArrayOf(0.74f, 0.86f, 0.96f),
                fogColor = floatArrayOf(0.70f, 0.80f, 0.90f),
                sunDir = floatArrayOf(0.42f, 0.74f, -0.52f),
                sunColor = floatArrayOf(1.0f, 0.96f, 0.88f),
                groundTint = floatArrayOf(0.36f, 0.40f, 0.32f),
                wallColors = listOf(
                    floatArrayOf(0.62f, 0.63f, 0.65f), // hormigón claro al sol
                    floatArrayOf(0.54f, 0.56f, 0.58f),
                    floatArrayOf(0.68f, 0.64f, 0.58f),
                    floatArrayOf(0.72f, 0.48f, 0.32f), // ladrillo cálido
                    floatArrayOf(0.46f, 0.52f, 0.60f),
                ),
                roofColor = floatArrayOf(0.38f, 0.41f, 0.45f),
                stairColor = floatArrayOf(0.58f, 0.57f, 0.55f),
                rampColor = floatArrayOf(0.62f, 0.42f, 0.24f),
                accentHex = "#FF3B30",
                isDusk = false,
            ),
        ),
        TrackDefinition(
            id = "cerro_san_bernardo",
            name = "Cerro San Bernardo",
            location = "Salta, Norte Argentino",
            description = "Curvas rápidas de tierra colorada, escalinatas de piedra tallada y rampas suspendidas sobre el valle andino.",
            difficulty = "INTERMEDIO",
            difficultyLevel = 2,
            lengthMeters = 1980f,
            dropMeters = 290,
            stairsCount = 20,
            rampsCount = 18,
            seed = 4403,
            imageRes = R.drawable.img_track_salta_1798506026975,
            palette = TrackPalette(
                skyTop = floatArrayOf(0.14f, 0.29f, 0.50f),
                skyHorizon = floatArrayOf(0.98f, 0.56f, 0.26f),
                fogColor = floatArrayOf(0.84f, 0.54f, 0.35f),
                sunDir = floatArrayOf(0.15f, 0.30f, -0.94f),
                sunColor = floatArrayOf(1.0f, 0.80f, 0.50f),
                groundTint = floatArrayOf(0.54f, 0.30f, 0.20f),
                wallColors = listOf(
                    floatArrayOf(0.58f, 0.33f, 0.22f), // tierra roja
                    floatArrayOf(0.48f, 0.42f, 0.34f), // roca andina
                    floatArrayOf(0.24f, 0.39f, 0.20f), // arbusto verde
                    floatArrayOf(0.66f, 0.40f, 0.26f),
                ),
                roofColor = floatArrayOf(0.35f, 0.31f, 0.27f),
                stairColor = floatArrayOf(0.64f, 0.55f, 0.46f),
                rampColor = floatArrayOf(0.61f, 0.42f, 0.23f),
                accentHex = "#38BDF8",
                isDusk = false,
            ),
        ),
        TrackDefinition(
            id = "barrio_guemes",
            name = "Barrio Güemes",
            location = "Sierras de Córdoba",
            description = "Adoquines históricos a pleno sol, calles ultra-angostas entre fachadas coloridas, obstáculos de madera y gran meta con 500 personas celebrando.",
            difficulty = "RÁPIDO",
            difficultyLevel = 3,
            lengthMeters = 1760f,
            dropMeters = 224,
            stairsCount = 25,
            rampsCount = 15,
            seed = 3514,
            imageRes = R.drawable.img_track_cordoba_1798506027235,
            palette = TrackPalette(
                skyTop = floatArrayOf(0.12f, 0.44f, 0.88f),
                skyHorizon = floatArrayOf(0.76f, 0.89f, 0.99f),
                fogColor = floatArrayOf(0.72f, 0.83f, 0.93f),
                sunDir = floatArrayOf(-0.46f, 0.72f, -0.52f),
                sunColor = floatArrayOf(1.0f, 0.97f, 0.88f),
                groundTint = floatArrayOf(0.34f, 0.46f, 0.26f),
                wallColors = listOf(
                    floatArrayOf(0.84f, 0.36f, 0.26f), // terracota viva
                    floatArrayOf(0.24f, 0.54f, 0.80f), // azul colonial
                    floatArrayOf(0.92f, 0.70f, 0.22f), // mostaza solar
                    floatArrayOf(0.84f, 0.52f, 0.36f), // salmón antiguo
                    floatArrayOf(0.24f, 0.62f, 0.52f), // verde sierra
                    floatArrayOf(0.88f, 0.83f, 0.74f), // adobe crema
                ),
                roofColor = floatArrayOf(0.64f, 0.30f, 0.20f),
                stairColor = floatArrayOf(0.62f, 0.59f, 0.55f),
                rampColor = floatArrayOf(0.66f, 0.46f, 0.26f),
                accentHex = "#FFB703",
                isDusk = false,
            ),
        ),
    )

    val parts: List<BikePart> = listOf(
        // FRAMES / CHASSIS (Bikes & Enduro E-Moto Hybrids)
        BikePart("frame_enduro_alu", PartCategory.FRAME, "Enduro Alu 6061", "PAMPA WORKS", "200mm · Geometría urbana", 0, speedBonus = 0.06f, suspensionBonus = 0.08f, agilityBonus = 0.08f),
        BikePart("frame_carbon_dh", PartCategory.FRAME, "Carbono DH Race", "PAMPA WORKS", "215mm · Chasis ultraliviano", 900, speedBonus = 0.16f, suspensionBonus = 0.14f, agilityBonus = 0.18f),
        BikePart("frame_emoto_pro", PartCategory.FRAME, "E-Moto Cerro 450", "ANDINA MOTO", "Asistencia 12kW · Doble cuna", 1800, speedBonus = 0.24f, suspensionBonus = 0.20f, agilityBonus = 0.10f),

        // FORKS
        BikePart("fork_dual_180", PartCategory.FORK, "Dual Crown 180", "KOVA SUSP", "Barras negras 38mm", 0, suspensionBonus = 0.08f, primaryHex = "#262B35"),
        BikePart("fork_pro_203", PartCategory.FORK, "Factory Gold 203", "KOVA SUSP", "Recubrimiento Kashima dorado", 800, suspensionBonus = 0.20f, primaryHex = "#D49B27"),
        BikePart("fork_usd_moto", PartCategory.FORK, "Invertida USD 220", "VALIENTE PRO", "Cartucho nitrógeno moto", 1400, suspensionBonus = 0.30f, primaryHex = "#E63946"),

        // BRAKES
        BikePart("brakes_hydro_2p", PartCategory.BRAKES, "Hidráulicos 2-Pistón", "TORQUE ARG", "Discos 180mm acero", 0, brakeBonus = 0.08f, primaryHex = "#64748B"),
        BikePart("brakes_dh_4p", PartCategory.BRAKES, "Downhill 4-Pistón", "TORQUE ARG", "Discos flotantes 203mm", 650, brakeBonus = 0.22f, primaryHex = "#F59E0B"),
        BikePart("brakes_radial_pro", PartCategory.BRAKES, "Radial Moto 220", "BREM-AR PRO", "Pinzas CNC ventiladas", 1250, brakeBonus = 0.34f, primaryHex = "#EF4444"),

        // WHEELS
        BikePart("wheels_dh_29", PartCategory.WHEELS, "Alloy DH 29\"", "RUTA SUR", "Cubiertas 2.4\" taqueado urbano", 0, speedBonus = 0.04f, gripBonus = 0.08f),
        BikePart("wheels_mullet_pro", PartCategory.WHEELS, "Mullet 29/27.5 Pro", "RUTA SUR", "Blando 2.5\" · Aro reforzado", 700, speedBonus = 0.09f, gripBonus = 0.20f),
        BikePart("wheels_carbon_mx", PartCategory.WHEELS, "Carbono Enduro MX", "PAMPA WORKS", "Compuesto Súper-Grip 2.6\"", 1350, speedBonus = 0.14f, gripBonus = 0.30f),

        // COCKPIT
        BikePart("cockpit_alloy_780", PartCategory.COCKPIT, "Alloy Riser 780mm", "SIERRA LAB", "Stem CNC 35mm", 0, agilityBonus = 0.06f, primaryHex = "#334155"),
        BikePart("cockpit_carbon_800", PartCategory.COCKPIT, "Carbono Pro 800mm", "SIERRA LAB", "Puños lock-on competición", 550, speedBonus = 0.04f, agilityBonus = 0.16f, primaryHex = "#0F172A"),
        BikePart("cockpit_moto_fatbar", PartCategory.COCKPIT, "Fatbar Moto 810", "ANDINA MOTO", "Refuerzo central + protectores", 1100, speedBonus = 0.06f, agilityBonus = 0.22f, primaryHex = "#FFB703"),

        // LIVERIES
        BikePart("livery_sol_patagonia", PartCategory.LIVERY, "Sol Patagonia", "OFICIAL AR", "Ámbar eléctrico y carbón", 0, primaryHex = "#FFB703", secondaryHex = "#101828"),
        BikePart("livery_albiceleste", PartCategory.LIVERY, "Albiceleste Pro", "OFICIAL AR", "Celeste cielo y blanco puro", 450, primaryHex = "#38BDF8", secondaryHex = "#E2E8F0"),
        BikePart("livery_fuego_porte", PartCategory.LIVERY, "Fuego Porteño", "OFICIAL AR", "Carmesí racing y titanio", 600, primaryHex = "#FF3B30", secondaryHex = "#1F2937"),
        BikePart("livery_verde_sierra", PartCategory.LIVERY, "Verde Sierra", "OFICIAL AR", "Esmeralda neón y grafito", 500, primaryHex = "#22C55E", secondaryHex = "#111827"),
    )

    fun trackById(id: String): TrackDefinition = tracks.firstOrNull { it.id == id } ?: tracks.first()

    fun partById(category: PartCategory, id: String): BikePart =
        parts.firstOrNull { it.category == category && it.id == id }
            ?: parts.first { it.category == category }

    fun partsFor(category: PartCategory): List<BikePart> = parts.filter { it.category == category }

    fun resolveLoadout(profile: RiderProfile): BikeLoadout = BikeLoadout(
        frame = partById(PartCategory.FRAME, profile.bikeFrameId),
        fork = partById(PartCategory.FORK, profile.bikeForkId),
        brakes = partById(PartCategory.BRAKES, profile.bikeBrakesId),
        wheels = partById(PartCategory.WHEELS, profile.bikeWheelsId),
        cockpit = partById(PartCategory.COCKPIT, profile.bikeCockpitId),
        livery = partById(PartCategory.LIVERY, profile.bikeLiveryId),
    )

    fun formatTimeMs(timeMs: Long): String {
        val clamped = timeMs.coerceAtLeast(0L)
        val minutes = clamped / 60000L
        val seconds = (clamped % 60000L) / 1000L
        val hundredths = (clamped % 1000L) / 10L
        return "%d:%02d.%02d".format(minutes, seconds, hundredths)
    }
}
