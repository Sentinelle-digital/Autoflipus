package com.sentinelledigital.autoflip.ui.components

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import com.sentinelledigital.autoflip.R
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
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
import com.sentinelledigital.autoflip.ui.i18n.Text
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

/** Flat near-black canvas with one very soft green glow at the top, for a calm premium dashboard look. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(com.sentinelledigital.autoflip.ui.theme.Background)
            .drawBehind {
                val w = size.width
                val h = size.height
                val r = maxOf(w, h)
                drawGlow(Offset(w * 0.85f, h * 0.02f), r * 0.55f, com.sentinelledigital.autoflip.ui.theme.Primary.copy(alpha = 0.06f))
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
 * Clean premium surface: solid dark card, hairline border, soft corners, no shadow or reflection.
 */
fun Modifier.glassSurface(
    shape: Shape = RoundedCornerShape(18.dp),
    tint: Color = Color.White,
    strength: Float = 1f
): Modifier = this
    .clip(shape)
    .background(com.sentinelledigital.autoflip.ui.theme.Surface)
    .border(1.dp, com.sentinelledigital.autoflip.ui.theme.Border, shape)

/** Kept for callers; the clean design system does not draw specular sweeps anymore. */
fun Modifier.glassSheen(progress: Float, strength: Float = 0.06f): Modifier = this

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
 * The Flipus logo (official artwork). On dark backgrounds the silver version, on light
 * backgrounds the dark one. No other logo is drawn anywhere in the app.
 */
@Composable
fun FlipusLogo(modifier: Modifier = Modifier, height: Dp = 40.dp, onLightBackground: Boolean = false) {
    val painter = painterResource(if (onLightBackground) R.drawable.flipus_logo_dark else R.drawable.flipus_logo_light)
    val ratio = painter.intrinsicSize.let { if (it.height > 0f && it.width > 0f) it.width / it.height else 2.06f }
    Image(
        painter = painter,
        contentDescription = "Flipus",
        contentScale = ContentScale.Fit,
        modifier = modifier.height(height).aspectRatio(ratio)
    )
}

/**
 * Animated Flipus logo (silver artwork, dark backgrounds): the car and wordmark slide in,
 * the green arrow shoots up from its tail to its tip, then a light reflection sweeps across.
 * With [animate] false the logo is shown complete and only the reflection plays.
 * [shineEveryMs] > 0 repeats the reflection.
 */
@Composable
fun FlipusAnimatedLogo(
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    animate: Boolean = true,
    shineEveryMs: Long = 0L
) {
    val car = remember { Animatable(if (animate) 0f else 1f) }
    val arrow = remember { Animatable(if (animate) 0f else 1f) }
    val shine = remember { Animatable(0f) }
    LaunchedEffect(animate) {
        kotlinx.coroutines.coroutineScope {
            launch { car.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
            launch {
                kotlinx.coroutines.delay(if (animate) 380 else 0)
                arrow.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
            }
        }
        do {
            shine.snapTo(0f)
            shine.animateTo(1f, tween(900, easing = LinearEasing))
            if (shineEveryMs > 0) kotlinx.coroutines.delay(shineEveryMs)
        } while (shineEveryMs > 0)
    }
    val base = painterResource(R.drawable.flipus_logo_light_base)
    val arrowPainter = painterResource(R.drawable.flipus_logo_light_arrow)
    val ratio = base.intrinsicSize.let { if (it.height > 0f && it.width > 0f) it.width / it.height else 2.06f }
    Box(
        modifier = modifier
            .height(height)
            .aspectRatio(ratio)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val p = shine.value
                if (p in 0.001f..0.999f) {
                    // Diagonal light band, drawn only over the logo pixels (SrcAtop).
                    val band = size.width * 0.22f
                    val x = -band + (size.width + band * 2) * p
                    drawRect(
                        brush = Brush.linearGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent),
                            start = Offset(x - band, 0f),
                            end = Offset(x + band, size.height)
                        ),
                        blendMode = BlendMode.SrcAtop
                    )
                }
            }
            .semantics { contentDescription = "Flipus" }
    ) {
        Image(
            painter = base,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = car.value
                    translationX = (1f - car.value) * -0.18f * size.width
                }
        )
        Image(
            painter = arrowPainter,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = (arrow.value * 1.6f).coerceAtMost(1f)
                    translationY = (1f - arrow.value) * 0.06f * size.height
                }
                .drawWithContent {
                    // Reveal from the tail (bottom left) to the tip (top right).
                    val from = size.width * 0.47f
                    clipRect(right = from + (size.width - from) * arrow.value, top = size.height * (1f - arrow.value) * 0.9f) {
                        this@drawWithContent.drawContent()
                    }
                }
        )
    }
}

/** Launch intro: the animated logo plays, the tagline rises, then everything fades out. */
@Composable
fun FlipusIntro(onFinished: () -> Unit) {
    val scale = remember { Animatable(0.85f) }
    val alpha = remember { Animatable(1f) }
    val tagline = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.coroutineScope {
            launch { scale.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow)) }
            launch { kotlinx.coroutines.delay(800); tagline.animateTo(1f, tween(450)) }
        }
        kotlinx.coroutines.delay(1100)
        alpha.animateTo(0f, tween(380))
        onFinished()
    }
    AuroraBackground(modifier = Modifier.graphicsLayer { this.alpha = alpha.value }) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            FlipusAnimatedLogo(
                height = 130.dp,
                modifier = Modifier.graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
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
