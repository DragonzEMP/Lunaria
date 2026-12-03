package com.lunaria.musicplayer.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lunaria.musicplayer.player.VisualizerManager
import com.lunaria.musicplayer.player.VisualizerStyle
import com.lunaria.musicplayer.ui.theme.ThemeManager
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private data class SpectrumStop(val pos: Float, val color: Color)

private val FullSpectrumPalette = listOf(
    SpectrumStop(0.00f, Color(0xFFFFB300)), // Warm Gold / Amber
    SpectrumStop(0.18f, Color(0xFFFF2A6D)), // Neon Red / Pink
    SpectrumStop(0.38f, Color(0xFFAA2BFF)), // Magenta / Purple
    SpectrumStop(0.58f, Color(0xFF00F0FF)), // Electric Cyan / Blue
    SpectrumStop(0.80f, Color(0xFF00FF88)), // Neon Green
    SpectrumStop(1.00f, Color(0xFFFF8C00))  // Amber / Orange
)

private fun sampleSpectrumColor(fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    for (i in 0 until FullSpectrumPalette.size - 1) {
        val start = FullSpectrumPalette[i]
        val end = FullSpectrumPalette[i + 1]
        if (t in start.pos..end.pos) {
            val localT = ((t - start.pos) / (end.pos - start.pos)).coerceIn(0f, 1f)
            return lerp(start.color, end.color, localT)
        }
    }
    return FullSpectrumPalette.last().color
}

/**
 * Multi-style reactive audio visualizer supporting Neon LED Spectrum,
 * Liquid Aurora Wave, and Cyber Pulse with dynamic 82% headroom scaling.
 */
@Composable
fun NeonVisualizer(
    modifier: Modifier = Modifier,
    height: Dp? = null,
    barSpacing: Dp = 3.dp,
    styleOverride: VisualizerStyle? = null
) {
    val magnitudes by VisualizerManager.magnitudes.collectAsState()
    val persistedStyle by ThemeManager.visualizerStyle.collectAsState()
    val activeStyle = styleOverride ?: persistedStyle

    val barCount = VisualizerManager.NUM_BARS
    val maxRatio = VisualizerManager.MAX_BAR_HEIGHT_RATIO

    val animatedMagnitudes = List(barCount) { index ->
        val rawMag = magnitudes.getOrElse(index) { 0.03f }.coerceIn(0.03f, maxRatio)
        animateFloatAsState(
            targetValue = rawMag,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessHigh
            ),
            label = "vis_bar_$index"
        ).value.coerceIn(0.03f, maxRatio)
    }

    // Track peak-hold levels and gravity velocities across frames
    val peakLevels = remember(barCount) { FloatArray(barCount) { 0.03f } }
    val peakVelocities = remember(barCount) { FloatArray(barCount) { 0f } }

    // Continuous smooth wave phase for Liquid Aurora Wave
    val wavePhase = if (activeStyle == VisualizerStyle.AURORA_WAVE) {
        val transition = rememberInfiniteTransition(label = "AuroraWavePhase")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "WavePhaseAngle"
        ).value
    } else {
        0f
    }

    val canvasModifier = if (height != null) {
        modifier
            .fillMaxWidth()
            .height(height)
    } else {
        modifier.fillMaxWidth()
    }

    Canvas(modifier = canvasModifier) {
        if (animatedMagnitudes.isEmpty() || size.width <= 0f || size.height <= 0f) return@Canvas

        when (activeStyle) {
            VisualizerStyle.LED_SPECTRUM -> drawLedSpectrum(
                magnitudes = animatedMagnitudes,
                peakLevels = peakLevels,
                barSpacing = barSpacing,
                maxRatio = maxRatio
            )
            VisualizerStyle.AURORA_WAVE -> drawAuroraWave(
                magnitudes = animatedMagnitudes,
                phase = wavePhase,
                maxRatio = maxRatio
            )
            VisualizerStyle.CYBER_PULSE -> drawCyberPulse(
                magnitudes = animatedMagnitudes,
                peakDots = peakLevels,
                peakVelocities = peakVelocities,
                barSpacing = barSpacing,
                maxRatio = maxRatio
            )
        }
    }
}

