package com.zepinto.peta

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Colours of the party look. */
object Palette {
    val Ink = Color(0xFF140B2E)
    val Violet = Color(0xFF2D1B69)
    val Grape = Color(0xFF4B2A9B)
    val Pink = Color(0xFFFF5C8A)
    val Aqua = Color(0xFF5CE1E6)
    val Sun = Color(0xFFFFD166)
    val Mint = Color(0xFF6EE7B7)
    val Lilac = Color(0xFFB69CFF)
    val Coral = Color(0xFFFF8A5C)

    val avatars = listOf(Pink, Aqua, Sun, Mint, Lilac, Coral)
    fun avatar(index: Int) = avatars[index % avatars.size]
}

fun Color.lighten(f: Float) = lerp(this, Color.White, f)
fun Color.darken(f: Float) = lerp(this, Color.Black, f)

val Pill = RoundedCornerShape(50)
val Soft = RoundedCornerShape(22.dp)

/** Fredoka (SIL Open Font License, see licenses/): one variable font file, used at four weights. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun fredoka(weight: Int) = Font(
    R.font.fredoka,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Fredoka = FontFamily(fredoka(400), fredoka(500), fredoka(600), fredoka(700))

val AppTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = Fredoka),
        displayMedium = displayMedium.copy(fontFamily = Fredoka),
        displaySmall = displaySmall.copy(fontFamily = Fredoka),
        headlineLarge = headlineLarge.copy(fontFamily = Fredoka),
        headlineMedium = headlineMedium.copy(fontFamily = Fredoka),
        headlineSmall = headlineSmall.copy(fontFamily = Fredoka),
        titleLarge = titleLarge.copy(fontFamily = Fredoka),
        titleMedium = titleMedium.copy(fontFamily = Fredoka),
        titleSmall = titleSmall.copy(fontFamily = Fredoka),
        bodyLarge = bodyLarge.copy(fontFamily = Fredoka),
        bodyMedium = bodyMedium.copy(fontFamily = Fredoka),
        bodySmall = bodySmall.copy(fontFamily = Fredoka),
        labelLarge = labelLarge.copy(fontFamily = Fredoka),
        labelMedium = labelMedium.copy(fontFamily = Fredoka),
        labelSmall = labelSmall.copy(fontFamily = Fredoka),
    )
}

/** Seconds since this composable entered the screen, updated every frame. Read it while drawing, not while composing. */
@Composable
fun rememberTime(): State<Float> {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time.floatValue = (it - start) / 1e9f }
    }
    return time
}

private class Orb(val color: Color, val x: Float, val y: Float, val r: Float, val speed: Float, val phase: Float, val depth: Float)
private class Star(val x: Float, val y: Float, val r: Float, val speed: Float, val phase: Float)

/**
 * The room behind every screen: a deep indigo gradient with slowly drifting lights and a few twinkling stars.
 * The lights shift a little when the phone is tilted. It draws in its own layer, so it never redraws the screen above it.
 */
@Composable
fun Backdrop(modifier: Modifier = Modifier) {
    val time = rememberTime()
    val tilt = LocalTilt.current
    val orbs = remember {
        listOf(
            Orb(Palette.Pink, 0.95f, 0.06f, 0.62f, 0.21f, 0.0f, 28f),
            Orb(Palette.Aqua, 0.02f, 0.97f, 0.66f, 0.17f, 1.7f, 36f),
            Orb(Palette.Lilac, 0.10f, 0.30f, 0.34f, 0.26f, 3.1f, 18f),
            Orb(Palette.Sun, 0.92f, 0.66f, 0.26f, 0.31f, 4.4f, 46f),
        )
    }
    val stars = remember {
        val rng = Random(7)
        List(34) { Star(rng.nextFloat(), rng.nextFloat(), 0.5f + rng.nextFloat() * 1.1f, 0.6f + rng.nextFloat() * 1.6f, rng.nextFloat() * 6.28f) }
    }
    Canvas(modifier.graphicsLayer()) {
        val t = time.value
        val lean = tilt.value
        drawRect(Brush.verticalGradient(listOf(Palette.Ink, Palette.Violet)))
        orbs.forEach { o ->
            val radius = size.width * o.r
            val centre = Offset(
                size.width * (o.x + 0.05f * sin(t * o.speed + o.phase)) + lean.x * o.depth * density,
                size.height * (o.y + 0.03f * sin(t * o.speed * 1.3f + o.phase * 2f)) + lean.y * o.depth * density,
            )
            drawCircle(
                Brush.radialGradient(listOf(o.color.copy(alpha = 0.26f), o.color.copy(alpha = 0.10f), Color.Transparent), centre, radius),
                radius, centre,
            )
        }
        stars.forEach { s ->
            val twinkle = 0.5f + 0.5f * sin(t * s.speed + s.phase)
            drawCircle(
                Color.White.copy(alpha = 0.06f + 0.36f * twinkle),
                s.r * density,
                Offset(size.width * s.x + lean.x * 8f * density, size.height * s.y + lean.y * 8f * density),
            )
        }
    }
}

/** A player's token: a glossy ball in the player's colour with their initial, sitting on a darker rim. */
@Composable
fun Token(name: String, index: Int, size: Dp = 44.dp, modifier: Modifier = Modifier, color: Color = Palette.avatar(index)) {
    Box(
        modifier
            .size(size)
            .drawBehind {
                val s = this.size.minDimension
                val lip = s * 0.07f
                val r = (s - lip) / 2f
                val c = Offset(s / 2f, r)
                drawCircle(color.darken(0.45f), r, c + Offset(0f, lip))
                drawCircle(
                    Brush.radialGradient(
                        listOf(color.lighten(0.55f), color, color.darken(0.22f)),
                        center = c + Offset(-r * 0.35f, -r * 0.4f),
                        radius = r * 1.7f,
                    ),
                    r, c,
                )
                drawOval(
                    Color.White.copy(alpha = 0.45f),
                    topLeft = c + Offset(-r * 0.62f, -r * 0.78f),
                    size = Size(r * 0.62f, r * 0.34f),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.firstOrNull()?.uppercase() ?: "?",
            color = Palette.Ink,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.44f).sp,
            modifier = Modifier.graphicsLayer { translationY = -this.size.height * 0.05f },
        )
    }
}

/** A frosted panel that groups things on a screen. */
@Composable
fun Panel(modifier: Modifier = Modifier, tint: Color = Color.White, content: @Composable () -> Unit) {
    Box(
        modifier
            .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.13f), tint.copy(alpha = 0.06f))), Soft)
            .border(1.dp, Color.White.copy(alpha = 0.10f), Soft)
    ) { content() }
}

internal const val TWO_PI = (2 * PI).toFloat()
