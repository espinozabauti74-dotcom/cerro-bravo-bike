package com.example.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AsphaltObsidian
import com.example.ui.theme.RaceAmber
import com.example.ui.theme.RaceCrimson
import com.example.ui.theme.TextPrimary

private val PedalArmGray = Color(0xFF7D858E)
private val PedalArmHighlight = Color(0xFFA2ABB3)
private val PedalRimDark = Color(0xFF2F3439)
private val PedalBevelMid = Color(0xFF737C84)
private val PedalPlateTop = Color(0xFFC2CBD2)
private val PedalPlateMid = Color(0xFFA2ACB5)
private val PedalPlateBot = Color(0xFF8C969F)
private val PedalHoleDark = Color(0xFF565C63)
private val PedalHoleRim = Color(0xFFD2DADF)

/**
 * Wide hanging metallic brake pedal matching the user's reference illustration:
 * straight vertical steel stalk, rounded-bottom trapezoidal aluminum pad, and
 * staggered 7-6-7-6 recessed circular grip holes.
 */
@Composable
fun BrakePedalControl(
    pressed: Boolean,
    onPressChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pressAnim by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh,
        ),
        label = "brake_pedal_press",
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            modifier = Modifier
                .width(126.dp)
                .height(96.dp)
                .semantics {
                    contentDescription = "Pedal de freno"
                    role = Role.Button
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            onPressChange(true)
                            tryAwaitRelease()
                            onPressChange(false)
                        },
                    )
                }
                .testTag("landscape_brake_pedal"),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = pressAnim * 7.dp.toPx()
                        scaleX = 1f - pressAnim * 0.045f
                        scaleY = 1f - pressAnim * 0.06f
                    },
            ) {
                val w = size.width
                val h = size.height

                // Straight vertical hanging metal stalk
                val armW = w * 0.065f
                val armX = (w - armW) * 0.5f
                val padTop = h * 0.30f
                drawRect(
                    color = Color.Black.copy(alpha = 0.35f),
                    topLeft = Offset(armX + 2.dp.toPx(), 0f),
                    size = Size(armW, padTop + 4.dp.toPx()),
                )
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(PedalArmGray, PedalArmHighlight, PedalArmGray),
                        startX = armX,
                        endX = armX + armW,
                    ),
                    topLeft = Offset(armX, 0f),
                    size = Size(armW, padTop + 4.dp.toPx()),
                )

                // Soft drop shadow behind pad
                val padLeft = w * 0.05f
                val padRight = w * 0.95f
                val padBot = h * 0.95f
                val padH = padBot - padTop
                val outerPath = brakePadPath(
                    left = padLeft,
                    top = padTop,
                    right = padRight,
                    bottom = padBot,
                )
                drawPath(
                    path = brakePadPath(
                        left = padLeft,
                        top = padTop + 4.dp.toPx(),
                        right = padRight,
                        bottom = padBot + 4.dp.toPx(),
                    ),
                    color = Color.Black.copy(alpha = if (pressed) 0.25f else 0.45f),
                )

                // Active crimson brake glow rim when pressed
                if (pressAnim > 0.02f) {
                    drawPath(
                        path = outerPath,
                        color = RaceCrimson.copy(alpha = pressAnim * 0.72f),
                        style = Stroke(width = 6.dp.toPx(), join = StrokeJoin.Round),
                    )
                }

                // Dark charcoal outer pedal rim/thickness
                drawPath(path = outerPath, color = PedalRimDark)

                // Inner metallic beveled frame
                val frameInsetX = w * 0.028f
                val frameInsetTop = padH * 0.045f
                val frameInsetBot = padH * 0.095f
                val bevelPath = brakePadPath(
                    left = padLeft + frameInsetX,
                    top = padTop + frameInsetTop,
                    right = padRight - frameInsetX,
                    bottom = padBot - frameInsetBot,
                )
                drawPath(path = bevelPath, color = PedalBevelMid)

                // Brushed steel face plate
                val faceInsetX = w * 0.05f
                val faceInsetTop = padH * 0.085f
                val faceInsetBot = padH * 0.135f
                val faceLeft = padLeft + faceInsetX
                val faceRight = padRight - faceInsetX
                val faceTop = padTop + faceInsetTop
                val faceBot = padBot - faceInsetBot
                val facePath = brakePadPath(
                    left = faceLeft,
                    top = faceTop,
                    right = faceRight,
                    bottom = faceBot,
                )
                drawPath(
                    path = facePath,
                    brush = Brush.verticalGradient(
                        colors = if (pressed) {
                            listOf(Color(0xFFB5BFC7), Color(0xFF919BA4), Color(0xFF7B858E))
                        } else {
                            listOf(PedalPlateTop, PedalPlateMid, PedalPlateBot)
                        },
                        startY = faceTop,
                        endY = faceBot,
                    ),
                )

                // Specular top curved highlight
                val sheenPath = Path().apply {
                    moveTo(faceLeft + (faceRight - faceLeft) * 0.10f, faceTop + (faceBot - faceTop) * 0.09f)
                    quadraticTo(
                        w * 0.5f,
                        faceTop + (faceBot - faceTop) * 0.02f,
                        faceRight - (faceRight - faceLeft) * 0.10f,
                        faceTop + (faceBot - faceTop) * 0.09f,
                    )
                }
                drawPath(
                    path = sheenPath,
                    color = Color.White.copy(alpha = 0.65f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                )

                // Staggered 7-6-7-6 dark recessed grip holes
                val rows = intArrayOf(7, 6, 7, 6)
                val faceW = faceRight - faceLeft
                val faceH = faceBot - faceTop
                val colStep = faceW / 7.8f
                val rowStartY = faceTop + faceH * 0.21f
                val rowStep = (faceH * 0.62f) / (rows.size - 1)
                val holeR = minOf(colStep, rowStep) * 0.30f

                for (r in rows.indices) {
                    val count = rows[r]
                    val cy = rowStartY + r * rowStep
                    val rowW = (count - 1) * colStep
                    val startX = w * 0.5f - rowW * 0.5f
                    for (c in 0 until count) {
                        val cx = startX + c * colStep
                        // Subtle bright bottom rim for punched depth
                        drawCircle(
                            color = PedalHoleRim.copy(alpha = 0.35f),
                            radius = holeR,
                            center = Offset(cx, cy + 0.9.dp.toPx()),
                        )
                        drawCircle(
                            color = if (pressed) Color(0xFF42474D) else PedalHoleDark,
                            radius = holeR,
                            center = Offset(cx, cy),
                        )
                    }
                }
            }
        }

        Surface(
            color = if (pressed) RaceCrimson else AsphaltObsidian.copy(alpha = 0.72f),
            shape = RoundedCornerShape(999.dp),
        ) {
            Text(
                text = "FRENO",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.8.sp,
                ),
                color = if (pressed) TextPrimary else RaceCrimson,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
    }
}