private fun DrawScope.drawLedSpectrum(
    magnitudes: List<Float>,
    peakLevels: FloatArray,
    barSpacing: Dp,
    maxRatio: Float
) {
    val count = magnitudes.size
    val spacingPx = barSpacing.toPx()
    val totalSpacing = spacingPx * (count - 1)
    val barWidthPx = ((size.width - totalSpacing) / count).coerceAtLeast(2.5f)
    val canvasHeight = size.height

    val reflectionGapPx = 2.dp.toPx()
    val reflectionHeight = (canvasHeight * 0.18f).coerceIn(10.dp.toPx(), 30.dp.toPx())
    val baselineY = (canvasHeight - reflectionHeight - reflectionGapPx).coerceAtLeast(canvasHeight * 0.6f)

    val segmentHeightPx = 3.6.dp.toPx()
    val segmentGapPx = 1.8.dp.toPx()
    val stepPx = segmentHeightPx + segmentGapPx
    val totalSegments = (baselineY / stepPx).toInt().coerceAtLeast(5)
    val maxHeadroomSegments = (totalSegments * maxRatio).roundToInt().coerceIn(3, totalSegments)
    val cornerRadius = CornerRadius(1.8.dp.toPx(), 1.8.dp.toPx())
    val reflectionSegmentsMax = (reflectionHeight / stepPx).toInt().coerceAtLeast(2)

    for (i in 0 until count) {
        val magnitude = magnitudes[i].coerceIn(0.03f, maxRatio)
        val prevPeak = peakLevels[i]
        val currentPeak = if (magnitude >= prevPeak) {
            magnitude
        } else {
            (prevPeak * 0.968f).coerceAtLeast(magnitude)
        }
        peakLevels[i] = currentPeak

        val fraction = if (count > 1) i.toFloat() / (count - 1).toFloat() else 0f
        val baseColor = sampleSpectrumColor(fraction)
        val x = i * (barWidthPx + spacingPx)

        val litSegments = (magnitude * totalSegments).roundToInt().coerceIn(1, maxHeadroomSegments)
        val peakSegment = (currentPeak * totalSegments).roundToInt().coerceIn(litSegments, maxHeadroomSegments)
        val litHeightPx = litSegments * stepPx

        // 1. Soft Neon Bloom Halo behind active LED column
        val bloomTopY = (baselineY - litHeightPx - 4.dp.toPx()).coerceAtLeast(0f)
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    baseColor.copy(alpha = (0.30f * magnitude).coerceIn(0.03f, 0.30f)),
                    baseColor.copy(alpha = (0.12f * magnitude).coerceIn(0.02f, 0.14f)),
                    Color.Transparent
                ),
                startY = bloomTopY,
                endY = baselineY
            ),
            topLeft = Offset(x - 2.dp.toPx(), bloomTopY),
            size = Size(barWidthPx + 4.dp.toPx(), (baselineY - bloomTopY).coerceAtLeast(1f)),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )

        // 2. Stacked Rounded LED Blocks from baseline upwards (capped at 82% headroom)
        for (seg in 0 until litSegments) {
            val segBottom = baselineY - (seg * stepPx)
            val segTop = segBottom - segmentHeightPx
            if (segTop < 0f) break

            val heightRatio = (seg + 1).toFloat() / maxHeadroomSegments.toFloat()
            val blockColor = if (seg >= litSegments - 2 && magnitude > 0.28f) {
                lerp(baseColor, Color.White, 0.25f)
            } else {
                baseColor
            }

            if (heightRatio > 0.35f) {
                drawRoundRect(
                    color = baseColor.copy(alpha = 0.24f),
                    topLeft = Offset(x - 1.dp.toPx(), segTop - 0.8.dp.toPx()),
                    size = Size(barWidthPx + 2.dp.toPx(), segmentHeightPx + 1.6.dp.toPx()),
                    cornerRadius = cornerRadius
                )
            }

            drawRoundRect(
                color = blockColor.copy(alpha = (0.74f + 0.26f * heightRatio).coerceIn(0.74f, 1f)),
                topLeft = Offset(x, segTop),
                size = Size(barWidthPx, segmentHeightPx),
                cornerRadius = cornerRadius
            )
        }

        // 3. Dynamic Peak Hold Cap
        if (currentPeak > 0.10f) {
            val capIndex = (peakSegment - 1).coerceIn(0, maxHeadroomSegments - 1)
            val capTop = (baselineY - ((capIndex + 1) * stepPx) + segmentGapPx).coerceAtLeast(0f)
            val capColor = lerp(baseColor, Color.White, 0.55f)

            drawRoundRect(
                color = baseColor.copy(alpha = 0.42f),
                topLeft = Offset(x - 1.5.dp.toPx(), capTop - 1.dp.toPx()),
                size = Size(barWidthPx + 3.dp.toPx(), segmentHeightPx + 2.dp.toPx()),
                cornerRadius = cornerRadius
            )
            drawRoundRect(
                color = capColor,
                topLeft = Offset(x, capTop),
                size = Size(barWidthPx, segmentHeightPx),
                cornerRadius = cornerRadius
            )
        }

        // 4. Subtle Mirror Floor Reflection below baseline
        val reflectionSegCount = ((litSegments * 0.35f).roundToInt()).coerceIn(1, reflectionSegmentsMax)
        val reflStartY = baselineY + reflectionGapPx
        for (rSeg in 0 until reflectionSegCount) {
            val rTop = reflStartY + (rSeg * stepPx)
            if (rTop + segmentHeightPx > canvasHeight) break

            val fadeProgress = (rSeg + 1).toFloat() / reflectionSegmentsMax.toFloat()
            val reflAlpha = ((1f - fadeProgress).pow(1.7f) * (0.28f * magnitude + 0.04f)).coerceIn(0f, 0.28f)

            drawRoundRect(
                color = baseColor.copy(alpha = reflAlpha),
                topLeft = Offset(x, rTop),
                size = Size(barWidthPx, segmentHeightPx),
                cornerRadius = cornerRadius
            )
        }
    }
}

