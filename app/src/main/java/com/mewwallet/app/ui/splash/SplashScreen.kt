package com.mewwallet.app.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.mewwallet.app.R
import com.mewwallet.app.domain.usecase.Mood
import com.mewwallet.app.ui.mascot.FloatingHearts
import com.mewwallet.app.ui.mascot.MewCat
import com.mewwallet.app.ui.theme.LocalExtra

/** About one second, and a tap skips it. */
@Composable
fun SplashScreen(done: () -> Unit) {
    val x = LocalExtra.current; val v = remember { Animatable(if (x.animate) 0f else 1f) }
    LaunchedEffect(Unit) { if (x.animate) { v.animateTo(1f, tween(550)); kotlinx.coroutines.delay(550) }; done() }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(x.heroStart, MaterialTheme.colorScheme.background))).clickable(onClick = done), contentAlignment = Alignment.Center) {
        FloatingHearts(Modifier.fillMaxSize())
        Column(Modifier.graphicsLayer { alpha = v.value; scaleX = .85f + .15f * v.value; scaleY = .85f + .15f * v.value }, horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.logo_mewwallet), null, Modifier.size(150.dp)); Spacer(Modifier.height(18.dp))
            Text("MewWallet", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground)
            if (x.sweet) Text("Made with love, just for Mew.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
        }
        MewCat(Mood.HAPPY, 92.dp, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 36.dp), disc = false)
    }
}
