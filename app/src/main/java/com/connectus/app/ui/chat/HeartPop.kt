package com.connectus.app.ui.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Double-tapping a message reacts with this, or takes it back if it's already your reaction. */
const val DOUBLE_TAP_REACTION = "❤️"

/**
 * A heart that springs up over a message and fades away, each time [pops] goes up: the sign that a
 * double tap has reacted. Lay it over the bubble; it can grow past the bubble's edges.
 */
@Composable
fun HeartPop(pops: Int, modifier: Modifier = Modifier) {
    val scale = remember { Animatable(0f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(pops) {
        if (pops == 0) return@LaunchedEffect
        alpha.snapTo(1f)
        scale.snapTo(0f)
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        delay(250)
        alpha.animateTo(0f, tween(250))
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(
            DOUBLE_TAP_REACTION,
            fontSize = 40.sp,
            modifier = Modifier
                // Measure at full size even over a one-line bubble, so the heart isn't cut off.
                .wrapContentSize(unbounded = true)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    this.alpha = alpha.value
                },
        )
    }
}