private fun DrawScope.drawAuroraWave(
    magnitudes: List<Float>,
    phase: Float,
    maxRatio: Float
) {
    val baselineY = size.height - 6.dp.toPx()
    val maxWaveHeight = baselineY * maxRatio

    // Partition 36 FFT bands into Low, Mid, High slices
    val lowSlice = magnitudes.subList(0, 12.coerceAtMost(magnitudes.size))
    val midSlice = magnitudes.subList(12.coerceAtMost(magnitudes.size), 24.coerceAtMost(magnitudes.size))
    val highSlice = magnitudes.subList(24.coerceAtMost(magnitudes.size), magnitudes.size)

    // Draw back-to-front: Neon Purple (Mid) -> Magenta (High) -> Electric Cyan (Low)
    drawSingleAuroraRibbon(
        bandSlice = midSlice,
        color = Color(0xFF9C47FC),
        baselineY = baselineY,
        maxWaveHeight = maxWaveHeight,
        phase = phase + 1.9f,
        phaseCycles = 2.4f,
        heightWeight = 0.92f
    )
    drawSingleAuroraRibbon(
        bandSlice = highSlice,
        color = Color(0xFFFF2A85),
        baselineY = baselineY,
        maxWaveHeight = maxWaveHeight,
        phase = phase + 3.8f,
        phaseCycles = 3.1f,
        heightWeight = 0.85f
    )
    drawSingleAuroraRibbon(
        bandSlice = lowSlice,
        color = Color(0xFF00F0FF),
        baselineY = baselineY,
        maxWaveHeight = maxWaveHeight,
        phase = phase,
        phaseCycles = 1.8f,
        heightWeight = 1.0f
    )
}

