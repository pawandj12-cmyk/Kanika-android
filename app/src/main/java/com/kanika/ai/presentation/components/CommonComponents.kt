package com.kanika.ai.presentation.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kanika.ai.R
import com.kanika.ai.domain.model.Candle
import com.kanika.ai.domain.model.KanikaThemePreset
import com.kanika.ai.presentation.theme.LocalKanikaTheme

@Composable
fun KanikaCard(
    modifier: Modifier = Modifier,
    highlightColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalKanikaTheme.current
    val borderColor = highlightColor ?: palette.cardBorder
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = palette.cardDark.copy(alpha = 0.92f)),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            content = content
        )
    }
}

@Composable
fun StatusPill(
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalKanikaTheme.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(palette.surfaceDark)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textPrimary
        )
    }
}

@Composable
fun SystemStatusRadarWidget(modifier: Modifier = Modifier) {
    val palette = LocalKanikaTheme.current
    val transition = rememberInfiniteTransition(label = "radar_sweep")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(4200, easing = LinearEasing)),
        label = "sweep"
    )

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(modifier = Modifier.size(44.dp)) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.minDimension / 2f
            drawCircle(color = palette.primaryAccent.copy(alpha = 0.35f), radius = r, center = c, style = Stroke(1.2.dp.toPx()))
            drawCircle(color = palette.primaryAccent.copy(alpha = 0.25f), radius = r * 0.62f, center = c, style = Stroke(1.dp.toPx()))
            drawLine(palette.primaryAccent.copy(alpha = 0.25f), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1f)
            drawLine(palette.primaryAccent.copy(alpha = 0.25f), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1f)
            rotate(sweep, pivot = c) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(Color.Transparent, palette.primaryAccent.copy(alpha = 0.55f))),
                    startAngle = 0f,
                    sweepAngle = 70f,
                    useCenter = true,
                    topLeft = Offset(c.x - r, c.y - r),
                    size = Size(r * 2f, r * 2f)
                )
            }
        }
        Text("STATUS", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = palette.textSecondary)
    }
}

@Composable
fun PowerCoreRingWidget(percentText: String = "100%", modifier: Modifier = Modifier) {
    val palette = LocalKanikaTheme.current
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(44.dp)) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension / 2f - 2.dp.toPx()
                drawCircle(
                    color = palette.primaryAccent,
                    radius = r,
                    center = c,
                    style = Stroke(
                        width = 3.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 5f), 0f)
                    )
                )
                drawCircle(
                    color = palette.secondaryAccent.copy(alpha = 0.35f),
                    radius = r * 0.72f,
                    center = c,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            Text(percentText, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = palette.textPrimary)
        }
        Text("CORE", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = palette.textSecondary)
    }
}

@Composable
fun CircularVoiceWaveButton(
    isListening: Boolean,
    isGenerating: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalKanikaTheme.current
    val transition = rememberInfiniteTransition(label = "voice_wave")
    val pulse by transition.animateFloat(
        initialValue = 0.7f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isListening) 420 else 1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wave_pulse"
    )
    val accent = if (isListening) palette.bearishRed else palette.primaryAccent

    Column(
        modifier = modifier.clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(74.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(74.dp)) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension / 2f
                // Radiating circular sound waves
                drawCircle(
                    color = accent.copy(alpha = 0.22f * pulse),
                    radius = r * 0.98f,
                    center = c,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawCircle(
                    color = accent.copy(alpha = 0.40f * pulse),
                    radius = r * 0.80f,
                    center = c,
                    style = Stroke(width = 1.8.dp.toPx())
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF2B303B), Color(0xFF101218))
                    ),
                    radius = r * 0.62f,
                    center = c
                )
                drawCircle(
                    color = accent.copy(alpha = 0.85f),
                    radius = r * 0.62f,
                    center = c,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
            Icon(
                imageVector = if (isGenerating) Icons.Default.Stop else Icons.Default.Mic,
                contentDescription = "Tap to speak or command KANIKA",
                tint = accent,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = if (isListening) "Listening..." else "Tap to speak or command KANIKA",
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textSecondary
        )
    }
}