/**
 * Tall narrow hanging metallic accelerator pedal matching the user's reference illustration:
 * S-curved hanging steel arm, tall rectangular beveled aluminum pad, and
 * staggered 3-2-3-2-3-2-3-2-3 recessed circular grip holes.
 */
@Composable
fun AcceleratorPedalControl(
    pressed: Boolean,
    boostActive: Boolean,
    onPressChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pressAnim by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh,
        ),
        label = "accel_pedal_press",
    )

    val glowColor = if (boostActive) RaceAmber else Color(0xFF39D98A)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            modifier = Modifier
                .width(86.dp)
                .height(136.dp)
                .semantics {
                    contentDescription = "Pedal de acelerar"
                    role = Role.Button
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            onPressChange(true)
                            tryAwaitRelease()
                            onPressChange(false)
                        },
                    )
                }
                .testTag("landscape_accel_pedal"),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = pressAnim * 7.dp.toPx()
                        scaleX = 1f - pressAnim * 0.045f
                        scaleY = 1f - pressAnim * 0.055f
                    },
            ) {
                val w = size.width
                val h = size.height

                // Classic S-curved hanging metal arm descending from top-left to top-center
                val padTop = h * 0.24f
                val armPath = Path().apply {
                    moveTo(w * 0.14f, 0f)
                    cubicTo(
                        w * 0.14f, h * 0.13f,
                        w * 0.50f, h * 0.06f,
                        w * 0.50f, padTop + 4.dp.toPx(),
                    )
                }
                val armShadowPath = Path().apply {
                    moveTo(w * 0.14f + 2.dp.toPx(), 0f)
                    cubicTo(
                        w * 0.14f + 2.dp.toPx(), h * 0.13f,
                        w * 0.50f + 2.dp.toPx(), h * 0.06f,
                        w * 0.50f + 2.dp.toPx(), padTop + 4.dp.toPx(),
                    )
                }
                drawPath(
                    path = armShadowPath,
                    color = Color.Black.copy(alpha = 0.35f),
                    style = Stroke(width = w * 0.095f, cap = StrokeCap.Butt),
                )
                drawPath(
                    path = armPath,
                    color = PedalArmGray,
                    style = Stroke(width = w * 0.095f, cap = StrokeCap.Butt),
                )
                drawPath(
                    path = armPath,
                    color = PedalArmHighlight.copy(alpha = 0.55f),
                    style = Stroke(width = w * 0.032f, cap = StrokeCap.Butt),
                )

                val padLeft = w * 0.14f
                val padRight = w * 0.86f
                val padBot = h * 0.96f
                val padW = padRight - padLeft
                val padH = padBot - padTop

                // Soft shadow behind pedal
                drawRoundRect(
                    color = Color.Black.copy(alpha = if (pressed) 0.25f else 0.45f),
                    topLeft = Offset(padLeft, padTop + 4.dp.toPx()),
                    size = Size(padW, padH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )

                // Active glow rim when pressed
                if (pressAnim > 0.02f) {
                    drawRoundRect(
                        color = glowColor.copy(alpha = pressAnim * 0.78f),
                        topLeft = Offset(padLeft - 2.dp.toPx(), padTop - 2.dp.toPx()),
                        size = Size(padW + 4.dp.toPx(), padH + 4.dp.toPx()),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                        style = Stroke(width = 5.dp.toPx()),
                    )
                }

                // Dark charcoal outer pedal rim/thickness
                drawRoundRect(
                    color = PedalRimDark,
                    topLeft = Offset(padLeft, padTop),
                    size = Size(padW, padH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )

                // Mid-gray inner bevel
                val bInsetX = padW * 0.065f
                val bInsetTop = padH * 0.025f
                val bInsetBot = padH * 0.048f
                drawRoundRect(
                    color = PedalBevelMid,
                    topLeft = Offset(padLeft + bInsetX, padTop + bInsetTop),
                    size = Size(padW - bInsetX * 2f, padH - bInsetTop - bInsetBot),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )

                // Brushed steel face plate
                val fInsetX = padW * 0.115f
                val fInsetTop = padH * 0.048f
                val fInsetBot = padH * 0.072f
                val faceLeft = padLeft + fInsetX
                val faceTop = padTop + fInsetTop
                val faceW = padW - fInsetX * 2f
                val faceH = padH - fInsetTop - fInsetBot
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = if (pressed) {
                            listOf(Color(0xFFB5BFC7), Color(0xFF919BA4), Color(0xFF7B858E))
                        } else {
                            listOf(PedalPlateTop, PedalPlateMid, PedalPlateBot)
                        },
                        startY = faceTop,
                        endY = faceTop + faceH,
                    ),
                    topLeft = Offset(faceLeft, faceTop),
                    size = Size(faceW, faceH),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                )

                // Top specular white sheen
                drawLine(
                    color = Color.White.copy(alpha = 0.68f),
                    start = Offset(faceLeft + faceW * 0.16f, faceTop + 4.dp.toPx()),
                    end = Offset(faceLeft + faceW * 0.84f, faceTop + 4.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                // Staggered 3-2-3-2-3-2-3-2-3 recessed circular grip holes
                val rows = intArrayOf(3, 2, 3, 2, 3, 2, 3, 2, 3)
                val colStep = faceW / 3.4f
                val rowStartY = faceTop + faceH * 0.095f
                val rowStep = (faceH * 0.81f) / (rows.size - 1)
                val holeR = minOf(colStep, rowStep) * 0.32f

                for (r in rows.indices) {
                    val count = rows[r]
                    val cy = rowStartY + r * rowStep
                    val rowW = (count - 1) * colStep
                    val startX = w * 0.5f - rowW * 0.5f
                    for (c in 0 until count) {
                        val cx = startX + c * colStep
                        drawCircle(
                            color = PedalHoleRim.copy(alpha = 0.35f),
                            radius = holeR,
                            center = Offset(cx, cy + 0.8.dp.toPx()),
                        )
                        drawCircle(
                            color = if (pressed) Color(0xFF42474D) else PedalHoleDark,
                            radius = holeR,
                            center = Offset(cx, cy),
                        )
                    }
                }
            }
        }

        Surface(
            color = if (pressed) glowColor else AsphaltObsidian.copy(alpha = 0.72f),
            shape = RoundedCornerShape(999.dp),
        ) {
            Text(
                text = "ACELERAR",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.8.sp,
                ),
                color = if (pressed) AsphaltObsidian else glowColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
    }
}

private fun brakePadPath(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
): Path {
    val w = right - left
    val h = bottom - top
    val midY = top + h * 0.38f
    return Path().apply {
        moveTo(left + w * 0.14f, top + h * 0.03f)
        quadraticTo(left + w * 0.5f, top - h * 0.03f, right - w * 0.14f, top + h * 0.03f)
        quadraticTo(right + w * 0.01f, top + h * 0.06f, right, midY)
        cubicTo(
            right, bottom - h * 0.10f,
            right - w * 0.08f, bottom,
            right - w * 0.24f, bottom,
        )
        lineTo(left + w * 0.24f, bottom)
        cubicTo(
            left + w * 0.08f, bottom,
            left, bottom - h * 0.10f,
            left, midY,
        )
        quadraticTo(left - w * 0.01f, top + h * 0.06f, left + w * 0.14f, top + h * 0.03f)
        close()
    }
}
