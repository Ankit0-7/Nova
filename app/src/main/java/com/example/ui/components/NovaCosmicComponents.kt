package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.LocalNovaColors
import kotlin.math.sin
import kotlin.random.Random

private data class StarSpec(
    val xFraction: Float,
    val yFraction: Float,
    val radiusPx: Float,
    val phase: Float,
    val baseAlpha: Float,
)

@Composable
fun CosmicBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val novaColors = LocalNovaColors.current
    val bgColor = MaterialTheme.colorScheme.background
    val stars = remember {
        val rng = Random(42)
        List(44) {
            StarSpec(
                xFraction = rng.nextFloat(),
                yFraction = rng.nextFloat(),
                radiusPx = 1.2f + rng.nextFloat() * 2.2f,
                phase = rng.nextFloat() * 6.283f,
                baseAlpha = 0.18f + rng.nextFloat() * 0.45f,
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "star_twinkle")
    val twinkleTime by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.2831855f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "twinkle_phase",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .drawBehind {
                val blueAlpha = if (novaColors.isDark) 0.18f else 0.08f
                val purpleAlpha = if (novaColors.isDark) 0.18f else 0.07f

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(novaColors.glowPurple.copy(alpha = purpleAlpha), Color.Transparent),
                        center = Offset(size.width * 0.15f, size.height * 0.10f),
                        radius = size.maxDimension * 0.55f,
                    ),
                    center = Offset(size.width * 0.15f, size.height * 0.10f),
                    radius = size.maxDimension * 0.55f,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(novaColors.glowBlue.copy(alpha = blueAlpha), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.38f),
                        radius = size.maxDimension * 0.50f,
                    ),
                    center = Offset(size.width * 0.88f, size.height * 0.38f),
                    radius = size.maxDimension * 0.50f,
                )
                if (novaColors.isDark) {
                    stars.forEach { star ->
                        val pulse = 0.55f + 0.45f * sin(twinkleTime + star.phase)
                        drawCircle(
                            color = Color.White.copy(alpha = star.baseAlpha * pulse),
                            radius = star.radiusPx,
                            center = Offset(size.width * star.xFraction, size.height * star.yFraction),
                        )
                    }
                }
            },
    ) {
        content()
    }
}

@Composable
fun NovaOrbVisual(
    size: Dp,
    modifier: Modifier = Modifier,
    animatePulse: Boolean = true,
) {
    val novaColors = LocalNovaColors.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_nova_orb)
    } else {
        null
    }

    val pulseScale = if (animatePulse) {
        val transition = rememberInfiniteTransition(label = "orb_pulse")
        transition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.04f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "orb_scale",
        ).value
    } else {
        1f
    }

    Box(
        modifier = modifier.size(size + 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Soft ambient cosmic halo
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .scale(pulseScale),
        ) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        novaColors.glowPurple.copy(alpha = if (novaColors.isDark) 0.42f else 0.25f),
                        novaColors.glowBlue.copy(alpha = if (novaColors.isDark) 0.22f else 0.14f),
                        Color.Transparent,
                    ),
                ),
            )
        }

        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            novaColors.glowBlue.copy(alpha = 0.85f),
                            novaColors.glowPurple.copy(alpha = 0.85f),
                        ),
                    ),
                    shape = CircleShape,
                ),
        ) {
            AsyncImage(
                model = R.drawable.img_nova_orb,
                contentDescription = "NOVA cosmic orb emblem",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun NovaTypingIndicator(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "typing_dots")
    val dots = listOf(0, 180, 360).map { delayMs ->
        transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 600, delayMillis = delayMs),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dot_$delayMs",
        )
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        dots.forEachIndexed { idx, alphaState ->
            val color = if (idx == 1) secondary else primary
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .scale(0.8f + alphaState.value * 0.25f)
                    .clip(CircleShape)
                    .background(color.copy(alpha = alphaState.value)),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "NOVA is thinking…",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun FirebasePreviewBanner(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val novaColors = LocalNovaColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = novaColors.noticeBackground,
        border = BorderStroke(1.dp, novaColors.noticeBorder.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = if (compact) 8.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = "Preview mode info",
                tint = novaColors.noticeContent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = if (compact) {
                    stringResource(R.string.firebase_notice_short)
                } else {
                    stringResource(R.string.firebase_notice_banner)
                },
                style = MaterialTheme.typography.bodySmall,
                color = novaColors.noticeContent,
            )
        }
    }
}

@Composable
fun CreatorFooter(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(13.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.nova_creator_credit),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