@Composable
fun JarvisCoreOrb(
    isListening: Boolean,
    isGenerating: Boolean,
    isConnected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalKanikaTheme.current
    val transition = rememberInfiniteTransition(label = "kanika_core")
    val outerAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isGenerating || isListening) 2400 else 9000,
                easing = LinearEasing
            )
        ),
        label = "outer_angle"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.7f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isListening) 450 else 1300),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val coreColor = when {
        isListening -> palette.primaryAccent
        isGenerating -> palette.glowAccent
        isConnected -> palette.primaryAccent
        else -> palette.amberWarn
    }

    val statusText = when {
        isListening -> "VOICE LINK ACTIVE"
        isGenerating -> "NEURAL PROCESSING"
        isConnected -> "KANIKA CORE ONLINE"
        else -> "KANIKA COGNITIVE CORE • STANDBY"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (palette.preset == KanikaThemePreset.ULTRON_CRIMSON) {
            // Exact user-approved HUD image integrated cleanly as interactive core
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(
                        width = if (isListening || isGenerating) 1.8.dp else 1.dp,
                        color = coreColor.copy(alpha = 0.7f * pulse),
                        shape = RoundedCornerShape(16.dp)
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.kanika_hud_backdrop),
                    contentDescription = "KANIKA HUD Interface",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            // Cyan Arc-Reactor or Emerald Bio-Digital Plasma Core for alternate inside themes
            Box(
                modifier = Modifier.size(152.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(152.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxR = size.minDimension / 2f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(coreColor.copy(alpha = 0.30f * pulse), Color.Transparent),
                            center = center,
                            radius = maxR
                        ),
                        radius = maxR,
                        center = center
                    )
                    rotate(outerAngle, pivot = center) {
                        drawCircle(
                            color = coreColor.copy(alpha = 0.85f),
                            radius = maxR * 0.88f,
                            center = center,
                            style = Stroke(
                                width = 2.6.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(26f, 12f, 8f, 12f), 0f),
                                cap = StrokeCap.Round
                            )
                        )
                    }
                    drawCircle(
                        color = palette.secondaryAccent.copy(alpha = 0.7f),
                        radius = maxR * 0.64f,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = coreColor.copy(alpha = 0.25f * pulse),
                        radius = maxR * 0.42f,
                        center = center
                    )
                }
                Text(
                    text = if (isListening) "MIC" else "KANIKA",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = palette.textPrimary,
                    letterSpacing = 1.4.sp
                )
            }
        }

        Text(
            text = statusText,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp,
            color = coreColor,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
fun DemoModeBanner(sourceName: String) {
    val palette = LocalKanikaTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        palette.amberWarn.copy(alpha = 0.22f),
                        palette.cardDark
                    )
                )
            )
            .border(1.dp, palette.amberWarn.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "DEMO MODE ACTIVE",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = palette.amberWarn
            )
            Text(
                text = "$sourceName — Simulated prices only. Add Market API key in Settings for live data.",
                fontSize = 11.sp,
                color = palette.textSecondary
            )
        }
    }
}

@Composable
fun CandlestickAndVolumeChart(
    candles: List<Candle>,
    modifier: Modifier = Modifier
) {
    val palette = LocalKanikaTheme.current
    val visible = candles.takeLast(45)
    if (visible.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(220.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("No candle data available", color = palette.textSecondary)
        }
        return
    }

    val minPrice = visible.minOf { it.low }
    val maxPrice = visible.maxOf { it.high }
    val priceRange = (maxPrice - minPrice).coerceAtLeast(0.01)
    val maxVol = visible.maxOf { it.volume }.coerceAtLeast(1L).toFloat()

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.background)
                .padding(8.dp)
        ) {
            val w = size.width
            val h = size.height
            val slotW = w / visible.size
            val bodyW = (slotW * 0.62f).coerceAtLeast(2f)

            for (g in 1..3) {
                val gy = h * g / 4f
                drawLine(
                    color = palette.cardBorder.copy(alpha = 0.5f),
                    start = Offset(0f, gy),
                    end = Offset(w, gy),
                    strokeWidth = 1f
                )
            }

            visible.forEachIndexed { idx, c ->
                val cx = idx * slotW + slotW / 2f
                val isBull = c.close >= c.open
                val col = if (isBull) palette.bullishGreen else palette.bearishRed

                val highY = h - (((c.high - minPrice) / priceRange).toFloat() * h)
                val lowY = h - (((c.low - minPrice) / priceRange).toFloat() * h)
                val openY = h - (((c.open - minPrice) / priceRange).toFloat() * h)
                val closeY = h - (((c.close - minPrice) / priceRange).toFloat() * h)

                drawLine(
                    color = col,
                    start = Offset(cx, highY),
                    end = Offset(cx, lowY),
                    strokeWidth = 1.6f
                )

                val topY = minOf(openY, closeY)
                val bodyH = kotlin.math.abs(closeY - openY).coerceAtLeast(2f)
                drawRect(
                    color = col,
                    topLeft = Offset(cx - bodyW / 2f, topY),
                    size = Size(bodyW, bodyH)
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.background)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            val w = size.width
            val h = size.height
            val slotW = w / visible.size
            val barW = (slotW * 0.62f).coerceAtLeast(2f)

            visible.forEachIndexed { idx, c ->
                val cx = idx * slotW + slotW / 2f
                val barH = (c.volume.toFloat() / maxVol) * h
                val col = if (c.close >= c.open) {
                    palette.bullishGreen.copy(alpha = 0.6f)
                } else {
                    palette.bearishRed.copy(alpha = 0.6f)
                }
                drawRect(
                    color = col,
                    topLeft = Offset(cx - barW / 2f, h - barH),
                    size = Size(barW, barH)
                )
            }
        }
    }
}
