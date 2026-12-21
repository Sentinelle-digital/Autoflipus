package com.sentinelledigital.autoflip.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sentinelledigital.autoflip.ui.theme.BrandOrange
import com.sentinelledigital.autoflip.ui.theme.BrandOrangeLight
import com.sentinelledigital.autoflip.ui.theme.MojitoGreen
import com.sentinelledigital.autoflip.ui.theme.MojitoLime
import com.sentinelledigital.autoflip.ui.theme.SpaceGroteskFontFamily
import com.sentinelledigital.autoflip.ui.theme.TerminalCard
import com.sentinelledigital.autoflip.ui.theme.TerminalObsidian
import com.sentinelledigital.autoflip.ui.theme.TerminalSurface
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import kotlin.math.cos
import kotlinx.coroutines.launch
import kotlin.math.sin

/** Near-black canvas with two slowly drifting glows (mojito + brand orange) that the glass cards sit on. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val drift = rememberInfiniteTransition(label = "aurora")
    val phase by drift.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing)),
        label = "auroraPhase"
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(TerminalObsidian)
            .drawBehind {
                val w = size.width
                val h = size.height
                val r = maxOf(w, h)
                drawGlow(Offset(w * (0.15f + 0.08f * cos(phase)), h * (0.08f + 0.05f * sin(phase))), r * 0.75f, MojitoGreen.copy(alpha = 0.20f))
                drawGlow(Offset(w * (0.95f - 0.07f * sin(phase)), h * (0.55f + 0.06f * cos(phase))), r * 0.6f, BrandOrange.copy(alpha = 0.10f))
                drawGlow(Offset(w * (0.3f + 0.1f * sin(phase)), h * 1.02f), r * 0.6f, MojitoLime.copy(alpha = 0.07f))
            },
        content = content
    )
}

private fun DrawScope.drawGlow(center: Offset, radius: Float, color: Color) {
    drawCircle(
        brush = Brush.radialGradient(listOf(color, Color.Transparent), center = center, radius = radius),
        radius = radius,
        center = center
    )
}

/**
 * Thick frosted glass, built in layers so cards have real depth instead of a flat tint:
 * coloured soft shadow, translucent body, beveled thick edge, inner top highlight and a
 * diagonal specular reflection.
 */
fun Modifier.glassSurface(
    shape: Shape = RoundedCornerShape(24.dp),
    tint: Color = Color.White,
    strength: Float = 1f
): Modifier = this
    .shadow(
        elevation = 10.dp,
        shape = shape,
        clip = false,
        ambientColor = Color.Black,
        spotColor = Color.Black.copy(alpha = 0.35f)
    )
    .clip(shape)
    .background(
        Brush.verticalGradient(
            listOf(
                // Dark, nearly opaque body: a light tint only warms the top edge.
                tint.copy(alpha = 0.07f * strength).compositeOver(TerminalCard),
                TerminalCard,
                TerminalSurface
            )
        )
    )
    .drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val innerRim = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.16f * strength),
                Color.White.copy(alpha = 0.03f),
                Color.Black.copy(alpha = 0.30f)
            ),
            startY = 0f,
            endY = size.height
        )
        val bevel = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.07f * strength),
                Color.Transparent,
                MojitoGreen.copy(alpha = 0.08f * strength),
                Color.Transparent
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        )
        val reflection = Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = 0.05f * strength),
                Color.Transparent
            ),
            start = Offset(size.width * 0.05f, 0f),
            end = Offset(size.width * 0.55f, size.height * 0.65f)
        )
        onDrawWithContent {
            drawContent()
            drawOutline(outline, brush = reflection)
            drawOutline(outline, brush = bevel, style = Stroke(width = 2.dp.toPx()))
            drawOutline(outline, brush = innerRim, style = Stroke(width = 1.2.dp.toPx()))
        }
    }
    .border(
        width = 1.dp,
        brush = Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.18f * strength),
                Color.White.copy(alpha = 0.05f),
                MojitoGreen.copy(alpha = 0.14f * strength)
            )
        ),
        shape = shape
    )

/** Animated specular sweep drawn inside an already-clipped glass card. [progress] goes from 0 to 1. */
fun Modifier.glassSheen(progress: Float, strength: Float = 0.06f): Modifier = drawWithCache {
    val x = -size.width * 0.6f + progress * size.width * 2.1f
    val brush = Brush.linearGradient(
        colors = listOf(Color.Transparent, Color.White.copy(alpha = strength), Color.Transparent),
        start = Offset(x, 0f),
        end = Offset(x + size.width * 0.45f, size.height * 0.6f)
    )
    onDrawWithContent {
        drawContent()
        drawRect(brush = brush)
    }
}