private fun DrawScope.drawSingleAuroraRibbon(
    bandSlice: List<Float>,
    color: Color,
    baselineY: Float,
    maxWaveHeight: Float,
    phase: Float,
    phaseCycles: Float,
    heightWeight: Float
) {
    if (bandSlice.isEmpty()) return

    val sampleCount = 18
    val points = ArrayList<Offset>(sampleCount + 2)
    points.add(Offset(0f, baselineY))

    for (step in 0 until sampleCount) {
        val xNorm = step.toFloat() / (sampleCount - 1).toFloat()
        val x = xNorm * size.width

        // Smooth edge envelope tapers cleanly at left/right boundaries
        val edgeEnvelope = sin(xNorm * PI).toFloat().pow(0.55f)

        // Interpolate band energy smoothly along width
        val bandPos = xNorm * (bandSlice.size - 1)
        val idx0 = bandPos.toInt().coerceIn(0, bandSlice.size - 1)
        val idx1 = (idx0 + 1).coerceIn(0, bandSlice.size - 1)
        val frac = bandPos - idx0
        val energy = bandSlice[idx0] * (1f - frac) + bandSlice[idx1] * frac

        // Subtle organic liquid ripple modulation
        val ripple = 0.86f + 0.14f * sin(xNorm * phaseCycles * PI.toFloat() * 2f + phase)
        val amplitude = (energy * heightWeight * ripple * edgeEnvelope).coerceIn(0.02f, 1.0f)

        val y = (baselineY - amplitude * maxWaveHeight).coerceAtLeast(baselineY - maxWaveHeight)
        points.add(Offset(x, y))
    }
    points.add(Offset(size.width, baselineY))

    val strokePath = Path().apply {
        moveTo(points[0].x, points[0].y)
        var prev = points[0]
        for (j in 1 until points.size) {
            val curr = points[j]
            val midX = (prev.x + curr.x) / 2f
            val midY = (prev.y + curr.y) / 2f
            quadraticTo(prev.x, prev.y, midX, midY)
            prev = curr
        }
        lineTo(points.last().x, points.last().y)
    }

    val fillPath = Path().apply {
        addPath(strokePath)
        lineTo(size.width, baselineY)
        lineTo(0f, baselineY)
        close()
    }

    // Soft vertical gradient ribbon fill
    drawPath(
        path = fillPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                color.copy(alpha = 0.30f),
                color.copy(alpha = 0.08f),
                Color.Transparent
            ),
            startY = baselineY - maxWaveHeight,
            endY = baselineY
        )
    )

    // Outer neon bloom stroke
    drawPath(
        path = strokePath,
        color = color.copy(alpha = 0.24f),
        style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // Crisp bright ribbon crest
    drawPath(
        path = strokePath,
        color = color.copy(alpha = 0.92f),
        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawCyberPulse(
    magnitudes: List<Float>,
    peakDots: FloatArray,
    peakVelocities: FloatArray,
    barSpacing: Dp,
    maxRatio: Float
) {
    val count = magnitudes.size
    val spacingPx = barSpacing.toPx()
    val totalSpacing = spacingPx * (count - 1)
    val slotWidthPx = ((size.width - totalSpacing) / count).coerceAtLeast(3f)
    val barWidthPx = (slotWidthPx * 0.56f).coerceIn(2.2.dp.toPx(), 6.dp.toPx())
    val barOffsetInSlot = (slotWidthPx - barWidthPx) / 2f

    val baselineY = size.height - 6.dp.toPx()
    val cyan = Color(0xFF00F0FF)
    val purple = Color(0xFF9C47FC)
    val deepViolet = Color(0xFF7A14F3)

    val barBrush = Brush.verticalGradient(
        colors = listOf(
            cyan,
            purple,
            deepViolet.copy(alpha = 0.35f)
        ),
        startY = baselineY * (1f - maxRatio),
        endY = baselineY
    )

    // Subtle glowing floor line
    drawLine(
        brush = Brush.horizontalGradient(listOf(purple.copy(alpha = 0.25f), cyan.copy(alpha = 0.5f), purple.copy(alpha = 0.25f))),
        start = Offset(0f, baselineY),
        end = Offset(size.width, baselineY),
        strokeWidth = 1.dp.toPx()
    )

    for (i in 0 until count) {
        val magnitude = magnitudes[i].coerceIn(0.03f, maxRatio)

        // Update gravity-based peak-hold dot
        if (magnitude >= peakDots[i]) {
            peakDots[i] = magnitude
            peakVelocities[i] = 0f
        } else {
            peakVelocities[i] = (peakVelocities[i] + 0.0014f).coerceAtMost(0.035f)
            peakDots[i] = (peakDots[i] - peakVelocities[i]).coerceAtLeast(magnitude)
        }

        val x = i * (slotWidthPx + spacingPx) + barOffsetInSlot
        val barHeight = (magnitude * baselineY).coerceAtLeast(4.dp.toPx())
        val topY = (baselineY - barHeight).coerceAtLeast(baselineY * (1f - maxRatio))

        // Outer neon pulse halo
        drawRoundRect(
            color = cyan.copy(alpha = (0.20f * magnitude).coerceIn(0.02f, 0.20f)),
            topLeft = Offset(x - 1.5.dp.toPx(), topY - 1.dp.toPx()),
            size = Size(barWidthPx + 3.dp.toPx(), barHeight + 1.dp.toPx()),
            cornerRadius = CornerRadius(barWidthPx, barWidthPx)
        )

        // Sleek rounded gradient bar
        drawRoundRect(
            brush = barBrush,
            topLeft = Offset(x, topY),
            size = Size(barWidthPx, barHeight),
            cornerRadius = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)
        )

        // Glowing floating peak-hold dot
        val dotCenterX = x + barWidthPx / 2f
        val dotY = (baselineY - (peakDots[i] * baselineY) - 4.dp.toPx())
            .coerceIn(baselineY * (1f - maxRatio) - 4.dp.toPx(), baselineY - 3.dp.toPx())

        drawCircle(
            color = cyan.copy(alpha = 0.42f),
            radius = (barWidthPx * 0.95f).coerceAtMost(4.5.dp.toPx()),
            center = Offset(dotCenterX, dotY)
        )
        drawCircle(
            color = Color.White,
            radius = (barWidthPx * 0.50f).coerceAtLeast(1.8.dp.toPx()),
            center = Offset(dotCenterX, dotY)
        )
    }
}
