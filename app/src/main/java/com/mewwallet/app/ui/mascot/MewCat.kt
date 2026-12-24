package com.mewwallet.app.ui.mascot

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mewwallet.app.R
import com.mewwallet.app.domain.usecase.Mood
import com.mewwallet.app.ui.theme.LocalExtra
import com.mewwallet.app.ui.theme.MewColors
import com.mewwallet.app.ui.theme.t

fun Mood.drawable(): Int = when (this) {
    Mood.HAPPY -> R.drawable.mew_happy; Mood.SHOPPING -> R.drawable.mew_shopping; Mood.SAVING -> R.drawable.mew_saving; Mood.THINKING -> R.drawable.mew_thinking
    Mood.SLEEPY -> R.drawable.mew_sleepy; Mood.CELEBRATION -> R.drawable.mew_celebration; Mood.ENCOURAGING -> R.drawable.mew_encouraging; Mood.ERROR -> R.drawable.mew_error
}

/** Mew Cat. [breathe] adds a slow, small movement; it is off when animations are turned off in Settings. */
@Composable
fun MewCat(mood: Mood, size: Dp, modifier: Modifier = Modifier, breathe: Boolean = false, disc: Boolean = true) {
    val move = breathe && LocalExtra.current.animate
    val scale = if (move) {
        val tr = rememberInfiniteTransition(label = "cat")
        val v by tr.animateFloat(1f, 1.035f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "breathe"); v
    } else 1f
    Box(modifier.size(size).then(if (disc) Modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
        Image(painterResource(mood.drawable()), contentDescription = t("น้องเหมียว Mew Cat", "Mew Cat"), modifier = Modifier.size(if (disc) size * .86f else size).graphicsLayer { scaleY = scale; scaleX = 2f - scale })
    }
}

/** Pops in once, for "saved" and "done" moments. */
@Composable
fun PopCat(mood: Mood, size: Dp) {
    val animate = LocalExtra.current.animate
    val s = remember { Animatable(if (animate) .5f else 1f) }
    LaunchedEffect(Unit) { s.animateTo(1f, spring(dampingRatio = .45f, stiffness = 300f)) }
    MewCat(mood, size, Modifier.graphicsLayer { scaleX = s.value; scaleY = s.value })
}

fun DrawScope.heart(center: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(center.x, center.y + r * .8f)
        cubicTo(center.x - r * 1.4f, center.y - r * .1f, center.x - r * .8f, center.y - r * 1.1f, center.x, center.y - r * .4f)
        cubicTo(center.x + r * .8f, center.y - r * 1.1f, center.x + r * 1.4f, center.y - r * .1f, center.x, center.y + r * .8f)
        close()
    }
    drawPath(p, color)
}

@Composable
fun FloatingHearts(modifier: Modifier = Modifier, count: Int = 7) {
    if (!LocalExtra.current.animate) return
    val tr = rememberInfiniteTransition(label = "hearts")
    val v by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "rise")
    val colors = listOf(MewColors.Pink, MewColors.Lavender, MewColors.Gold)
    Canvas(modifier) {
        repeat(count) { i ->
            val p = (v + i * .37f) % 1f
            val x = size.width * ((i * .618f + .1f) % 1f) + kotlin.math.sin((p * 6.28f + i).toDouble()).toFloat() * 10.dp.toPx()
            heart(Offset(x, size.height * (1f - p)), (4 + i % 3 * 2).dp.toPx(), colors[i % 3].copy(alpha = (if (p < .2f) p * 5 else (1 - p) * 1.25f).coerceIn(0f, 1f) * .7f))
        }
    }
}

/** Mew Cat drops a coin into the box. Plays each time [trigger] changes. */
@Composable
fun CoinDrop(trigger: Int, size: Dp) {
    val animate = LocalExtra.current.animate
    val y = remember { Animatable(1f) }
    LaunchedEffect(trigger) { if (trigger > 0 && animate) { y.snapTo(0f); y.animateTo(1f, tween(700)) } }
    Box(Modifier.size(size)) {
        MewCat(Mood.SAVING, size, breathe = true)
        if (y.value < 1f) Canvas(Modifier.size(size)) {
            val c = Offset(this.size.width / 2, this.size.height * (.05f + .6f * y.value * y.value)); val r = this.size.width * .07f
            drawCircle(MewColors.Gold, r, c); heart(c, r * .55f, Color.White)
        }
    }
}