/** Scroll-triggered entrance (fade + rise + slight scale), replayed each time an item enters a lazy list. */
fun Modifier.revealOnAppear(delayMs: Int = 0): Modifier = composed {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (delayMs > 0) kotlinx.coroutines.delay(delayMs.toLong())
        progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow))
    }
    graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 48.dp.toPx()
        val s = 0.96f + 0.04f * p
        scaleX = s
        scaleY = s
    }
}

/**
 * The AutoFlip mark redrawn for dark backgrounds: two "flip" arrows orbit the wordmark,
 * "Auto" in white and "Flip" in the brand orange gradient.
 * [orbit] slides both arrows along their ellipse (degrees) and [reveal] (0..1) draws them in,
 * so the ellipse keeps its shape whatever the animation.
 */
@Composable
fun AutoFlipLogo(modifier: Modifier = Modifier, height: Dp = 40.dp, orbit: Float = 0f, reveal: Float = 1f) {
    Box(modifier = modifier.height(height).aspectRatio(2.1f), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) { drawFlipArrows(size, orbit, reveal) }
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = TextPrimary)) { append("Auto") }
                withStyle(SpanStyle(brush = Brush.verticalGradient(listOf(BrandOrangeLight, BrandOrange)))) { append("Flip") }
            },
            style = TextStyle(
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontStyle = FontStyle.Italic,
                fontSize = (height.value * 0.38f).sp,
                letterSpacing = (-0.02f * height.value).sp
            ),
            maxLines = 1
        )
    }
}

private fun DrawScope.drawFlipArrows(size: Size, orbit: Float, reveal: Float) {
    if (reveal <= 0f) return
    val stroke = size.height * 0.075f
    val arcSize = Size(size.width * 0.80f, size.height - stroke * 2.2f)
    val topLeft = Offset((size.width - arcSize.width) / 2, stroke * 1.1f)
    val brush = Brush.linearGradient(listOf(BrandOrangeLight, BrandOrange), start = Offset.Zero, end = Offset(size.width, size.height))
    val sweep = 108f * reveal.coerceIn(0f, 1f)
    // Upper arrow travels over the word towards the right, lower arrow under it towards the left.
    for (start in listOf(214f, 34f)) {
        val from = start + orbit
        drawArc(brush, startAngle = from, sweepAngle = sweep, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        drawArrowHead(from + sweep, arcSize, topLeft, stroke, brush)
    }
}

private fun DrawScope.drawArrowHead(angleDeg: Float, arcSize: Size, topLeft: Offset, stroke: Float, brush: Brush) {
    val rad = Math.toRadians(angleDeg.toDouble())
    val rx = arcSize.width / 2
    val ry = arcSize.height / 2
    val tip = Offset(topLeft.x + rx + rx * cos(rad).toFloat(), topLeft.y + ry + ry * sin(rad).toFloat())
    // Unit tangent of the ellipse in the direction of travel (increasing angle).
    val tx = -rx * sin(rad).toFloat()
    val ty = ry * cos(rad).toFloat()
    val len = kotlin.math.sqrt(tx * tx + ty * ty).coerceAtLeast(1f)
    val dx = tx / len
    val dy = ty / len
    val head = stroke * 2.1f
    val path = Path().apply {
        moveTo(tip.x + dx * head * 1.1f, tip.y + dy * head * 1.1f)
        lineTo(tip.x - dy * head, tip.y + dx * head)
        lineTo(tip.x + dy * head, tip.y - dx * head)
        close()
    }
    drawPath(path, brush)
}

/** Launch intro: the logo springs in while its arrows do one full flip, then the whole thing fades out. */
@Composable
fun AutoFlipIntro(onFinished: () -> Unit) {
    val scale = remember { Animatable(0.6f) }
    val flip = remember { Animatable(-180f) }
    val reveal = remember { Animatable(0f) }
    val alpha = remember { Animatable(1f) }
    val tagline = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.coroutineScope {
            launch { scale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)) }
            launch { flip.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessVeryLow)) }
            launch { kotlinx.coroutines.delay(250); reveal.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
            launch { kotlinx.coroutines.delay(500); tagline.animateTo(1f, tween(500)) }
        }
        kotlinx.coroutines.delay(350)
        alpha.animateTo(0f, tween(380))
        onFinished()
    }
    AuroraBackground(modifier = Modifier.graphicsLayer { this.alpha = alpha.value }) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            AutoFlipLogo(
                height = 120.dp,
                reveal = reveal.value,
                modifier = Modifier.graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    rotationY = flip.value
                    cameraDistance = 12f * density
                }
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = "Trouve. Calcule. Revends.",
                style = TextStyle(fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Medium, fontSize = 15.sp, letterSpacing = 0.4.sp),
                color = TextSecondary,
                modifier = Modifier.graphicsLayer {
                    this.alpha = tagline.value
                    translationY = (1f - tagline.value) * 12.dp.toPx()
                }
            )
            Spacer(Modifier.width(1.dp))
        }
    }
}
