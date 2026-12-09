package com.michaelconaway.sideline.ui.effects

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.michaelconaway.sideline.data.prefs.CelebrationStyle
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** One celebration to play: the scoring team's colors and the style. Each one gets a new id so it restarts. */
data class CelebrationShow(val colors: List<Color>, val style: CelebrationStyle, val id: Long = System.nanoTime()) {
    companion object {
        const val DURATION_SECONDS = 4.8f
    }
}

private data class Particle(val x: Float, val y: Float, val angle: Float, val speed: Float, val color: Color, val delay: Float, val spin: Float)

/** Draws a celebration over the screen for 4.8 seconds, then calls [onFinished]. Never takes touches. */
@Composable
fun CelebrationOverlay(show: CelebrationShow, onFinished: () -> Unit, modifier: Modifier = Modifier) {
    var t by remember(show.id) { mutableFloatStateOf(0f) }
    LaunchedEffect(show.id) {
        val start = withFrameMillis { it }
        while (t < CelebrationShow.DURATION_SECONDS) {
            t = (withFrameMillis { it } - start) / 1000f
        }
        onFinished()
    }
    val particles = remember(show.id) {
        val rnd = Random(show.id)
        val palette = show.colors.ifEmpty { listOf(Color.Red, Color.Blue) } + Color.White
        List(160) {
            Particle(
                x = rnd.nextFloat(), y = 0.15f + rnd.nextFloat() * 0.4f,
                angle = rnd.nextFloat() * 6.283f, speed = 0.4f + rnd.nextFloat(),
                color = palette[rnd.nextInt(palette.size)], delay = rnd.nextFloat() * 2.5f, spin = rnd.nextFloat() * 720f,
            )
        }
    }

    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val fade = ((CelebrationShow.DURATION_SECONDS - t) / 0.8f).coerceIn(0f, 1f)
        when (show.style) {
            CelebrationStyle.FIREWORKS -> {
                // Bursts at six points, each scattering its sparks outward and falling.
                particles.forEachIndexed { i, p ->
                    val burst = i % 6
                    val burstDelay = burst * 0.55f
                    val local = t - burstDelay
                    if (local < 0f || local > 1.8f) return@forEachIndexed
                    val cx = w * (0.15f + 0.7f * ((burst * 37) % 100) / 100f)
                    val cy = h * (0.15f + 0.3f * ((burst * 53) % 100) / 100f)
                    val r = local * p.speed * w * 0.28f
                    val pos = Offset(cx + cos(p.angle) * r, cy + sin(p.angle) * r + local * local * h * 0.06f)
                    drawCircle(p.color.copy(alpha = (1f - local / 1.8f) * fade), radius = 4f + 3f * (1 - local / 1.8f), center = pos)
                }
            }
            CelebrationStyle.CONFETTI -> particles.forEach { p ->
                val local = t - p.delay * 0.4f
                if (local < 0f) return@forEach
                val x = w * p.x + sin(local * 3 + p.angle) * 30f
                val y = -20f + local * h * 0.28f * p.speed
                rotate(p.spin * local, Offset(x, y)) {
                    drawRect(p.color.copy(alpha = fade), Offset(x - 6f, y - 3f), Size(12f, 6f))
                }
            }
            CelebrationStyle.SHOCKWAVE -> for (ring in 0 until 4) {
                val local = t - ring * 0.6f
                if (local < 0f || local > 2.2f) continue
                val color = show.colors.getOrElse(ring % show.colors.size.coerceAtLeast(1)) { Color.White }
                drawCircle(
                    color.copy(alpha = (1f - local / 2.2f) * fade),
                    radius = local / 2.2f * maxOf(w, h),
                    center = Offset(w / 2, h * 0.3f),
                    style = Stroke(width = 18f * (1f - local / 2.2f) + 2f),
                )
            }
            CelebrationStyle.SPOTLIGHT -> {
                val sweep = sin(t * 2.2f)
                show.colors.ifEmpty { listOf(Color.White) }.forEachIndexed { i, c ->
                    val origin = Offset(if (i % 2 == 0) 0f else w, h)
                    val target = Offset(w / 2 + sweep * w * 0.45f * (if (i % 2 == 0) 1 else -1), h * 0.2f)
                    drawLine(
                        Brush.linearGradient(listOf(c.copy(alpha = 0.55f * fade), Color.Transparent), origin, target),
                        origin, target, strokeWidth = w * 0.22f,
                    )
                }
            }
        }
    }
}
